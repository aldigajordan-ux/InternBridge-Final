package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Administrator;
import internbridge.model.Student;
import internbridge.model.User;
import internbridge.service.AccountService;
import internbridge.storage.JsonRepository;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class AccountServiceTest {
    private static final String PASSWORD = "correct horse 7";
    private Path folder;
    private AccountService accounts;

    @Before
    public void setUp() throws IOException {
        folder = Files.createTempDirectory("internbridge-accounts");
        accounts = restart();
    }

    @After
    public void deleteFolder() {
        for (File each : folder.toFile().listFiles()) {
            each.delete();
        }
        folder.toFile().delete();
    }

 /** Recreates the account service using existing storage files to verify data persistence after restarting the application. */
    private AccountService restart() {
        return new AccountService(
                new JsonRepository<>(folder.resolve("students.json"), Student[].class),
                new JsonRepository<>(folder.resolve("administrators.json"),
                        Administrator[].class));
    }

    private void assertEmailRefused(String email) throws DataStorageException {
        try {
            accounts.checkNewEmail(email);
            fail("This email should be refused: " + email);
        } catch (InvalidInputException e) {
            assertFalse(e.getMessage().isEmpty());
        }
    }

    // ---------- Registration ----------

    @Test
    public void invalidEmailsAreRefused() throws DataStorageException {
        String[] wrong = {null, "", "   ", "sara", "sara@", "@example.com",
            "sara@example", "sara example@mail.com", "sara@@example.com",
            "sara@example..com", "sara@example.c", "sara@exa mple.com"};
        for (String email : wrong) {
            assertEmailRefused(email);
        }
    }

    @Test
    public void normalEmailsAreAccepted() throws Exception {
        accounts.checkNewEmail("sara@example.com");
        accounts.checkNewEmail("sara.t+jobs@student.aau.edu.et");
        accounts.checkNewEmail("  SARA_99@Example.org ");
    }

    @Test
    public void anEmailCanBeUsedOnlyOnce() throws Exception {
        accounts.registerStudent("Sara", "sara@example.com", PASSWORD);
        assertEmailRefused("sara@example.com");
        assertEmailRefused(" SARA@Example.COM ");
        try {
            accounts.registerStudent("Other", "Sara@example.com", PASSWORD);
            fail("The second account should be refused.");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("already exists"));
        }
    }

    @Test
    public void aStudentCannotTakeAnAdministratorsEmail() throws Exception {
        accounts.registerAdministrator(null, "Abel", "abel@example.com", PASSWORD);
        assertEmailRefused("abel@example.com");
    }

    @Test
    public void weakPasswordsAndMissingNamesCreateNoAccount() throws Exception {
        String[][] wrong = {{"Sara", "short"}, {"Sara", "        "}, {"Sara", null},
            {"", PASSWORD}, {null, PASSWORD}, {"Sa\u0000ra", PASSWORD}};
        for (String[] each : wrong) {
            try {
                accounts.registerStudent(each[0], "sara@example.com", each[1]);
                fail("This registration should be refused.");
            } catch (InvalidInputException e) {
                accounts.checkNewEmail("sara@example.com");   // still free
            }
        }
    }

    // ---------- Passwords ----------

    @Test
    public void thePasswordIsStoredOnlyAsASaltedHash() throws Exception {
        accounts.registerStudent("Sara", "sara@example.com", PASSWORD);
        String file = Files.readString(folder.resolve("students.json"));
        assertFalse(file.contains(PASSWORD));
        String[] parts = accounts.login("sara@example.com", PASSWORD)
                .getPasswordHash().split(":");
        assertEquals(3, parts.length);
        assertEquals("600000", parts[0]);
    }

    @Test
    public void theSamePasswordGivesDifferentHashes() throws Exception {
        Student first = accounts.registerStudent("Sara", "sara@example.com", PASSWORD);
        Student second = accounts.registerStudent("Musa", "musa@example.com", PASSWORD);
        assertNotEquals(first.getPasswordHash(), second.getPasswordHash());
    }

    // ---------- Login ----------

    @Test
    public void loginWorksAfterARestart() throws Exception {
        accounts.registerStudent("Sara", "sara@example.com", PASSWORD);
        User user = restart().login(" Sara@Example.com", PASSWORD);
        assertEquals("Sara", user.getFullName());
        assertTrue(user instanceof Student);
    }

    @Test
    public void wrongPasswordAndUnknownEmailGiveTheSameMessage() throws Exception {
        accounts.registerStudent("Sara", "sara@example.com", PASSWORD);
        String[][] wrong = {{"sara@example.com", "wrong password"},
            {"sara@example.com", PASSWORD.toUpperCase()}, {"sara@example.com", ""},
            {"sara@example.com", null}, {"nobody@example.com", PASSWORD},
            {"", ""}, {null, null}};
        String message = null;
        for (String[] each : wrong) {
            try {
                accounts.login(each[0], each[1]);
                fail("This login should be refused.");
            } catch (InvalidInputException e) {
                if (message != null) {
                    assertEquals(message, e.getMessage());
                }
                message = e.getMessage();
            }
        }
    }

    @Test(expected = DataStorageException.class)
    public void aDamagedStoredPasswordIsReported() throws Exception {
        Student student = new Student("s1", "Sara", "sara@example.com", "nonsense");
        new JsonRepository<>(folder.resolve("students.json"), Student[].class).save(student);
        accounts.login("sara@example.com", PASSWORD);
    }

    @Test
    public void afterAChangeOnlyTheNewPasswordWorks() throws Exception {
        Student student = accounts.registerStudent("Sara", "sara@example.com", PASSWORD);
        try {
            accounts.changePassword(student, "not my password", "new password 8");
            fail("The current password must be checked.");
        } catch (InvalidInputException e) {
            accounts.login("sara@example.com", PASSWORD);   // still the old one
        }
        accounts.changePassword(student, PASSWORD, "new password 8");
        restart().login("sara@example.com", "new password 8");
        try {
            restart().login("sara@example.com", PASSWORD);
            fail("The old password should not work any more.");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("not correct"));
        }
    }

    // ---------- Roles ----------

    @Test
    public void onlyAnAdministratorMayListStudentsOrAddAdministrators() throws Exception {
        User admin = accounts.registerAdministrator(null, "Abel", "abel@example.com", PASSWORD);
        User student = accounts.registerStudent("Sara", "sara@example.com", PASSWORD);
        assertEquals(1, accounts.listStudents(admin).size());

        User[] notAllowed = {student, null};
        for (User each : notAllowed) {
            try {
                accounts.listStudents(each);
                fail("Listing students should be refused.");
            } catch (InvalidInputException e) {
                assertTrue(e.getMessage().contains("administrator"));
            }
            try {
                accounts.registerAdministrator(each, "Eve", "eve@example.com", PASSWORD);
                fail("Adding an administrator should be refused.");
            } catch (InvalidInputException e) {
                assertTrue(e.getMessage().contains("administrator"));
            }
        }
        accounts.registerAdministrator(admin, "Hana", "hana@example.com", PASSWORD);
        assertTrue(restart().login("hana@example.com", PASSWORD).canAdminister());
    }

    // ---------- Profile ----------

    @Test
    public void theProfileSurvivesARestart() throws Exception {
        Student student = accounts.registerStudent("Sara", "sara@example.com", PASSWORD);
        accounts.updateProfile(student, "  አዲስ አበባ University ", "Engineering", 3, false);
        accounts.addSkills(student, "Java, SQL,  java , ,Excel");
        accounts.removeSkill(student, "EXCEL");

        Student loaded = (Student) restart().login("sara@example.com", PASSWORD);
        assertEquals("አዲስ አበባ University", loaded.getUniversity());
        assertEquals("Engineering", loaded.getFieldOfStudy());
        assertEquals(3, loaded.getYearOfStudy());
        assertEquals(2, loaded.getSkills().size());
        assertTrue(loaded.hasSkill("java"));
        assertTrue(loaded.hasSkill("sql"));
    }

    @Test
    public void aMistakeNeverSavesHalfAProfile() throws Exception {
        Student student = accounts.registerStudent("Sara", "sara@example.com", PASSWORD);
        try {
            accounts.updateProfile(student, "Some University", "Law", 99, true);
            fail("Year 99 should be refused.");
        } catch (InvalidInputException e) {
            assertNull(student.getUniversity());
        }
    }
}
