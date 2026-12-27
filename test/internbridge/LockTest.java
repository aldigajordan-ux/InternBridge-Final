package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import internbridge.model.Opportunity;
import internbridge.storage.DataLock;
import internbridge.storage.JsonRepository;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Locks between two parts of one program, and between two real programs. */
public class LockTest {
    private Path folder;
    private Path lockFile;

    @Before
    public void setUp() throws Exception {
        folder = Files.createTempDirectory("internbridge-lock");
        lockFile = folder.resolve("collecting.lock");
    }

    @After
    public void deleteFolder() {
        for (File each : folder.toFile().listFiles()) {
            each.delete();
        }
        folder.toFile().delete();
    }

    /** Starts Java again, with the same classes. */
    private Process startOther(String what) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        return new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                OtherProgram.class.getName(), what, folder.toString())
                .redirectErrorStream(true)
                .redirectOutput(folder.resolve("output-" + what).toFile())
                .start();
    }

    @Test
    public void onlyOneCanHaveTheLockAndItCanBeGivenBack() throws Exception {
        try (DataLock first = DataLock.tryToGet(lockFile)) {
            assertNotNull(first);
            assertNull(DataLock.tryToGet(lockFile));
        }
        try (DataLock again = DataLock.tryToGet(lockFile)) {
            assertNotNull("the file stays, but the lock is free", again);
        }
    }

    @Test(timeout = 30000)
    public void aLockOfAnotherProgramIsRespected() throws Exception {
        Process other = startOther("hold");
        while (!Files.exists(folder.resolve("ready"))) {
            Thread.sleep(20);
        }
        assertNull("the other program is working", DataLock.tryToGet(lockFile));
        Files.writeString(folder.resolve("stop"), "");
        other.waitFor();
        try (DataLock lock = DataLock.tryToGet(lockFile)) {
            assertNotNull("a program that ended keeps no lock", lock);
        }
    }

    @Test(timeout = 30000)
    public void aCrashedProgramKeepsNoLock() throws Exception {
        Process other = startOther("hold");
        while (!Files.exists(folder.resolve("ready"))) {
            Thread.sleep(20);
        }
        other.destroyForcibly().waitFor();
        try (DataLock lock = DataLock.tryToGet(lockFile)) {
            assertNotNull(lock);
        }
    }

    /** Without the lock in JsonRepository, some of the 120 would be missing. */
    @Test(timeout = 60000)
    public void threeProgramsWritingOneFileLoseNothing() throws Exception {
        Process[] others = {startOther("a"), startOther("b"), startOther("c")};
        for (Process each : others) {
            assertEquals(0, each.waitFor());
        }
        assertEquals(120, new JsonRepository<>(folder.resolve("opportunities.json"),
                Opportunity[].class).findAll().size());
        assertTrue(Files.exists(folder.resolve("writing.lock")));
    }
}
