package internbridge.model;

/**
 * What kind of opportunity a listing is.
 *
 * "Remote" is not here on purpose. An internship can also be remote,
 * so that is recorded separately in WorkArrangement.
 */
public enum OpportunityType {
    INTERNSHIP("Internship"),
    GRADUATE_TRAINEE("Graduate trainee"),
    ENTRY_LEVEL("Entry-level job"),
    FREELANCE("Freelance"),
    SCHOLARSHIP("Scholarship"),
    TRAINING("Training program"),
    OTHER("Other opportunity");

    private final String label;

    OpportunityType(String label) {
        this.label = label;
    }

    /** The words shown to the student. */
    public String getLabel() {
        return label;
    }
}
