package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.User;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.event.ActionListener;
import java.util.List;
import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/**
 * A page with a list on one side and the chosen item on the other.
 *
 * This class does the loading, choosing and messages. A subclass says which
 * items there are and what stands on both sides. T is the kind of item: an
 * ActivityRecord for students, a ReviewItem or a backup for administrators.
 * So the same code works for all of them, and Java still checks the types.
 */
public abstract class ListScreen<T> extends Screen implements ActionListener {
    private final JPanel messageArea = Theme.column();
    protected final JPanel extra = Theme.column();   // a subclass may use it
    private final JPanel list = Theme.column();
    private final JPanel side = Theme.column();
    private final JScrollPane listArea;
    private final JScrollPane sideArea;

    private List<T> items;   // null until the first loading
    private String chosenId;                // the ID of the item, or null
    private boolean goToChosen = false;     // scroll to it after loading
    private boolean refused = false;        // another record could not be opened
    private boolean busy = false;           // a change is being stored
    private String focusNext;               // the part for the next key, or null
    private LoadTask newest;                // older answers are ignored
    protected boolean asking = false;       // "do you really want to remove it?"

    /**
     * One side has a fixed width, and the other one takes the rest. With
     * listWidth 0 the side has sideWidth, otherwise the list has listWidth.
     */
    protected ListScreen(AppServices services, Navigator navigator, String title,
            String explanation, int listWidth, int sideWidth) {
        super(services, navigator);
        JPanel head = Theme.column();
        head.add(Theme.label(title, 26, true, Theme.INK));
        head.add(Box.createVerticalStrut(3));
        head.add(Theme.paragraph(explanation, 15, false, Theme.GREY, 640));
        head.add(Box.createVerticalStrut(10));
        head.add(messageArea);
        head.add(extra);
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        Theme.space(top, 22, 28, 4, 28);
        top.add(head, BorderLayout.CENTER);

        listArea = scrollable(list, 28, 10);
        sideArea = scrollable(side, 4, 24);
        add(top, BorderLayout.NORTH);
        if (listWidth == 0) {
            sideArea.setPreferredSize(new Dimension(sideWidth, 0));
            add(listArea, BorderLayout.CENTER);
            add(sideArea, BorderLayout.EAST);
        } else {
            listArea.setPreferredSize(new Dimension(listWidth, 0));
            add(listArea, BorderLayout.WEST);
            add(sideArea, BorderLayout.CENTER);
        }
    }

    private static JScrollPane scrollable(JPanel content, int left, int right) {
        Page page = new Page(new BorderLayout(), Theme.GROUND);
        Theme.space(page, 4, left, 24, right);
        page.add(content, BorderLayout.NORTH);
        return page.inScrollArea();
    }

    // ---------- What a subclass must say ----------

    /** Runs in the background. */
    protected abstract List<T> readItems(User person)
            throws InvalidInputException, DataStorageException;

    protected abstract String idOf(T item);

    /** Fills the list. It can also be empty. */
    protected abstract void fillList(JPanel list, List<T> items);

    /** Fills the other side for the chosen item. */
    protected abstract void fillSide(JPanel side, T chosen);

    /** The beginning of the message when the files cannot be read. */
    protected String problemStart() {
        return "This page cannot be shown. ";
    }

    /** Another record was chosen, or everybody was logged out. */
    protected abstract void forgetTyping();

    /** What must be stored before another record is opened, or null. */
    protected String unsavedText() {
        return null;
    }

    // ---------- Loading and choosing ----------

    @Override
    public void refresh() {
        if (asking) {
            asking = false;
            if (items != null) {
                draw();   // an old question is not asked again
            }
        }
        showMessage(takeMessage(), true);
        if (refused) {
            refused = false;
            showMessage(unsavedText(), false);
        }
        if (items == null) {
            list.removeAll();
            list.add(Theme.label("Loading ...", 16, false, Theme.GREY));
        }
        load(null);
    }

    /** Reads the files again. The message appears together with the result. */
    protected void load(String message) {
        newest = new LoadTask(navigator.getUser(), message);
        newest.execute();
    }

    @Override
    public void clear() {
        setMessage(null);
        showMessage(null, true);
        items = null;
        chosenId = null;
        refused = false;
        newest = null;
        busy = false;
        asking = false;
        focusNext = null;
        forgetTyping();
        list.removeAll();
        side.removeAll();
    }

    /** Called from another screen: this record should be open. */
    public void choose(String id) {
        refused = !id.equals(chosenId) && unsavedText() != null;
        if (!refused) {   // typed notes must not disappear
            open(id);
            goToChosen = true;
        }
    }

    private void open(String id) {
        asking = false;
        if (!id.equals(chosenId)) {
            chosenId = id;
            forgetTyping();
            sideArea.getVerticalScrollBar().setValue(0);
        }
    }

    /** Called by a click on a card. */
    void click(String id) {
        showMessage(null, true);
        if (!id.equals(chosenId) && unsavedText() != null) {
            showMessage(unsavedText(), false);
            return;
        }
        open(id);
        draw();
    }

    protected boolean isChosen(T item) {
        return idOf(item).equals(chosenId);
    }

    private T findChosen() {
        for (T each : items) {
            if (isChosen(each)) {
                return each;
            }
        }
        return null;
    }

    /** Draws both sides again. Neither of them jumps to another place. */
    protected void draw() {
        int listPlace = listArea.getVerticalScrollBar().getValue();
        int sidePlace = sideArea.getVerticalScrollBar().getValue();
        String focused = FocusFinder.nameOfFocused(list, side);
        if (findChosen() == null) {
            chosenId = items.isEmpty() ? null : idOf(items.get(0));
            forgetTyping();
        }
        list.removeAll();
        fillList(list, items);
        side.removeAll();
        if (chosenId != null) {
            fillSide(side, findChosen());
        }
        revalidate();
        repaint();
        validate();   // arrange now, because the places below depend on it
        listArea.getVerticalScrollBar().setValue(listPlace);
        sideArea.getVerticalScrollBar().setValue(sidePlace);
        if (goToChosen) {
            goToChosen = false;
            scrollToChosen();
        }
        if (focusNext != null) {
            showPart(FocusFinder.findNamed(side, focusNext));
        }
        if (focused != null) {
            focusAgain(focusNext == null ? focused : focusNext);
        } else if (chosenId != null) {
            FocusFinder.rescue(findCard());
        }
        focusNext = null;
    }

    // ---------- The keyboard stays where it was ----------

    /** A new question may be below the visible part of the page. */
    private static void showPart(Component part) {
        if (part instanceof JComponent) {
            ((JComponent) part).scrollRectToVisible(
                    new Rectangle(0, -8, part.getWidth(), part.getHeight() + 32));
        }
    }

    /** After the next drawing this part is visible and has the keyboard. */
    void focusNext(String name) {
        focusNext = name;
    }

    private void focusAgain(String name) {
        Component part = FocusFinder.findNamed(side, name);
        if (part == null) {
            part = FocusFinder.findNamed(list, name);
        }
        if (part == null) {
            part = findCard();   // it is gone: take the card
        }
        if (part != null) {
            part.requestFocusInWindow();
        }
    }

    /** The title of the chosen card, or null if the list does not show it. */
    private Component findCard() {
        for (Component each : list.getComponents()) {
            if (each instanceof ChoiceCard && ((ChoiceCard) each).isChosen()) {
                return ((ChoiceCard) each).getTitle();
            }
        }
        return null;
    }

    private void scrollToChosen() {
        for (Component each : list.getComponents()) {
            if (each instanceof ChoiceCard && ((ChoiceCard) each).isChosen()) {
                list.scrollRectToVisible(new Rectangle(each.getBounds()));
            }
        }
    }

    private class LoadTask extends BackgroundTask<List<T>> {
        private final User person;
        private final String message;   // what was changed before, or null

        LoadTask(User person, String message) {
            this.person = person;
            this.message = message;
        }

        @Override
        protected List<T> work()
                throws InvalidInputException, DataStorageException {
            return readItems(person);
        }

        @Override
        protected void succeeded(List<T> found) {
            if (this == newest) {
                items = found;
                draw();
                showDone();
            }
        }

        @Override
        protected void failed(String problem) {
            if (this == newest) {
                items = null;
                list.removeAll();
                side.removeAll();
                list.add(Theme.banner(problemStart() + problem,
                        Theme.PALE_RED, Theme.RED, 340));
                showDone();
                revalidate();
                repaint();
            }
        }

        private void showDone() {
            if (message != null) {
                showMessage(message, true);
            }
        }
    }

    // ---------- Changing ----------

    /** One change after the other. A second click meanwhile does nothing. */
    void change(BackgroundTask<String> task) {
        if (!busy) {
            busy = true;
            task.execute();
        }
    }

    /** Called by the task when it is over. Then the files are read again. */
    void changeIsOver(User person, String message, boolean worked) {
        if (person != navigator.getUser()) {
            return;   // that person has logged out meanwhile
        }
        busy = false;
        if (worked) {
            asking = false;
            load(message);   // the message appears together with the new state
        } else {
            showMessage(message, false);
            load(null);
        }
    }

    protected void showMessage(String text, boolean good) {
        messageArea.removeAll();
        if (text != null) {
            messageArea.add(Theme.banner(text, good ? Theme.PALE_GREEN : Theme.PALE_RED,
                    good ? Theme.GREEN_HOVER : Theme.RED, 600));
            messageArea.add(Box.createVerticalStrut(8));
        }
        messageArea.revalidate();
        messageArea.repaint();
    }
}
