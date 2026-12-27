package internbridge.model;

import java.util.ArrayList;
import java.util.List;

/**
 * The stages of an application, written in the order they happen.
 *
 * SAVED is not a status. Saving a listing and applying for it are
 * different actions, so saving has its own class, SavedOpportunity.
 */
public enum ApplicationStatus {
    APPLIED("Applied"),
    UNDER_REVIEW("Under review"),
    INTERVIEW("Interview"),
    ACCEPTED("Accepted"),
    REJECTED("Rejected"),
    WITHDRAWN("Withdrawn");

    private final String label;

    ApplicationStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** After a final status, the application cannot change any more. */
    public boolean isFinal() {
        return this == ACCEPTED || this == REJECTED || this == WITHDRAWN;
    }

    /** The statuses that may follow this one. Empty after a final status. */
    public List<ApplicationStatus> findNext() {
        List<ApplicationStatus> next = new ArrayList<>();
        for (ApplicationStatus each : values()) {
            if (canChangeTo(each)) {
                next.add(each);
            }
        }
        return next;
    }

    /**
     * Statuses only move forward. ordinal() is the position of a constant
     * in the list above: APPLIED is 0, UNDER_REVIEW is 1, and so on.
     */
    public boolean canChangeTo(ApplicationStatus next) {
        if (next == null || isFinal()) {
            return false;
        }
        return next.ordinal() > this.ordinal();
    }
}
