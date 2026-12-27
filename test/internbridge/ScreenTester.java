package internbridge;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import internbridge.app.AppServices;
import internbridge.gui.ChoiceBox;
import internbridge.gui.FormField;
import internbridge.gui.MainPanel;
import internbridge.gui.Place;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;

/**
 * The hands and eyes for testing screens: type, press, choose and read.
 * The test classes of the later GUI stages extend it. No window is opened.
 */
public abstract class ScreenTester {
    protected static final String PASSWORD = "password1";

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    protected AppServices services;
    protected MainPanel panel;

    /** Something that the event thread should do for the test. */
    protected abstract static class Step implements Runnable {
        private Throwable problem;

        abstract void act() throws Exception;

        @Override
        public void run() {
            try {
                act();
            } catch (Throwable e) {
                problem = e;
            }
        }

        void now() throws Exception {
            SwingUtilities.invokeAndWait(this);
            if (problem != null) {
                throw new AssertionError(problem.getMessage(), problem);
            }
        }
    }

    protected void openProgram() throws Exception {
        services = new AppServices(folder.getRoot().toPath());
        new Step() {
            void act() {
                panel = new MainPanel(services);
            }
        }.now();
    }

    protected void go(final Place place) throws Exception {
        new Step() {
            void act() {
                panel.open(place);
            }
        }.now();
    }

    private static void collect(Container from, List<Component> found) {
        for (Component each : from.getComponents()) {
            if (each.isVisible()) {
                found.add(each);
                if (each instanceof Container) {
                    collect((Container) each, found);
                }
            }
        }
    }

    protected List<Component> visible() {
        List<Component> found = new ArrayList<>();
        collect(panel, found);
        return found;
    }

    /** Everything on one screen, also when another one is in front of it. */
    protected String readBehind(final Place place) throws Exception {
        final List<Component> found = new ArrayList<>();
        new Step() {
            void act() {
                collect(panel.getScreen(place), found);
            }
        }.now();
        return textOf(found);
    }

    protected String read() throws Exception {
        return textOf(null);
    }

    /** null means everything that is visible now. */
    private String textOf(final List<Component> given) throws Exception {
        final StringBuilder words = new StringBuilder();
        new Step() {
            void act() {
                for (Component each : given == null ? visible() : given) {
                    if (each instanceof JLabel) {
                        words.append(((JLabel) each).getText()).append('\n');
                    } else if (each instanceof AbstractButton) {
                        words.append(((AbstractButton) each).getText()).append('\n');
                    } else if (each instanceof JTextComponent
                            && !(each instanceof JPasswordField)) {
                        words.append(((JTextComponent) each).getText()).append('\n');
                    }
                }
            }
        }.now();
        return words.toString();
    }

    protected void see(String words) throws Exception {
        String all = read();
        assertTrue("'" + words + "' is not in:\n" + all, all.contains(words));
    }

    protected void doNotSee(String words) throws Exception {
        String all = read();
        assertTrue("'" + words + "' is in:\n" + all, !all.contains(words));
    }

    protected void waitFor(String words) throws Exception {
        for (int i = 0; i < 800 && !read().contains(words); i++) {
            Thread.sleep(25);
        }
        see(words);
    }

    protected void waitUntilGone(String words) throws Exception {
        for (int i = 0; i < 800 && read().contains(words); i++) {
            Thread.sleep(25);
        }
        doNotSee(words);
    }

    /** Finds a form box or a filter by its name. */
    private Component named(String name) {
        for (Component each : visible()) {
            if (each instanceof FormField || each instanceof ChoiceBox) {
                for (Component part : ((Container) each).getComponents()) {
                    if (part instanceof JLabel && ((JLabel) part).getText().equals(name)) {
                        return each;
                    }
                }
            }
        }
        throw new AssertionError("There is no box " + name);
    }

    protected FormField box(String name) {
        return (FormField) named(name);
    }

    protected ChoiceBox filter(String name) {
        return (ChoiceBox) named(name);
    }

    protected void type(final String name, final String text) throws Exception {
        new Step() {
            void act() {
                box(name).setText(text);
            }
        }.now();
    }

    protected void choose(final String filter, final String choice) throws Exception {
        new Step() {
            void act() {
                filter(filter).choose(choice);
            }
        }.now();
    }

    protected AbstractButton button(String name) {
        AbstractButton last = null;
        for (Component each : visible()) {
            if (each instanceof AbstractButton
                    && name.equals(((AbstractButton) each).getText())) {
                last = (AbstractButton) each;
            }
        }
        assertNotNull("There is no button " + name, last);
        return last;
    }

    /** Finds a part by the name that a screen reader says, for example "Edit CV". */
    private Component spoken(String name) {
        for (Component each : visible()) {
            if ((each instanceof AbstractButton || each instanceof JTextComponent)
                    && name.equals(each.getAccessibleContext().getAccessibleName())) {
                return each;
            }
        }
        throw new AssertionError("There is no part named " + name);
    }

    /** For checkboxes and for buttons that are there several times. */
    protected void pressSpoken(final String name) throws Exception {
        new Step() {
            void act() {
                ((AbstractButton) spoken(name)).doClick(0);
            }
        }.now();
    }

    protected boolean isTicked(String name) {
        return ((AbstractButton) spoken(name)).isSelected();
    }

    /** For a box with several lines, like the notes. */
    protected void write(final String name, final String text) throws Exception {
        new Step() {
            void act() {
                ((JTextComponent) spoken(name)).setText(text);
            }
        }.now();
    }

    protected String written(String name) {
        return ((JTextComponent) spoken(name)).getText();
    }

    protected void press(final String name) throws Exception {
        new Step() {
            void act() {
                button(name).doClick(0);
            }
        }.now();
    }

    /** A real mouse event on the area behind a text, for example on a card. */
    protected void clickCard(final String title) throws Exception {
        new Step() {
            void act() {
                Component card = button(title).getParent();
                while (card.getMouseListeners().length == 0) {
                    card = card.getParent();   // like Swing: the next one behind it
                }
                card.dispatchEvent(new MouseEvent(card, MouseEvent.MOUSE_CLICKED, 0L, 0,
                        5, 5, 1, false));
            }
        }.now();
    }

    protected void logIn(String email) throws Exception {
        type("Email", email);
        type("Password", PASSWORD);
        press("Log in");
    }

    protected Path data(String name) {
        return folder.getRoot().toPath().resolve("data").resolve(name);
    }

    protected String file(String name) throws Exception {
        return Files.exists(data(name)) ? Files.readString(data(name)) : "";
    }
}
