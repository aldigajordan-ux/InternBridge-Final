package internbridge.model;

import java.util.HashSet;
import java.util.Set;

/** The main user of InternBridge. The profile is used to find matches. */
public class Student extends User {
    private String university;
    private String fieldOfStudy;
    private int yearOfStudy;       // 0 means not stated
    private boolean graduate;

    // A HashSet refuses duplicates, so "Java" cannot be added twice.
    private HashSet<String> skills = new HashSet<>();

    /** Used only by Gson. */
    private Student() {
    }

    public Student(String id, String fullName, String email, String passwordHash) {
        super(id, fullName, email, passwordHash);
    }

    /** Takes over what is in the file. The ID and the email never change. */
    public void copyFrom(Student stored) {
        setFullName(stored.getFullName());
        setPasswordHash(stored.getPasswordHash());
        university = stored.university;
        fieldOfStudy = stored.fieldOfStudy;
        yearOfStudy = stored.yearOfStudy;
        graduate = stored.graduate;
        skills = new HashSet<>(stored.skills);
    }

    @Override
    public boolean canAdminister() {
        return false;
    }

    /** Skills are kept in small letters so "Java" and "java" are equal. */
    public void addSkill(String skill) {
        if (skill == null || skill.isBlank()) {
            return;
        }
        // A new set each time. The window may be reading the old one now.
        HashSet<String> changed = new HashSet<>(skills);
        changed.add(skill.trim().toLowerCase());
        skills = changed;
    }

    public void removeSkill(String skill) {
        if (skill != null) {
            HashSet<String> changed = new HashSet<>(skills);
            changed.remove(skill.trim().toLowerCase());
            skills = changed;
        }
    }

    public boolean hasSkill(String skill) {
        return skill != null && skills.contains(skill.trim().toLowerCase());
    }

    public Set<String> getSkills() {
        return new HashSet<>(skills);
    }

    public String getUniversity() {
        return university;
    }

    public void setUniversity(String university) {
        this.university = university;
    }

    public String getFieldOfStudy() {
        return fieldOfStudy;
    }

    public void setFieldOfStudy(String fieldOfStudy) {
        this.fieldOfStudy = fieldOfStudy;
    }

    public int getYearOfStudy() {
        return yearOfStudy;
    }

    public void setYearOfStudy(int yearOfStudy) {
        if (yearOfStudy < 0 || yearOfStudy > 8) {
            throw new IllegalArgumentException("Year of study must be from 0 to 8.");
        }
        this.yearOfStudy = yearOfStudy;
    }

    public boolean isGraduate() {
        return graduate;
    }

    public void setGraduate(boolean graduate) {
        this.graduate = graduate;
    }
}
