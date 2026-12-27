package internbridge.model;

/**
 * Who may apply. Many Ethiopian "internships" require a finished degree,
 * so a second-year student needs to see this before opening the listing.
 */
public enum Audience {
    CURRENT_STUDENTS("Current students"),
    RECENT_GRADUATES("Recent graduates"),
    STUDENTS_AND_GRADUATES("Students and graduates"),
    NOT_STATED("Not stated");

    private final String label;

    Audience(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
