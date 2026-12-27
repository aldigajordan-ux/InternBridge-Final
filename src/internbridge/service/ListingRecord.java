package internbridge.service;

import internbridge.model.ModerationRecord;
import internbridge.model.Opportunity;
import java.util.ArrayList;
import java.util.List;

/**
 * One listing with everything an administrator needs to decide: the main
 * listing if it is a copy, its own copies, and the decisions so far. It is
 * made for reading, like ActivityRecord, and is never stored.
 */
public class ListingRecord {
    private final Opportunity listing;
    private Opportunity main;       // null if it is no copy, or if the main one is gone
    private Opportunity twin;       // the program thinks it may be the same, or null
    private final List<Opportunity> copies = new ArrayList<>();
    private final List<ModerationRecord> decisions = new ArrayList<>();   // newest first

    ListingRecord(Opportunity listing) {
        this.listing = listing;
    }

    void setMain(Opportunity main) {
        this.main = main;
    }

    void setTwin(Opportunity twin) {
        this.twin = twin;
    }

    void addCopy(Opportunity copy) {
        copies.add(copy);
    }

    void addDecision(ModerationRecord decision) {
        decisions.add(decision);
    }

    public Opportunity getListing() {
        return listing;
    }

    public Opportunity getMain() {
        return main;
    }

    public Opportunity getTwin() {
        return twin;
    }

    public List<Opportunity> getCopies() {
        return new ArrayList<>(copies);
    }

    public List<ModerationRecord> getDecisions() {
        return new ArrayList<>(decisions);
    }
}
