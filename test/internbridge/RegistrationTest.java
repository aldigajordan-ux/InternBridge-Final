package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.exception.InvalidInputException;
import internbridge.model.Administrator;
import internbridge.model.Student;
import internbridge.service.AccountService;
import internbridge.service.RegistrationField;
import internbridge.service.RegistrationForm;
import internbridge.storage.JsonRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** The registration form of the window: what is checked and what is stored. */
public class RegistrationTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private Path file;
    private JsonRepository<Student> students;
    private AccountService accounts;
    private RegistrationForm form;

    @Before
    public void prepare() {
        file = folder.getRoot().toPath().resolve("students.json");
        students = new JsonRepository<>(file, Student[].class);
        accounts = new AccountService(students, new JsonRepository<>(
                folder.getRoot().toPath().resolve("administrators.json"),
                Administrator[].class));
        form = new RegistrationForm();
        form.set(RegistrationField.FULL_NAME, " Sara Bekele ");
        form.set(RegistrationField.EMAIL, " Sara@Example.com ");
        form.set(RegistrationField.PASSWORD, "password1");
        form.set(RegistrationField.REPEATED_PASSWORD, "password1");
    }

    private String problemOf(RegistrationField field, String text) throws Exception {
        form.set(field, text);
        return accounts.findProblems(form)[field.ordinal()];
    }

    @Test
    public void aShortFormIsEnoughAndTheRestStaysNotStated() throws Exception {
        Student student = accounts.registerStudent(form);
        Student stored = students.findById(student.getId());
        assertEquals("Sara Bekele", stored.getFullName());
        assertEquals("sara@example.com", stored.getEmail());
        assertNull(stored.getUniversity());
        assertNull(stored.getFieldOfStudy());
        assertEquals(0, stored.getYearOfStudy());
        assertFalse(stored.isGraduate());
        assertTrue(stored.getSkills().isEmpty());
    }

    @Test
    public void aFullFormFillsTheProfile() throws Exception {
        form.set(RegistrationField.UNIVERSITY, " Example University ");
        form.set(RegistrationField.FIELD_OF_STUDY, "Electrical Engineering");
        form.set(RegistrationField.YEAR_OF_STUDY, " 3 ");
        form.set(RegistrationField.SKILLS, "Java, , AutoCAD,java");
        form.setGraduate(true);
        Student stored = students.findById(accounts.registerStudent(form).getId());
        assertEquals("Example University", stored.getUniversity());
        assertEquals("Electrical Engineering", stored.getFieldOfStudy());
        assertEquals(3, stored.getYearOfStudy());
        assertEquals(2, stored.getSkills().size());
        assertTrue(stored.isGraduate());
    }

    /** Both ways to register must give the same kind of record. */
    @Test
    public void theFormStoresTheSameAsTheConsole() throws Exception {
        form.set(RegistrationField.UNIVERSITY, "AAU");
        form.set(RegistrationField.YEAR_OF_STUDY, "2");
        form.set(RegistrationField.SKILLS, "Java, SQL");
        accounts.registerStudent(form);
        String fromForm = withoutSecrets();
        Files.delete(file);
        Student student = accounts.registerStudent("Sara Bekele", "sara@example.com",
                "password1");
        accounts.updateProfile(student, "AAU", "", 2, false);
        accounts.addSkills(student, "Java, SQL");
        assertEquals(withoutSecrets(), fromForm);
    }

    private String withoutSecrets() throws Exception {
        return Files.readString(file).replaceAll("student-[0-9a-f-]+", "ID")
                .replaceAll("600000:[^\"]+", "HASH");
    }

    @Test
    public void everyMistakeIsFoundTogether() throws Exception {
        RegistrationForm bad = new RegistrationForm();
        bad.set(RegistrationField.EMAIL, "sara");
        bad.set(RegistrationField.PASSWORD, "short");
        bad.set(RegistrationField.YEAR_OF_STUDY, "third");
        bad.set(RegistrationField.UNIVERSITY, "x".repeat(101));
        String[] problems = accounts.findProblems(bad);
        assertEquals("Your name is needed.", problems[0]);
        assertTrue(problems[1].startsWith("That is not a valid email address."));
        assertEquals("The password must have at least 8 characters.", problems[2]);
        assertEquals("The two passwords are different.", problems[3]);
        assertTrue(problems[4].startsWith("The university is too long"));
        assertNull(problems[5]);
        assertEquals("Please write the year as a number, like 3.", problems[6]);
        assertNull(problems[7]);
    }

    @Test
    public void theYearIsFromZeroToEight() throws Exception {
        assertNull(problemOf(RegistrationField.YEAR_OF_STUDY, "0"));
        assertNull(problemOf(RegistrationField.YEAR_OF_STUDY, "8"));
        assertNull(problemOf(RegistrationField.YEAR_OF_STUDY, "  "));
        assertEquals("The year must be from 0 to 8.",
                problemOf(RegistrationField.YEAR_OF_STUDY, "9"));
        assertEquals("The year must be from 0 to 8.",
                problemOf(RegistrationField.YEAR_OF_STUDY, "-1"));
    }

    @Test
    public void thirtySkillsAreAllowedAndOneMoreIsNot() throws Exception {
        assertNull(problemOf(RegistrationField.SKILLS, "a" + ",b".repeat(29)));
        assertEquals("A profile can hold up to 30 skills.",
                problemOf(RegistrationField.SKILLS, "a" + ",b".repeat(30)));
    }

    @Test
    public void aWrongFormStoresNothing() throws Exception {
        form.set(RegistrationField.SKILLS, "x".repeat(101));   // the very last box
        try {
            accounts.registerStudent(form);
            fail("The list of skills was too long.");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().startsWith("The list of skills is too long"));
        }
        assertFalse(Files.exists(file));
    }

    @Test
    public void anEmailBelongsToOneAccount() throws Exception {
        accounts.registerAdministrator(null, "Abel", "sara@example.com", "password1");
        assertEquals("An account with this email already exists.",
                accounts.findProblems(form)[RegistrationField.EMAIL.ordinal()]);
    }
}
