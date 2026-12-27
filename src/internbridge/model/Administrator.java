package internbridge.model;

/** A secondary user who checks listings. Owns no student data. */
public class Administrator extends User {

    /** Used only by Gson. */
    private Administrator() {
    }

    public Administrator(String id, String fullName, String email, String passwordHash) {
        super(id, fullName, email, passwordHash);
    }

    @Override
    public boolean canAdminister() {
        return true;
    }
}
