package internbridge.service;

import internbridge.model.ModerationRecord;
import internbridge.model.Opportunity;

/** One decision, and the listing it was about if that still exists. */
public class HistoryItem {
    private final ModerationRecord decision;
    private final Opportunity listing;    // null for an announcement or a channel
    private final String kind;

    HistoryItem(ModerationRecord decision, Opportunity listing, String kind) {
        this.decision = decision;
        this.listing = listing;
        this.kind = kind;
    }

    public ModerationRecord getDecision() {
        return decision;
    }

    public Opportunity getListing() {
        return listing;
    }

    /** "Listing", "Announcement" or "Channel". */
    public String getKind() {
        return kind;
    }
}
