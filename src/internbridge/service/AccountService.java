package internbridge.service;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Administrator;
import internbridge.model.Student;
import internbridge.model.User;
import internbridge.storage.Repository;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Everything about accounts: registration, login, profiles and passwords.
 *
 * All rules are checked here and not in the menus or windows. So the
 * console and the graphical interface always follow the same rules.
 */
public class AccountService {
    private static final int MIN_PASSWORD_LENGTH = 8;
    private static final int MAX_PASSWORD_LENGTH = 128;
    private static final int MAX_TEXT_LENGTH = 100;
    private static final int MAX_EMAIL_LENGTH = 254;
    private static final int MAX_SKILLS = 30;

    // Letters, digits and . _ % + - then @ then a domain such as mail.edu.et
    private static final String EMAIL_PATTERN =
            "[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}";

    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int ITERATIONS = 600_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BITS = 256;

    private final Repository<Student> students;
    private final Repository<Administrator> administrators;
    private final SecureRandom random = new SecureRandom();

    public AccountService(Repository<Student> students,
                          Repository<Administrator> administrators) {
        this.students = students;
        this.administrators = administrators;
    }

    // ---------- Registration ----------

    public Student registerStudent(String fullName, String email, String password)
            throws InvalidInputException, DataStorageException {
        checkNewEmail(email);
        String name = checkText(fullName, "Your name", true);
        checkPassword(password);

        String id = "student-" + UUID.randomUUID();
        Student student = new Student(id, name, email, hashPassword(password));
        students.save(student);
        return student;
    }

    /**
     * Checks a whole form at once, so a student sees every mistake together.
     * The answer has one place for each RegistrationField. It is null where
     * the field is fine, and says what is wrong where it is not.
     */
    public String[] findProblems(RegistrationForm form) throws DataStorageException {
        RegistrationField[] fields = RegistrationField.values();
        String[] problems = new String[fields.length];
        for (int i = 0; i < fields.length; i++) {
            try {
                checkField(fields[i], form);
            } catch (InvalidInputException e) {
                problems[i] = e.getMessage();
            }
        }
        return problems;
    }

    private void checkField(RegistrationField field, RegistrationForm form)
            throws InvalidInputException, DataStorageException {
        String text = form.get(field);
        switch (field) {
            case FULL_NAME:
                checkText(text, "Your name", true);
                break;
            case EMAIL:
                checkNewEmail(text);
                break;
            case PASSWORD:
                checkPassword(text);
                break;
            case REPEATED_PASSWORD:
                if (!text.equals(form.get(RegistrationField.PASSWORD))) {
                    throw new InvalidInputException("The two passwords are different.");
                }
                break;
            case UNIVERSITY:
                checkText(text, "The university", false);
                break;
            case FIELD_OF_STUDY:
                checkText(text, "The field of study", false);
                break;
            case YEAR_OF_STUDY:
                toYear(text);
                break;
            case SKILLS:
                checkText(text, "The list of skills", false);
                checkSkillCount(text.split(",").length);
                break;
        }
    }

    /**
     * Creates the account and fills the profile. Everything is checked first
     * and written once, so there is never an account with half a profile.
     */
    public Student registerStudent(RegistrationForm form)
            throws InvalidInputException, DataStorageException {
        for (String problem : findProblems(form)) {
            if (problem != null) {
                throw new InvalidInputException(problem);
            }
        }
        String id = "student-" + UUID.randomUUID();
        Student student = new Student(id, form.get(RegistrationField.FULL_NAME),
                form.get(RegistrationField.EMAIL),
                hashPassword(form.get(RegistrationField.PASSWORD)));
        student.setUniversity(
                checkText(form.get(RegistrationField.UNIVERSITY), "The university", false));
        student.setFieldOfStudy(checkText(
                form.get(RegistrationField.FIELD_OF_STUDY), "The field of study", false));
        student.setYearOfStudy(toYear(form.get(RegistrationField.YEAR_OF_STUDY)));
        student.setGraduate(form.isGraduate());
        for (String skill : form.get(RegistrationField.SKILLS).split(",")) {
            student.addSkill(skill);   // the student ignores blanks and repeats
        }
        students.save(student);
        return student;
    }

    /**
     * The very first administrator is created from the command line, with
     * no creator (null). After that, only an administrator can add another,
     * so a student can never become one.
     */
    public Administrator registerAdministrator(User creator, String fullName,
            String email, String password)
            throws InvalidInputException, DataStorageException {
        if (hasAdministrator()) {
            requireAdministrator(creator);
        }
        checkNewEmail(email);
        String name = checkText(fullName, "The name", true);
        checkPassword(password);

        String id = "admin-" + UUID.randomUUID();
        Administrator administrator =
                new Administrator(id, name, email, hashPassword(password));
        administrators.save(administrator);
        return administrator;
    }

    public boolean hasAdministrator() throws DataStorageException {
        return !administrators.findAll().isEmpty();
    }

    /** Checks the form of the address, and that no account uses it yet. */
    public void checkNewEmail(String email)
            throws InvalidInputException, DataStorageException {
        if (email == null || email.isBlank()) {
            throw new InvalidInputException("An email address is needed.");
        }
        String address = email.trim();
        if (address.length() > MAX_EMAIL_LENGTH || address.contains("..")
                || !address.matches(EMAIL_PATTERN)) {
            throw new InvalidInputException(
                    "That is not a valid email address. Example: name@example.com");
        }
        if (findByEmail(address) != null) {
            throw new InvalidInputException("An account with this email already exists.");
        }
    }

    // ---------- Login ----------

    /**
     * Returns a Student or an Administrator. The message is the same for an
     * unknown email and a wrong password, so it does not reveal who has an
     * account.
     */
    public User login(String email, String password)
            throws InvalidInputException, DataStorageException {
        User user = (email == null || email.isBlank()) ? null : findByEmail(email);
        boolean correct;
        if (user == null) {
            // Do the same slow work anyway. Otherwise a quick answer would
            // tell a stranger that this email has no account.
            hashPassword(password == null ? "" : password);
            correct = false;
        } else {
            correct = passwordMatches(password, user.getPasswordHash());
        }
        if (!correct) {
            throw new InvalidInputException("The email or password is not correct.");
        }
        return user;
    }

    /**
     * Checks the three boxes for a new password at once. The answer has one
     * place for each box, and null means that the box is fine.
     */
    public synchronized String[] findPasswordProblems(User user, String currentPassword,
            String newPassword, String repeated) throws DataStorageException {
        refresh(user);
        String[] problems = new String[3];
        if (!passwordMatches(currentPassword, user.getPasswordHash())) {
            problems[0] = "The current password is not correct.";
        }
        try {
            checkPassword(newPassword);
        } catch (InvalidInputException e) {
            problems[1] = e.getMessage();
        }
        if (!newPassword.equals(repeated)) {
            problems[2] = "The two passwords are different.";
        }
        return problems;
    }

    public synchronized void changePassword(User user, String currentPassword, String newPassword)
            throws InvalidInputException, DataStorageException {
        refresh(user);
        if (!passwordMatches(currentPassword, user.getPasswordHash())) {
            throw new InvalidInputException("The current password is not correct.");
        }
        checkPassword(newPassword);
        user.setPasswordHash(hashPassword(newPassword));
        if (user instanceof Student) {
            students.save((Student) user);
        } else {
            administrators.save((Administrator) user);
        }
    }

    /** An email belongs to one account only, whichever kind it is. */
    private User findByEmail(String email) throws DataStorageException {
        String wanted = User.normalizeEmail(email);
        for (Student student : students.findAll()) {
            if (wanted.equals(student.getEmail())) {
                return student;
            }
        }
        for (Administrator administrator : administrators.findAll()) {
            if (wanted.equals(administrator.getEmail())) {
                return administrator;
            }
        }
        return null;
    }

    // ---------- Permissions ----------

    /** Student accounts are private, so only an administrator may list them. */
    public List<Student> listStudents(User requester)
            throws InvalidInputException, DataStorageException {
        requireAdministrator(requester);
        return students.findAll();
    }

    public void requireAdministrator(User user) throws InvalidInputException {
        if (user == null || !user.canAdminister()) {
            throw new InvalidInputException("Only an administrator may do this.");
        }
    }

    // ---------- Profile ----------

    /**
     * Reads the student from the file again. Another window may have changed
     * the profile or the password meanwhile. A change is stored as a whole
     * record, so without this it would bring the old values back.
     *
     * All methods that change an account are "synchronized": one at a time.
     * The window reads the profile again when the page opens. Without this,
     * that could happen in the middle of saving.
     */
    public synchronized void refresh(User user) throws DataStorageException {
        if (user instanceof Student) {
            Student stored = students.findById(user.getId());
            if (stored != null) {
                ((Student) user).copyFrom(stored);
            }
        }
    }

    /** The boxes of the profile page. The others belong to registration. */
    public static final RegistrationField[] PROFILE_FIELDS = {
        RegistrationField.FULL_NAME, RegistrationField.UNIVERSITY,
        RegistrationField.FIELD_OF_STUDY, RegistrationField.YEAR_OF_STUDY};

    /** Like findProblems, but only for the boxes of the profile page. */
    public String[] findProfileProblems(RegistrationForm form) throws DataStorageException {
        String[] problems = new String[PROFILE_FIELDS.length];
        for (int i = 0; i < problems.length; i++) {
            try {
                checkField(PROFILE_FIELDS[i], form);
            } catch (InvalidInputException e) {
                problems[i] = e.getMessage();
            }
        }
        return problems;
    }

    /** Overloaded for the window: a whole form, and the name can change too. */
    public synchronized void updateProfile(Student student, RegistrationForm form)
            throws InvalidInputException, DataStorageException {
        for (String problem : findProfileProblems(form)) {
            if (problem != null) {
                throw new InvalidInputException(problem);
            }
        }
        refresh(student);
        student.setFullName(form.get(RegistrationField.FULL_NAME));
        saveProfile(student, form.get(RegistrationField.UNIVERSITY),
                form.get(RegistrationField.FIELD_OF_STUDY),
                toYear(form.get(RegistrationField.YEAR_OF_STUDY)), form.isGraduate());
    }

    /** Empty text is allowed and means "not stated". */
    public synchronized void updateProfile(Student student, String university,
            String fieldOfStudy, int yearOfStudy, boolean graduate)
            throws InvalidInputException, DataStorageException {
        refresh(student);
        saveProfile(student, university, fieldOfStudy, yearOfStudy, graduate);
    }

    private void saveProfile(Student student, String university, String fieldOfStudy,
            int yearOfStudy, boolean graduate)
            throws InvalidInputException, DataStorageException {
        // Check everything first, so a mistake never saves half a profile.
        String checkedUniversity = checkText(university, "The university", false);
        String checkedField = checkText(fieldOfStudy, "The field of study", false);
        checkYear(yearOfStudy);
        student.setUniversity(checkedUniversity);
        student.setFieldOfStudy(checkedField);
        student.setYearOfStudy(yearOfStudy);
        student.setGraduate(graduate);
        students.save(student);
    }

    /** Accepts several skills at once: "Java, SQL, Excel". */
    public synchronized void addSkills(Student student, String commaSeparated)
            throws InvalidInputException, DataStorageException {
        String text = checkText(commaSeparated, "The list of skills", true);
        refresh(student);
        String[] parts = text.split(",");
        checkSkillCount(student.getSkills().size() + parts.length);
        for (String part : parts) {
            student.addSkill(part);   // the student ignores blanks and repeats
        }
        students.save(student);
    }

    public synchronized void removeSkill(Student student, String skill)
            throws InvalidInputException, DataStorageException {
        refresh(student);
        if (!student.hasSkill(skill)) {
            throw new InvalidInputException("That skill is not in your profile.");
        }
        student.removeSkill(skill);
        students.save(student);
    }

    // ---------- Checks ----------

    private String checkText(String text, String what, boolean required)
            throws InvalidInputException {
        if (text == null || text.isBlank()) {
            if (required) {
                throw new InvalidInputException(what + " is needed.");
            }
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.length() > MAX_TEXT_LENGTH) {
            throw new InvalidInputException(what + " is too long (maximum "
                    + MAX_TEXT_LENGTH + " characters).");
        }
        for (int i = 0; i < trimmed.length(); i++) {
            if (Character.isISOControl(trimmed.charAt(i))) {
                throw new InvalidInputException(what
                        + " contains a character that cannot be stored.");
            }
        }
        return trimmed;
    }

    /** An empty box means "not stated", and that is stored as 0. */
    private int toYear(String text) throws InvalidInputException {
        if (text.isBlank()) {
            return 0;
        }
        int year;
        try {
            year = Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            throw new InvalidInputException("Please write the year as a number, like 3.");
        }
        checkYear(year);
        return year;
    }

    private void checkYear(int year) throws InvalidInputException {
        if (year < 0 || year > 8) {
            throw new InvalidInputException("The year must be from 0 to 8.");
        }
    }

    private void checkSkillCount(int count) throws InvalidInputException {
        if (count > MAX_SKILLS) {
            throw new InvalidInputException("A profile can hold up to "
                    + MAX_SKILLS + " skills.");
        }
    }

    private void checkPassword(String password) throws InvalidInputException {
        if (password == null || password.isBlank()
                || password.length() < MIN_PASSWORD_LENGTH) {
            throw new InvalidInputException("The password must have at least "
                    + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (password.length() > MAX_PASSWORD_LENGTH) {
            throw new InvalidInputException("The password can have at most "
                    + MAX_PASSWORD_LENGTH + " characters.");
        }
    }

    // ---------- Password hashing ----------

    /**
     * Turns a password into text that is safe to store:
     * iterations:salt:hash
     *
     * The salt is random and different for every account, so two people with
     * the same password get different hashes. The many iterations make each
     * guess slow for anyone who steals the file.
     */
    private String hashPassword(String password) {
        byte[] salt = new byte[SALT_BYTES];
        random.nextBytes(salt);
        byte[] hash = pbkdf2(password, salt, ITERATIONS);
        Base64.Encoder encoder = Base64.getEncoder();
        return ITERATIONS + ":" + encoder.encodeToString(salt)
                + ":" + encoder.encodeToString(hash);
    }

    /**
     * A hash cannot be turned back into a password. So we hash the typed
     * password with the stored salt and compare the two results.
     */
    private boolean passwordMatches(String password, String stored)
            throws DataStorageException {
        if (password == null || password.isEmpty()) {
            return false;
        }
        try {
            String[] parts = stored.split(":");
            int iterations = Integer.parseInt(parts[0]);
            byte[] salt = Base64.getDecoder().decode(parts[1]);
            byte[] expected = Base64.getDecoder().decode(parts[2]);
            byte[] actual = pbkdf2(password, salt, iterations);
            // Always compares every byte, so the time taken gives no hint.
            return MessageDigest.isEqual(expected, actual);
        } catch (RuntimeException e) {
            throw new DataStorageException("The stored password of this account is damaged.", e);
        }
    }

    private byte[] pbkdf2(String password, byte[] salt, int iterations) {
        try {
            PBEKeySpec settings =
                    new PBEKeySpec(password.toCharArray(), salt, iterations, HASH_BITS);
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(settings).getEncoded();
        } catch (GeneralSecurityException e) {
            // Every Java 21 installation has this algorithm.
            throw new IllegalStateException("Password hashing is not available.", e);
        }
    }
}
