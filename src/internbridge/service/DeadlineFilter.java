package internbridge.service;

import internbridge.model.Opportunity;
import java.time.LocalDate;

/** The choices of the deadline filter. No filter at all is null. */
public enum DeadlineFilter {
    NEXT_7_DAYS("In the next 7 days"),
    NEXT_30_DAYS("In the next 30 days"),
    STATED("Any stated deadline"),
    NOT_STATED("Not stated or not clear");

    private final String label;

    DeadlineFilter(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** The deadline day itself still counts. A missing one is never guessed. */
    public boolean fits(Opportunity listing, LocalDate today) {
        LocalDate deadline = listing.getDeadline();
        switch (this) {
            case NOT_STATED:
                return deadline == null;
            case STATED:
                return deadline != null;
            default:
                int days = (this == NEXT_7_DAYS) ? 7 : 30;
                return deadline != null && !deadline.isBefore(today)
                        && !deadline.isAfter(today.plusDays(days));
        }
    }
}
