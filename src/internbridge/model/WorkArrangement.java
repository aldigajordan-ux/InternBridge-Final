package internbridge.model;

/** Where the work is done. */
public enum WorkArrangement {
    ON_SITE("On-site"),
    REMOTE("Remote"),
    HYBRID("Hybrid"),
    NOT_STATED("Not stated");

    private final String label;

    WorkArrangement(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
