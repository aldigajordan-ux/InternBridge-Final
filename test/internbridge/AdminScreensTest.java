package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import internbridge.FakeServices.FakeSource;
import internbridge.gui.MainPanel;
import internbridge.gui.Place;
import internbridge.gui.Questioner;
import internbridge.model.Administrator;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.source.OpenInternSource;
import java.awt.Component;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import javax.swing.AbstractButton;
import javax.swing.text.JTextComponent;
import org.junit.Before;
import org.junit.Test;

/**
 * GUI stage 5: the pages for administrators. The tests press the real
 * buttons and then look at the screen and at the files.
 */
public class AdminScreensTest extends ScreenTester {
    private static final Place[] PAGES = {Place.REVIEW, Place.NOT_SHOWN, Place.MANAGE,
        Place.SOURCES, Place.HISTORY, Place.BACKUPS};

    private FakeServices fake;
    private Administrator alem;
    private TestQuestioner questioner;

    /** Answers at once, and remembers what was asked. */
    private static class TestQuestioner implements Questioner {
        private boolean answer = true;
        private String asked;
        private String button;

        @Override
        public boolean isSure(String question) {
            return confirms(question, null);
        }

        @Override
        public boolean confirms(String question, String yes) {
            asked = question;
            button = yes;
            return answer;
        }
    }

    @Before
    public void prepare() throws Exception {
        fake = new FakeServices(folder.getRoot().toPath());
        services = fake;
        alem = fake.addAdministrator();
        fake.getAccounts().registerStudent("Sara Bekele", "sara@example.com", PASSWORD);
        fake.collectExamples();
        questioner = new TestQuestioner();
        new Step() {
            void act() {
                panel = new MainPanel(services);
                panel.setQuestioner(questioner);
            }
        }.now();
        go(Place.WELCOME);
    }

    private void enter(Place place, String result) throws Exception {
        if (panel.getUser() == null) {
            logIn("alem@example.com");
            waitFor("Latest decisions");
        }
        go(place);
        waitFor(result);
    }

    private void manage(final String title) throws Exception {
        final String id = fake.find(title).getId();
        enter(Place.HOME, "Latest decisions");
        new Step() {
            void act() {
                panel.manageListing(id);
            }
        }.now();
        waitFor("Details from the announcement");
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

    private boolean isRed(String start) {
        for (Component each : visible()) {
            if (each instanceof JTextComponent
                    && ((JTextComponent) each).getText().startsWith(start)) {
                return each.getForeground().getRed() > each.getForeground().getGreen();
            }
        }
        throw new AssertionError("There is no text " + start);
    }

    private void decide(String button, String reason) throws Exception {
        press(button);
        type("Reason", reason);
        press("Confirm");
    }

    private Path backups() {
        return folder.getRoot().toPath().resolve("backups");
    }

    // ---------- Who may go in ----------

    @Test
    public void aGuestIsSentToTheLogin() throws Exception {
        for (Place each : PAGES) {
            go(each);
            assertEquals(Place.WELCOME, panel.getCurrent());
            see("This page is only for administrators.");
        }
        go(Place.REVIEW);
        logIn("alem@example.com");
        waitFor("Why it is here");   // the wish comes true after the login
        assertEquals(Place.REVIEW, panel.getCurrent());
    }

    @Test
    public void aStudentSeesNoDoorAndCannotUseOne() throws Exception {
        logIn("sara@example.com");
        waitFor("Welcome, Sara Bekele");
        String[] doors = {"Review", "Hidden and joined", "Sources", "History", "Backups"};
        for (String each : doors) {
            assertFalse(each, hasButton(each));
        }
        for (Place each : PAGES) {
            go(each);
            assertEquals(Place.HOME, panel.getCurrent());
        }
        new Step() {
            void act() throws Exception {
                panel.manageListing(fake.find("Java Intern").getId());
            }
        }.now();
        assertEquals(Place.HOME, panel.getCurrent());
        go(Place.DISCOVER);
        waitFor("listings.");
        press("Java Intern");
        waitFor("Hibret Tech");
        assertFalse(hasButton("Manage this listing"));
    }

    @Test
    public void theNextPersonSeesNothingOfTheAdministrator() throws Exception {
        fake.getModeration().hide(alem, fake.find("Java Intern").getId(), "Secret reason");
        manage("Java Intern");
        enter(Place.HISTORY, "Secret reason");
        enter(Place.NOT_SHOWN, "Secret reason");
        enter(Place.SOURCES, "Never collected");
        enter(Place.BACKUPS, "There is no backup yet");
        enter(Place.REVIEW, "Why it is here");
        press("It looks fine");
        type("Reason", "half a reason");
        press("Log out");
        assertTrue(questioner.asked, questioner.asked.contains(
                "the reason that you typed on the page Review"));
        assertNull(panel.getUser());
        for (Place each : PAGES) {
            String text = readBehind(each);
            for (String secret : new String[] {"Data Clerk", "half a reason", "Alem",
                "Secret reason"}) {
                assertFalse(each + " still shows " + secret, text.contains(secret));
            }
        }
        assertFalse(readBehind(Place.HOME).contains("Data Clerk"));
        logIn("alem@example.com");
        waitFor("Latest decisions");
        go(Place.REVIEW);
        waitFor("Why it is here");
        assertFalse("the old form is closed", hasButton("Confirm"));
    }

    // ---------- The dashboard ----------

    @Test
    public void theDashboardShowsOnlyRealNumbers() throws Exception {
        enter(Place.HOME, "Welcome, Alem Admin");
        see("3 stored = 2 active + 0 old without a deadline + 0 expired or closed + 0 hidden "
                + "by a person + 1 held back + 0 joined.");
        see("1 about a payment or suspicious, 0 failed.");
        see("NEVER COLLECTED");   // OpenIntern was not used here
        see("Worked last time");
        see("No administrator has decided anything yet.");
        doNotSee("University");
        fake.getModeration().hide(alem, fake.find("Java Intern").getId(), "Wrong link");
        go(Place.HOME);
        waitFor("Hidden: Java Intern");
        see("3 stored = 1 active");
        see("Wrong link");
        press("Data Clerk");   // the first one to look at
        assertEquals(Place.REVIEW, panel.getCurrent());
        waitFor("It seems to ask for money");
        assertEquals("", file("notifications.json"));
    }

    @Test
    public void oneDamagedFileHidesOnlyItsPart() throws Exception {
        enter(Place.HOME, "Welcome, Alem Admin");
        String good = file("sources.json");
        Files.writeString(data("sources.json"), "{ broken");
        go(Place.HOME);
        waitFor("The sources cannot be shown.");
        see("3 stored = 2 active");
        assertEquals("{ broken", file("sources.json"));   // nobody "repairs" it
        Files.writeString(data("sources.json"), good);
        go(Place.HOME);
        waitUntilGone("The sources cannot be shown.");
    }

    // ---------- Review ----------

    @Test
    public void theReviewShowsWhyAndTheOriginalText() throws Exception {
        enter(Place.REVIEW, "Why it is here");
        see("It seems to ask for money: \"");
        see("Pay a registration fee of 500 birr by Telebirr");
        see("The original announcement");
        see("Held back");
        see("What the program read");
        doNotSee("Java Intern");   // it was fine and needs nobody
        choose("Show", "Other uncertain ones");
        waitFor("Laboratory Intern");
        assertFalse(hasButton("Data Clerk"));
        choose("Show", "Processing failed");
        waitFor("Nothing fits this choice.");
    }

    @Test
    public void aDecisionNeedsAReasonAndSomeAQuestion() throws Exception {
        enter(Place.REVIEW, "Why it is here");
        press("Hide what was made from it");
        see("Nothing is deleted.");
        press("Confirm");
        see("Please give a reason. Nothing was changed.");
        assertNull("no question without a reason", questioner.asked);
        type("Reason", "It asks for a fee");
        questioner.answer = false;
        press("Confirm");
        assertTrue(questioner.asked, questioner.asked.contains("It asks for a fee"));
        assertEquals("Yes, do it", questioner.button);
        assertEquals("", file("moderation.json"));
        assertEquals("It asks for a fee", box("Reason").getText());
        questioner.answer = true;
        press("Confirm");
        waitFor("Done. The decision is in the history.");
        assertFalse(hasButton("Data Clerk"));
        assertTrue(fake.find("Data Clerk").isHidden());
        assertTrue(file("moderation.json").contains("It asks for a fee"));
        assertTrue(file("announcements.json").contains("500 birr"));   // still there
    }

    @Test
    public void approvingShowsAListingThatWasHeldBack() throws Exception {
        enter(Place.REVIEW, "Why it is here");
        assertTrue(fake.find("Data Clerk").isHeld());
        questioner.asked = null;
        decide("It looks fine", "I called them");
        waitFor("Done. The decision is in the history.");
        assertNull("nothing dangerous, so no question", questioner.asked);
        assertFalse(fake.find("Data Clerk").isHidden());
    }

    @Test
    public void dismissingAndProcessingAgain() throws Exception {
        enter(Place.REVIEW, "Why it is here");
        decide("Process it again", "The program was improved");
        waitFor("It was processed again. The new result: ");
        press("Laboratory Intern");
        decide("It is not an opportunity", "Only an advert");
        waitFor("Done. The decision is in the history.");
        assertTrue(fake.find("Laboratory Intern").isHidden());
    }

    @Test
    public void aTypedReasonIsNotLostByAClick() throws Exception {
        enter(Place.REVIEW, "Why it is here");
        press("It looks fine");
        type("Reason", "Half a sen");
        press("Laboratory Intern");
        see("You typed a reason.");
        assertEquals("Half a sen", box("Reason").getText());
        go(Place.HISTORY);
        go(Place.REVIEW);
        waitFor("Half a sen");
        press("Cancel");
        press("Laboratory Intern");
        press("It looks fine");
        assertEquals("", box("Reason").getText());
    }

    @Test
    public void aChannelIsBlockedAndAllowedAgain() throws Exception {
        enter(Place.REVIEW, "Why it is here");
        decide("Block this channel", "Only fees");
        waitFor("The channel is blocked for new posts.");
        assertFalse("it is blocked already", hasButton("Block this channel"));
        go(Place.SOURCES);
        waitFor("Blocked channels");
        waitFor("Only fees");
        press(blockedButton());
        type("Reason", "They stopped it");
        press("Confirm");
        waitFor("Posts from this channel are accepted again.");
        waitFor("No channel is blocked.");
        assertTrue(fake.getAdmin().findBlocks(alem).isEmpty());
    }

    private String blockedButton() {
        for (Component each : visible()) {
            if (each instanceof AbstractButton
                    && ((AbstractButton) each).getText().startsWith("Allow '")) {
                return ((AbstractButton) each).getText();
            }
        }
        throw new AssertionError("There is no button to allow a channel again");
    }

    // ---------- Hiding, joining and going back ----------

    @Test
    public void hidingFromTheDetailsAndRestoringFromTheList() throws Exception {
        enter(Place.DISCOVER, "listings.");
        press("Java Intern");
        waitFor("Manage this listing");
        press("Manage this listing");
        waitFor("Hide this listing");
        decide("Hide this listing", "Wrong link");
        waitFor("It is hidden. You can restore it at any time.");
        see("Hidden: Wrong link");
        assertFalse(hasButton("Hide this listing"));
        press("Back");
        assertEquals(Place.DETAILS, panel.getCurrent());
        go(Place.NOT_SHOWN);
        waitFor("The listing, unchanged");
        press("Java Intern");
        see("Decisions so far");
        decide("Restore this listing", "Link is fine");
        waitFor("It is restored. Students can find it again.");
        assertFalse(fake.find("Java Intern").isHidden());
        assertEquals(1, services.getSearch().search("Java Intern").size());
    }

    @Test
    public void joiningBySearchAndSeparating() throws Exception {
        Opportunity copy = new Opportunity("copy", "Java Internship");
        copy.setOrganization("Hibret");
        fake.getOpportunities().save(copy);
        String before = fake.getOpportunities().findById("copy").getTitle();
        manage("Java Internship");
        type("Words from the title of the other listing", "zebra");
        press("Search");
        waitFor("No other listing has these words.");
        type("Words from the title of the other listing", "java intern");
        press("Search");
        waitFor("Hibret Tech, Hawassa");
        press("Java Intern");   // the found one
        see("stays stored with all its details");
        type("Reason", "The same post");
        press("Confirm");
        waitFor("They are joined. You can separate them again.");
        assertTrue(questioner.asked, questioner.asked.contains("Join 'Java Internship"));
        see("The main listing");
        assertEquals(1, services.getSearch().search("Java").size());
        press("Java Intern");
        waitFor("Joined to this listing");
        go(Place.NOT_SHOWN);
        choose("Show", "Joined copies");
        waitFor("The same as: Java Intern");
        assertFalse("this one was held back", hasButton("Data Clerk"));
        press("Java Internship");
        decide("Separate them", "Two different jobs");
        waitFor("They are separated. Both are shown again.");
        assertEquals(2, services.getSearch().search("Java").size());
        assertEquals(before, fake.getOpportunities().findById("copy").getTitle());
    }

    /** Somebody else was faster: the service refuses, and nothing is lost. */
    @Test
    public void aDecisionThatIsTooLateIsExplained() throws Exception {
        manage("Java Intern");
        press("Hide this listing");
        type("Reason", "Second");
        fake.getModeration().hide(alem, fake.find("Java Intern").getId(), "First");
        press("Confirm");
        waitUntilGone("Please wait");
        waitFor("already");
        assertEquals("Second", box("Reason").getText());
        assertEquals("First", fake.find("Java Intern").getHiddenReason());
    }

    // ---------- The history ----------

    @Test
    public void theHistoryShowsActionReasonTimeAndPerson() throws Exception {
        String id = fake.find("Java Intern").getId();
        fake.getModeration().hide(alem, id, "Wrong link");
        fake.getModeration().restore(alem, id, "Works again");
        enter(Place.HISTORY, "Reason: Wrong link");
        see("Works again");
        see("Listing. By Alem Admin");
        see(LocalDate.now().getYear() + ", ");
        choose("Show", "Restored");
        waitUntilGone("Reason: Wrong link\n");
        see("Works again");
        choose("Show", "Joined");
        see("No decision fits this choice");
        choose("Show", null);
        press("Manage this listing");
        waitFor("Details from the announcement");
        press("Back");
        assertEquals(Place.HISTORY, panel.getCurrent());
    }

    @Test
    public void aLongHistoryIsShownInSteps() throws Exception {
        String id = fake.find("Java Intern").getId();
        for (int i = 0; i < 20; i++) {
            fake.getModeration().hide(alem, id, "round " + i + ".");
            fake.getModeration().restore(alem, id, "back " + i + ".");
        }
        enter(Place.HISTORY, "back 19.");
        doNotSee("round 0.");
        press("Show older ones");
        see("round 0.");
        assertFalse(hasButton("Show older ones"));
    }

    // ---------- Sources ----------

    @Test
    public void aCollectionShowsItsProgressAndItsResult() throws Exception {
        final CountDownLatch goOn = new CountDownLatch(1);
        FakeSource openIntern = new FakeSource(OpenInternSource.NAME);
        openIntern.posts.add(new RawAnnouncement(OpenInternSource.NAME, "1", "Position: Nurse "
                + "Intern\nCompany: Example Clinic\nLocation: Adama\nApply: "
                + "https://example.com/n", LocalDate.now()));
        openIntern.meanwhile = new Runnable() {
            @Override
            public void run() {
                try {
                    goOn.await();
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
        FakeSource broken = new FakeSource("Broken source");
        broken.offline = true;
        fake.sources.add(openIntern);
        fake.sources.add(broken);
        enter(Place.SOURCES, "Never collected");
        questioner.answer = false;
        press("Collect now");
        assertTrue(questioner.asked, questioner.asked.contains("same Telegram bots"));
        assertFalse(hasButton("Collecting ..."));
        questioner.answer = true;
        press("Collect now");
        waitFor("Collecting from OpenIntern (1 of 2)");
        press("Collecting ...");   // a second click starts nothing
        go(Place.REVIEW);
        waitFor("Why it is here");
        decide("It looks fine", "While it runs");
        waitFor("working");   // the service says that it must wait
        press("Cancel");
        questioner.answer = false;
        assertFalse(panel.mayClose());
        assertTrue(questioner.asked, questioner.asked.contains("A collection is running."));
        questioner.answer = true;
        go(Place.SOURCES);
        waitFor("You can keep using InternBridge.");
        goOn.countDown();
        waitFor("The collection is finished.");
        see("OpenIntern: 1 received, 0 known already, 1 processed, 0 uncertain, 0 failed");
        see("Broken source: ");
        waitFor("Problem");
        assertTrue("a failure is not green", isRed("The collection is finished."));
        assertEquals(4, fake.getOpportunities().findAll().size());
        assertTrue(hasButton("Collect now"));
        questioner.asked = null;
        assertTrue(panel.mayClose());
        assertNull(questioner.asked);
    }

    /** The one who started it is gone. The next person is not disturbed. */
    @Test
    public void aCollectionGoesOnAfterTheLogout() throws Exception {
        final CountDownLatch goOn = new CountDownLatch(1);
        FakeSource slow = new FakeSource(OpenInternSource.NAME);
        slow.posts.add(new RawAnnouncement(OpenInternSource.NAME, "1",
                FakeServices.GOOD.replace("Java", "Python").replace("jobs/1", "jobs/2"),
                LocalDate.now()));
        slow.meanwhile = new Runnable() {
            @Override
            public void run() {
                try {
                    goOn.await();
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
        fake.sources.add(slow);
        enter(Place.SOURCES, "Never collected");
        press("Collect now");
        waitFor("Collecting from OpenIntern (1 of 1)");
        press("Log out");
        logIn("sara@example.com");
        waitFor("Welcome, Sara Bekele");
        goOn.countDown();
        for (int i = 0; i < 400 && !file("sources.json").contains("OpenIntern"); i++) {
            Thread.sleep(25);
        }
        Thread.sleep(200);
        assertEquals("Python Intern", fake.find("Python Intern").getTitle());
        doNotSee("The collection is finished.");
        assertFalse(readBehind(Place.SOURCES).contains("The collection is finished."));
    }

    // ---------- Backups ----------

    @Test
    public void aBackupIsMadeAndChecked() throws Exception {
        enter(Place.BACKUPS, "There is no backup yet");
        press("Make a backup now");
        waitFor("The backup is complete. Every copy was compared.");
        see("Yes. Every file is there, and none was changed since the backup.");
        see("3 records, fine");
        File made = backups().toFile().listFiles()[0];
        Files.writeString(made.toPath().resolve("opportunities.json"), "[]");
        press("Check them again");
        waitFor("PROBLEM: changed after the backup");
        see("Cannot be used");
        see("This backup cannot be restored.");
        assertFalse(hasButton("Restore this backup ..."));
    }

    @Test
    public void restoringNeedsTheWordAndAYesAndLogsOut() throws Exception {
        String name = fake.getAdminBackup().makeBackup(alem, LocalDateTime.now().minusDays(1));
        fake.getModeration().hide(alem, fake.find("Java Intern").getId(), "Later");
        String later = file("opportunities.json");
        enter(Place.BACKUPS, "Restore this backup ...");
        press("Restore this backup ...");
        see("What came later is then missing");
        type("Type RESTORE to continue", "restore");
        press("Restore now");
        see("Please type RESTORE in capital letters. Nothing was changed.");
        type("Type RESTORE to continue", "RESTORE");
        questioner.answer = false;
        press("Restore now");
        assertEquals("Restore", questioner.button);
        assertEquals(later, file("opportunities.json"));
        questioner.answer = true;
        press("Restore now");
        waitFor("The backup is restored, and every file was checked.");
        assertNull(panel.getUser());
        assertEquals(Place.WELCOME, panel.getCurrent());
        assertFalse(fake.find("Java Intern").isHidden());
        assertEquals("", file("moderation.json"));
        boolean kept = false;
        for (String each : backups().toFile().list()) {
            kept = kept || each.startsWith("before-restore-") && later.equals(Files.readString(
                    backups().resolve(each).resolve("opportunities.json")));
        }
        assertTrue("the data from before the restore", kept);
        logIn("alem@example.com");
        waitFor("3 stored = 2 active");
        go(Place.BACKUPS);
        waitFor("Kept before a restore");
        List<String> all = List.of(backups().toFile().list());
        assertTrue(all.contains(name));
    }

    /** An old question must not be answered by accident later. */
    @Test
    public void aQuestionForRestoringIsForgottenOnAnotherPage() throws Exception {
        fake.getAdminBackup().makeBackup(alem, LocalDateTime.now());
        enter(Place.BACKUPS, "Restore this backup ...");
        press("Restore this backup ...");
        type("Type RESTORE to continue", "RESTORE");
        go(Place.HISTORY);
        go(Place.BACKUPS);
        waitFor("Restore this backup ...");
        assertFalse(hasButton("Restore now"));
        press("Restore this backup ...");
        assertEquals("", box("Type RESTORE to continue").getText());
    }

    @Test
    public void missingDataIsReportedOnThePage() throws Exception {
        fake.getAdminBackup().makeBackup(alem, LocalDateTime.now());
        enter(Place.HOME, "Latest decisions");
        Files.delete(data("sources.json"));
        go(Place.BACKUPS);
        waitFor("sources.json is in your last backup, but not in the data folder.");
    }
}
