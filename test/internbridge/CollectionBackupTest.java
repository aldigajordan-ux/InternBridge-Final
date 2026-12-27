package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.FakeServices.FakeSource;
import internbridge.FakeServices.Listener;
import internbridge.app.AppServices;
import internbridge.app.CollectionRunner;
import internbridge.app.RealSources;
import internbridge.app.SourceRecord;
import internbridge.app.StartCheck;
import internbridge.app.TelegramSwitch;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.gui.MainPanel;
import internbridge.gui.Place;
import internbridge.gui.Questioner;
import internbridge.model.Administrator;
import internbridge.model.RawAnnouncement;
import internbridge.model.SourceState;
import internbridge.model.Student;
import internbridge.model.User;
import internbridge.service.AdminBackupService;
import internbridge.source.OpenInternSource;
import internbridge.source.OpportunitySource;
import internbridge.source.PartnerChannelSource;
import internbridge.source.TelegramSettings;
import internbridge.storage.BackupReport;
import internbridge.storage.BackupService;
import java.awt.Component;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import javax.swing.AbstractButton;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * GUI stage 6: collecting and backups from the window, also when something
 * fails or takes long. All posts, tokens and files are invented. No test
 * uses the internet.
 */
public class CollectionBackupTest extends ScreenTester {
    /** They have the right form, but no such bots exist. */
    private static final String TOKEN_1 = "111111:AAAAAAAAAAAAAAAAAAAAAAAA";
    private static final String TOKEN_2 = "222222:BBBBBBBBBBBBBBBBBBBBBBBB";

    private final PrintStream realErrors = System.err;
    private Services own;
    private Administrator alem;
    private Student sara;
    private TestQuestioner questioner;

    /** A test can put in a backup service that is slow or that stops. */
    private static class Services extends FakeServices {
        private AdminBackupService special;
        private final Path root;

        Services(Path root) {
            super(root);
            this.root = root;
        }

        void use(BackupService backup) {
            special = new AdminBackupService(getAccounts(), backup, getLockFile());
        }

        @Override
        public AdminBackupService getAdminBackup() {
            return special == null ? super.getAdminBackup() : special;
        }
    }

    private static class TestQuestioner implements Questioner {
        private boolean answer = true;
        private String asked;

        @Override
        public boolean isSure(String question) {
            asked = question;
            return answer;
        }
    }

    /** Something that takes as long as the test wants. */
    private static class Pause implements Runnable {
        private final CountDownLatch reached = new CountDownLatch(1);
        private final CountDownLatch goOn = new CountDownLatch(1);

        @Override
        public void run() {
            reached.countDown();
            try {
                goOn.await();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** Waits before it copies the first file. */
    private static class SlowBackup extends BackupService {
        private final Pause pause = new Pause();
        private int copies = 0;

        SlowBackup(Path root) {
            super(root.resolve("data"), root.resolve("backups"));
        }

        @Override
        protected void copy(Path from, Path to) throws IOException, DataStorageException {
            if (copies == 0) {
                pause.run();
            }
            copies++;
            super.copy(from, to);
        }
    }

    @Before
    public void prepare() throws Exception {
        own = new Services(folder.getRoot().toPath());
        services = own;
        alem = own.addAdministrator();
        sara = own.getAccounts().registerStudent("Sara Bekele", "sara@example.com", PASSWORD);
        own.collectExamples();
        questioner = new TestQuestioner();
        openWindow();
    }

    /** The program prints an invented power cut. Nobody should worry about it. */
    private void printNoErrors() {
        System.setErr(new PrintStream(OutputStream.nullOutputStream()));
    }

    @After
    public void printErrorsAgain() {
        System.setErr(realErrors);
    }

    /** Like a new start of the program with the same data. */
    private void openWindow() throws Exception {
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

    private static RawAnnouncement post(String source, String number, String title) {
        return new RawAnnouncement(source, number, "Position: " + title + "\nCompany: Example "
                + "Clinic\nLocation: Adama\nApply: https://example.com/" + number,
                LocalDate.now());
    }

    private FakeSource addSource(String name, String... titles) {
        FakeSource source = new FakeSource(name);
        for (String each : titles) {
            source.posts.add(post(name, "" + (source.posts.size() + 1), each));
        }
        own.sources.add(source);
        return source;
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

    private Path root() {
        return folder.getRoot().toPath();
    }

    // ---------- Telegram stays off ----------

    @Test
    public void onlyTheWordOnSwitchesTelegramOn() throws Exception {
        Path channels = root().resolve("telegram-channels.txt");
        assertFalse("without a file", TelegramSwitch.isOn(channels));
        String[] off = {"", "off", "# on", "on\noff", "off\non", "onn", "yes", "on on"};
        for (String each : off) {
            Files.writeString(root().resolve(TelegramSwitch.FILE), each);
            assertFalse("'" + each + "'", TelegramSwitch.isOn(channels));
        }
        Files.writeString(root().resolve(TelegramSwitch.FILE), "# a comment\r\n On \r\n");
        assertTrue(TelegramSwitch.isOn(channels));
        Files.write(root().resolve(TelegramSwitch.FILE), new byte[] {(byte) 0xff, 0x6f});
        assertFalse("a damaged file", TelegramSwitch.isOn(channels));
    }

    /** The file that comes with the program. Stage 9 is the collector. */
    @Test
    public void thisProjectIsDeliveredWithTelegramOff() {
        assertFalse(TelegramSwitch.isOn(Path.of("telegram-channels.txt")));
        assertTrue(Files.exists(Path.of(TelegramSwitch.FILE)));
    }

    @Test
    public void withTwoTokensTheSwitchStillDecides() throws Exception {
        TelegramSettings settings = new TelegramSettings(TOKEN_1, TOKEN_2,
                Arrays.asList("example"));
        RealSources off = new RealSources(settings, false, own.getModeration());
        assertEquals(1, off.getSources().size());
        assertEquals(OpenInternSource.NAME, off.getSources().get(0).getName());
        String told = String.join("\n", off.getMessages());
        assertTrue(told, told.contains("Telegram channels: not used. Telegram is switched off"));
        assertTrue(told, told.contains("Telegram inbox: not used. Telegram is switched off"));
        assertFalse(told, told.contains("AAAA") || told.contains("BBBB"));
        assertEquals(3, new RealSources(settings, true, own.getModeration()).getSources()
                .size());
        // Without tokens the console says the same as in stage 9.
        String missing = String.join("\n", new RealSources(new TelegramSettings(null, null,
                new ArrayList<String>()), false, own.getModeration()).getMessages());
        assertTrue(missing, missing.contains("not set up (INTERNBRIDGE_CHANNEL_BOT_TOKEN"));
    }

    /** As on a computer where both tokens are set for stage 9. */
    private class RunnerWithTokens extends CollectionRunner {
        RunnerWithTokens() {
            super(own, root().resolve("telegram-channels.txt"));
        }

        @Override
        protected TelegramSettings readSettings() {
            return new TelegramSettings(TOKEN_1, TOKEN_2, Arrays.asList("example"));
        }

        private List<OpportunitySource> sources() throws DataStorageException {
            return makeSources();
        }
    }

    @Test
    public void theWindowNeverCreatesATelegramSource() throws Exception {
        RunnerWithTokens runner = new RunnerWithTokens();
        assertEquals(1, runner.sources().size());
        List<SourceRecord> found = runner.findSources(alem);
        assertTrue(found.get(0).isReady());
        for (int i = 1; i < 3; i++) {
            assertFalse(found.get(i).isReady());
            assertTrue(found.get(i).isSwitchedOff());
            assertTrue(found.get(i).getSetup().contains("Stage 9 collects from it"));
        }
        Files.writeString(root().resolve(TelegramSwitch.FILE), "on");
        assertEquals("the switch is read again", 3, runner.sources().size());
        assertTrue(runner.findSources(alem).get(1).isReady());
    }

    @Test
    public void thePagesSayThatTelegramIsSwitchedOff() throws Exception {
        SourceState old = own.getStates().findById(PartnerChannelSource.NAME);
        old.startRun(LocalDateTime.now().minusDays(9));
        old.succeed(LocalDateTime.now().minusDays(9));
        old.checkForLoss(24, LocalDateTime.now());
        own.getStates().save(old);
        enter(Place.HOME, "Switched off here");
        doNotSee("Please collect now");   // wrong advice here
        go(Place.SOURCES);
        waitFor("Telegram is switched off in this folder, because Stage 9 collects from it.");
        see("Switched off here");
        see("Ready");
        see("This folder does not read them. Stage 9 does.");
        doNotSee("Please collect now");
        questioner.answer = false;
        press("Collect now");
        assertTrue(questioner.asked, questioner.asked.contains("- OpenIntern, last success: "
                + "never"));
        assertTrue(questioner.asked, questioner.asked.contains("Telegram is not used here"));
        assertFalse(questioner.asked, questioner.asked.contains("- Telegram"));
    }

    // ---------- A collection that works ----------

    /** Remembers the steps, too. */
    private static class StepListener extends Listener {
        private final List<String> steps = new ArrayList<>();

        @Override
        public void stepStarted(int step, String text) {
            steps.add("" + step);
            if (step == 2) {
                steps.add(text);
            }
        }

        @Override
        public void sourceFinished(SourceState result) {
            steps.add("end of " + result.getId());
        }
    }

    @Test
    public void everyStepIsToldAndNothingElseChanges() throws Exception {
        addSource("First", "Nurse Intern", "Biology Intern");
        FakeSource second = addSource("Second");
        second.offline = true;
        StepListener listener = new StepListener();
        List<SourceState> results = own.getCollector().collect(alem, listener);
        assertEquals("[1, 2, Comparing 2 received with the stored ones, 3, end of First, 1, "
                + "end of Second]", listener.steps.toString());
        assertEquals(2, results.get(0).getProcessed());
        assertEquals("read", results.get(0).getBookmark());
        assertNull(results.get(1).getBookmark());
        assertEquals(2, own.getCollector().collect(alem, new Listener()).get(0).getSkipped());
    }

    /** Telegram deletes its posts after this message, so it must arrive. */
    @Test
    public void theSourceIsToldWhatWasStored() throws Exception {
        final List<String> told = new ArrayList<>();
        FakeSource source = new FakeSource("Careful") {
            @Override
            public void onSaved(List<RawAnnouncement> saved) {
                try {
                    told.add(saved.size() + " " + file("announcements.json").contains(
                            "Nurse Intern"));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
        };
        source.posts.add(post("Careful", "1", "Nurse Intern"));
        own.sources.add(source);
        own.getCollector().collect(alem, new Listener());
        assertEquals("[1 true]", told.toString());
    }

    @Test
    public void theNextPersonDoesNotSeeTheResultOfAnother() throws Exception {
        FakeSource source = addSource(OpenInternSource.NAME, "Nurse Intern");
        Pause pause = new Pause();
        source.meanwhile = pause;
        enter(Place.SOURCES, "Never collected");
        press("Collect now");
        pause.reached.await();
        press("Log out");
        enter(Place.SOURCES, "A collection is running");
        pause.goOn.countDown();
        waitUntilGone("A collection is running");
        doNotSee("Result: OpenIntern");
        doNotSee("The collection is finished.");
        assertTrue(hasButton("Collect now"));
    }

    @Test
    public void theResultShowsEveryNumber() throws Exception {
        FakeSource source = addSource(OpenInternSource.NAME, "Nurse Intern");
        source.posts.add(new RawAnnouncement(OpenInternSource.NAME, "u",
                FakeServices.UNCERTAIN.replace("Laboratory", "Museum"), LocalDate.now()));
        enter(Place.SOURCES, "Never collected");
        press("Collect now");
        waitFor("The collection is finished.");
        waitFor("Result: OpenIntern");
        see("1 (students can find them now)");
        see("1 (uncertain, see the page Review)");
        doNotSee("Unreadable");
        waitFor("Worked last time");
        press("Collect now");   // the same again
        waitFor("The collection is finished.");
        waitFor("2 (we had them already)");
        source.posts.clear();
        press("Collect now");
        waitFor("There is nothing new since the last collection.");
        assertEquals(5, own.getOpportunities().findAll().size());
    }

    @Test
    public void theResultLeadsToTheReviewAndIsGoneAfterTheLogout() throws Exception {
        FakeSource source = addSource(OpenInternSource.NAME);
        source.posts.add(new RawAnnouncement(OpenInternSource.NAME, "u",
                FakeServices.UNCERTAIN.replace("Laboratory", "Museum"), LocalDate.now()));
        enter(Place.SOURCES, "Never collected");
        press("Collect now");
        waitFor("Open the review list");
        go(Place.HISTORY);
        go(Place.SOURCES);
        see("Result: OpenIntern");   // still there after another page
        press("Open the review list");
        waitFor("Museum Intern");
        assertEquals(Place.REVIEW, panel.getCurrent());
        press("Log out");
        assertFalse(readBehind(Place.SOURCES).contains("Result:"));
    }

    // ---------- Long work ----------

    /** Opens pages meanwhile. The slowest answer of the window, in milliseconds. */
    private long useTheWindow() throws Exception {
        Place[] places = {Place.HOME, Place.DISCOVER, Place.REVIEW, Place.HISTORY,
            Place.SOURCES, Place.BACKUPS};
        long slowest = 0;
        for (int round = 0; round < 5; round++) {
            for (Place each : places) {
                long before = System.nanoTime();
                go(each);
                slowest = Math.max(slowest, (System.nanoTime() - before) / 1000000);
            }
        }
        return slowest;
    }

    @Test
    public void theWindowAnswersDuringALongCollection() throws Exception {
        FakeSource source = addSource(OpenInternSource.NAME, "Nurse Intern");
        Pause pause = new Pause();
        source.meanwhile = pause;
        enter(Place.SOURCES, "Never collected");
        press("Collect now");
        waitFor("Step 1 of 3: Asking the source for its announcements");
        pause.reached.await();
        long slowest = useTheWindow();
        assertTrue("one page needed " + slowest + " ms", slowest < 2000);
        go(Place.DISCOVER);
        waitFor("listings.");   // reading works, too
        go(Place.SOURCES);
        waitFor("2 seconds");   // the clock goes on
        see("Collecting ...");
        pause.goOn.countDown();
        waitFor("The collection is finished.");
        see("Result: OpenIntern");
        doNotSee("A collection is running");
    }

    @Test
    public void onlyOneCollectionRuns() throws Exception {
        FakeSource source = addSource(OpenInternSource.NAME, "Nurse Intern");
        Pause pause = new Pause();
        source.meanwhile = pause;
        enter(Place.SOURCES, "Never collected");
        press("Collect now");
        pause.reached.await();
        questioner.asked = null;
        press("Collecting ...");
        press("Collecting ...");
        assertNull("the second click asked again", questioner.asked);
        // Another window or program with the same folder.
        FakeServices other = new FakeServices(root());
        FakeSource never = new FakeSource("Never");
        other.sources.add(never);
        Listener listener = new Listener();
        try {
            other.getCollector().collect(alem, listener);
            fail("two collections at the same time");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("Another collection"));
        }
        assertTrue(listener.started.isEmpty());
        pause.goOn.countDown();
        waitFor("The collection is finished.");
        see("Result: OpenIntern");
        assertEquals(1, own.getStates().findById(OpenInternSource.NAME).getReceived());
    }

    // ---------- A collection that fails ----------

    @Test
    public void aFailureIsExplainedAndCanBeRepeated() throws Exception {
        FakeSource source = addSource(OpenInternSource.NAME, "Nurse Intern");
        source.offline = true;
        String listings = file("opportunities.json");
        enter(Place.SOURCES, "Never collected");
        press("Collect now");
        waitFor("The collection is finished.");
        see("The test source is offline.");
        see("Everything from before is still there.");
        assertEquals(listings, file("opportunities.json"));
        source.offline = false;
        press("Collect now");
        waitFor("The collection is finished.");
        see("1 (students can find them now)");
        doNotSee("Everything from before is still there.");
    }

    /** The disk or a file fails after the first source has finished. */
    @Test
    public void aStorageProblemKeepsWhatWasFinished() throws Exception {
        addSource(OpenInternSource.NAME, "Nurse Intern");
        FakeSource second = addSource("Second", "Biology Intern");
        second.meanwhile = new Runnable() {
            @Override
            public void run() {
                try {
                    Files.writeString(data("sources.json"), "{ broken");
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
        enter(Place.SOURCES, "Never collected");
        press("Collect now");
        waitFor("The collection has stopped. Storage problem:");
        see("Result: OpenIntern");
        doNotSee("Result: Second");
        assertEquals("{ broken", file("sources.json"));   // nobody "repairs" it
        assertEquals("Nurse Intern", own.find("Nurse Intern").getTitle());
        assertTrue(hasButton("Collect now"));
        go(Place.DISCOVER);
        waitFor("listings.");   // the rest of the program works
    }

    /** A mistake in a source, for example an answer with another form. */
    @Test
    public void aMistakeInASourceDoesNotStopTheProgram() throws Exception {
        FakeSource source = addSource(OpenInternSource.NAME);
        source.meanwhile = new Runnable() {
            @Override
            public void run() {
                throw new IllegalStateException("https://secret.example/token");
            }
        };
        enter(Place.SOURCES, "Never collected");
        press("Collect now");
        waitFor("There is a mistake in this source: IllegalStateException");
        doNotSee("secret.example");
    }

    @Test
    public void nothingIsCollectedAfterAnUnfinishedRestore() throws Exception {
        FakeSource source = addSource("Never", "Nurse Intern");
        source.meanwhile = new Runnable() {
            @Override
            public void run() {
                fail("the source was asked");
            }
        };
        String name = own.getAdminBackup().makeBackup(alem, LocalDateTime.now());
        Files.writeString(data("restoring.txt"), name);
        try {
            own.getCollector().collect(alem, new Listener());
            fail("collected in the middle of a restore");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("A restore is not finished."));
        }
        assertTrue("the next start finishes it", Files.exists(data("restoring.txt")));
    }

    // ---------- Permissions ----------

    @Test
    public void guestsAndStudentsCannotCollectOrLookAtBackups() throws Exception {
        addSource("Never", "Nurse Intern");
        for (User person : new User[] {null, sara}) {
            try {
                own.getCollector().collect(person, new Listener());
                fail("collected");
            } catch (InvalidInputException e) {
                assertTrue(e.getMessage().contains("dministrator"));
            }
            try {
                own.getAdminBackup().inspectData(person);
                fail("looked");
            } catch (InvalidInputException e) {
                assertTrue(e.getMessage().contains("dministrator"));
            }
        }
        assertNull(own.getStates().findById("Never"));
        logIn("sara@example.com");
        waitFor("Welcome, Sara Bekele");
        for (Place each : new Place[] {Place.SOURCES, Place.BACKUPS}) {
            go(each);
            assertEquals(Place.HOME, panel.getCurrent());
        }
        assertFalse(hasButton("Collect now"));
        assertFalse(hasButton("Make a backup now"));
    }

    // ---------- Backups ----------

    @Test
    public void aBackupIsComparedWithTheDataOfNow() throws Exception {
        own.getAdminBackup().makeBackup(alem, LocalDateTime.now().minusHours(1));
        addSource("Later", "Nurse Intern");
        own.getCollector().collect(alem, new Listener());
        own.getModeration().hide(alem, own.find("Nurse Intern").getId(), "x");
        enter(Place.BACKUPS, "Is it valid?");
        see("3 records, fine. Now: 4 records");
        see("Not in this backup. Now: 1 record");   // moderation.json came later
        Files.delete(data("sources.json"));
        press("Check them again");
        waitFor("2 records, fine. Now: missing");
        BackupReport now = own.getAdminBackup().inspectData(alem);
        assertEquals(5, now.getFiles().size());
        assertTrue(now.isUsable());
        Files.writeString(data("students.json"), "{ broken");
        press("Check them again");
        waitFor("1 record, fine. Now: damaged");
    }

    /** Valid when the page opened, but changed before the button. */
    @Test
    public void aBackupIsCheckedAgainBeforeItIsRestored() throws Exception {
        String name = own.getAdminBackup().makeBackup(alem, LocalDateTime.now());
        enter(Place.BACKUPS, "Restore this backup ...");
        press("Restore this backup ...");
        type("Type RESTORE to continue", "RESTORE");
        Files.writeString(root().resolve("backups").resolve(name).resolve("students.json"),
                "[]");
        String before = file("students.json");
        press("Restore now");
        waitFor("Nothing was changed.");
        waitFor("Cannot be used");   // the page looked again
        see("PROBLEM: changed after the backup");
        assertEquals(before, file("students.json"));
        assertEquals("Alem Admin", panel.getUser().getFullName());
        assertFalse(hasButton("Restore now"));
        assertFalse(hasButton("Restore this backup ..."));
    }

    @Test
    public void theResultOfARestoreIsExplained() throws Exception {
        own.getAdminBackup().makeBackup(alem, LocalDateTime.of(2026, 12, 20, 9, 30));
        enter(Place.BACKUPS, "Restore this backup ...");
        press("Restore this backup ...");
        type("Type RESTORE to continue", "RESTORE");
        press("Restore now");
        waitFor("The backup is restored, and every file was checked.");
        see("It is from 20 December 2026, 09:30: 3 listing(s), 1 student account(s).");
        see("The data from before is in backups/before-restore-");
    }

    @Test
    public void damagedDataIsNotCopiedOverGoodBackups() throws Exception {
        String old = own.getAdminBackup().makeBackup(alem, LocalDateTime.now().minusDays(1));
        enter(Place.BACKUPS, "Restore this backup ...");
        Files.writeString(data("saved.json"), "{ broken");
        press("Make a backup now");
        waitFor("is damaged. The older backups were kept.");
        assertEquals(1, own.getAdminBackup().findBackups(alem).size());
        assertEquals(old, own.getAdminBackup().findBackups(alem).get(0).getName());
    }

    @Test
    public void theWindowAnswersDuringALongBackup() throws Exception {
        SlowBackup slow = new SlowBackup(root());
        own.use(slow);
        enter(Place.BACKUPS, "There is no backup yet");
        press("Make a backup now");
        slow.pause.reached.await();
        waitFor("Please wait. A backup is being made.");
        press("Please wait");   // a second click makes no second backup
        long slowest = useTheWindow();
        assertTrue("one page needed " + slowest + " ms", slowest < 2000);
        go(Place.BACKUPS);
        see("Please wait. A backup is being made.");
        questioner.answer = false;
        assertFalse(panel.mayClose());
        slow.pause.goOn.countDown();
        waitFor("The backup is complete. Every copy was compared.");
        assertEquals(1, own.getAdminBackup().findBackups(alem).size());
    }

    @Test
    public void theWindowAnswersDuringALongRestore() throws Exception {
        own.getAdminBackup().makeBackup(alem, LocalDateTime.now().minusDays(1));
        SlowBackup slow = new SlowBackup(root());
        own.use(slow);
        enter(Place.BACKUPS, "Restore this backup ...");
        press("Restore this backup ...");
        type("Type RESTORE to continue", "RESTORE");
        press("Restore now");
        slow.pause.reached.await();
        waitFor("A restore is running.");
        long slowest = useTheWindow();
        assertTrue("one page needed " + slowest + " ms", slowest < 2000);
        questioner.answer = false;
        assertFalse(panel.mayClose());
        slow.pause.goOn.countDown();
        waitFor("The backup is restored, and every file was checked.");
        assertNull(panel.getUser());
    }

    // ---------- Work that stops in the middle ----------

    @Test
    public void aBackupThatStoppedIsShownButNeverUsed() throws Exception {
        String good = own.getAdminBackup().makeBackup(alem, LocalDateTime.now().minusDays(1));
        String listings = file("opportunities.json");
        own.use(new BackupTest.StoppingService(root().resolve("data"),
                root().resolve("backups"), 5, false));
        enter(Place.BACKUPS, "Restore this backup ...");
        printNoErrors();
        press("Make a backup now");
        waitFor("Something unexpected happened");
        assertTrue(hasButton("Make a backup now"));
        own.special = null;   // the power is back
        press("Check them again");
        waitFor("Cannot be used");
        List<BackupReport> found = own.getAdminBackup().findBackups(alem);
        assertEquals(2, found.size());
        assertFalse(found.get(0).isUsable());
        assertEquals(good, found.get(1).getName());
        assertTrue(found.get(1).isUsable());
        assertEquals(listings, file("opportunities.json"));
        press("Make a backup now");
        waitFor("The backup is complete. Every copy was compared.");
    }

    @Test
    public void aRestoreThatStoppedIsFinishedByTheNextStart() throws Exception {
        String name = own.getAdminBackup().makeBackup(alem, LocalDateTime.now().minusDays(1));
        String then = file("opportunities.json");
        own.getModeration().hide(alem, own.find("Java Intern").getId(), "Later");
        int stopAt = findPlaceInTheMiddle(name);
        own.use(new BackupTest.StoppingService(root().resolve("data"),
                root().resolve("backups"), stopAt, false));
        enter(Place.BACKUPS, "Restore this backup ...");
        press("Restore this backup ...");
        type("Type RESTORE to continue", "RESTORE");
        printNoErrors();
        press("Restore now");
        waitFor("The restore stopped in the middle.");
        see("Please close InternBridge and start it again.");
        assertNull(panel.getUser());
        logIn("alem@example.com");
        waitFor("restore");   // the half finished data is not used
        assertNull(panel.getUser());

        own = new Services(root());   // the next start
        services = own;
        StartCheck start = new StartCheck(own);
        assertTrue(start.protectData(false));
        String notes = String.join("\n", start.getNotes());
        assertTrue(notes, notes.contains("The restore that was stopped is finished now."));
        assertTrue(start.getWarnings().isEmpty());
        assertEquals(then, file("opportunities.json"));
        openWindow();
        enter(Place.BACKUPS, "Kept before a restore");
        assertFalse(own.find("Java Intern").isHidden());
        // An ordinary start has nothing to tell.
        StartCheck again = new StartCheck(new AppServices(root()));
        again.protectData(false);
        assertTrue(again.getNotes().isEmpty());
    }

    /** Tries it in a copy: the first place where the restore must be finished later. */
    private int findPlaceInTheMiddle(String name) throws Exception {
        for (int place = 1; place < 100; place++) {
            Path copy = folder.newFolder().toPath();
            for (String part : new String[] {"data", "backups/" + name}) {
                Files.createDirectories(copy.resolve(part));
                for (File each : root().resolve(part).toFile().listFiles()) {
                    if (each.isFile() && !each.getName().endsWith(".lock")) {
                        Files.copy(each.toPath(), copy.resolve(part).resolve(each.getName()));
                    }
                }
            }
            BackupService stopping = new BackupTest.StoppingService(copy.resolve("data"),
                    copy.resolve("backups"), place, false);
            try {
                stopping.restore(name, LocalDateTime.now());
            } catch (Error e) {   // the invented power cut of BackupTest
                if (stopping.isRestoreUnfinished()) {
                    return place + 3;   // and a few files later
                }
            }
        }
        throw new AssertionError("The restore never stopped in the middle");
    }
}
