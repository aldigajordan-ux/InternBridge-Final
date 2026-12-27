package internbridge.service;

import java.util.ArrayList;
import java.util.List;

/**
 * The numbers of the administrator's dashboard. AdminService counts them in
 * the files each time. Every stored listing is in exactly one group, so the
 * groups together are always the total.
 */
public class AdminSummary {
    int stored;
    int active;
    int old;
    int over;
    int hidden;
    int held;
    int joined;
    int toReview;
    int payment;
    int failed;
    final List<ReviewItem> urgent = new ArrayList<>();
    final List<HistoryItem> decisions = new ArrayList<>();

    AdminSummary() {
        // Only AdminService makes one. The others can only read it.
    }

    public int getStored() {
        return stored;
    }

    /** What students and guests find in Discover without any filter. */
    public int getActive() {
        return active;
    }

    /** Telegram posts without a deadline that are more than a month old. */
    public int getOld() {
        return old;
    }

    /** Expired, or closed by the source. */
    public int getOver() {
        return over;
    }

    /** Hidden by an administrator. */
    public int getHidden() {
        return hidden;
    }

    /** Hidden by the program itself, until an administrator looks. */
    public int getHeld() {
        return held;
    }

    /** Copies that point to another listing. */
    public int getJoined() {
        return joined;
    }

    /** Announcements that are uncertain or failed. */
    public int getToReview() {
        return toReview;
    }

    /** Those of them that name a payment or were held back. */
    public int getPayment() {
        return payment;
    }

    public int getFailed() {
        return failed;
    }

    /** The first ones to look at: payment first. */
    public List<ReviewItem> getUrgent() {
        return new ArrayList<>(urgent);
    }

    public List<HistoryItem> getDecisions() {
        return new ArrayList<>(decisions);
    }
}
