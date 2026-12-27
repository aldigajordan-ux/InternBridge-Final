package internbridge.model;

/**
 * What every account has in common.
 *
 * The class is abstract because nobody is "just a user": each account is
 * a Student or an Administrator. The shared data and code are written
 * once here, and each subclass answers canAdminister() in its own way.
 */
public abstract class User implements Identifiable {
    private String id;
    private String fullName;
    private String email;
    private String passwordHash;   // never the real password (Stage 2)

    /** Used only by Gson, through the subclasses. */
    protected User() {
    }

    protected User(String id, String fullName, String email, String passwordHash) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("A user needs an ID.");
        }
        this.id = id;
        setFullName(fullName);
        this.email = normalizeEmail(email);
        this.passwordHash = passwordHash;
    }

    /** May this user review listings and see collection problems? */
    public abstract boolean canAdminister();

    /** "Sara@Example.com " and "sara@example.com" are the same address. */
    public static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("A user needs an email.");
        }
        return email.trim().toLowerCase();
    }

    @Override
    public String getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("A user needs a name.");
        }
        this.fullName = fullName.trim();
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** The hash is left out on purpose, so it is never printed. */
    @Override
    public String toString() {
        return fullName + " (" + email + ")";
    }
}
