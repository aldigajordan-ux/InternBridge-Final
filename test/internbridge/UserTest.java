package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import internbridge.model.Administrator;
import internbridge.model.Student;
import internbridge.model.User;
import org.junit.Test;

public class UserTest {

    /** The variable type is User; the object decides which method runs. */
    @Test
    public void eachKindOfUserAnswersForItself() {
        User student = new Student("s1", "Sara", "sara@example.com", "hash");
        User admin = new Administrator("a1", "Abel", "abel@example.com", "hash");
        assertFalse(student.canAdminister());
        assertTrue(admin.canAdminister());
    }

    @Test
    public void emailIsStoredInOneForm() {
        User student = new Student("s1", "Sara", " Sara@Example.com ", "hash");
        assertEquals("sara@example.com", student.getEmail());
    }

    @Test
    public void aSkillIsStoredOnlyOnce() {
        Student student = new Student("s1", "Sara", "sara@example.com", "hash");
        student.addSkill("Java");
        student.addSkill(" java ");
        assertEquals(1, student.getSkills().size());
        assertTrue(student.hasSkill("JAVA"));
    }

    @Test
    public void thePasswordHashIsNeverPrinted() {
        User student = new Student("s1", "Sara", "sara@example.com", "secret-hash");
        assertFalse(student.toString().contains("secret-hash"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void anImpossibleYearIsRefused() {
        new Student("s1", "Sara", "sara@example.com", "hash").setYearOfStudy(20);
    }
}
