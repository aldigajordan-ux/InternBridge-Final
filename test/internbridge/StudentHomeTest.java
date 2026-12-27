package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.exception.InvalidInputException;
import internbridge.gui.Place;
import internbridge.gui.Questioner;
import internbridge.gui.StyledButton;
import internbridge.model.Opportunity;
import internbridge.model.SourceReference;
import internbridge.model.Student;
import internbridge.service.StudentActivityService;
import java.awt.Component;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import org.junit.Before;
import org.junit.Test;

/**
 * GUI stage 4: dashboard, notifications and profile. The tests press the
 * real buttons and then look at the screen and at the files.
 */
public class StudentHomeTest extends ScreenTester {
    private static final LocalDate TODAY = LocalDate.now();

    private StudentActivityService activity;
    private Student sara;

    /** Answers at once, and remembers what was asked. */
    private static class TestQuestioner implements Questioner {
        private boolean answer = false;
        private String asked;

        @Override
        public boolean isSure(String question) {
            asked = question;
            return answer;
        }
    }

    @Before
    public void prepare() throws Exception {
        openProgram();
        activity = services.getActivity();
        sara = services.getAccounts().registerStudent("Sara Bekele", "sara@example.com",
                PASSWORD);
        services.getAccounts().registerStudent("Musa Ali", "musa@example.com", PASSWORD);
        Opportunity power = make("power", "Electrical Intern");
        power.setOrganization("Example Power");
        power.setDeadline(TODAY.plusDays(5));
        services.getOpportunities().save(power);
        make("berlin", "Software Intern");
        go(Place.WELCOME);
    }

    private Opportunity make(String id, String title) throws Exception {
        Opportunity listing = new Opportunity(id, title);
        listing.addSource(new SourceReference("Demo Jobs, Telegram",
                "https://example.com/post/" + id, TODAY));
        listing.setDateCollected(TODAY);
        services.getOpportunities().save(listing);
        return listing;
    }

    private void hide(String id, String reason) throws Exception {
        Opportunity listing = services.getOpportunities().findById(id);
        listing.hide(reason, LocalDateTime.now());
        services.getOpportunities().save(listing);
    }

    /** Waits until the check after the login is over too. */
    private void enter(Place place, String result) throws Exception {
        if (panel.getUser() == null) {
            logIn("sara@example.com");
            waitFor("Recently published");
        }
        go(place);
        waitFor(result);
    }

    private boolean hasButton(String name) {
        for (Component each : visible()) {
            if (each instanceof AbstractButton
                    && name.equals(((AbstractButton) each).getText())) {
                return true;
            }
        }
        return false;
    }

    private int unread() {
        return ((StyledButton) button("Notifications")).getCount();
    }

    private void waitForUnread(int number) throws Exception {
        for (int i = 0; i < 400 && unread() != number; i++) {
            Thread.sleep(25);
        }
        assertEquals(number, unread());
    }

    private void waitForNotices(int number) throws Exception {
        for (int i = 0; i < 400
                && services.getNotices().findNotices(sara).size() != number; i++) {
            Thread.sleep(25);
        }
        assertEquals(number, services.getNotices().findNotices(sara).size());
    }

    // ---------- Dashboard ----------

    @Test
    public void anEmptyDashboardSaysWhatToDo() throws Exception {
        enter(Place.HOME, "Saved opportunities: 0. Applications: 0.");
        see("Welcome, Sara Bekele");
        see("0\nClosing within 7 days");
        see("0\nWaiting for a result");
        see("0\nDocuments not ready");
        see("0\nUnread notifications");
        see("There is no coming deadline.");
        see("You have not saved anything yet.");
        see("No applications yet.");
        see("Recent notifications\nNothing yet.");
        see("Software Intern");   // recently published
        see("Found today");
        doNotSee("Last change:");
        assertEquals(0, unread());
    }

    @Test
    public void theDashboardShowsTheStoredRecords() throws Exception {
        activity.save(sara, "power");
        activity.addDocuments(sara, "power", "CV, Transcript");
        activity.switchDocument(sara, "power", "CV");
        activity.recordApplication(sara, "berlin", TODAY, "");
        enter(Place.HOME, "Saved opportunities: 1. Applications: 1.");
        waitForUnread(1);   // the deadline
        waitFor("1\nUnread notifications");
        see("1\nClosing within 7 days");
        see("1\nWaiting for a result");
        see("1\nDocuments not ready");
        see("5 days left");
        see("Documents: 1 of 2 ready");
        see("Applied\n1\n");
        see("Interview\n0\n");
        see("Last change: Software Intern, Applied since ");
        see("Unread: Deadline soon, ");
    }

    @Test
    public void theDashboardChangesWithTheRecords() throws Exception {
        enter(Place.HOME, "Saved opportunities: 0.");
        activity.save(sara, "berlin");   // for example in the console
        go(Place.DISCOVER);
        go(Place.HOME);
        waitFor("Saved opportunities: 1.");
        see("1 saved listing does not state a deadline.");
        activity.removeSaved(sara, "berlin");
        go(Place.HOME);
        waitFor("Saved opportunities: 0.");
    }

    @Test
    public void theDashboardLeadsToEveryPage() throws Exception {
        activity.save(sara, "power");
        String[] buttons = {"Find opportunities", "Open saved opportunities",
            "Open my applications", "Open notifications", "Open my profile"};
        Place[] places = {Place.DISCOVER, Place.SAVED, Place.APPLICATIONS, Place.NOTICES,
            Place.PROFILE};
        enter(Place.HOME, "Saved opportunities: 1.");
        for (int i = 0; i < buttons.length; i++) {
            go(Place.HOME);
            press(buttons[i]);
            assertEquals(places[i], panel.getCurrent());
        }
    }

    @Test
    public void aRowOpensItsRecordOrItsListing() throws Exception {
        activity.save(sara, "power");
        enter(Place.HOME, "Saved opportunities: 1.");
        clickCard("Software Intern");   // only in "Recently published"
        assertEquals(Place.DETAILS, panel.getCurrent());
        waitFor("Save this opportunity");
        press("Back");
        assertEquals(Place.HOME, panel.getCurrent());
        activity.save(sara, "berlin");
        go(Place.HOME);
        waitFor("Saved opportunities: 2.");
        new Step() {   // the first one stands in "Upcoming deadlines"
            void act() {
                for (Component each : visible()) {
                    if (each instanceof AbstractButton && ((AbstractButton) each).getText()
                            .equals("Electrical Intern")) {
                        ((AbstractButton) each).doClick(0);
                        return;
                    }
                }
            }
        }.now();
        assertEquals(Place.SAVED, panel.getCurrent());
        waitFor("Deadline: " + internbridge.app.DisplayText.longDate(TODAY.plusDays(5)));
    }

    /** One damaged file does not hide the rest, and is not overwritten. */
    @Test
    public void aDamagedFileHidesOnlyItsOwnPart() throws Exception {
        Files.writeString(data("notifications.json"), "{ damaged");
        enter(Place.HOME, "Your notifications cannot be shown.");
        see("Saved opportunities: 0. Applications: 0.");
        doNotSee("Unread notifications");
        go(Place.NOTICES);
        waitFor("Your notifications cannot be shown.");
        assertFalse(button("Mark all as read").isEnabled());
        assertEquals("{ damaged", file("notifications.json"));
        Files.delete(data("notifications.json"));
        Files.writeString(data("saved.json"), "{ damaged");
        go(Place.HOME);
        waitFor("Your records cannot be shown.");
        waitFor("Software Intern");
        assertEquals("{ damaged", file("saved.json"));
    }

    // ---------- Notifications ----------

    @Test
    public void theLoginChecksForNotifications() throws Exception {
        activity.save(sara, "power");
        logIn("sara@example.com");
        waitFor("Welcome, Sara Bekele");
        waitForUnread(1);
        enter(Place.NOTICES, "'Electrical Intern' closes on ");
        see("Deadline soon\nUnread\n");
        see("InternBridge sends no email, SMS or phone messages.");
        waitForNotices(1);   // the second check made no second one
    }

    @Test
    public void openingWhatANotificationIsAboutReadsIt() throws Exception {
        activity.save(sara, "power");   // and berlin is not saved
        activity.recordApplication(sara, "berlin", TODAY, "About berlin");
        hide("berlin", "It asks for money");
        enter(Place.NOTICES, "'Software Intern' was hidden. Reason: It asks for money.");
        waitForUnread(2);
        press("My application");
        assertEquals(Place.APPLICATIONS, panel.getCurrent());
        waitFor("About berlin");
        waitForUnread(1);
        go(Place.NOTICES);
        waitFor("closes on");
        choose("Show", "Deadlines soon");
        press("My saved record");
        assertEquals(Place.SAVED, panel.getCurrent());
        waitFor("5 days left)");
        waitForUnread(0);
        go(Place.NOTICES);
        waitFor("closes on");
        press("Open the listing");
        assertEquals(Place.DETAILS, panel.getCurrent());
        waitFor("Electrical Intern");
        press("Back");
        assertEquals(Place.NOTICES, panel.getCurrent());
    }

    @Test
    public void notificationsAreMarkedOneByOneOrTogether() throws Exception {
        activity.save(sara, "power");
        services.getNotices().sendToAllStudents(services.getAccounts().registerAdministrator(
                null, "Abel", "abel@example.com", PASSWORD), "The library is closed.");
        services.getNotices().sendToAllStudents(services.getAccounts().login(
                "abel@example.com", PASSWORD), "The library is open.");
        enter(Place.NOTICES, "The library is closed.");
        waitForUnread(3);
        pressSpoken("Mark as read: The library is closed.");
        waitForUnread(2);
        waitFor("System notice\nUnread\n");
        press("Mark all as read");
        waitFor("All notifications are marked as read.");
        waitForUnread(0);
        doNotSee("\nUnread\n");
        assertFalse(hasButton("Mark as read"));
        assertFalse(button("Mark all as read").isEnabled());
        openProgram();
        logIn("sara@example.com");
        waitFor("0\nUnread notifications");
        go(Place.NOTICES);
        waitFor("The library is closed.");
        assertFalse(hasButton("Mark as read"));
    }

    @Test
    public void theFilterShowsOneKind() throws Exception {
        activity.save(sara, "power");
        services.getNotices().sendToAllStudents(services.getAccounts().registerAdministrator(
                null, "Abel", "abel@example.com", PASSWORD), "The library is closed.");
        enter(Place.NOTICES, "The library is closed.");
        waitFor("closes on");
        choose("Show", "System notices");
        see("The library is closed.");
        doNotSee("closes on");
        choose("Show", "Expired or closed");
        see("No notification fits this choice");
        choose("Show", null);
        see("closes on");
    }

    @Test
    public void aSummaryShowsItsListings() throws Exception {
        services.getAccounts().addSkills(sara, "software, electrical");
        enter(Place.NOTICES, "2 listings match your profile: ");
        doNotSee("choose 1 and then M");
        assertFalse(hasButton("Software Intern"));
        press("Show the 2 listings");
        press("Hide the listings");
        assertFalse(hasButton("Software Intern"));
        press("Show the 2 listings");
        press("Software Intern");
        assertEquals(Place.DETAILS, panel.getCurrent());
        waitFor("Save this opportunity");
        waitForUnread(0);
    }

    @Test
    public void aListingThatIsGoneIsExplained() throws Exception {
        activity.save(sara, "power");
        services.getNotices().checkAll(sara);
        services.getOpportunities().delete("power");
        enter(Place.NOTICES, "The listing cannot be opened any more.");
        assertFalse(hasButton("Open the listing"));
        assertTrue(hasButton("My saved record"));
    }

    // ---------- Profile ----------

    @Test
    public void theProfileIsEditedAndStaysAfterARestart() throws Exception {
        enter(Place.PROFILE, "sara@example.com");
        assertEquals("Sara Bekele", box("Full name").getText());
        type("Full name", "Sara B. Tolosa");
        type("University", " SIT ");
        type("Field of study", "Electrical Engineering");
        type("Year of study", "3");
        press("I have already graduated");
        press("Save changes");
        waitFor("Your profile is saved.");
        assertEquals("SIT", box("University").getText());
        type("Full name", "Sara B.");
        press("Save changes");
        waitFor("\nSara B.\nStudent\n");   // in the side bar
        type("Full name", "Sara B. Tolosa");
        press("Save changes");
        waitFor("\nSara B. Tolosa\nStudent\n");
        openProgram();
        logIn("sara@example.com");
        waitFor("Welcome, Sara B. Tolosa");
        go(Place.PROFILE);
        assertEquals("Electrical Engineering", box("Field of study").getText());
        assertEquals("3", box("Year of study").getText());
        assertTrue(button("I have already graduated").isSelected());
    }

    @Test
    public void mistakesStandUnderTheirBoxes() throws Exception {
        enter(Place.PROFILE, "sara@example.com");
        String before = file("students.json");
        type("Full name", "  ");
        type("Year of study", "9");
        type("University", "SIT");
        press("Save changes");
        waitFor("Your name is needed.");
        assertEquals("The year must be from 0 to 8.", box("Year of study").getError());
        assertEquals("SIT", box("University").getText());   // typing is not lost
        assertEquals(before, file("students.json"));
        press("Undo my changes");
        assertEquals("Sara Bekele", box("Full name").getText());
        assertEquals("", box("University").getText());
        assertEquals(null, box("Year of study").getError());
    }

    @Test
    public void typedChangesSurviveAVisitElsewhere() throws Exception {
        enter(Place.PROFILE, "sara@example.com");
        type("University", "SIT");
        go(Place.DISCOVER);
        go(Place.PROFILE);
        see("This is not saved yet: your changes in My profile.");
        Thread.sleep(300);   // the file is read again, and the typing stays
        assertEquals("SIT", box("University").getText());
        press("Save changes");
        waitFor("Your profile is saved.");
        doNotSee("This is not saved yet");
    }

    @Test
    public void skillsAreAddedAndRemoved() throws Exception {
        enter(Place.PROFILE, "No skills yet.");
        press("Add");
        waitFor("The list of skills is needed.");
        type("Add skills", "Java, SQL, java");
        press("Add");
        waitFor("2 skills are added.");
        assertEquals("", box("Add skills").getText());
        type("Add skills", "JAVA");
        press("Add");
        waitFor("Nothing new");
        pressSpoken("Remove java");
        waitFor("'java' is removed.");
        openProgram();
        logIn("sara@example.com");
        waitFor("Skills\nsql");
        assertEquals(1, ((Student) panel.getUser()).getSkills().size());
    }

    /** The keyboard would jump from a switched off button to a skill. */
    @Test
    public void nothingIsSwitchedOffWhileSaving() throws Exception {
        enter(Place.PROFILE, "sara@example.com");
        final boolean[] enabled = new boolean[1];
        new Step() {
            void act() {
                AbstractButton save = button("Save changes");
                save.doClick(0);
                enabled[0] = save.isEnabled() && box("University").isEnabled();
            }
        }.now();
        assertTrue(enabled[0]);
        waitFor("Your profile is saved.");
    }

    @Test
    public void thePasswordIsChanged() throws Exception {
        enter(Place.PROFILE, "Password");
        type("Current password", "wrong-one");
        type("New password", "short");
        type("New password again", "different");
        press("Change my password");
        waitFor("The current password is not correct.");
        assertNotNull(box("New password").getError());
        assertEquals("The two passwords are different.", box("New password again").getError());
        type("Current password", PASSWORD);
        type("New password", "a-new-password");
        type("New password again", "a-new-password");
        press("Change my password");
        waitFor("Your password is changed.");
        assertEquals("", box("Current password").getText());
        assertEquals("", box("New password").getText());
        assertFalse(file("students.json").contains("a-new-password"));
        services.getAccounts().login("sara@example.com", "a-new-password");
        try {
            services.getAccounts().login("sara@example.com", PASSWORD);
            fail("The old password must not work.");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("not correct"));
        }
    }

    @Test
    public void noSecretIsEverShown() throws Exception {
        enter(Place.PROFILE, "sara@example.com");
        String all = read();
        go(Place.HOME);
        all += read();
        assertFalse(all.contains(sara.getPasswordHash()));
        assertFalse(all.contains("600000:"));
        assertFalse(all.contains(sara.getId()));
    }

    // ---------- Permissions and the next person ----------

    @Test
    public void onlyAStudentMayOpenThesePages() throws Exception {
        Place[] own = {Place.NOTICES, Place.PROFILE};
        press("Explore without an account");
        assertFalse(hasButton("Notifications"));
        assertFalse(hasButton("My profile"));
        for (Place each : own) {
            go(each);
            assertEquals(Place.WELCOME, panel.getCurrent());
            see("This page needs a student account.");
        }
        services.getAccounts().registerAdministrator(null, "Hana", "hana@example.com",
                PASSWORD);
        logIn("hana@example.com");
        waitFor("Welcome, Hana");
        assertFalse(hasButton("Notifications"));
        doNotSee("Closing within 7 days");
        for (Place each : own) {
            go(each);
            assertEquals(Place.HOME, panel.getCurrent());
        }
        Thread.sleep(200);
        assertEquals("No check for an administrator", "", file("notifications.json"));
    }

    @Test
    public void theNextPersonSeesNothingOfTheOneBefore() throws Exception {
        activity.save(sara, "power");
        services.getAccounts().addSkills(sara, "welding");
        enter(Place.NOTICES, "'Electrical Intern' closes on ");
        waitForUnread(1);
        go(Place.PROFILE);
        type("Current password", PASSWORD);
        type("Add skills", "secret skill");
        press("Log out");
        Place[] own = {Place.HOME, Place.NOTICES, Place.PROFILE};
        for (Place each : own) {
            String behind = readBehind(each);
            assertFalse(behind, behind.contains("Sara"));
            assertFalse(behind, behind.contains("sara@"));
            assertFalse(behind, behind.contains("Electrical Intern"));
            assertFalse(behind, behind.contains("secret skill"));
            assertFalse(behind, behind.contains("welding"));
        }
        logIn("musa@example.com");
        waitFor("Saved opportunities: 0. Applications: 0.");
        assertEquals(0, unread());
        go(Place.NOTICES);
        waitFor("No notifications yet");
        go(Place.PROFILE);
        assertEquals("Musa Ali", box("Full name").getText());
        assertEquals("", box("Current password").getText());
        see("No skills yet.");
    }

    /** Before the files are read, nothing of the last person may be there. */
    @Test
    public void notEvenForAMoment() throws Exception {
        activity.save(sara, "power");
        enter(Place.NOTICES, "'Electrical Intern' closes on ");
        waitForUnread(1);
        press("Log out");
        final Student musa = (Student) services.getAccounts().login("musa@example.com",
                PASSWORD);
        new Step() {
            void act() {   // one step, so no background answer comes between
                panel.logIn(musa, null);
                assertEquals(0, unread());
                assertFalse(hasButton("Electrical Intern"));
                panel.open(Place.NOTICES);
                assertTrue(isLoading());
            }
        }.now();
        waitFor("No notifications yet");
    }

    private boolean isLoading() {
        for (Component each : visible()) {
            if (each instanceof JLabel && "Loading ...".equals(((JLabel) each).getText())) {
                return true;
            }
        }
        return false;
    }

    /** The check after the login can be slower than the dashboard. */
    @Test
    public void theDashboardShowsWhatTheCheckFindsLater() throws Exception {
        activity.save(sara, "power");
        synchronized (services.getNotices()) {   // the check must wait for us
            logIn("sara@example.com");
            waitFor("0\nUnread notifications");
        }
        waitFor("1\nUnread notifications");
        see("Unread: Deadline soon, ");
    }

    // ---------- Nothing typed is lost without a question ----------

    @Test
    public void theLogoutAsksBeforeTypingIsLost() throws Exception {
        final TestQuestioner questioner = new TestQuestioner();
        panel.setQuestioner(questioner);
        activity.recordApplication(sara, "power", TODAY, "Old note");
        enter(Place.APPLICATIONS, "Old note");
        write("Notes", "They called");
        go(Place.PROFILE);
        type("University", "SIT");
        press("Log out");
        assertTrue(questioner.asked, questioner.asked.contains("your notes in My applications"));
        assertTrue(questioner.asked, questioner.asked.contains("your changes in My profile"));
        assertEquals("sara@example.com", panel.getUser().getEmail());
        assertEquals("SIT", box("University").getText());
        assertFalse(panel.mayClose());
        questioner.answer = true;
        assertTrue(panel.mayClose());
        press("Log out");
        assertEquals(null, panel.getUser());
    }

    @Test
    public void nobodyIsAskedWithoutAReason() throws Exception {
        TestQuestioner questioner = new TestQuestioner();
        panel.setQuestioner(questioner);
        activity.recordApplication(sara, "power", TODAY, "Old note");
        enter(Place.APPLICATIONS, "Old note");
        go(Place.PROFILE);
        waitFor("sara@example.com");
        go(Place.NOTICES);
        waitFor("No notifications yet");
        assertTrue(panel.mayClose());
        press("Log out");
        assertEquals(null, questioner.asked);
        assertEquals(null, panel.getUser());
    }

    @Test
    public void anApplicationThatIsBeingWrittenIsNotLostEither() throws Exception {
        TestQuestioner questioner = new TestQuestioner();
        panel.setQuestioner(questioner);
        enter(Place.DISCOVER, "Electrical Intern");
        press("Electrical Intern");
        waitFor("I have applied: track it");
        press("I have applied: track it");
        go(Place.HOME);
        waitFor("Software Intern");
        press("Software Intern");   // nothing was typed yet, so no question
        assertEquals(null, questioner.asked);
        waitFor("I have applied: track it");
        press("I have applied: track it");
        type("Notes", "By email");
        go(Place.HOME);
        waitFor("Electrical Intern");
        press("Electrical Intern");
        assertTrue(questioner.asked, questioner.asked.contains("in the details"));
        assertEquals(Place.HOME, panel.getCurrent());
        press("Software Intern");   // the same one: the text is still there
        assertEquals("By email", box("Notes").getText());
    }
}
