package internbridge;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.exception.SourceUnavailableException;
import internbridge.model.Administrator;
import internbridge.model.Application;
import internbridge.model.ApplicationStatus;
import internbridge.model.ModerationAction;
import internbridge.model.ModerationRecord;
import internbridge.model.Notification;
import internbridge.model.NotificationType;
import internbridge.model.Opportunity;
import internbridge.model.ProcessingStatus;
import internbridge.model.RawAnnouncement;
import internbridge.model.SavedOpportunity;
import internbridge.model.SourceState;
import internbridge.model.Student;
import internbridge.model.User;
import internbridge.service.AccountService;
import internbridge.service.CollectionService;
import internbridge.service.ModerationService;
import internbridge.service.NotificationService;
import internbridge.service.SearchService;
import internbridge.service.StudentActivityService;
import internbridge.source.FetchResult;
import internbridge.source.OpportunitySource;
import internbridge.storage.DataLock;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import internbridge.ui.GuestMenu;
import internbridge.ui.Menu;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** What administrators decide, and what must never change by it. */
public class ModerationTest {
    private static final String GOOD = "Position: Java Intern\nCompany: Hibret Tech\n"
            + "Location: Hawassa\nDeadline: " + LocalDate.now().plusDays(60)
            + "\nApply: https://hibret.example/jobs/1";
    private static final String UNCERTAIN = "Position: Java Intern\nLocation: Hawassa";
    private static final String GREETING = "Good morning everybody!";

    private Path folder;
    private PrintStream realScreen;
    private Repository<Opportunity> opportunities;
    private Repository<RawAnnouncement> announcements;
    private Repository<ModerationRecord> history;
    private Repository<SourceState> states;
    private AccountService accounts;
    private StudentActivityService activity;
    private NotificationService notices;
    private ModerationService moderation;
    private CollectionService collection;
    private FakeSource source;
    private Administrator admin;
    private Student sara;

    /** A source that gives exactly what a test puts into it. */
    private static class FakeSource implements OpportunitySource {
        private final List<RawAnnouncement> posts = new ArrayList<>();
        private String withdrawn = null;
        private boolean offline = false;

        private void post(String number, String text) {
            posts.clear();
            posts.add(new RawAnnouncement(getName(), number, text, LocalDate.now()));
        }

        @Override
        public String getName() {
            return "Test source";
        }

        @Override
        public FetchResult fetch(String bookmark) throws SourceUnavailableException {
            if (offline) {
                throw new SourceUnavailableException("The test source is offline.");
            }
            FetchResult result = new FetchResult(posts, "read");
            if (withdrawn != null) {
                result.addWithdrawnId(withdrawn);
            }
            return result;
        }

        @Override
        public void onSaved(List<RawAnnouncement> saved) {
            // nobody waits for an answer
        }
    }

    @Before
    public void setUp() throws Exception {
        realScreen = System.out;
        Menu.hidePasswordsWith(null);
        folder = Files.createTempDirectory("internbridge-moderation");
        opportunities = new JsonRepository<>(
                folder.resolve("opportunities.json"), Opportunity[].class);
        announcements = new JsonRepository<>(
                folder.resolve("announcements.json"), RawAnnouncement[].class);
        history = new JsonRepository<>(
                folder.resolve("moderation.json"), ModerationRecord[].class);
        accounts = new AccountService(
                new JsonRepository<>(folder.resolve("students.json"), Student[].class),
                new JsonRepository<>(folder.resolve("administrators.json"),
                        Administrator[].class));
        activity = new StudentActivityService(opportunities,
                new JsonRepository<>(folder.resolve("saved.json"), SavedOpportunity[].class),
                new JsonRepository<>(folder.resolve("applications.json"), Application[].class));
        notices = new NotificationService(new JsonRepository<>(
                folder.resolve("notifications.json"), Notification[].class),
                activity, accounts);
        states = new JsonRepository<>(folder.resolve("sources.json"), SourceState[].class);
        moderation = new ModerationService(accounts, opportunities, announcements, history,
                states, folder.resolve("collecting.lock"));
        collection = new CollectionService(announcements, opportunities, states);
        source = new FakeSource();
        admin = accounts.registerAdministrator(null, "Abel", "abel@example.com", "password1");
        sara = accounts.registerStudent("Sara", "sara@example.com", "password1");
    }

    @After
    public void cleanUp() {
        System.setOut(realScreen);
        for (File each : folder.toFile().listFiles()) {
            each.delete();
        }
        folder.toFile().delete();
    }

    private String collectOne(String number, String text) throws Exception {
        source.post(number, text);
        collection.collect(source);
        return "Test source#" + number;
    }

    private int countFound() throws Exception {
        return new SearchService(opportunities).search("intern").size();
    }

    private byte[] bytesOf(String file) throws Exception {
        return Files.readAllBytes(folder.resolve(file));
    }

    private String typeAsAdmin(String... lines) {
        List<String> all = new ArrayList<>(List.of("3", "abel@example.com", "password1"));
        all.addAll(List.of(lines));
        all.addAll(List.of("L", "Q"));
        return type(all);
    }

    private String type(List<String> lines) {
        ByteArrayOutputStream screen = new ByteArrayOutputStream();
        System.setOut(new PrintStream(screen, true, StandardCharsets.UTF_8));
        new GuestMenu(new Scanner(String.join(System.lineSeparator(), lines)), opportunities, accounts,
                activity, notices, moderation).show();
        System.setOut(realScreen);
        return screen.toString(StandardCharsets.UTF_8)
                .replace(System.lineSeparator(), "\n");   // the same on Windows
    }

    // ---------- Hiding and restoring ----------

    @Test
    public void hideAndRestoreKeepEveryRecordAndACompleteHistory() throws Exception {
        String id = collectOne("1", GOOD) + "-1";
        activity.save(sara, id);
        activity.addDocuments(sara, id, "CV, Transcript");
        activity.recordApplication(sara, id, LocalDate.now(), "by email");
        byte[] saved = bytesOf("saved.json");
        byte[] applications = bytesOf("applications.json");

        moderation.hide(admin, id, "The company says it is false");
        assertEquals(0, countFound());
        assertNotNull("hidden, not deleted", opportunities.findById(id));
        moderation.restore(admin, id, "The company confirmed it");
        assertEquals(1, countFound());
        moderation.hide(admin, id, "Second report");

        assertArrayEquals(saved, bytesOf("saved.json"));
        assertArrayEquals(applications, bytesOf("applications.json"));
        List<ModerationRecord> all = moderation.findHistory(admin, id);
        assertEquals(3, all.size());
        assertEquals("newest first", "Second report", all.get(0).getReason());
        ModerationRecord restored = all.get(1);
        assertEquals(ModerationAction.RESTORE, restored.getAction());
        assertTrue(restored.getReason().contains("The company confirmed it"));
        assertTrue("the old reason is not lost",
                restored.getReason().contains("The company says it is false"));
        ModerationRecord first = all.get(2);
        assertEquals(admin.getId(), first.getAdministratorId());
        assertEquals("Abel", first.getAdministratorName());
        assertEquals("Java Intern", first.getTargetTitle());
        assertEquals(LocalDate.now(), first.getDecidedOn().toLocalDate());
        assertTrue(first.toString().contains("Hidden | Java Intern | by Abel"));
    }

    private void assertRefused(User user, String id, String reason, String expected)
            throws Exception {
        try {
            moderation.hide(user, id, reason);
            fail("must be refused: " + expected);
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage(), e.getMessage().contains(expected));
        }
        assertFalse(opportunities.findById("Test source#1-1").isHidden());
        assertEquals("nothing happened, so no record", 0, history.findAll().size());
    }

    @Test
    public void onlyAdministratorsWithAReasonMayDecide() throws Exception {
        String id = collectOne("1", GOOD) + "-1";
        assertRefused(sara, id, "reason", "Only an administrator");
        assertRefused(null, id, "reason", "Only an administrator");
        assertRefused(admin, id, "  ", "give a reason");
        assertRefused(admin, id, null, "give a reason");
        assertRefused(admin, id, "x".repeat(301), "too long");
        assertRefused(admin, "unknown", "reason", "does not exist");
        String post = "Test source#1";
        for (int i = 0; i < 9; i++) {
            try {
                switch (i) {
                    case 0: moderation.restore(sara, id, "r"); break;
                    case 1: moderation.approve(sara, post, "r"); break;
                    case 2: moderation.hideAll(sara, post, "r"); break;
                    case 3: moderation.dismiss(sara, post, "r"); break;
                    case 4: moderation.tryAgain(sara, post, "r"); break;
                    case 5: moderation.findToReview(sara); break;
                    case 6: moderation.findNotShown(sara); break;
                    case 7: moderation.findHistory(sara, id); break;
                    default: moderation.findListingsOf(sara, announcements.findById(post));
                }
                fail("a student must not do number " + i);
            } catch (InvalidInputException e) {
                assertTrue(e.getMessage().contains("Only an administrator"));
            }
        }
    }

    @Test
    public void hidingTwiceOrRestoringAVisibleOneIsRefused() throws Exception {
        String id = collectOne("1", GOOD) + "-1";
        try {
            moderation.restore(admin, id, "why not");
            fail();
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("not hidden"));
        }
        moderation.hide(admin, id, "first reason");
        try {
            moderation.hide(admin, id, "another reason");
            fail();
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("already hidden"));
        }
        assertEquals("first reason", opportunities.findById(id).getHiddenReason());
        assertEquals(1, history.findAll().size());
    }

    // ---------- Together with collections ----------

    @Test
    public void aDecisionWaitsWhileACollectionIsRunning() throws Exception {
        String id = collectOne("1", GOOD) + "-1";
        try (DataLock lock = DataLock.tryToGet(folder.resolve("collecting.lock"))) {
            assertRefused(admin, id, "reason", "try again in a minute");
        }
        moderation.hide(admin, id, "reason");
        assertTrue(opportunities.findById(id).isHidden());
        DataLock free = DataLock.tryToGet(folder.resolve("collecting.lock"));
        assertNotNull("a decision gives the lock back", free);
        free.close();
    }

    @Test
    public void anEditedPostStaysHiddenAndIsReviewedAgain() throws Exception {
        String post = collectOne("1", UNCERTAIN);
        moderation.hideAll(admin, post, "False offer");
        assertEquals(0, moderation.findToReview(admin).size());
        collectOne("1", UNCERTAIN + "\nDuration: 3 months");
        Opportunity listing = opportunities.findById(post + "-1");
        assertEquals("3 months", listing.getDuration());
        assertTrue(listing.isHidden());
        assertEquals("False offer", listing.getHiddenReason());
        assertNotNull(listing.getHiddenOn());
        assertEquals("the new text needs a new look",
                1, moderation.findToReview(admin).size());
        collectOne("1", UNCERTAIN + "\nDuration: 3 months");
        assertEquals(0, countFound());
    }

    // ---------- The review list ----------

    @Test
    public void onlyUncertainAnnouncementsAreInTheReviewList() throws Exception {
        collectOne("1", GOOD);
        String uncertain = collectOne("2", UNCERTAIN.replace("Java", "Python"));
        String greeting = collectOne("3", GREETING);
        List<RawAnnouncement> waiting = moderation.findToReview(admin);
        assertEquals(2, waiting.size());
        assertEquals(uncertain, waiting.get(0).getId());
        assertEquals("an uncertain listing is visible while it waits", 2, countFound());

        moderation.approve(admin, uncertain, "Asked the company");
        assertFalse(opportunities.findById(uncertain + "-1").isNeedsReview());
        assertEquals(1, moderation.findToReview(admin).size());
        try {
            moderation.approve(admin, greeting, "fine");
            fail("there is nothing to approve");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("no listing to approve"));
        }
        moderation.dismiss(admin, greeting, "A greeting");
        assertEquals(0, moderation.findToReview(admin).size());
        assertNotNull("the original is kept", announcements.findById(greeting));
        assertEquals(2, history.findAll().size());
    }

    @Test
    public void whatIsNotAnOpportunityIsHiddenWithARecordForEach() throws Exception {
        String post = collectOne("1", UNCERTAIN);
        moderation.dismiss(admin, post, "This is a course");
        assertTrue(opportunities.findById(post + "-1").isHidden());
        assertEquals(1, moderation.findHistory(admin, post).size());
        assertEquals(1, moderation.findHistory(admin, post + "-1").size());
        moderation.restore(admin, post + "-1", "It was one after all");
        assertEquals(1, countFound());
    }

    @Test
    public void aFailedAnnouncementCanBeTriedAgain() throws Exception {
        String post = collectOne("1", GOOD);
        RawAnnouncement raw = announcements.findById(post);
        for (int i = 0; i < 3; i++) {
            raw.startAttempt();
            raw.fail("a mistake in an older version");
        }
        announcements.save(raw);
        opportunities.delete(post + "-1");
        collection.collect(source);
        assertEquals("three times is enough", 0, countFound());
        assertEquals(1, moderation.findToReview(admin).size());

        RawAnnouncement result = moderation.tryAgain(admin, post, "The program was repaired");
        assertEquals(ProcessingStatus.PROCESSED, result.getStatus());
        assertEquals(1, countFound());
        assertEquals(0, moderation.findToReview(admin).size());
        assertEquals(ModerationAction.TRY_AGAIN, history.findAll().get(0).getAction());
    }

    // ---------- Posts that ask for money ----------

    private static final String SCAM = GOOD + "\nPay a registration fee of 500 birr by Telebirr";

    @Test
    public void aPostThatAsksForMoneyIsHiddenUntilSomebodyLooks() throws Exception {
        String post = collectOne("1", SCAM);
        Opportunity listing = opportunities.findById(post + "-1");
        assertTrue(listing.isHidden());
        assertTrue(listing.isHeld());
        assertEquals("It may ask for money: 'Pay a registration fee of 500 birr by Telebirr'",
                listing.getHiddenReason());
        assertEquals(0, countFound());
        assertEquals(1, moderation.findToReview(admin).size());

        // An honest organization can have a real fee. Looking once is enough.
        moderation.approve(admin, post, "A known university, the fee is real");
        assertEquals(1, countFound());
        assertTrue("the history says why it was hidden", moderation.findHistory(admin,
                post + "-1").get(0).getReason().contains("It may ask for money"));
        collectOne("1", SCAM + "\nDuration: 3 months");
        assertEquals("the same sentence was already checked", 1, countFound());
        collectOne("1", SCAM.replace("500", "900"));
        assertEquals("another amount is new", 0, countFound());
    }

    @Test
    public void aHeldListingCanBeHiddenForGood() throws Exception {
        String id = collectOne("1", SCAM) + "-1";
        moderation.hide(admin, id, "The company says it is false");
        assertFalse(opportunities.findById(id).isHeld());
        assertTrue(opportunities.findById(id).isHidden());
        assertEquals("The company says it is false", opportunities.findById(id).getHiddenReason());
        assertEquals(1, moderation.findHistory(admin, id).size());
        moderation.approve(admin, "Test source#1", "The text is read correctly");
        assertTrue("a decision is not undone by the way", opportunities.findById(id).isHidden());
    }

    @Test
    public void aHeldListingCanBeRestoredFromTheListToo() throws Exception {
        String id = collectOne("1", SCAM) + "-1";
        String screen = typeAsAdmin("7", "1", "R", "A real fee", "");
        assertTrue(screen.contains("[waits for a check] It may ask for money"));
        assertFalse(opportunities.findById(id).isHidden());
        assertEquals(1, countFound());
    }

    @Test
    public void removingTheSentenceLaterDoesNotShowItAgain() throws Exception {
        String post = collectOne("1", SCAM);
        collectOne("1", GOOD);
        assertEquals("easy to do for somebody dishonest", 0, countFound());
        assertTrue(moderation.findToReview(admin).get(0).getProblems().get(0)
                .contains("an earlier text"));
        moderation.approve(admin, post, "ok");
        assertEquals(1, countFound());
    }

    /** Neither may a scam hide the good one, nor the good one show the scam. */
    @Test
    public void aGoodListingAndACopyThatAsksForMoneyStayApart() throws Exception {
        String good = collectOne("1", GOOD) + "-1";
        String scam = collectOne("2", SCAM) + "-1";
        assertEquals(1, countFound());
        assertFalse(opportunities.findById(good).isHidden());
        assertEquals(1, opportunities.findById(good).getSources().size());
        assertTrue(opportunities.findById(scam).isHeld());
    }

    @Test
    public void aGoodAnnouncementIsShownAlthoughACopyIsHeld() throws Exception {
        collectOne("1", SCAM);
        String good = collectOne("2", GOOD) + "-1";
        assertEquals(1, countFound());
        assertFalse(opportunities.findById(good).isHidden());
        String again = collectOne("3", GOOD);
        assertEquals("the third one joins the visible one", good,
                announcements.findById(again).getOpportunityIds().get(0));
        collectOne("4", SCAM);
        assertEquals("the second bad one joins the held one", 2, opportunities.findAll().size());
        assertEquals(1, countFound());
    }

    /** An administrator said no to this opportunity, so a copy stays hidden. */
    @Test
    public void aCopyOfAHiddenListingIsHiddenToo() throws Exception {
        String id = collectOne("1", GOOD) + "-1";
        moderation.hide(admin, id, "False");
        String copy = collectOne("2", GOOD);
        assertEquals(0, countFound());
        assertEquals("but somebody can see that it came again", 1,
                moderation.findToReview(admin).size());
        assertTrue(announcements.findById(copy).getProblems().get(0).contains("hidden"));
    }

    @Test
    public void aFeeWithoutADemandIsOnlyANote() throws Exception {
        String id = collectOne("1", GOOD + "\nRegistration fee applies") + "-1";
        assertEquals(1, countFound());
        assertTrue(opportunities.findById(id).isNeedsReview());
        collectOne("2", GOOD.replace("Java", "Python").replace("jobs/1", "jobs/2")
                + "\nThere is no registration fee.");
        assertFalse(opportunities.findById("Test source#2-1").isNeedsReview());
        assertEquals(2, countFound());
    }

    // ---------- Copies of the same opportunity ----------

    private static final String COPY = GOOD.replace("Java Intern", "Junior Java Trainee Intern")
            .replace("jobs/1", "careers/9");

    private String mainId;
    private String copyId;

    private void collectTwo() throws Exception {
        mainId = collectOne("1", GOOD) + "-1";
        copyId = collectOne("2", COPY) + "-1";
        assertEquals("the program is not sure, so both are shown", 2, countFound());
    }

    private void assertJoinRefused(String copy, String main, String expected)
            throws Exception {
        try {
            moderation.join(admin, copy, main, "same job");
            fail("must be refused: " + expected);
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage(), e.getMessage().contains(expected));
        }
    }

    @Test
    public void joiningAndSeparatingChangeNoRecordAtAll() throws Exception {
        collectTwo();
        activity.save(sara, mainId);
        activity.addDocuments(sara, mainId, "CV");
        activity.save(sara, copyId);
        activity.addDocuments(sara, copyId, "Transcript, Letter");
        Application application =
                activity.recordApplication(sara, copyId, LocalDate.now(), "sent by email");
        activity.changeStatus(sara, application.getId(), ApplicationStatus.UNDER_REVIEW);
        byte[] saved = bytesOf("saved.json");
        byte[] applications = bytesOf("applications.json");
        String listings = Files.readString(folder.resolve("opportunities.json"));

        moderation.join(admin, copyId, mainId, "Confirmed by the company");
        assertEquals("students find it once", 1, countFound());
        assertEquals("nothing is deleted", 2, opportunities.findAll().size());
        assertArrayEquals(saved, bytesOf("saved.json"));
        assertArrayEquals(applications, bytesOf("applications.json"));
        assertEquals("both checklists can still be read", 1,
                activity.findSaved(sara, mainId).getDocuments().size());
        assertEquals(2, activity.findSaved(sara, copyId).getDocuments().size());
        assertEquals("the application counts for the main listing too", application.getId(),
                activity.findApplicationFor(sara, mainId).getId());
        assertEquals("the record of the copy shows the main listing", mainId,
                activity.findListings(List.of(copyId)).get(0).getId());

        moderation.separate(admin, copyId, "Two different jobs after all");
        assertEquals(2, countFound());
        assertEquals("exactly as before", listings,
                Files.readString(folder.resolve("opportunities.json")));
        assertArrayEquals(saved, bytesOf("saved.json"));
        assertArrayEquals(applications, bytesOf("applications.json"));
        List<ModerationRecord> decisions = moderation.findHistory(admin, copyId);
        assertEquals(2, decisions.size());
        assertTrue(decisions.get(1).getReason().contains(mainId));
    }

    @Test
    public void aStudentCannotSaveOrApplyTwiceForJoinedListings() throws Exception {
        collectTwo();
        activity.save(sara, copyId);
        activity.recordApplication(sara, copyId, LocalDate.now(), "");
        moderation.join(admin, copyId, mainId, "same job");
        try {
            activity.save(sara, mainId);
            fail("already saved");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("already in your saved list"));
        }
        try {
            activity.recordApplication(sara, mainId, LocalDate.now(), "");
            fail("already applied");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("already have a record"));
        }
        // The screens work with the record of the copy.
        String screen = type(List.of("3", "sara@example.com", "password1",
                "1", "1", "D", "CV", "A", "", "", "B", "7", "1", "S", "Y", "", "L", "Q"));
        assertTrue(screen.contains("The checklist was updated."));
        assertTrue(screen.contains("MY APPLICATION"));
        assertTrue(screen.contains("Removed from your saved list."));
        assertEquals(0, activity.findSaved(sara).size());
        assertEquals(1, activity.findApplications(sara).size());
    }

    @Test
    public void impossibleJoinsAreRefused() throws Exception {
        collectTwo();
        String third = collectOne("3", GOOD.replace("Java Intern", "Cook Intern")
                .replace("jobs/1", "jobs/3")) + "-1";
        assertJoinRefused(copyId, copyId, "itself");
        assertJoinRefused(copyId, "unknown", "does not exist");
        moderation.hide(admin, third, "False");
        assertJoinRefused(copyId, third, "hidden");
        assertJoinRefused(third, copyId, "hidden");
        moderation.restore(admin, third, "ok");
        moderation.join(admin, copyId, mainId, "same job");
        assertJoinRefused(mainId, copyId, "already joined");
        assertJoinRefused(copyId, third, "already joined");
        try {
            moderation.hide(admin, copyId, "False");
            fail("the main listing must be hidden instead");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("joined copy"));
        }
        // A main listing can become a copy itself. Everything leads to the last one.
        moderation.join(admin, mainId, third, "all the same");
        assertEquals(1, countFound());
        assertEquals(third, activity.findListings(List.of(copyId)).get(0).getId());
        moderation.separate(admin, mainId, "no");
        assertEquals(mainId, activity.findListings(List.of(copyId)).get(0).getId());
    }

    @Test
    public void hidingTheMainListingWarnsStudentsOfTheCopy() throws Exception {
        collectTwo();
        activity.save(sara, copyId);
        activity.save(sara, mainId);
        moderation.join(admin, copyId, mainId, "same job");
        moderation.hide(admin, mainId, "It asks for money");
        logInSara();
        assertEquals("one notice, not two", 1, countNotices(NotificationType.HIDDEN));
        activity.removeSaved(sara, mainId);
        String screen = type(List.of("3", "sara@example.com", "password1", "7", "1", "",
                "L", "Q"));
        assertTrue(screen.contains("*** HIDDEN: It asks for money ***"));
    }

    @Test
    public void newAnnouncementsOfTheCopyReachTheMainListing() throws Exception {
        collectTwo();
        moderation.join(admin, copyId, mainId, "same job");
        collectOne("2", COPY + "\nDuration: 3 months");
        assertTrue("an edited post stays joined", opportunities.findById(copyId).isJoined());
        assertEquals("3 months", opportunities.findById(copyId).getDuration());
        String again = collectOne("3", COPY);
        assertEquals(mainId, announcements.findById(again).getOpportunityIds().get(0));
        assertEquals(1, countFound());
        collectOne("4", COPY + "\nPay a registration fee of 500 birr");
        assertEquals("a false copy does not get into it", 1, countFound());
        assertFalse(opportunities.findById(mainId).isHidden());
        assertTrue(opportunities.findById("Test source#4-1").isHeld());
    }

    @Test
    public void aCopyIsShownAgainWhenItsMainListingIsWithdrawn() throws Exception {
        collectTwo();
        activity.save(sara, copyId);
        moderation.join(admin, copyId, mainId, "same job");
        source.withdrawn = "Test source#1";
        source.posts.clear();
        collection.collect(source);
        assertEquals(1, countFound());
        assertFalse(opportunities.findById(copyId).isJoined());
        assertEquals(copyId, activity.findListings(List.of(copyId)).get(0).getId());
    }

    @Test
    public void aCircleMadeByHandDoesNotStopTheProgram() throws Exception {
        collectTwo();
        Opportunity one = opportunities.findById(mainId);
        Opportunity two = opportunities.findById(copyId);
        one.joinTo(copyId);
        two.joinTo(mainId);
        opportunities.saveAll(List.of(one, two));
        assertEquals(1, activity.findListings(List.of(copyId)).size());
        moderation.separate(admin, mainId, "repair");
        assertEquals(1, countFound());
    }

    @Test
    public void joiningOnTheScreen() throws Exception {
        collectTwo();
        String open = opportunities.findById(copyId).getTitle();
        int number = new SearchService(opportunities).search("intern").get(0).getTitle()
                .equals(open) ? 1 : 2;
        String screen = typeAsAdmin("1", "" + number,
                "J", "zebra", "J", "java", "", "J", "java", "1", "N",
                "J", "java", "1", "Y", "Same company and job", "", "B",
                "7", "1", "T", "Not the same", "");
        assertTrue(screen.contains("No other listing has these words."));
        assertTrue(screen.contains("Nothing was changed."));
        assertTrue(screen.contains("Students will see only 'Java Intern"));
        assertTrue(screen.contains("Joined."));
        assertTrue(screen.contains("[COPY] Junior Java Trainee Intern"));
        assertTrue(screen.contains("Separated. Both are shown again."));
        assertEquals(2, history.findAll().size());
    }

    // ---------- What students see ----------

    private int countNotices(NotificationType type) throws Exception {
        int count = 0;
        for (Notification each : notices.findNotices(sara)) {
            if (each.getType() == type) {
                count++;
            }
        }
        return count;
    }

    private void logInSara() throws Exception {
        notices.checkDeadlines(sara);
        notices.checkHiddenListings(sara);
    }

    @Test
    public void studentsAreWarnedOncePerHidingAndToldWhenItIsBack() throws Exception {
        String soon = GOOD.replace(LocalDate.now().plusDays(60).toString(),
                LocalDate.now().plusDays(3).toString());
        String id = collectOne("1", soon) + "-1";
        activity.save(sara, id);
        activity.recordApplication(sara, id, LocalDate.now(), "");
        activity.removeApplication(sara, sara.getId() + "_" + id);
        logInSara();
        assertEquals("nothing is hidden", 0, countNotices(NotificationType.HIDDEN));

        moderation.hide(admin, id, "It asks for money");
        logInSara();
        logInSara();
        assertEquals(1, countNotices(NotificationType.HIDDEN));
        assertTrue(notices.findNotices(sara).get(0).getText().contains("It asks for money"));
        moderation.restore(admin, id, "It was a mistake");
        logInSara();
        logInSara();
        assertEquals(1, countNotices(NotificationType.RESTORED));
        moderation.hide(admin, id, "Again");
        logInSara();
        assertEquals("a second hiding is news", 2, countNotices(NotificationType.HIDDEN));
    }

    @Test
    public void aHiddenListingGetsNoDeadlineNoticeAndCannotBeSaved() throws Exception {
        String soon = GOOD.replace(LocalDate.now().plusDays(60).toString(),
                LocalDate.now().plusDays(3).toString());
        String id = collectOne("1", soon) + "-1";
        activity.save(sara, id);
        moderation.hide(admin, id, "False");
        logInSara();
        assertEquals(0, countNotices(NotificationType.DEADLINE_SOON));
        activity.removeSaved(sara, id);
        try {
            activity.save(sara, id);
            fail("hidden");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("hidden"));
        }
        // Somebody who applied already must still be able to write it down.
        activity.recordApplication(sara, id, LocalDate.now(), "");
        assertEquals(1, activity.findApplications(sara).size());
        moderation.restore(admin, id, "ok");
        activity.removeApplication(sara, sara.getId() + "_" + id);
        activity.save(sara, id);
        logInSara();
        assertEquals("reminders come back", 1, countNotices(NotificationType.DEADLINE_SOON));
    }

    @Test
    public void aStudentSeesTheWarningButNotTheLink() throws Exception {
        String id = collectOne("1", GOOD) + "-1";
        activity.save(sara, id);
        activity.recordApplication(sara, id, LocalDate.now(), "my notes");
        moderation.hide(admin, id, "It asks for money");
        String screen = type(List.of("3", "sara@example.com", "password1", "9",
                "7", "1", "A", "", "", "8", "1", "1", "2", "", "L", "Q"));
        assertTrue(screen.contains("1 unread notice"));
        assertTrue(screen.contains("[HIDDEN] Java Intern"));
        assertTrue(screen.contains("*** HIDDEN: It asks for money ***"));
        assertFalse(screen, screen.contains("hibret.example"));
        assertTrue(screen.contains("my notes"));
        assertEquals("the record still works", ApplicationStatus.UNDER_REVIEW,
                activity.findApplications(sara).get(0).getStatus());
    }

    // ---------- Do the sources work? ----------

    private String conditionAfter(SourceState state, int hours) {
        return state.describeCondition(LocalDateTime.of(2027, 1, 1, 10, 0).plusHours(hours));
    }

    @Test
    public void theConditionTellsWhatToDo() {
        LocalDateTime start = LocalDateTime.of(2027, 1, 1, 10, 0);
        SourceState daily = new SourceState("Daily file");
        daily.startRun(start);
        daily.setProblem("offline");
        assertTrue(conditionAfter(daily, 0).startsWith("PROBLEM: it has never worked. offline"));
        daily.startRun(start);
        daily.checkForLoss(0, start);
        daily.succeed(start);
        assertEquals("OK", conditionAfter(daily, 48));
        assertTrue(conditionAfter(daily, 49).startsWith("LATE"));

        SourceState telegram = new SourceState("Telegram");
        telegram.startRun(start);
        telegram.checkForLoss(24, start);
        telegram.succeed(start);
        assertEquals("OK", conditionAfter(telegram, 12));
        assertTrue(conditionAfter(telegram, 13).startsWith("LATE"));
        assertTrue(conditionAfter(telegram, 25).startsWith("POSSIBLE LOSS"));
        telegram.startRun(start.plusHours(13));
        telegram.setProblem("offline");
        assertEquals("PROBLEM: offline", conditionAfter(telegram, 13));
    }

    @Test
    public void aLossAndAProblemStayInTheHistory() {
        LocalDateTime time = LocalDateTime.of(2027, 1, 1, 10, 0);
        SourceState state = new SourceState("Telegram");
        state.startRun(time);
        state.checkForLoss(24, time);
        state.succeed(time);
        assertEquals("a good run is no event", 0, state.getHistory().size());
        for (int i = 1; i <= 5; i++) {
            state.startRun(time.plusHours(i));
            state.setProblem("offline");
        }
        assertEquals("not every hour again", 1, state.getHistory().size());
        for (int i = 40; i <= 42; i++) {
            state.startRun(time.plusHours(i));
            state.checkForLoss(24, time.plusHours(i));
            state.succeed(time.plusHours(i));
        }
        List<String> events = state.getHistory();
        assertEquals(3, events.size());
        assertEquals("2027-01-03T02:00 | It works again.".replace('T', ' '), events.get(0));
        assertTrue(events.get(1).contains("POSSIBLE LOSS"));
        assertEquals("2027-01-01 11:00 | offline", events.get(2));
        state.startRun(time.plusHours(43));
        state.setProblem("half of the list is missing");
        state.succeed(time.plusHours(43));   // it answered, but something was wrong
        assertTrue("this is not working again",
                state.getHistory().get(0).endsWith("half of the list is missing"));
        for (int i = 1; i <= 30; i++) {
            state.startRun(time.plusDays(i));
            state.setProblem("problem " + i);
        }
        assertEquals(20, state.getHistory().size());
        assertTrue(state.getHistory().get(0).endsWith("problem 30"));
    }

    @Test
    public void theAdministratorSeesTheSourcesOnTheScreen() throws Exception {
        assertTrue(typeAsAdmin("10").contains("Nothing was collected yet."));
        collectOne("1", GOOD);
        assertTrue(typeAsAdmin("10").contains("Test source: OK"));
        source.offline = true;
        collection.collect(source);
        String screen = typeAsAdmin("10");
        assertTrue(screen.contains("Test source: PROBLEM: The test source is offline."));
        source.offline = false;
        collection.collect(source);
        screen = typeAsAdmin("10");
        assertTrue("the problem is over, but not forgotten", screen.contains("Test source: OK"));
        assertTrue(screen.contains("| The test source is offline."));
        assertTrue(screen.contains("It works again."));
        try {
            moderation.findSources(sara);
            fail("only for administrators");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("Only an administrator"));
        }
    }

    // ---------- The screens of an administrator ----------

    @Test
    public void theAdministratorHidesAndRestoresOnTheScreen() throws Exception {
        String id = collectOne("1", GOOD) + "-1";
        String screen = typeAsAdmin("1", "1", "H", "", "H", "False offer", "Y", "", "B",
                "7", "1", "R", "Confirmed by phone", "", "8");
        assertTrue(screen.contains("Please give a reason. Nothing was changed."));
        assertTrue(screen.contains("Hidden. You can restore it at any time."));
        assertTrue(screen.contains("*** HIDDEN: False offer ***"));
        assertTrue(screen.contains("HIDDEN AND JOINED LISTINGS: 1"));
        assertTrue(screen.contains("Restored. Students can find it again."));
        assertTrue(screen.contains("MODERATION HISTORY: 2 decisions"));
        assertFalse(opportunities.findById(id).isHidden());
        String guest = type(List.of("1", "1", "H", "", "B", "Q"));
        assertFalse(guest.contains("Hide this listing"));
        assertFalse("a guest cannot hide", opportunities.findById(id).isHidden());
    }

    @Test
    public void theReviewScreenShowsTheReasonAndTheOriginal() throws Exception {
        collectOne("1", UNCERTAIN + "\n\u001b[2JContact me");
        collectOne("2", GREETING);
        String screen = typeAsAdmin("6", "1", "", "1", "7", "1", "1", "Checked by phone",
                "1", "3", "Only a greeting", "99", "");
        assertTrue(screen.contains("REVIEW LIST: 2 to check"));
        assertTrue(screen.contains("the organization is not stated"));
        assertTrue(screen.contains("Location: Hawassa"));
        assertFalse("no control signs on the screen", screen.contains("\u001b"));
        assertTrue(screen.contains("Please choose one of the numbers shown."));
        assertTrue(screen.contains("REVIEW LIST: 1 to check"));
        assertTrue(screen.contains("Nothing to check."));
        assertEquals(2, history.findAll().size());
        assertFalse(opportunities.findById("Test source#1-1").isNeedsReview());
    }

    @Test
    public void aDamagedHistoryIsReportedAndNothingIsHidden() throws Exception {
        String id = collectOne("1", GOOD) + "-1";
        Files.writeString(folder.resolve("moderation.json"), "{ broken");
        try {
            moderation.hide(admin, id, "reason");
            fail("a decision without a record is not allowed");
        } catch (DataStorageException e) {
            assertFalse(opportunities.findById(id).isHidden());
        }
        assertEquals("{ broken", Files.readString(folder.resolve("moderation.json")));
        try (DataLock lock = DataLock.tryToGet(folder.resolve("collecting.lock"))) {
            assertNotNull("a failure gives the lock back too", lock);
        }
    }
}
