package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.FakeServices.FakeSource;
import internbridge.FakeServices.Listener;
import internbridge.app.AppServices;
import internbridge.app.SourceRecord;
import internbridge.exception.InvalidInputException;
import internbridge.model.Administrator;
import internbridge.model.ModerationAction;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.model.SourceState;
import internbridge.model.Student;
import internbridge.model.User;
import internbridge.service.AdminBackupService;
import internbridge.service.AdminService;
import internbridge.service.AdminSummary;
import internbridge.service.HistoryItem;
import internbridge.service.ListingRecord;
import internbridge.service.ReviewFilter;
import internbridge.service.ReviewItem;
import internbridge.service.SearchCriteria;
import internbridge.source.OpenInternSource;
import internbridge.source.PartnerChannelSource;
import internbridge.source.StudentInboxSource;
import internbridge.storage.BackupReport;
import internbridge.storage.DataLock;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** GUI stage 5 without a window: what the administrator pages stand on. */
public class AdminServiceTest {
    private static final LocalDate TODAY = LocalDate.now();
    private static final LocalDateTime NOW = LocalDateTime.now();

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private FakeServices services;
    private AdminService admin;
    private Administrator alem;
    private Student sara;

    @Before
    public void prepare() throws Exception {
        services = new FakeServices(folder.getRoot().toPath());
        admin = services.getAdmin();
        alem = services.addAdministrator();
        sara = services.getAccounts().registerStudent("Sara Bekele", "sara@example.com",
                FakeServices.PASSWORD);
        services.collectExamples();
    }

    private Path data(String name) {
        return folder.getRoot().toPath().resolve("data").resolve(name);
    }

    /** All files of the data folder, to see that nothing was written. */
    private String everything() throws Exception {
        String all = "";
        for (File each : folder.getRoot().toPath().resolve("data").toFile().listFiles()) {
            if (each.getName().endsWith(".json")) {
                all += each.getName() + Files.readString(each.toPath());
            }
        }
        return all;
    }

    private ReviewItem review(String title) throws Exception {
        for (ReviewItem each : admin.findReviewItems(alem)) {
            if (!each.getListings().isEmpty()
                    && each.getListings().get(0).getListing().getTitle().equals(title)) {
                return each;
            }
        }
        throw new AssertionError(title + " is not waiting for a review");
    }

    // ---------- Who may do it ----------

    /** Calls method number i. The buttons are not involved at all. */
    private void call(int i, User person) throws Exception {
        String id = services.find("Java Intern").getId();
        AdminBackupService backups = services.getAdminBackup();
        switch (i) {
            case 0: admin.summarize(person, TODAY, 3); break;
            case 1: admin.findReviewItems(person); break;
            case 2: admin.findNotShown(person); break;
            case 3: admin.findListing(person, id); break;
            case 4: admin.findOthers(person, id, "data", 5); break;
            case 5: admin.findHistory(person); break;
            case 6: admin.findBlocks(person); break;
            case 7: backups.findBackups(person); break;
            case 8: backups.findMissingFiles(person); break;
            case 9: backups.makeBackup(person, NOW); break;
            case 10: backups.restore(person, "backup-1", NOW); break;
            case 11: services.getCollector().findSources(person); break;
            case 12: services.getCollector().findApprovedChannels(person); break;
            case 13: services.getCollector().collect(person, new Listener()); break;
            case 14: services.getModeration().hide(person, id, "x"); break;
            default: services.getModeration().unblockChannel(person, "@x", "x"); break;
        }
    }

    @Test
    public void guestsAndStudentsAreRefusedByEveryMethod() throws Exception {
        FakeSource source = new FakeSource("Test source");
        source.meanwhile = new Runnable() {
            @Override
            public void run() {
                fail("the collection started");
            }
        };
        services.sources.add(source);
        String before = everything();
        for (User person : new User[] {null, sara}) {
            for (int i = 0; i < 16; i++) {
                try {
                    call(i, person);
                    fail("method " + i + " did not check who asks");
                } catch (InvalidInputException e) {
                    assertTrue(e.getMessage(), e.getMessage().toLowerCase()
                            .contains("administrator"));
                }
            }
        }
        assertEquals(before, everything());
        assertFalse(Files.exists(folder.getRoot().toPath().resolve("backups")));
    }

    // ---------- Publishing without an approval ----------

    @Test
    public void ordinaryPostsAppearByThemselves() throws Exception {
        List<Opportunity> found = services.getSearch().search(new SearchCriteria());
        boolean shown = false;
        for (Opportunity each : found) {
            shown = shown || each.getTitle().equals("Java Intern");
        }
        assertTrue("nobody has approved it, and it must be there", shown);
        assertTrue(admin.findHistory(alem).isEmpty());
        for (ReviewItem each : admin.findReviewItems(alem)) {
            assertFalse(each.getAnnouncement().getText().equals(FakeServices.GOOD));
        }
    }

    // ---------- The numbers ----------

    @Test
    public void theNumbersAreCountedInTheFiles() throws Exception {
        AdminSummary now = admin.summarize(alem, TODAY, 5);
        assertEquals(3, now.getStored());
        assertEquals(services.getSearch().search(new SearchCriteria()).size(),
                now.getActive());
        assertEquals(2, now.getToReview());
        assertEquals(1, now.getPayment());
        assertEquals(0, now.getFailed());

        Opportunity late = new Opportunity("late", "Late Intern");
        late.setDeadline(TODAY.minusDays(1));
        services.getOpportunities().save(late);
        Opportunity copy = new Opportunity("copy", "Java Intern");
        services.getOpportunities().save(copy);
        services.getModeration().join(alem, "copy", services.find("Java Intern").getId(),
                "the same");
        services.getModeration().hide(alem, services.find("Laboratory Intern").getId(), "old");
        now = admin.summarize(alem, TODAY, 5);
        assertEquals(5, now.getStored());
        assertEquals(1, now.getOver());
        assertEquals(1, now.getJoined());
        assertEquals(1, now.getHidden());
        assertEquals(now.getStored(), now.getActive() + now.getOld() + now.getOver()
                + now.getHidden() + now.getHeld() + now.getJoined());
        assertEquals(services.getSearch().search(new SearchCriteria()).size(),
                now.getActive());
        assertEquals(2, now.getDecisions().size());
        assertEquals(ModerationAction.HIDE, now.getDecisions().get(0).getDecision()
                .getAction());
        assertEquals("the number is a limit", 1,
                admin.summarize(alem, TODAY, 1).getDecisions().size());
    }

    // ---------- Reviewing ----------

    @Test
    public void aPaymentComesFirstWithItsOwnWords() throws Exception {
        List<ReviewItem> items = admin.findReviewItems(alem);
        ReviewItem first = items.get(0);
        assertEquals(FakeServices.FEE, first.getAnnouncement().getText());
        assertTrue(first.isDemand());
        assertTrue(first.isHeld());
        assertTrue(first.getPayment(), first.getPayment().contains("500 birr"));
        assertEquals("-1001", first.getChannel());
        assertFalse(first.isChannelBlocked());
        assertEquals(ReviewFilter.PAYMENT, ReviewFilter.of(first));
        assertEquals(ReviewFilter.OTHER, ReviewFilter.of(items.get(1)));
        assertNull(items.get(1).getPayment());
        services.getModeration().blockChannel(alem, first.getAnnouncement().getId(), "Fees");
        assertTrue(admin.findReviewItems(alem).get(0).isChannelBlocked());
        assertEquals("-1001", admin.findBlocks(alem).get(0).getTargetId());
    }

    /** Only looking must not decide anything. */
    @Test
    public void readingChangesNoFile() throws Exception {
        services.getModeration().hide(alem, services.find("Java Intern").getId(), "x");
        String before = everything();
        admin.summarize(alem, TODAY, 5);
        admin.findReviewItems(alem);
        admin.findNotShown(alem);
        admin.findHistory(alem);
        admin.findListing(alem, services.find("Java Intern").getId());
        services.getCollector().findSources(alem);
        services.getAdminBackup().findBackups(alem);
        assertEquals(before, everything());
    }

    @Test
    public void joinedCopiesKnowTheirMainListing() throws Exception {
        Opportunity copy = new Opportunity("copy", "Java Internship");
        copy.setOrganization("Hibret");
        services.getOpportunities().save(copy);
        Opportunity main = services.find("Java Intern");
        services.getModeration().join(alem, "copy", main.getId(), "the same");
        ListingRecord record = admin.findListing(alem, "copy");
        assertEquals(main.getId(), record.getMain().getId());
        assertEquals("copy", admin.findListing(alem, main.getId()).getCopies().get(0).getId());
        assertTrue(record.getDecisions().get(0).getReason().startsWith("the same"));
        int joined = 0;
        for (ListingRecord each : admin.findNotShown(alem)) {
            joined += each.getListing().isJoined() ? 1 : 0;
        }
        assertEquals(1, joined);
        services.getModeration().separate(alem, "copy", "different");
        assertNull(admin.findListing(alem, "copy").getMain());
        assertEquals("Hibret", services.getOpportunities().findById("copy").getOrganization());
    }

    @Test
    public void onlyPossibleListingsAreOfferedForJoining() throws Exception {
        String own = services.find("Java Intern").getId();
        services.getOpportunities().save(new Opportunity("a", "Java Intern Adama"));
        services.getOpportunities().save(new Opportunity("b", "Java Intern Bahir Dar"));
        assertEquals(2, admin.findOthers(alem, own, "java intern", 5).size());
        assertEquals(1, admin.findOthers(alem, own, "java", 1).size());
        services.getModeration().hide(alem, "a", "old");
        assertEquals("b", admin.findOthers(alem, own, "java", 5).get(0).getId());
        for (String words : new String[] {"", "zebra"}) {
            try {
                admin.findOthers(alem, own, words, 5);
                fail("'" + words + "' was searched");
            } catch (InvalidInputException e) {
                assertNotNull(e.getMessage());
            }
        }
    }

    // ---------- The history ----------

    @Test
    public void theHistoryTellsEverythingAndKeepsUndoneDecisions() throws Exception {
        String id = services.find("Java Intern").getId();
        services.getModeration().hide(alem, id, "Wrong link");
        services.getModeration().restore(alem, id, "Link works again");
        ReviewItem uncertain = review("Laboratory Intern");
        services.getModeration().approve(alem, uncertain.getAnnouncement().getId(), "Checked");
        List<HistoryItem> history = admin.findHistory(alem);
        assertEquals(3, history.size());
        assertEquals(ModerationAction.APPROVE, history.get(0).getDecision().getAction());
        assertEquals("Announcement", history.get(0).getKind());
        assertEquals("Listing", history.get(2).getKind());
        assertEquals("Java Intern", history.get(2).getListing().getTitle());
        assertEquals("Wrong link", history.get(2).getDecision().getReason());
        assertEquals("Alem Admin", history.get(2).getDecision().getAdministratorName());
        assertEquals(TODAY, history.get(2).getDecision().getDecidedOn().toLocalDate());
        services.getOpportunities().delete(id);   // only a damaged folder can cause this
        assertNull(admin.findHistory(alem).get(2).getListing());
    }

    // ---------- Sources and collecting ----------

    @Test
    public void aSourceIsNeverCalledWorkingWithoutACollection() throws Exception {
        Files.writeString(folder.getRoot().toPath().resolve("telegram-channels.txt"),
                "# a comment\n@aau_careers\n");
        List<SourceRecord> found = services.getCollector().findSources(alem);
        assertEquals(3, found.size());
        assertEquals(OpenInternSource.NAME, found.get(0).getName());
        assertTrue(found.get(0).isReady());
        assertEquals("NEVER COLLECTED", found.get(0).getShortCondition(NOW));
        assertNull(found.get(0).getState());
        assertEquals("OK", found.get(1).getShortCondition(LocalDateTime.now()));
        assertEquals(1, services.getCollector().findApprovedChannels(alem).size());

        FakeSource broken = new FakeSource(PartnerChannelSource.NAME);
        broken.offline = true;
        services.sources.add(broken);
        services.getCollector().collect(alem, new Listener());
        SourceRecord channels = services.getCollector().findSources(alem).get(1);
        assertEquals("PROBLEM", channels.getShortCondition(LocalDateTime.now()));
        assertTrue(channels.getState().getHistory().get(0).contains("offline"));
        assertNotNull("the last success is still known", channels.getState().getLastSuccess());
    }

    @Test
    public void aFailedSourceDamagesNothingAndTheOthersGoOn() throws Exception {
        String listings = Files.readString(data("opportunities.json"));
        String posts = Files.readString(data("announcements.json"));
        FakeSource broken = new FakeSource("Broken source");
        broken.offline = true;
        services.sources.add(broken);
        Listener listener = new Listener();
        List<SourceState> results = services.getCollector().collect(alem, listener);
        assertTrue(results.get(0).getProblem().contains("offline"));
        assertEquals(listings, Files.readString(data("opportunities.json")));
        assertEquals(posts, Files.readString(data("announcements.json")));

        FakeSource working = new FakeSource("Working source");
        working.posts.add(new RawAnnouncement("Working source", "1", "Position: Nurse Intern\n"
                + "Company: Example Clinic\nLocation: Adama\nApply: https://example.com/n",
                TODAY));
        services.sources.add(working);
        results = services.getCollector().collect(alem, listener);
        assertEquals(1, results.get(1).getProcessed());
        assertEquals("[Broken source 1/1, Broken source 1/2, Working source 2/2]",
                listener.started.toString());
        assertEquals("Nurse Intern", services.find("Nurse Intern").getTitle());
        assertEquals("one backup on this day", 1,
                services.getAdminBackup().findBackups(alem).size());
    }

    /** Collecting, deciding and backups never run at the same time. */
    @Test
    public void onlyOneWorksAtATime() throws Exception {
        String before = everything();
        try (DataLock other = DataLock.tryToGet(services.getLockFile())) {
            assertNotNull(other);
            for (int i : new int[] {9, 10, 13, 14}) {
                try {
                    call(i, alem);
                    fail("method " + i + " did not wait");
                } catch (InvalidInputException e) {
                    assertTrue(e.getMessage(), e.getMessage().contains("working"));
                }
            }
        }
        assertEquals(before, everything());
    }

    // ---------- Backups ----------

    @Test
    public void backupsAreCheckedFileByFile() throws Exception {
        AdminBackupService backups = services.getAdminBackup();
        String old = backups.makeBackup(alem, NOW.minusHours(2));
        String name = backups.makeBackup(alem, NOW);
        List<BackupReport> found = backups.findBackups(alem);
        assertEquals(name, found.get(0).getName());
        assertTrue(found.get(0).isUsable());
        assertFalse(found.get(0).isBeforeRestore());
        assertEquals(NOW.withNano(0), found.get(0).getMadeOn());
        int listings = -1;
        for (BackupReport.FileLine each : found.get(0).getFiles()) {
            assertNull(each.getProblem());
            listings = each.getName().equals("opportunities.json") ? each.getRecords()
                    : listings;
        }
        assertEquals(3, listings);

        Path copy = folder.getRoot().toPath().resolve("backups").resolve(old)
                .resolve("opportunities.json");
        Files.writeString(copy, Files.readString(copy).replace("Java", "Jawa"));
        found = backups.findBackups(alem);
        assertTrue(found.get(0).isUsable());
        assertFalse("somebody changed it", found.get(1).isUsable());
        String before = everything();
        try {
            backups.restore(alem, old, NOW.plusMinutes(1));
            fail("a damaged backup was restored");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("Nothing was changed"));
        }
        assertEquals(before, everything());
    }

    @Test
    public void restoringKeepsTheDataFromBefore() throws Exception {
        AdminBackupService backups = services.getAdminBackup();
        String name = backups.makeBackup(alem, NOW);
        String then = everything();
        services.getModeration().hide(alem, services.find("Java Intern").getId(), "later");
        String later = Files.readString(data("opportunities.json"));
        String aside = backups.restore(alem, name, NOW.plusMinutes(1));
        assertEquals(then, everything());
        assertFalse("the same program reads the files again",
                services.find("Java Intern").isHidden());
        assertEquals(later, Files.readString(folder.getRoot().toPath().resolve("backups")
                .resolve(aside).resolve("opportunities.json")));
        // Going back to the later state works in the same way.
        backups.restore(alem, aside, NOW.plusMinutes(2));
        assertEquals(later, Files.readString(data("opportunities.json")));
        assertTrue(services.find("Java Intern").isHidden());
    }

    /** The power fails at every possible place, one after the other. */
    @Test
    public void aRestoreThatStopsIsFinishedOrNeverStarted() throws Exception {
        String name = services.getAdminBackup().makeBackup(alem, NOW);
        String then = Files.readString(data("opportunities.json"));
        String id = services.find("Java Intern").getId();
        Path root = folder.getRoot().toPath();
        int stops = 0;
        for (int place = 1; place < 200; place++) {
            services.getModeration().hide(alem, id, "later " + place);
            String later = Files.readString(data("opportunities.json"));
            AdminBackupService breaking = new AdminBackupService(services.getAccounts(),
                    new BackupTest.StoppingService(root.resolve("data"),
                            root.resolve("backups"), place, false), services.getLockFile());
            boolean stopped = false;
            try {
                breaking.restore(alem, name, NOW.plusMinutes(place));
            } catch (Error e) {   // the invented power cut of BackupTest
                stopped = true;
                stops++;
            }
            boolean started = services.getAdminBackup().isRestoreUnfinished();
            if (started) {   // this is what the next start does
                new AppServices(root).getBackup().finishRestore();
            }
            String now = Files.readString(data("opportunities.json"));
            assertEquals("stopped at " + place, stopped && !started ? later : then, now);
            assertFalse(services.getAdminBackup().isRestoreUnfinished());
            if (!stopped) {
                assertTrue("it was never stopped", stops > 10);
                return;
            }
            if (!started) {
                services.getModeration().restore(alem, id, "for the next round");
            }
        }
        fail("the restore never ended");
    }

    /** Files that are gone are named, so nobody backs up an empty folder. */
    @Test
    public void missingFilesAreReported() throws Exception {
        services.getAdminBackup().makeBackup(alem, NOW);
        assertTrue(services.getAdminBackup().findMissingFiles(alem).isEmpty());
        Files.delete(data("sources.json"));
        assertEquals(1, services.getAdminBackup().findMissingFiles(alem).size());
    }

    @Test
    public void theInboxWithoutATokenIsNotCalledReady() throws Exception {
        for (SourceRecord each : services.getCollector().findSources(alem)) {
            if (each.getName().equals(StudentInboxSource.NAME)
                    && System.getenv("INTERNBRIDGE_INBOX_BOT_TOKEN") == null) {
                assertFalse(each.isReady());
                assertTrue(each.getSetup(), each.getSetup().startsWith("Not used"));
            }
        }
    }
}
