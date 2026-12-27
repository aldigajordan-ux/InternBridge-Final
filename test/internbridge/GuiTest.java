package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.gui.BackgroundTask;
import internbridge.gui.FormField;
import internbridge.gui.MainPanel;
import internbridge.gui.Place;
import internbridge.gui.Theme;
import internbridge.model.Opportunity;
import internbridge.model.SourceReference;
import internbridge.model.Student;
import java.awt.Component;
import java.awt.Container;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Uses the screens like a person: types into boxes, presses buttons and
 * reads what is shown. No window is opened, so it also works without a
 * screen. Whether it LOOKS right, only a person can see.
 */
public class GuiTest {
    private static final String PASSWORD = "password1";

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private AppServices services;
    private MainPanel panel;

    @Before
    public void prepare() throws Exception {
        services = new AppServices(folder.getRoot().toPath());
        services.getAccounts().registerStudent("Sara Bekele", "sara@example.com", PASSWORD);
        open();
    }

    // ---------- Helpers: the hands and eyes of a person ----------

    /** Something that the event thread should do for the test. */
    private abstract static class Step implements Runnable {
        private Exception problem;

        abstract void act() throws Exception;

        @Override
        public void run() {
            try {
                act();
            } catch (Exception e) {
                problem = e;
            }
        }

        void now() throws Exception {
            SwingUtilities.invokeAndWait(this);
            if (problem != null) {
                throw problem;
            }
        }
    }

    private void open() throws Exception {
        new Step() {
            void act() {
                panel = new MainPanel(services);
            }
        }.now();
    }

    private void go(final Place place) throws Exception {
        new Step() {
            void act() {
                panel.open(place);
            }
        }.now();
    }

    /** Everything visible: hidden screens and hidden messages are left out. */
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

    private List<Component> visible() {
        List<Component> found = new ArrayList<>();
        collect(panel, found);
        return found;
    }

    /** All words on the screen. Passwords are dots, so they are left out. */
    private String read() throws Exception {
        final StringBuilder words = new StringBuilder();
        new Step() {
            void act() {
                for (Component each : visible()) {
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

    /** Also what is hidden now. */
    private static String allTexts(Container from) {
        StringBuilder words = new StringBuilder();
        for (Component each : from.getComponents()) {
            if (each instanceof JLabel) {
                words.append(((JLabel) each).getText()).append('\n');
            } else if (each instanceof JTextComponent) {
                words.append(((JTextComponent) each).getText()).append('\n');
            } else if (each instanceof Container) {
                words.append(allTexts((Container) each));
            }
        }
        return words.toString();
    }

    private void see(String words) throws Exception {
        String all = read();
        assertTrue("'" + words + "' is not in:\n" + all, all.contains(words));
    }

    /** Waits for the background work, at most 20 seconds. */
    private void waitFor(String words) throws Exception {
        for (int i = 0; i < 400 && !read().contains(words); i++) {
            Thread.sleep(50);
        }
        see(words);
    }

    private FormField box(String name) {
        for (Component each : visible()) {
            if (each instanceof FormField) {
                for (Component part : ((FormField) each).getComponents()) {
                    if (part instanceof JLabel && ((JLabel) part).getText().equals(name)) {
                        return (FormField) each;
                    }
                }
            }
        }
        throw new AssertionError("There is no box " + name);
    }

    private void type(final String name, final String text) throws Exception {
        new Step() {
            void act() {
                box(name).setText(text);
            }
        }.now();
    }

    /** The last one, because the side bar can have a line with the same name. */
    private void press(String name) throws Exception {
        press(name, null);
    }

    /** With a busy text: a double click, and the second one finds it busy. */
    private void press(final String name, final String busy) throws Exception {
        new Step() {
            void act() {
                AbstractButton last = null;
                for (Component each : visible()) {
                    if (each instanceof AbstractButton
                            && name.equals(((AbstractButton) each).getText())) {
                        last = (AbstractButton) each;
                    }
                }
                assertNotNull("There is no button " + name, last);
                last.doClick(0);
                if (busy != null) {
                    assertEquals(busy, last.getText());
                    last.doClick(0);
                }
            }
        }.now();
    }

    private void logIn(String email, String password) throws Exception {
        type("Email", email);
        type("Password", password);
        press("Log in");
    }

    private void fillForm(String email) throws Exception {
        type("Full name *", "Hana Girma");
        type("Email *", email);
        type("Password *", PASSWORD);
        type("Password again *", PASSWORD);
    }

    private int countStudents() throws Exception {
        String text = Files.readString(data("students.json"));
        return text.split("\"id\"").length - 1;
    }

    private Path data(String name) {
        return folder.getRoot().toPath().resolve("data").resolve(name);
    }

    private Opportunity listing(String id, String title, String source) throws Exception {
        Opportunity listing = new Opportunity(id, title);
        listing.addSource(new SourceReference(source, "https://example.com/" + id,
                LocalDate.now()));
        services.getOpportunities().save(listing);
        return listing;
    }

    // ---------- Welcome ----------

    @Test
    public void theFirstScreenIsWelcomeForAGuest() throws Exception {
        assertEquals(Place.WELCOME, panel.getCurrent());
        assertNull(panel.getUser());
        waitFor("There is nothing from Ethiopia or Telegram yet.");
        assertFalse(read().contains("Log out"));
    }

    @Test
    public void localListingsAreShownWithTheirSource() throws Exception {
        Opportunity near = listing("a", "Electrical Intern", "Sample data");
        near.setCountry("Ethiopia");
        near.setDeadline(LocalDate.now().plusDays(5));
        services.getOpportunities().save(near);
        Opportunity hidden = listing("b", "Bad Offer", "Sample data");
        hidden.setCountry("Ethiopia");
        hidden.hide("It asks for a fee", java.time.LocalDateTime.now());
        services.getOpportunities().save(hidden);
        listing("c", "Intern in Berlin", "OpenIntern");
        go(Place.WELCOME);
        waitFor("Electrical Intern");
        see("Not stated, Ethiopia");
        see("Source: Sample data");
        see("5 days left");
        assertFalse(read().contains("Bad Offer"));
        assertFalse(read().contains("Berlin"));
    }

    /** Swing would show such a title as a web page, and could load pictures. */
    @Test
    public void aTitleIsNeverReadAsAWebPage() throws Exception {
        Opportunity odd = listing("a", "<html><h1>Win money</h1>", "Sample data");
        odd.setCountry("Ethiopia");
        services.getOpportunities().save(odd);
        go(Place.WELCOME);
        waitFor("<html><h1>Win money</h1>");
        for (Component each : visible()) {
            if (each instanceof JLabel) {
                assertNull(((JLabel) each).getClientProperty("html"));
            }
        }
    }

    @Test
    public void theLoginWorksEvenWhenTheListingsAreDamaged() throws Exception {
        Files.writeString(data("opportunities.json"), "[{");
        open();
        waitFor("The listings cannot be shown. Storage problem:");
        logIn("sara@example.com", PASSWORD);
        waitFor("Welcome, Sara Bekele");
    }

    // ---------- Login and logout ----------

    @Test
    public void aStudentLogsInAndOut() throws Exception {
        logIn(" Sara@Example.com ", PASSWORD);
        waitFor("Welcome, Sara Bekele");
        assertEquals(Place.HOME, panel.getCurrent());
        see("Student");
        see("University\nNot stated");
        press("Log out");
        assertNull(panel.getUser());
        assertEquals(Place.WELCOME, panel.getCurrent());
        assertEquals("", box("Email").getText());
        assertEquals("", box("Password").getText());
        assertFalse(read().contains("Sara"));
        // Also the home page, which is hidden now, has forgotten the person.
        assertFalse(allTexts(panel).contains("Sara"));
    }

    @Test
    public void anAdministratorIsRecognized() throws Exception {
        services.getAccounts().registerAdministrator(null, "Abel", "a@example.com", PASSWORD);
        logIn("a@example.com", PASSWORD);
        waitFor("Welcome, Abel");
        see("Administrator");
        assertFalse(read().contains("University"));
    }

    /** The two answers must be equal, or a stranger learns who has an account. */
    @Test
    public void aWrongLoginSaysNotWhatIsWrong() throws Exception {
        waitFor("There is nothing from Ethiopia or Telegram yet.");
        logIn("sara@example.com", "password2");
        waitFor("The email or password is not correct.");
        String first = read();
        assertEquals("password2", box("Password").getText());   // easy to correct
        logIn("sara@example.com", "");
        see("Please type your password.");
        logIn("nobody@example.com", "password2");
        waitFor("The email or password is not correct.");
        assertEquals(first.replace("sara@", "nobody@"), read());
        assertNull(panel.getUser());
        assertEquals(Place.WELCOME, panel.getCurrent());
    }

    @Test
    public void emptyBoxesAreExplained() throws Exception {
        press("Log in");
        see("Please type your email.");
        type("Email", "s");
        assertFalse(read().contains("Please type your email."));   // gone while typing
    }

    @Test
    public void whileCheckingASecondClickDoesNothing() throws Exception {
        type("Email", "sara@example.com");
        type("Password", PASSWORD);
        press("Log in", "Checking ...");
        waitFor("Welcome, Sara Bekele");
    }

    @Test
    public void damagedAccountsAreAStorageProblemAndNotAWrongPassword() throws Exception {
        Files.writeString(data("students.json"), "{oops");
        logIn("sara@example.com", PASSWORD);
        waitFor("Storage problem:");
        assertEquals("{oops", Files.readString(data("students.json")));
        see("Log in");   // and one can try again
    }

    @Test
    public void nobodyIsLoggedOutByNavigation() throws Exception {
        go(Place.HOME);
        assertEquals(Place.WELCOME, panel.getCurrent());   // a guest has no home
        logIn("sara@example.com", PASSWORD);
        waitFor("Welcome, Sara Bekele");
        go(Place.WELCOME);
        assertEquals(Place.HOME, panel.getCurrent());
        go(Place.REGISTER);
        assertEquals(Place.HOME, panel.getCurrent());
        assertEquals("Sara Bekele", panel.getUser().getFullName());
    }

    // ---------- Registration ----------

    @Test
    public void aNewStudentIsStoredAndLoggedIn() throws Exception {
        press("Create a student account");
        assertEquals(Place.REGISTER, panel.getCurrent());
        fillForm("hana@example.com");
        type("University", "Example University");
        type("Year of study", "3");
        type("Skills", "Python, AutoCAD");
        new Step() {
            void act() {
                for (Component each : visible()) {
                    if (each instanceof JCheckBox) {
                        ((JCheckBox) each).setSelected(true);
                    }
                }
            }
        }.now();
        press("Create account");
        waitFor("Your account is ready.");
        see("Welcome, Hana Girma");
        see("Example University");
        see("Graduated\nYes");
        see("autocad, python");
        // The console uses exactly this method.
        Student student = (Student) services.getAccounts().login("hana@example.com", PASSWORD);
        assertEquals(3, student.getYearOfStudy());
        go(Place.HOME);
        assertFalse(read().contains("Your account is ready."));   // shown once
    }

    @Test
    public void everyMistakeStandsUnderItsBox() throws Exception {
        go(Place.REGISTER);
        type("Email *", "sara@example.com");
        type("Password *", "short");
        type("Year of study", "x");
        press("Create account");
        waitFor("Your name is needed.");
        assertEquals("Your name is needed.", box("Full name *").getError());
        assertEquals("An account with this email already exists.", box("Email *").getError());
        assertEquals("The password must have at least 8 characters.",
                box("Password *").getError());
        assertEquals("The two passwords are different.", box("Password again *").getError());
        assertEquals("Please write the year as a number, like 3.",
                box("Year of study").getError());
        assertNull(box("University").getError());
        assertEquals(1, countStudents());
        assertNull(panel.getUser());
        // One is corrected. Only this message goes away.
        type("Full name *", "Hana");
        assertNull(box("Full name *").getError());
        assertNotNull(box("Email *").getError());
    }

    @Test
    public void aVisitToTheLoginKeepsWhatWasTyped() throws Exception {
        go(Place.REGISTER);
        type("Full name *", "Hana Girma");
        press("I already have one");
        assertEquals(Place.WELCOME, panel.getCurrent());
        press("Create a student account");
        assertEquals("Hana Girma", box("Full name *").getText());
    }

    /** Several students can share one computer. */
    @Test
    public void theNextPersonFindsEmptyBoxes() throws Exception {
        go(Place.REGISTER);
        fillForm("hana@example.com");
        press("Create account");
        waitFor("Welcome, Hana Girma");
        press("Log out");
        go(Place.REGISTER);
        for (String name : new String[] {"Full name *", "Email *", "Password *",
            "Password again *"}) {
            assertEquals("", box(name).getText());
        }
    }

    @Test
    public void aDoubleClickMakesOneAccount() throws Exception {
        go(Place.REGISTER);
        fillForm("hana@example.com");
        press("Create account", "Please wait");
        waitFor("Welcome, Hana Girma");
        assertEquals(2, countStudents());
    }

    @Test
    public void ifNothingCanBeStoredTheFormStaysFilled() throws Exception {
        go(Place.REGISTER);
        fillForm("hana@example.com");
        Files.writeString(data("students.json"), "{oops");
        press("Create account");
        waitFor("Storage problem:");
        assertEquals("Hana Girma", box("Full name *").getText());
        assertEquals("{oops", Files.readString(data("students.json")));
        assertNull(panel.getUser());
    }

    @Test
    public void anAmharicNameIsStoredAndHasLettersOnTheScreen() throws Exception {
        String name = "ሳራ በቀለ";
        go(Place.REGISTER);
        fillForm("hana@example.com");
        type("Full name *", name);
        press("Create account");
        waitFor("Welcome, " + name);
        assertEquals(name, services.getAccounts().login("hana@example.com", PASSWORD)
                .getFullName());
        assertEquals("This computer has no font for Amharic", -1,
                Theme.fontFor("Welcome, " + name, 28, true).canDisplayUpTo("Welcome, " + name));
    }

    // ---------- Secrets ----------

    @Test
    public void theScreenNeverShowsAPasswordOrItsHash() throws Exception {
        logIn("sara@example.com", PASSWORD);
        waitFor("Welcome, Sara Bekele");
        String all = read();
        assertFalse(all.contains(PASSWORD));
        assertFalse(all.contains("600000"));
        assertFalse(all.contains(panel.getUser().getPasswordHash()));
    }

    @Test
    public void aPasswordIsHiddenUntilSomebodyAsks() throws Exception {
        type("Password", PASSWORD);
        JPasswordField field = null;
        for (Component each : visible()) {
            if (each instanceof JPasswordField) {
                field = (JPasswordField) each;
            }
        }
        assertTrue(field.echoCharIsSet());
        press("Show");
        assertFalse(field.echoCharIsSet());
        press("Hide");
        assertTrue(field.echoCharIsSet());
        press("Show");
        logIn("sara@example.com", PASSWORD);
        waitFor("Welcome, Sara Bekele");
        press("Log out");
        assertTrue(field.echoCharIsSet());   // hidden again for the next person
    }

    // ---------- BackgroundTask ----------

    /** Writes down in which worker each part ran. */
    private static class Probe extends BackgroundTask<String> {
        private final Exception problem;
        private final StringBuffer log = new StringBuffer();

        Probe(Exception problem) {
            this.problem = problem;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            log.append(SwingUtilities.isEventDispatchThread() ? "work:window " : "work:back ");
            if (problem instanceof InvalidInputException) {
                throw (InvalidInputException) problem;
            }
            if (problem instanceof RuntimeException) {
                throw (RuntimeException) problem;
            }
            return "fine";
        }

        @Override
        protected void succeeded(String result) {
            log.append(SwingUtilities.isEventDispatchThread() ? "end:window " : "end:back ")
                    .append(result).append('.');
        }

        @Override
        protected void failed(String message) {
            log.append("failed ").append(message).append('.');
        }

        String runAndWait() throws Exception {
            execute();
            for (int i = 0; i < 200 && log.indexOf(".") < 0; i++) {
                Thread.sleep(20);
            }
            return log.toString();
        }
    }

    @Test
    public void slowWorkRunsBehindTheWindow() throws Exception {
        assertEquals("work:back end:window fine.", new Probe(null).runAndWait());
        assertEquals("work:back failed A mistake.",
                new Probe(new InvalidInputException("A mistake")).runAndWait());
    }

    /** A mistake in our program is told in plain words, without details. */
    @Test
    public void anUnexpectedProblemDoesNotEndTheProgram() throws Exception {
        java.io.PrintStream before = System.err;
        System.setErr(new java.io.PrintStream(new java.io.ByteArrayOutputStream()));
        try {
            String log = new Probe(new IllegalStateException("inner detail")).runAndWait();
            assertTrue(log, log.contains("failed Something unexpected happened"));
            assertFalse(log.contains("inner detail"));
        } catch (InterruptedException e) {
            fail("The test was stopped.");
        } finally {
            System.setErr(before);
        }
    }
}
