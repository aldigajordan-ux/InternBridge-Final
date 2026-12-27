package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import internbridge.model.Administrator;
import internbridge.model.Application;
import internbridge.model.ApplicationStatus;
import internbridge.model.ModerationRecord;
import internbridge.model.Notification;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import internbridge.model.RawAnnouncement;
import internbridge.model.SavedOpportunity;
import internbridge.model.SourceReference;
import internbridge.model.SourceState;
import internbridge.model.Student;
import internbridge.service.AccountService;
import internbridge.service.ModerationService;
import internbridge.service.NotificationService;
import internbridge.service.StudentActivityService;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import internbridge.ui.GuestMenu;
import internbridge.ui.Menu;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Scanner;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Plays a person typing at the keyboard and reads what the screen shows. */
public class MenuTest {
    private Path folder;
    private PrintStream realScreen;
    private Repository<Opportunity> opportunities;
    private Repository<Student> students;
    private AccountService accounts;
    private StudentActivityService activity;
    private NotificationService notices;
    private Repository<RawAnnouncement> announcements;
    private ModerationService moderation;

    @Before
    public void setUp() throws IOException {
        folder = Files.createTempDirectory("internbridge-menu");
        realScreen = System.out;
        Menu.hidePasswordsWith(null);
        opportunities = new JsonRepository<>(
                folder.resolve("opportunities.json"), Opportunity[].class);
        students = new JsonRepository<>(folder.resolve("students.json"), Student[].class);
        accounts = new AccountService(students, new JsonRepository<>(
                folder.resolve("administrators.json"), Administrator[].class));
        activity = new StudentActivityService(opportunities, new JsonRepository<>(
                folder.resolve("saved.json"), SavedOpportunity[].class),
                new JsonRepository<>(folder.resolve("applications.json"),
                        Application[].class));
        notices = new NotificationService(new JsonRepository<>(
                folder.resolve("notifications.json"), Notification[].class),
                activity, accounts);
        announcements = new JsonRepository<>(
                folder.resolve("announcements.json"), RawAnnouncement[].class);
        moderation = new ModerationService(accounts, opportunities, announcements,
                new JsonRepository<>(folder.resolve("moderation.json"),
                        ModerationRecord[].class),
                new JsonRepository<>(folder.resolve("sources.json"), SourceState[].class),
                folder.resolve("collecting.lock"));
    }

    @After
    public void cleanUp() {
        System.setOut(realScreen);
        for (File each : folder.toFile().listFiles()) {
            each.delete();
        }
        folder.toFile().delete();
    }

    /**
     * Each argument is one line typed by the person. Windows ends a line with
     * two signs (\r\n) and Linux with one (\n). println uses what the computer
     * uses, so we make it the same here. Then a test may compare two lines.
     */
    private String type(String... lines) {
        ByteArrayOutputStream screen = new ByteArrayOutputStream();
        System.setOut(new PrintStream(screen, true, StandardCharsets.UTF_8));
        Scanner keyboard = new Scanner(String.join(System.lineSeparator(), lines));
        new GuestMenu(keyboard, opportunities, accounts, activity, notices, moderation).show();
        System.setOut(realScreen);
        return screen.toString(StandardCharsets.UTF_8)
                .replace(System.lineSeparator(), "\n");
    }

    @Test
    public void registerFillProfileLogOutAndLogInAgain() throws Exception {
        String screen = type(
                "2", "sara@example.com", "Sara T", "password1", "password1",
                "3", "Shaggar Institute", "Electrical Engineering", "3", "n",
                "4", "Java, AutoCAD",
                "L",
                "3", "sara@example.com", "password1", "2", "L", "Q");
        assertTrue(screen.contains("Welcome, Sara T"));
        assertTrue(screen.contains("Welcome back, Sara T"));
        assertTrue(screen.contains("Goodbye."));
        Student saved = students.findAll().get(0);
        assertEquals("Shaggar Institute", saved.getUniversity());
        assertTrue(saved.hasSkill("autocad"));
    }

    @Test
    public void mistakesShowAMessageAndTheProgramContinues() throws Exception {
        String screen = type(
                "", "9", "hello",                                  // not a choice
                "2", "not-an-email",                               // bad email
                "2", "sara@example.com", "Sara", "short", "short", // short password
                "2", "sara@example.com", "Sara", "password1", "password2",
                "3", "sara@example.com", "password1",              // no such account
                "2", "sara@example.com", "Sara", "password1", "password1",
                "3", "", "", "abc",                                // year is not a number
                "3", "", "", "42", "",                             // impossible year
                "3", "", "", "2", "maybe",                         // not Y or N
                "4", "",                                           // no skill
                "5", "cooking",                                    // unknown skill
                "6", "wrong", "password3", "password3",            // wrong password
                "L", "Q");
        assertTrue(screen.contains("not a valid email"));
        assertTrue(screen.contains("at least 8 characters."));
        assertTrue(screen.contains("two passwords are different"));
        assertTrue(screen.contains("email or password is not correct"));
        assertTrue(screen.contains("'abc' is not a whole number"));
        assertTrue(screen.contains("from 0 to 8"));
        assertTrue(screen.contains("answer Y or N"));
        assertTrue(screen.contains("not in your profile"));
        assertTrue(screen.contains("current password is not correct"));
        assertTrue(screen.contains("Goodbye."));
        assertEquals(1, students.findAll().size());
        assertEquals(0, students.findAll().get(0).getYearOfStudy());
    }

    @Test
    public void eachRoleGetsItsOwnMenu() throws Exception {
        accounts.registerAdministrator(null, "Abel", "abel@example.com", "password1");
        String student = type("2", "sara@example.com", "Sara", "password1", "password1",
                "L", "Q");
        assertTrue(student.contains("=== STUDENT: Sara"));
        assertFalse(student.contains("List student accounts"));
        String admin = type("3", "abel@example.com", "password1", "2", "L", "Q");
        assertTrue(admin.contains("=== ADMINISTRATOR: Abel"));
        assertTrue(admin.contains("sara@example.com"));
        assertFalse("The hash must never be shown", admin.contains("600000"));
    }

    @Test
    public void guestsCanBrowseWithoutAnAccount() throws Exception {
        opportunities.save(new Opportunity("t1", "IT Intern"));
        String screen = type("1", "1", "", "7", "xy", "B", "Q");
        assertTrue(screen.contains("IT Intern"));
        assertTrue(screen.contains("Deadline:     Not stated"));
        assertTrue(screen.contains("no listing with that number"));
        assertTrue(screen.contains("Goodbye."));
    }

    @Test
    public void aDamagedAccountFileDoesNotStopTheProgram() throws Exception {
        Files.writeString(folder.resolve("students.json"), "{ broken");
        String screen = type("3", "sara@example.com", "password1", "1", "B", "Q");
        assertTrue(screen.contains("Storage problem"));
        assertTrue(screen.contains("Goodbye."));
    }

    // ---------- Stage 3: the search screen ----------

    private void saveListing(String id, String title, OpportunityType type,
                             int daysFromToday) throws Exception {
        Opportunity listing = new Opportunity(id, title);
        listing.setType(type);
        listing.setCity("Adama");
        listing.setDeadline(LocalDate.now().plusDays(daysFromToday));
        opportunities.save(listing);
    }

    @Test
    public void aGuestCanSearchFilterAndClear() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 5);
        saveListing("b", "Java Scholarship", OpportunityType.SCHOLARSHIP, 1);
        saveListing("c", "Law Intern", OpportunityType.INTERNSHIP, 0);
        String screen = type("1", "S", "jAvA", "T", "1", "L", "adama", "C", "B", "Q");
        assertTrue(screen.contains("Words: jAvA | Location: adama | Type: Internship"));
        assertTrue(screen.contains("Found 2 listings"));
        assertTrue(screen.contains("Found 1 listing."));
        assertTrue(screen.contains("(5 days left)"));
        assertTrue(screen.contains("(1 day left)"));
        assertTrue(screen.contains("(today)"));
        assertTrue(screen.contains("Location: Adama"));
        assertTrue(screen.contains("Goodbye."));
    }

    @Test
    public void expiredListingsAreHiddenFirstAndThenClearlyMarked() throws Exception {
        saveListing("old", "Old Internship", OpportunityType.INTERNSHIP, -3);
        String first = type("1", "B", "Q");
        assertFalse(first.contains("Old Internship"));
        assertTrue(first.contains("Show active and expired: 1 found"));
        String second = type("1", "E", "2", "1", "", "B", "Q");
        assertTrue(second.contains("1. [EXPIRED] Old Internship"));
        assertTrue(second.contains("*** EXPIRED"));
    }

    @Test
    public void noResultsGivesHelpAndNotAnError() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 5);
        String screen = type("1", "S", "java", "T", "5", "S", "zebra", "B", "Q");
        assertTrue(screen.contains("No opportunities match your search."));
        assertTrue(screen.contains("Remove the type: 1 found"));
        assertTrue(screen.contains("Try fewer or more general words"));
        assertFalse(screen.contains(">>"));
    }

    @Test
    public void anEmptyStoreIsNotAnError() {
        String screen = type("1", "S", "", "B", "Q");
        assertTrue(screen.contains("There are no listings here yet."));
        assertFalse(screen.contains(">>"));
    }

    @Test
    public void mistakesOnTheSearchScreenKeepTheResults() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 5);
        String screen = type("1", "S", "???", "T", "99", "T", "abc", "W", "-1",
                "E", "3", "N", "99999999999", "0", "T", "1", "B", "Q");
        assertTrue(screen.contains("no word to search for"));
        assertTrue(screen.contains("from 0 to 7"));
        assertTrue(screen.contains("'abc' is not a whole number"));
        assertTrue(screen.contains("from 0 to 4"));
        assertTrue(screen.contains("from 0 to 2"));
        assertTrue(screen.contains("no more pages"));
        assertFalse(screen.contains("No opportunities match"));
        // After all these mistakes, a correct filter must still work.
        assertTrue(screen.contains("Showing: Active only | Type: Internship"));
        assertTrue(screen.contains("Goodbye."));
    }

    @Test
    public void longResultsAreShownInPages() throws Exception {
        for (int i = 1; i <= 23; i++) {
            saveListing("id" + i, "Listing number " + i, OpportunityType.INTERNSHIP, i);
        }
        String screen = type("1", "N", "N", "N", "23", "", "P", "B", "Q");
        assertTrue(screen.contains("Showing 1 to 10."));
        assertTrue(screen.contains("Showing 11 to 20."));
        assertTrue(screen.contains("Showing 21 to 23."));
        assertTrue(screen.contains("no more pages"));
        assertTrue(screen.contains("Goodbye."));
    }

    // ---------- Stage 4: saved opportunities ----------

    /** Registers Sara and types the given lines in her menu. */
    private String asSara(String... lines) throws Exception {
        if (students.findAll().isEmpty()) {
            accounts.registerStudent("Sara", "sara@example.com", "password1");
        }
        String[] all = new String[lines.length + 5];
        all[0] = "3";
        all[1] = "sara@example.com";
        all[2] = "password1";
        for (int i = 0; i < lines.length; i++) {
            all[i + 3] = lines[i];
        }
        all[lines.length + 3] = "L";
        all[lines.length + 4] = "Q";
        String screen = type(all);
        assertTrue("The session should end normally", screen.contains("Goodbye."));
        return screen;
    }

    @Test
    public void aStudentSavesOpensAndRemovesAListing() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 5);
        String first = asSara("7", "1", "1", "S", "", "B", "7", "");
        assertTrue(first.contains("Nothing yet."));
        assertTrue(first.contains("Saved. You will find it"));
        assertTrue(first.contains("1. Java Intern"));
        String second = asSara("7", "1", "S", "", "7");     // open, remove
        assertTrue(second.contains("Remove it from my saved list"));
        assertTrue(second.contains("Removed from your saved list."));
        assertTrue(second.contains("Nothing yet."));
    }

    @Test
    public void aSavedListingThatExpiredOrDisappearedIsStillShown() throws Exception {
        saveListing("a", "Old Intern", OpportunityType.INTERNSHIP, -2);
        saveListing("b", "Lost Intern", OpportunityType.INTERNSHIP, 9);
        asSara("1", "E", "2", "2", "S", "", "1", "S", "", "B");
        opportunities.delete("b");
        String screen = asSara("7", "2", "maybe", "7", "2", "y", "7", "");
        assertTrue(screen.contains("1. [EXPIRED] Old Intern"));
        assertTrue(screen.contains("2. [NO LONGER AVAILABLE]"));
        assertEquals("maybe is not a yes", 1, screen.split("Removed\\.", -1).length - 1);
    }

    @Test
    public void guestsAndAdministratorsCannotSave() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 5);
        accounts.registerAdministrator(null, "Abel", "abel@example.com", "password1");
        String guest = type("1", "1", "S", "", "B", "Q");
        String admin = type("3", "abel@example.com", "password1",
                "1", "1", "S", "", "B", "L", "Q");
        assertTrue(guest.contains("log in as a student"));
        assertTrue(admin.contains("log in as a student"));
        assertFalse(Files.exists(folder.resolve("saved.json")));
    }

    @Test
    public void aDamagedSavedFileStopsNothingElse() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 5);
        Files.writeString(folder.resolve("saved.json"), "{ broken");
        String screen = asSara("7", "1", "1", "S", "", "B", "2");
        assertTrue(screen.contains("Storage problem"));
        assertTrue(screen.contains("Java Intern"));
        assertTrue(screen.contains("Your records cannot be used now."));
        assertTrue(screen.contains("MY PROFILE"));
        assertEquals("{ broken", Files.readString(folder.resolve("saved.json")));
    }

    @Test
    public void aStudentPreparesDocuments() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 5);
        String screen = asSara("1", "1", "D", "S", "D", "CV, Transcript, Photo", "D", "1",
                "D", "-3", "D", "9", "D", "", "S", "n", "", "B", "7", "");
        assertTrue(screen.contains("Save this listing first"));
        assertTrue(screen.contains("1  [ready]  CV"));
        assertTrue(screen.contains("2  [needed] Transcript"));
        assertTrue(screen.contains("no document with that number"));
        assertTrue(screen.contains("Nothing was removed."));
        assertTrue(screen.contains("Documents: 1 of 2 ready"));
    }

    // ---------- Stage 4: applications ----------

    @Test
    public void aStudentRecordsUpdatesCorrectsAndRemovesAnApplication() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 5);
        String first = asSara("8", "1", "1", "A", "2026-12-01", "Sent my CV", "", "B");
        assertTrue(first.contains("Nothing yet. After you apply"));
        assertTrue(first.contains("InternBridge does not send applications."));
        assertTrue(first.contains("Recorded with the status Applied."));

        Student sara = students.findAll().get(0);
        asSara("8", "1", "1", "5", "");                       // rejected
        assertEquals(ApplicationStatus.REJECTED,
                activity.findApplications(sara).get(0).getStatus());
        String refused = asSara("8", "1", "1", "3", "n", "");  // no confirmation
        assertTrue(refused.contains("Rejected to Interview is not a normal next step."));
        assertTrue(refused.contains("The status was not changed."));
        assertEquals(ApplicationStatus.REJECTED,
                activity.findApplications(sara).get(0).getStatus());
        asSara("8", "1", "1", "3", "y", "");                  // confirmed

        Application corrected = activity.findApplications(sara).get(0);
        assertEquals(ApplicationStatus.INTERVIEW, corrected.getStatus());
        assertEquals("Sent my CV", corrected.getNotes());
        assertEquals(LocalDate.of(2026, 12, 1), corrected.getAppliedOn());

        String removed = asSara("8", "1", "3", "n", "3", "y", "8");
        assertTrue(removed.contains("Nothing was removed."));
        assertTrue(removed.contains("The record was removed."));
        assertTrue(activity.findApplications(sara).isEmpty());
    }

    @Test
    public void applyingTwiceOpensTheExistingRecord() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 5);
        String screen = asSara("1", "1", "A", "", "First notes",
                "A", "2", "Better notes", "2", "", "", "", "B");
        assertTrue(screen.contains("Open my application record"));
        assertTrue(screen.contains("Notes:        First notes"));
        assertTrue(screen.contains("The notes were not changed."));
        Student sara = students.findAll().get(0);
        assertEquals(1, activity.findApplications(sara).size());
        assertEquals("Better notes", activity.findApplications(sara).get(0).getNotes());
    }

    @Test
    public void mistakesInApplicationsShowAMessage() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 5);
        String tomorrow = LocalDate.now().plusDays(1).toString();
        String screen = asSara("1", "1", "A", "22/12/2026", "A", "2026-02-30",
                "A", tomorrow, "", "A", "-", "zz", "A", "", "",
                "A", "9", "1", "7", "1", "x", "1", "1", "2", "-", "", "", "B", "8", "5");
        assertTrue(screen.contains("'22/12/2026' is not a date"));
        assertTrue(screen.contains("'2026-02-30' is not a date"));
        assertTrue(screen.contains("cannot be in the future"));
        assertTrue(screen.contains("Nothing was recorded."));
        assertTrue(screen.contains("one of the letters shown"));
        assertTrue(screen.contains("Please type 1, 2, 3"));
        assertTrue(screen.contains("from 1 to 6"));
        assertTrue(screen.contains("'x' is not a whole number"));
        assertTrue(screen.contains("nothing with that number"));
    }

    @Test
    public void anApplicationWhoseListingDisappearedStillWorks() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 5);
        asSara("1", "1", "A", "", "", "", "B");
        opportunities.delete("a");
        String screen = asSara("8", "1", "1", "2", "");
        assertTrue(screen.contains("Listing:      No longer available"));
        assertTrue(screen.contains("The status is now Under review."));
    }

    // ---------- Stage 4: notices ----------

    @Test
    public void aDeadlineNoticeIsNewOnceAndNotRepeated() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 3);
        String first = asSara("9", "1", "1", "S", "", "B");
        assertTrue(first.contains("Nothing yet. You get a notice"));
        String second = asSara("9", "9");
        assertTrue(second.contains("You have 1 unread notice."));
        assertTrue(second.contains("9  Notices (1 unread)"));
        assertEquals("NEW only the first time", 1, second.split("\\[NEW\\]", -1).length - 1);
        String third = asSara("9");
        assertFalse(third.contains("unread"));
        assertFalse(third.contains("[NEW]"));
        assertTrue(third.contains("Deadline soon | 'Java Intern' closes on"));
    }

    @Test
    public void anAdministratorSendsANoticeToAllStudents() throws Exception {
        accounts.registerAdministrator(null, "Abel", "abel@example.com", "password1");
        asSara();
        String admin = type("3", "abel@example.com", "password1", "5", "",
                "5", "No service on Friday", "n", "5", "No service on Friday", "y", "L", "Q");
        assertTrue(admin.contains("Nothing was sent."));
        assertTrue(admin.contains("Sent to 1 student."));
        String screen = asSara("9");
        assertTrue(screen.contains("You have 1 unread notice."));
        assertTrue(screen.contains("System notice | No service on Friday"));
    }

    @Test
    public void damagedNoticesDoNotBlockAnythingElse() throws Exception {
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 3);
        Files.writeString(folder.resolve("notifications.json"), "{ broken");
        String screen = asSara("9", "1", "1", "S", "A", "", "", "", "B", "7", "", "8", "", "2");
        assertTrue(screen.contains("Welcome back, Sara"));
        assertTrue(screen.contains("New notices could not be checked"));
        assertTrue(screen.contains("Saved. You will find it"));
        assertTrue(screen.contains("Recorded with the status Applied."));
        assertTrue(screen.contains("MY PROFILE"));
        assertEquals("{ broken", Files.readString(folder.resolve("notifications.json")));
    }

    @Test
    public void aDamagedSavedFileDoesNotHideSystemNotices() throws Exception {
        asSara();
        accounts.registerAdministrator(null, "Abel", "abel@example.com", "password1");
        notices.sendToAllStudents(accounts.login("abel@example.com", "password1"), "Hello");
        Files.writeString(folder.resolve("saved.json"), "{ broken");
        assertTrue(asSara("9").contains("System notice | Hello"));
    }

    @Test(timeout = 20000)
    public void closingTheInputEndsTheProgram() {
        type("2", "sara@example.com");
        type("2", "musa@example.com", "Musa", "password1", "password1", "3");
    }

    @Test
    public void theSummaryLeadsToTheMatchingListings() throws Exception {
        String empty = asSara("1", "M", "B");
        assertTrue(empty.contains("add your field of study or your skills"));
        saveListing("a", "Java Intern", OpportunityType.INTERNSHIP, 20);
        saveListing("b", "Cook", OpportunityType.INTERNSHIP, 20);
        String screen = asSara("4", "Java", "9", "1", "M", "1", "S", "", "C", "B", "9");
        assertTrue(screen.contains("New for you | 1 listing matches your profile: Java Intern"));
        assertTrue(screen.contains("Showing: active, matching my field or skills\nFound 1"));
        assertTrue(screen.contains("Found 2 listings"));
        assertFalse("told once", asSara().contains("unread notice"));
        String guest = type("1", "M", "B", "Q");
        assertTrue(guest.contains("Please log in as a student for this."));
        assertFalse(guest.contains("Matching my profile"));
    }

    /** The whole way: the notice, the list behind M, and the right listing. */
    @Test
    public void theSummaryAndTheChoiceMShowTheSameListings() throws Exception {
        saveListing("cook", "Cook", OpportunityType.INTERNSHIP, 1);
        saveListing("late", "Java Developer", OpportunityType.INTERNSHIP, 30);
        saveListing("soon", "Java Tester", OpportunityType.INTERNSHIP, 10);
        saveListing("over", "Java Teacher", OpportunityType.INTERNSHIP, -1);
        String screen = asSara("4", "Java", "9", "1", "M", "1", "S", "", "B");

        Student sara = students.findAll().get(0);
        List<String> announced = notices.findNotices(sara).get(0).getIncludedIds();
        assertEquals(List.of("soon", "late"), announced);

        int start = screen.indexOf("Showing: active, matching my field or skills");
        assertTrue("M opens the list", start != -1);
        String list = screen.substring(start, screen.indexOf("S Search words", start));
        assertTrue(list, list.contains("Found 2 listings."));
        assertTrue(list, list.contains("1. Java Tester"));
        assertTrue(list, list.contains("2. Java Developer"));
        assertFalse("does not match", list.contains("Cook"));
        assertFalse("is over", list.contains("Java Teacher"));

        assertEquals("number 1 opened the first one of the summary", announced.get(0),
                activity.findSaved(sara).get(0).getOpportunityId());
    }

    @Test
    public void theFirstPageShowsLocalListingsAndTheirDates() throws Exception {
        saveListing("usa", "Boston Intern", OpportunityType.INTERNSHIP, 1);
        Opportunity adama = new Opportunity("adama", "Adama Intern");
        adama.setDatePublished(LocalDate.now().minusDays(60));
        adama.addSource(new SourceReference("Demo Jobs (@demojobs), Telegram",
                "https://t.me/demojobs/1", LocalDate.now()));
        opportunities.save(adama);
        String screen = asSara("1", "O", "1", "", "O", "B");
        assertTrue("an old post comes last", screen.indexOf("1. Boston Intern")
                < screen.indexOf("2. [OLD] Adama Intern"));
        assertTrue(screen.contains("Showing: Active only | Only Ethiopia and Telegram\nFound 1"));
        assertTrue(screen.contains("(60 days ago)"));
        assertTrue(screen.contains("*** OLD: it has no deadline and may be over."));
        assertTrue(screen.contains("Location:     Not stated"));

        adama.setDatePublished(null);
        adama.setDateCollected(LocalDate.now());
        opportunities.save(adama);
        screen = type("1", "B", "Q");
        assertTrue(screen.indexOf("1. Adama Intern") < screen.indexOf("2. Boston Intern"));
        assertTrue(screen.contains("(today), first seen by us"));
    }

    @Test
    public void bothDatesOfADeadlineAreShown() throws Exception {
        Opportunity listing = new Opportunity("a", "Java Intern");
        listing.setDeadline(LocalDate.now().plusDays(2));
        listing.setDeadlineAsWritten("Tahsas 30, 2019 E.C.");
        opportunities.save(listing);
        String screen = type("1", "1", "", "B", "Q");
        assertTrue(screen.contains("Deadline:     " + LocalDate.now().plusDays(2)
                + " (2 days left) - in the announcement: 'Tahsas 30, 2019 E.C.'"));
        listing.setDeadline(null);
        opportunities.save(listing);
        assertTrue(type("1", "1", "", "B", "Q").contains("Deadline:     Not clear. "
                + "The announcement says: 'Tahsas 30, 2019 E.C.'"));
    }
}
