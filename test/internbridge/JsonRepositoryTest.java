package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Application;
import internbridge.model.ApplicationStatus;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import internbridge.model.SourceReference;
import internbridge.model.Student;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Every test uses its own temporary folder, never the real data folder. */
public class JsonRepositoryTest {
    private Path folder;
    private Path file;

    @Before
    public void createFolder() throws IOException {
        folder = Files.createTempDirectory("internbridge-test");
        file = folder.resolve("opportunities.json");
    }

    @After
    public void deleteFolder() {
        for (File each : folder.toFile().listFiles()) {
            each.delete();
        }
        folder.toFile().delete();
    }

    /** A new object on the same file, as if the program was restarted. */
    private Repository<Opportunity> open() {
        return new JsonRepository<>(file, Opportunity[].class);
    }

    @Test
    public void aMissingFileMeansAnEmptyList() throws DataStorageException {
        assertTrue(open().findAll().isEmpty());
        assertNull(open().findById("t1"));
    }

    @Test
    public void everythingSurvivesARestart() throws DataStorageException {
        Opportunity listing = new Opportunity("t1", "የሶፍትዌር ልምምድ");
        listing.setOrganization("R&D Center");
        listing.setType(OpportunityType.INTERNSHIP);
        listing.setDeadline(LocalDate.of(2026, 12, 28));
        listing.addRequiredSkill("Java");
        listing.addSource(new SourceReference("Channel A",
                "https://example.com/a?x=1&y=2", LocalDate.of(2026, 12, 22)));
        open().save(listing);

        Opportunity copy = open().findById("t1");
        assertEquals("የሶፍትዌር ልምምድ", copy.getTitle());
        assertEquals("R&D Center", copy.getOrganization());
        assertEquals(OpportunityType.INTERNSHIP, copy.getType());
        assertEquals(LocalDate.of(2026, 12, 28), copy.getDeadline());
        assertEquals("Java", copy.getRequiredSkills().get(0));
        assertEquals("https://example.com/a?x=1&y=2", copy.getSources().get(0).getLink());
        assertNull("Missing information must stay missing", copy.getCity());
    }

    @Test
    public void savingTheSameIdReplacesTheOldVersion() throws DataStorageException {
        open().save(new Opportunity("t1", "Old title"));
        open().save(new Opportunity("t2", "Another"));
        open().save(new Opportunity("t1", "New title"));
        assertEquals(2, open().findAll().size());
        assertEquals("New title", open().findById("t1").getTitle());
    }

    @Test
    public void saveAllAlsoReplacesRepeatedItems() throws DataStorageException {
        List<Opportunity> batch = new ArrayList<>();
        batch.add(new Opportunity("t1", "First"));
        batch.add(new Opportunity("t2", "Second"));
        batch.add(new Opportunity("t1", "First again"));
        open().saveAll(batch);
        open().saveAll(batch);
        assertEquals(2, open().findAll().size());
    }

    @Test
    public void deleteRemovesOnlyThatItem() throws DataStorageException {
        open().save(new Opportunity("t1", "First"));
        open().save(new Opportunity("t2", "Second"));
        assertTrue(open().delete("t1"));
        assertFalse(open().delete("t1"));
        assertEquals(1, open().findAll().size());
    }

    @Test
    public void aDamagedFileIsReportedAndNotOverwritten() throws IOException {
        String damaged = "[ { \"id\": \"t1\", \"title\": ";
        Files.writeString(file, damaged);
        try {
            open().save(new Opportunity("t2", "Second"));
            fail("A damaged file should be reported.");
        } catch (DataStorageException e) {
            assertEquals(damaged, Files.readString(file));
        }
    }

    @Test
    public void anUnknownTypeInTheFileBecomesOther()
            throws IOException, DataStorageException {
        Files.writeString(file, "[{\"id\":\"t1\",\"title\":\"X\",\"type\":\"SPACE_TRAVEL\"}]");
        Opportunity listing = open().findById("t1");
        assertEquals(OpportunityType.OTHER, listing.getType());
        assertTrue(listing.getSources().isEmpty());
    }

    @Test
    public void noTemporaryFileIsLeftBehind() throws DataStorageException {
        open().save(new Opportunity("t1", "First"));
        for (String name : folder.toFile().list()) {
            assertTrue(name, name.equals("writing.lock") || name.endsWith(".json"));
        }
    }

    /** The same repository class stores other types too: this is generics. */
    @Test
    public void studentsAndApplicationsUseTheSameClass()
            throws DataStorageException, InvalidInputException {
        Path studentFile = folder.resolve("students.json");
        Student sara = new Student("s1", "Sara", "sara@example.com", "hash");
        sara.addSkill("Java");
        new JsonRepository<>(studentFile, Student[].class).save(sara);
        Student loaded = new JsonRepository<>(studentFile, Student[].class).findById("s1");
        assertTrue(loaded.hasSkill("java"));
        assertEquals("sara@example.com", loaded.getEmail());

        Path applicationFile = folder.resolve("applications.json");
        Application application = new Application("s1", "t1", LocalDate.of(2026, 12, 1));
        application.changeStatus(ApplicationStatus.INTERVIEW, LocalDate.of(2026, 12, 9));
        new JsonRepository<>(applicationFile, Application[].class).save(application);
        Application copy = new JsonRepository<>(applicationFile, Application[].class)
                .findById(application.getId());
        assertEquals(ApplicationStatus.INTERVIEW, copy.getStatus());
    }
}
