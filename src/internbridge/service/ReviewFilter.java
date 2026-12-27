package internbridge.service;

import internbridge.model.ProcessingStatus;

/** The choices above the review list. No filter at all is null. */
public enum ReviewFilter {
    PAYMENT("Payment or suspicious"),
    TWIN("Possible duplicates"),
    FAILED("Processing failed"),
    OTHER("Other uncertain ones");

    private final String label;

    ReviewFilter(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** Each item belongs to exactly one choice, the most serious one. */
    public static ReviewFilter of(ReviewItem item) {
        if (item.getPayment() != null || item.isHeld()) {
            return PAYMENT;
        }
        if (item.getAnnouncement().getStatus() == ProcessingStatus.FAILED) {
            return FAILED;
        }
        for (ListingRecord each : item.getListings()) {
            if (each.getTwin() != null) {
                return TWIN;
            }
        }
        return OTHER;
    }
}
