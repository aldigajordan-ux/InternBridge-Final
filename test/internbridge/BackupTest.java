package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.exception.DataStorageException;
import internbridge.model.Administrator;
import internbridge.model.Application;
import internbridge.model.Opportunity;
import internbridge.model.SavedOpportunity;
import internbridge.model.Student;
import internbridge.service.AccountService;
import internbridge.service.StudentActivityService;
import internbridge.storage.BackupService;
import internbridge.storage.DataLock;
import internbridge.storage.JsonRepository;
import internbridge.ui.RestoreMenu;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Scanner;
import java.util.TreeMap;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Backups that stop in the middle, damaged files, and bringing data back. */
public class BackupTest {
    private static final LocalDateTime DAY_1 = LocalDateTime.of(2027, 1, 1, 10, 0);

    private Path folder;
    private Path data;
    private Path backups;
    private BackupService service;

    /** What a power cut looks like for the program. It is not an Exception. */
    private static class PowerCut extends Error {
        private static final long serialVersionUID = 1;
    }

    /**
     * The real service, but it stops at one place. Every file has three
     * places: before it, when only half is written, and after it.
     */
    static class StoppingService extends BackupService {
        private final int stopAt;
        private final boolean reallyStop;
        private int place = 0;

        StoppingService(Path data, Path backups, int stopAt, boolean reallyStop) {
            super(data, backups);
            this.stopAt = stopAt;
            this.reallyStop = reallyStop;
        }

        private boolean isHere() {
            place++;
            return place == stopAt;
        }

        private void stop() {
            if (reallyStop) {
                Runtime.getRuntime().halt(1);   // like the task manager
            }
            throw new PowerCut();
        }

        @Override
        protected void copy(Path from, Path to) throws IOException, DataStorageException {
            if (isHere()) {
                stop();
            }
            if (isHere()) {
                String text = Files.readString(from);
                Files.writeString(to.resolveSibling(to.getFileName() + ".tmp"),
                        text.substring(0, text.length() / 2));
                stop();
            }
            super.copy(from, to);
            if (isHere()) {
                stop();
            }
        }

        @Override
        protected void write(Path file, String text) throws IOException, DataStorageException {
            if (isHere()) {
                stop();
            }
            super.write(file, text);
            if (isHere()) {
                stop();
            }
        }
    }

    @Before
    public void setUp() throws Exception {
        folder = Files.createTempDirectory("internbridge-backup");
        data = folder.resolve("data");
        backups = folder.resolve("backups");
        service = new BackupService(data, backups);
        listings().saveAll(List.of(new Opportunity("a", "Java Intern"),
                new Opportunity("b", "የሂሳብ ልምምድ"), new Opportunity("c", "Cook")));
        students().save(new Student("s1", "Sara", "sara@example.com", "hash"));
    }

    @After
    public void deleteFolder() {
        delete(folder.toFile());
    }

    private void delete(File file) {
        if (file.isDirectory()) {
            for (File each : file.listFiles()) {
                delete(each);
            }
        }
        file.delete();
    }

    private JsonRepository<Opportunity> listings() {
        return new JsonRepository<>(data.resolve("opportunities.json"), Opportunity[].class);
    }

    private JsonRepository<Student> students() {
        return new JsonRepository<>(data.resolve("students.json"), Student[].class);
    }

    /** All JSON files of a folder: name and text. */
    private TreeMap<String, String> read(Path place) throws Exception {
        TreeMap<String, String> found = new TreeMap<>();
        for (File each : place.toFile().listFiles()) {
            if (each.getName().endsWith(".json")) {
                found.put(each.getName(), Files.readString(each.toPath()));
            }
        }
        return found;
    }

    /** Changes the data, so old and new can be told apart. */
    private void changeData() throws Exception {
        listings().delete("a");
        listings().save(new Opportunity("d", "Added later"));
        Files.writeString(data.resolve("moderation.json"), "[]");   // a file that is new
    }

    // ---------- Making ----------

    @Test
    public void aBackupHasEverythingAndIsMadeOnceADay() throws Exception {
        String name = service.makeDailyBackup(DAY_1);
        assertEquals("backup-2027-01-01_100000", name);
        assertEquals(read(data), read(backups.resolve(name)));
        assertEquals("opportunities 3, students 1", service.describe(name));
        assertNull("not twice a day", service.makeDailyBackup(DAY_1.plusHours(5)));
        assertNotNull(service.makeDailyBackup(DAY_1.plusDays(1)));
        assertNotNull("by hand it is always possible", service.makeBackup(DAY_1.plusDays(1)));
        assertEquals(3, service.findBackups().size());
        assertTrue("outside the data folder", backups.getParent().equals(data.getParent()));
    }

    @Test
    public void theFirstStartHasNothingToBackUp() throws Exception {
        assertNull(new BackupService(folder.resolve("new"), backups).makeDailyBackup(DAY_1));
        assertEquals(0, service.findBackups().size());
        assertEquals(0, service.findMissingFiles().size());
    }

    @Test
    public void damagedDataIsNeverBackedUpAndRemovesNothing() throws Exception {
        String good = service.makeBackup(DAY_1);
        String[] damaged = {"", "[", "{ broken", "[{\"id\":\"a\"}", "[1, 2]", "null"};
        for (String text : damaged) {
            Files.writeString(data.resolve("students.json"), text);
            try {
                service.makeBackup(DAY_1.plusDays(1));
                fail("must be refused: " + text);
            } catch (DataStorageException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("students.json"));
            }
            assertEquals(List.of(good), service.findBackups());
        }
    }

    @Test
    public void aStoppedBackupIsNeverValidAndChangesNoData() throws Exception {
        String good = service.makeBackup(DAY_1);
        changeData();
        TreeMap<String, String> now = read(data);
        int stops = 0;
        for (int place = 1; true; place++) {
            StoppingService stopping = new StoppingService(data, backups, place, false);
            LocalDateTime time = DAY_1.plusDays(1).plusMinutes(place);
            String name = null;
            try {
                name = stopping.makeBackup(time);
            } catch (PowerCut e) {
                stops++;
            }
            assertEquals("the data is only read", now, read(data));
            for (String each : service.findBackups()) {
                TreeMap<String, String> content = read(backups.resolve(each));
                assertEquals(each, each.equals(good) ? 2 : 3, content.size());
                assertTrue(each, each.equals(good) || content.equals(now));
            }
            if (name != null) {
                break;   // it was not stopped any more
            }
        }
        // Three files with three places, and the list with two.
        assertEquals(11, stops);
        assertTrue("nine without a list", service.findUnusable().size() >= 9);
    }

    @Test
    public void aBackupThatWasChangedLaterIsNotOffered() throws Exception {
        String one = service.makeBackup(DAY_1);
        String two = service.makeBackup(DAY_1.plusDays(1));
        Path file = backups.resolve(one).resolve("students.json");
        Files.writeString(file, Files.readString(file).replace("Sara", "Sarah"));
        Files.delete(backups.resolve(two).resolve("opportunities.json"));
        assertEquals(0, service.findBackups().size());
        assertEquals(2, service.findUnusable().size());
        TreeMap<String, String> before = read(data);
        try {
            service.restore(one, DAY_1);
            fail("must be refused");
        } catch (DataStorageException e) {
            assertTrue(e.getMessage().contains("Nothing was changed"));
        }
        assertEquals(before, read(data));
    }

    // ---------- Removing old ones ----------

    @Test
    public void onlyTheNewestSevenAreKept() throws Exception {
        for (int day = 0; day < 10; day++) {
            service.makeDailyBackup(DAY_1.plusDays(day));
        }
        List<String> names = service.findBackups();
        assertEquals(7, names.size());
        assertEquals("backup-2027-01-10_100000", names.get(0));
        assertEquals("backup-2027-01-04_100000", names.get(6));
    }

    /** The most dangerous case: everything looks fine, but the data is gone. */
    @Test
    public void nearlyEmptyDataNeverPushesOutTheLastGoodBackup() throws Exception {
        String good = service.makeBackup(DAY_1);
        listings().delete("b");
        listings().delete("c");
        Files.delete(data.resolve("students.json"));
        for (int day = 1; day <= 20; day++) {
            service.makeDailyBackup(DAY_1.plusDays(day));
        }
        assertTrue(service.findBackups().contains(good));
        assertEquals("the newest seven and the good one", 8, service.findBackups().size());
        service.restore(good, DAY_1.plusDays(30));
        assertEquals(3, listings().findAll().size());
        assertEquals(1, students().findAll().size());
    }

    @Test
    public void stoppedAndDamagedOnesAreRemovedOnlyWhenItIsSafe() throws Exception {
        String damaged = service.makeBackup(DAY_1);
        Files.writeString(backups.resolve(damaged).resolve("students.json"), "[]");
        try {
            new StoppingService(data, backups, 4, false).makeBackup(DAY_1.plusDays(1));
            fail();
        } catch (PowerCut e) {
            assertEquals(2, service.findUnusable().size());
        }
        for (int day = 2; day <= 8; day++) {
            service.makeBackup(DAY_1.plusDays(day));
        }
        assertEquals("a damaged one is for a person to look at", List.of(damaged),
                service.findUnusable());
        assertEquals(7, service.findBackups().size());
    }

    // ---------- Restoring ----------

    @Test
    public void damagedDataComesBackCompletely() throws Exception {
        AccountService accounts = new AccountService(students(), new JsonRepository<>(
                data.resolve("administrators.json"), Administrator[].class));
        StudentActivityService activity = new StudentActivityService(listings(),
                new JsonRepository<>(data.resolve("saved.json"), SavedOpportunity[].class),
                new JsonRepository<>(data.resolve("applications.json"), Application[].class));
        Student musa = accounts.registerStudent("Musa", "musa@example.com", "password1");
        activity.save(musa, "a");
        activity.addDocuments(musa, "a", "CV, Transcript");
        activity.recordApplication(musa, "b", LocalDate.now(), "sent by email");
        TreeMap<String, String> good = read(data);
        String name = service.makeBackup(DAY_1);

        Files.writeString(data.resolve("students.json"), "{ broken");
        Files.delete(data.resolve("saved.json"));
        Files.writeString(data.resolve("opportunities.json"), "");
        Files.writeString(data.resolve("later.json"), "[]");
        assertEquals(List.of("saved.json"), service.findMissingFiles());
        TreeMap<String, String> broken = read(data);

        String aside = service.restore(name, DAY_1.plusDays(1));
        assertEquals("every file is the same, and nothing else is there", good, read(data));
        assertEquals("the broken data is kept too", broken, read(backups.resolve(aside)));
        assertFalse("but it is not offered", service.findBackups().contains(aside));
        assertTrue(service.findUnusable().contains(aside));

        // The program really works with it.
        Student back = (Student) accounts.login("musa@example.com", "password1");
        assertEquals(2, activity.findSaved(back, "a").getDocuments().size());
        assertEquals("sent by email", activity.findApplications(back).get(0).getNotes());
        listings().save(new Opportunity("new", "Works again"));
    }

    @Test
    public void aRestoreCanBeUndone() throws Exception {
        String name = service.makeBackup(DAY_1);
        changeData();
        TreeMap<String, String> newer = read(data);
        String aside = service.restore(name, DAY_1.plusDays(1));
        assertTrue(service.findBackups().contains(aside));
        service.restore(aside, DAY_1.plusDays(2));
        assertEquals(newer, read(data));
    }

    /**
     * The most important test. Wherever a restore stops: either the old data
     * is complete, or nobody can use the folder until it is finished.
     */
    @Test
    public void aStoppedRestoreNeverLeavesMixedDataInUse() throws Exception {
        String name = service.makeBackup(DAY_1);
        TreeMap<String, String> wanted = read(data);
        changeData();
        TreeMap<String, String> old = read(data);
        int oldInUse = 0;
        int closed = 0;
        for (int place = 1; true; place++) {
            StoppingService stopping = new StoppingService(data, backups, place, false);
            boolean stopped = false;
            try {
                stopping.restore(name, DAY_1.plusMinutes(place));
            } catch (PowerCut e) {
                stopped = true;
            }
            if (!stopped) {
                assertEquals(wanted, read(data));
                break;
            }
            assertEquals("the backup itself never changes", wanted, read(backups.resolve(name)));
            if (service.isRestoreUnfinished()) {
                closed++;
                assertNobodyCanUseTheData();
                assertTrue("the data from before is complete in its own folder",
                        isSetAside(old));
                service.finishRestore();
                assertEquals("place " + place, wanted, read(data));
                assertFalse(service.isRestoreUnfinished());
                assertEquals(3, listings().findAll().size());
            } else {
                oldInUse++;
                assertEquals("place " + place, old, read(data));
                assertEquals(3, listings().findAll().size());
            }
            // Again from the beginning, for the next place.
            for (File each : data.toFile().listFiles()) {
                each.delete();
            }
            for (String file : old.keySet()) {
                Files.writeString(data.resolve(file), old.get(file));
            }
        }
        // Before the sign: 3 files and the list, and the first place of the sign.
        assertEquals(12, oldInUse);
        // After the sign, and 2 files with three places.
        assertEquals(7, closed);
    }

    private boolean isSetAside(TreeMap<String, String> old) throws Exception {
        for (String each : service.findBackups()) {
            if (each.startsWith("before-restore-") && read(backups.resolve(each)).equals(old)) {
                return true;
            }
        }
        return false;
    }

    private void assertNobodyCanUseTheData() throws Exception {
        try {
            listings().findAll();
            fail("reading must be refused");
        } catch (DataStorageException e) {
            assertTrue(e.getMessage().contains("being restored"));
        }
        TreeMap<String, String> before = read(data);
        try {
            students().save(new Student("s2", "Musa", "musa@example.com", "hash"));
            fail("writing must be refused");
        } catch (DataStorageException e) {
            assertTrue(e.getMessage().contains("being restored"));
        }
        try {
            service.makeBackup(DAY_1.plusDays(9));
            fail("a backup of mixed data must be refused");
        } catch (DataStorageException e) {
            assertTrue(e.getMessage().contains("not finished"));
        }
        assertEquals(before, read(data));
    }

    /** The same with a real second program that is really killed. */
    @Test(timeout = 60000)
    public void aKilledRestoreCanBeFinished() throws Exception {
        service.makeBackup(DAY_1);
        TreeMap<String, String> wanted = read(data);
        changeData();
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        // Place 15: the first file is only half written. See the test above.
        Process other = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                OtherProgram.class.getName(), "stop-15", folder.toString())
                .redirectErrorStream(true)
                .redirectOutput(folder.resolve("output").toFile()).start();
        assertEquals(1, other.waitFor());
        assertTrue(Files.readString(folder.resolve("output")), service.isRestoreUnfinished());
        assertNobodyCanUseTheData();
        service.finishRestore();
        assertEquals(wanted, read(data));
    }

    /** If the chosen backup breaks in the meantime, another one can be used. */
    @Test
    public void anUnfinishedRestoreCanUseAnotherBackup() throws Exception {
        String one = service.makeBackup(DAY_1);
        TreeMap<String, String> wanted = read(data);
        changeData();
        String two = service.makeBackup(DAY_1.plusDays(1));
        try {
            new StoppingService(data, backups, 15, false).restore(two, DAY_1.plusDays(2));
            fail();
        } catch (PowerCut e) {
            Files.delete(backups.resolve(two).resolve("students.json"));
        }
        try {
            service.finishRestore();
            fail("the backup is not complete any more");
        } catch (DataStorageException e) {
            assertTrue(service.isRestoreUnfinished());
        }
        assertNull("half-restored data is not set aside", service.restore(one, DAY_1));
        assertEquals(wanted, read(data));
    }

    @Test
    public void aFullDiskOrAnErrorChangesNothing() throws Exception {
        String name = service.makeBackup(DAY_1);
        changeData();
        TreeMap<String, String> old = read(data);
        BackupService full = new BackupService(data, backups) {
            @Override
            protected void copy(Path from, Path to) throws IOException {
                throw new IOException("There is not enough space on the disk");
            }
        };
        for (int i = 0; i < 2; i++) {
            try {
                if (i == 0) {
                    full.makeBackup(DAY_1.plusDays(1));
                } else {
                    full.restore(name, DAY_1.plusDays(1));
                }
                fail();
            } catch (DataStorageException e) {
                assertEquals(old, read(data));
                assertEquals(List.of(name), service.findBackups());
            }
        }
    }

    // ---------- The screen ----------

    private String type(String... lines) {
        PrintStream real = System.out;
        ByteArrayOutputStream screen = new ByteArrayOutputStream();
        System.setOut(new PrintStream(screen, true, StandardCharsets.UTF_8));
        new RestoreMenu(new Scanner(String.join(System.lineSeparator(), lines)), listings(),
                service, data.resolve("collecting.lock")).show();
        System.setOut(real);
        return screen.toString(StandardCharsets.UTF_8).replace(System.lineSeparator(), "\n");
    }

    @Test
    public void restoringOnTheScreen() throws Exception {
        assertTrue(type("Q").contains("There is no complete backup."));
        service.makeBackup(DAY_1);
        TreeMap<String, String> wanted = read(data);
        Files.writeString(data.resolve("opportunities.json"), "{ broken");
        String screen = type("5", "x", "1", "N", "1", "Y");
        assertTrue(screen.contains("1  backup-2027-01-01_100000\n"
                + "     opportunities 3, students 1"));
        assertTrue(screen.contains("There is no backup with that number."));
        assertTrue(screen.contains("Nothing was changed."));
        assertTrue(screen.contains("Done. Every file was checked."));
        assertEquals(wanted, read(data));
        try (DataLock lock = DataLock.tryToGet(data.resolve("collecting.lock"))) {
            assertTrue(type("1", "Y", "Q").contains("Please try again in a minute."));
        }
    }
}
