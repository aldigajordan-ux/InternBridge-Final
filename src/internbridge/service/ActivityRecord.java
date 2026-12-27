package internbridge.service;

import internbridge.model.Application;
import internbridge.model.Opportunity;
import internbridge.model.SavedOpportunity;

/**
 * One record of a student together with its listing, ready to be shown.
 *
 * The files keep them apart: a record knows only the ID of its listing.
 * This object is made for reading and is never stored.
 */
public class ActivityRecord {
    private final String opportunityId;      // as it stands in the record
    private final Opportunity listing;       // null when it is gone
    private final Application application;   // null for a saved listing
    private SavedOpportunity saved;          // null when it is not saved

    ActivityRecord(SavedOpportunity saved, Opportunity listing) {
        this.opportunityId = saved.getOpportunityId();
        this.listing = listing;
        this.application = null;
        this.saved = saved;
    }

    ActivityRecord(Application application, Opportunity listing) {
        this.opportunityId = application.getOpportunityId();
        this.listing = listing;
        this.application = application;
    }

    public String getOpportunityId() {
        return opportunityId;
    }

    public Opportunity getListing() {
        return listing;
    }

    public Application getApplication() {
        return application;
    }

    public SavedOpportunity getSaved() {
        return saved;
    }

    void setSaved(SavedOpportunity saved) {   // only the service connects them
        this.saved = saved;
    }
}
