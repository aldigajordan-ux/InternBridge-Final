package internbridge.model;

/** Why a notice exists. */
public enum NotificationType {
    DEADLINE_SOON("Deadline soon"),
    EXPIRED("Expired"),
    HIDDEN("Warning"),
    RESTORED("Visible again"),
    NEW_LISTINGS("New for you"),
    SYSTEM("System notice");

    private final String label;

    NotificationType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
