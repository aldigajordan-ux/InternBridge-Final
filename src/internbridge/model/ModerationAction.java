package internbridge.model;

/** What an administrator can decide. */
public enum ModerationAction {
    HIDE("Hidden"),
    RESTORE("Restored"),
    APPROVE("Checked, looks fine"),
    DISMISS("Not an opportunity"),
    TRY_AGAIN("Processed again"),
    JOIN("Joined"),
    SEPARATE("Separated"),
    BLOCK_CHANNEL("Channel blocked"),
    UNBLOCK_CHANNEL("Channel allowed again");

    private final String label;

    ModerationAction(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
