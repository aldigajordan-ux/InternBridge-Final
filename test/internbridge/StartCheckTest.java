package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import internbridge.app.AppServices;
import internbridge.app.DisplayText;
import internbridge.app.StartCheck;
import internbridge.model.Opportunity;
import internbridge.storage.DataLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** What both programs do before the first screen, and how they show facts. */
public class StartCheckTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private Path root;
    private AppServices services;
    private StartCheck start;

    @Before
    public void prepare() throws Exception {
        root = folder.getRoot().toPath();
        Files.createDirectory(root.resolve("sample"));
        Files.copy(Path.of("sample", "sample-opportunities.json"),
                root.resolve("sample").resolve("sample-opportunities.json"));
        services = new AppServices(root);
        start = new StartCheck(services);
    }

    @Test
    public void theFirstStartCopiesTheSamples() throws Exception {
        assertTrue(start.protectData(false));
        start.loadSamplesOnFirstStart();
        assertEquals("First start: copied 8 SAMPLE listings.", start.getMessages().get(0));
        assertEquals(8, services.getOpportunities().findAll().size());
        assertTrue(start.getWarnings().isEmpty());
    }

    @Test
    public void oneBackupIsMadeOnADay() throws Exception {
        start.loadSamplesOnFirstStart();
        StartCheck second = new StartCheck(services);
        assertTrue(second.protectData(false));
        assertTrue(second.getMessages().get(0).startsWith("Backup made: backups/"));
        StartCheck third = new StartCheck(services);
        assertTrue(third.protectData(false));
        assertTrue(third.getMessages().isEmpty());
        assertEquals(1, services.getBackup().findBackups().size());
    }

    /** Samples must never take the place of real listings that were lost. */
    @Test
    public void lostListingsAreReportedAndNotReplaced() throws Exception {
        start.loadSamplesOnFirstStart();
        start.protectData(true);
        Path file = root.resolve("data").resolve("opportunities.json");
        Files.delete(file);
        StartCheck later = new StartCheck(services);
        assertTrue(later.protectData(false));
        later.loadSamplesOnFirstStart();
        assertTrue(later.getWarnings().get(0).contains("opportunities.json is in your last"));
        assertFalse(later.getWarnings().get(0).contains(">>"));
        assertFalse(Files.exists(file));
    }

    @Test
    public void aRunningCollectionDoesNotStopTheStart() throws Exception {
        start.loadSamplesOnFirstStart();
        try (DataLock lock = DataLock.tryToGet(services.getLockFile())) {
            assertTrue(new StartCheck(services).protectData(false));
            StartCheck other = new StartCheck(services);
            assertFalse(other.protectData(true));   // but a backup must wait
            assertEquals(1, other.getWarnings().size());
        }
    }

    // ---------- DisplayText ----------

    @Test
    public void aCardShowsTheDeadlineInAFewWords() {
        Opportunity listing = new Opportunity("a", "Intern");
        assertEquals("Deadline not stated", DisplayText.shortDeadlineOf(listing));
        listing.setDeadlineAsWritten("soon");
        assertEquals("Deadline not clear", DisplayText.shortDeadlineOf(listing));
        listing.setDeadline(LocalDate.now());
        assertEquals("Closes today", DisplayText.shortDeadlineOf(listing));
        listing.setDeadline(LocalDate.now().plusDays(1));
        assertEquals("1 day left", DisplayText.shortDeadlineOf(listing));
        listing.setDeadline(LocalDate.now().plusDays(12));
        assertEquals("12 days left", DisplayText.shortDeadlineOf(listing));
    }

    // ---------- The parts of the program stay separate ----------

    /** So the console program works even on a computer without a screen. */
    @Test
    public void nothingOutsideTheWindowKnowsTheWindow() throws Exception {
        assertNoFileMentions(Path.of("src", "internbridge"), "gui",
                "javax.swing", "java.awt", "internbridge.gui");
    }

    /** Files, passwords and tokens are the work of the services. */
    @Test
    public void theWindowDoesNotReadFilesOrCheckPasswords() throws Exception {
        assertNoFileMentions(Path.of("src", "internbridge", "gui"), null,
                "JsonRepository", "java.nio.file.Files", "getPasswordHash", "PBKDF2",
                "TelegramSettings", "TOKEN", "System.getenv");
    }

    private void assertNoFileMentions(Path where, String except, String... words)
            throws Exception {
        for (java.io.File each : where.toFile().listFiles()) {
            if (each.isDirectory()) {
                if (!each.getName().equals(except)) {
                    assertNoFileMentions(each.toPath(), except, words);
                }
                continue;
            }
            String text = Files.readString(each.toPath(), StandardCharsets.UTF_8);
            for (String word : words) {
                assertFalse(each + " mentions " + word, text.contains(word));
            }
        }
    }
}
