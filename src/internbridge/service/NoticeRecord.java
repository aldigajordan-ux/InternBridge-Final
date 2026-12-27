package internbridge.service;

import internbridge.model.Notification;
import internbridge.model.Opportunity;
import java.util.ArrayList;
import java.util.List;

/**
 * One notice together with what it is about, ready to be shown.
 *
 * The file keeps only IDs. This object is made for reading, like
 * ActivityRecord, and is never stored.
 */
public class NoticeRecord {
    private final Notification notice;
    private final List<Opportunity> listings = new ArrayList<>();   // that still exist
    private String savedId;         // the ID in the saved item, or null
    private String applicationId;   // the ID in the application, or null

    NoticeRecord(Notification notice) {
        this.notice = notice;
    }

    /** One for a normal notice, many for a summary, none for a message. */
    List<String> getListingIds() {
        List<String> ids = notice.getIncludedIds();
        if (notice.getOpportunityId() != null) {
            ids.add(0, notice.getOpportunityId());
        }
        return ids;
    }

    /** Only the service calls this. A listing that is gone is null in found. */
    void connect(List<Opportunity> found, List<ActivityRecord> saved,
            List<ActivityRecord> applied) {
        for (Opportunity each : found) {
            if (each != null && !listings.contains(each)) {
                listings.add(each);
            }
        }
        if (notice.getOpportunityId() != null) {
            savedId = findId(saved);
            applicationId = findId(applied);
        }
    }

    /** The record may belong to a copy that was joined, with another ID. */
    private String findId(List<ActivityRecord> records) {
        for (ActivityRecord each : records) {
            boolean sameListing = each.getListing() != null && !listings.isEmpty()
                    && each.getListing().getId().equals(listings.get(0).getId());
            if (sameListing || each.getOpportunityId().equals(notice.getOpportunityId())) {
                return each.getOpportunityId();
            }
        }
        return null;
    }

    public Notification getNotice() {
        return notice;
    }

    public List<Opportunity> getListings() {
        return new ArrayList<>(listings);
    }

    public String getSavedId() {
        return savedId;
    }

    public String getApplicationId() {
        return applicationId;
    }
}
