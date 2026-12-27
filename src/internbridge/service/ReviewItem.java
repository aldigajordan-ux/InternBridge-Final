package internbridge.service;

import internbridge.model.ModerationRecord;
import internbridge.model.RawAnnouncement;
import java.util.ArrayList;
import java.util.List;

/** One uncertain announcement, what was made from it, and why it waits. */
public class ReviewItem {
    private final RawAnnouncement announcement;
    private final List<ListingRecord> listings = new ArrayList<>();
    private final List<ModerationRecord> decisions = new ArrayList<>();
    private String payment;            // the sentence about money, or null
    private boolean demand;            // it really asks for money
    private String channel;            // that can be blocked, or null
    private boolean channelBlocked;

    ReviewItem(RawAnnouncement announcement) {
        this.announcement = announcement;
    }

    void add(ListingRecord listing) {
        listings.add(listing);
    }

    void addDecision(ModerationRecord decision) {
        decisions.add(decision);
    }

    void setPayment(String sentence, boolean demand) {
        this.payment = sentence;
        this.demand = demand;
    }

    void setChannel(String channel, boolean blocked) {
        this.channel = channel;
        this.channelBlocked = blocked;
    }

    public RawAnnouncement getAnnouncement() {
        return announcement;
    }

    public List<ListingRecord> getListings() {
        return new ArrayList<>(listings);
    }

    /** Decisions about the announcement itself, the newest first. */
    public List<ModerationRecord> getDecisions() {
        return new ArrayList<>(decisions);
    }

    /** The sentence that asks for money or names a fee, or null. */
    public String getPayment() {
        return payment;
    }

    public boolean isDemand() {
        return demand;
    }

    /** The program has hidden something until somebody looks. */
    public boolean isHeld() {
        for (ListingRecord each : listings) {
            if (each.getListing().isHeld()) {
                return true;
            }
        }
        return false;
    }

    public String getChannel() {
        return channel;
    }

    public boolean isChannelBlocked() {
        return channelBlocked;
    }
}
