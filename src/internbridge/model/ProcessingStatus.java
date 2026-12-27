package internbridge.model;

/** How far an announcement has come. None of these ever deletes it. */
public enum ProcessingStatus {
    RECEIVED("Received, waiting"),
    PROCESSED("Processed"),
    NEEDS_REVIEW("Processed, but something is uncertain"),
    FAILED("Failed");

    private final String label;

    ProcessingStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
