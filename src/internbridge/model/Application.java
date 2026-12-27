package internbridge.model;

import internbridge.exception.InvalidInputException;
import java.time.LocalDate;

/**
 * A student's record of an application made outside InternBridge.
 *
 * It exists only because the student said "I applied". Opening a link
 * never creates one. The status is private and has no setter. It changes
 * through changeStatus (the normal next step) or correctStatus (fixing a
 * mistake). The ID, the notes and the application date always stay.
 */
public class Application implements Identifiable {
    private String id;
    private String studentId;
    private String opportunityId;
    private ApplicationStatus status = ApplicationStatus.APPLIED;
    private String notes = "";
    private String appliedOn;
    private String updatedOn;

    /** Used only by Gson. */
    private Application() {
    }

    public Application(String studentId, String opportunityId, LocalDate appliedOn) {
        this.id = makeId(studentId, opportunityId);
        this.studentId = studentId;
        this.opportunityId = opportunityId;
        this.appliedOn = appliedOn.toString();
        this.updatedOn = this.appliedOn;
    }

    /** One student has at most one application for one opportunity. */
    public static String makeId(String studentId, String opportunityId) {
        return studentId + "_" + opportunityId;
    }

    public void changeStatus(ApplicationStatus next, LocalDate day)
            throws InvalidInputException {
        if (next == null) {
            throw new InvalidInputException("Please choose a status.");
        }
        if (!status.canChangeTo(next)) {
            throw new InvalidInputException("An application cannot go from "
                    + status.getLabel() + " to " + next.getLabel() + ".");
        }
        this.status = next;
        this.updatedOn = day.toString();
    }

    /**
     * Repairs a wrongly chosen status, in any direction. This is a separate
     * method so that a step backwards never happens by accident: the screen
     * calls it only after the student has confirmed.
     */
    public void correctStatus(ApplicationStatus right, LocalDate day)
            throws InvalidInputException {
        if (right == null) {
            throw new InvalidInputException("Please choose a status.");
        }
        if (right == status) {
            throw new InvalidInputException("The status is already "
                    + right.getLabel() + ".");
        }
        this.status = right;
        this.updatedOn = day.toString();
    }

    @Override
    public String getId() {
        return id;
    }

    public String getStudentId() {
        return studentId;
    }

    public String getOpportunityId() {
        return opportunityId;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = (notes == null) ? "" : notes.trim();
    }

    public LocalDate getAppliedOn() {
        return LocalDate.parse(appliedOn);
    }

    public LocalDate getUpdatedOn() {
        return LocalDate.parse(updatedOn);
    }
}
