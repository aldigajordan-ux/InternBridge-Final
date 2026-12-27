package internbridge.service;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.ModerationAction;
import internbridge.model.ModerationRecord;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.model.User;
import internbridge.storage.Repository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Collects what the administrator pages show. It only reads. The decisions
 * themselves are made by ModerationService, for the console and the window.
 *
 * Every method asks for the administrator first. A hidden button is no
 * protection: the rule must be where the data is.
 */
public class AdminService {
    private static final String SAME = "it may be the same as '";   // from the processor

    private final AccountService accounts;
    private final ModerationService moderation;
    private final Repository<Opportunity> opportunities;
    private final Repository<RawAnnouncement> announcements;
    private final SuspicionDetector detector = new SuspicionDetector();

    public AdminService(AccountService accounts, ModerationService moderation,
            Repository<Opportunity> opportunities, Repository<RawAnnouncement> announcements) {
        this.accounts = accounts;
        this.moderation = moderation;
        this.opportunities = opportunities;
        this.announcements = announcements;
    }

    // ---------- The dashboard ----------

    /** At most this many are in each short list. */
    public AdminSummary summarize(User administrator, LocalDate today, int most)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        AdminSummary summary = new AdminSummary();
        for (Opportunity each : opportunities.findAll()) {
            summary.stored++;
            if (each.isJoined()) {
                summary.joined++;
            } else if (each.isHeld()) {
                summary.held++;
            } else if (each.isHidden()) {
                summary.hidden++;
            } else if (each.isExpired(today)) {
                summary.over++;
            } else if (each.isOld(today)) {
                summary.old++;
            } else {
                summary.active++;
            }
        }
        for (ReviewItem each : findReviewItems(administrator)) {
            summary.toReview++;
            ReviewFilter kind = ReviewFilter.of(each);
            if (kind == ReviewFilter.PAYMENT) {
                summary.payment++;
            } else if (kind == ReviewFilter.FAILED) {
                summary.failed++;
            }
            if (summary.urgent.size() < most) {
                summary.urgent.add(each);
            }
        }
        List<HistoryItem> decisions = findHistory(administrator);
        for (int i = 0; i < decisions.size() && i < most; i++) {
            summary.decisions.add(decisions.get(i));
        }
        return summary;
    }

    // ---------- The review list ----------

    /** Those about money come first, then in the order of the console. */
    public List<ReviewItem> findReviewItems(User administrator)
            throws InvalidInputException, DataStorageException {
        List<RawAnnouncement> waiting = moderation.findToReview(administrator);
        List<Opportunity> all = opportunities.findAll();
        List<ModerationRecord> decisions = moderation.findHistory(administrator);
        List<ModerationRecord> blocks = moderation.findBlocks();
        List<ReviewItem> items = new ArrayList<>();
        int serious = 0;
        for (RawAnnouncement each : waiting) {
            ReviewItem item = makeItem(each, all, decisions, blocks);
            if (ReviewFilter.of(item) == ReviewFilter.PAYMENT) {
                items.add(serious, item);
                serious++;
            } else {
                items.add(item);
            }
        }
        return items;
    }

    private ReviewItem makeItem(RawAnnouncement announcement, List<Opportunity> all,
            List<ModerationRecord> decisions, List<ModerationRecord> blocks) {
        ReviewItem item = new ReviewItem(announcement);
        for (String id : announcement.getOpportunityIds()) {
            Opportunity listing = findIn(all, id);
            if (listing != null) {
                ListingRecord record = makeRecord(listing, all, decisions);
                record.setTwin(findTwin(announcement, listing, all));
                item.add(record);
            }
        }
        for (ModerationRecord each : decisions) {
            if (announcement.getId().equals(each.getTargetId())) {
                item.addDecision(each);
            }
        }
        String demand = detector.findDemand(announcement.getText());
        item.setPayment(demand != null ? demand
                : detector.findMention(announcement.getText()), demand != null);
        String channel = moderation.findChannel(announcement);
        boolean blocked = false;
        for (ModerationRecord each : blocks) {
            blocked = blocked || each.getTargetId().equals(channel);
        }
        item.setChannel(channel, blocked);
        return item;
    }

    /**
     * The processor writes "it may be the same as 'Title' (ID)". We read the
     * ID and offer to join them. Nothing is joined without a person.
     */
    private static Opportunity findTwin(RawAnnouncement announcement, Opportunity listing,
            List<Opportunity> all) {
        for (String problem : announcement.getProblems()) {
            int start = problem.lastIndexOf('(');
            if (problem.startsWith(listing.getTitle() + ": " + SAME) && problem.endsWith(")")) {
                Opportunity twin = findIn(all, problem.substring(start + 1,
                        problem.length() - 1));
                boolean free = twin != null && !twin.isJoined() && !twin.isHidden();
                if (free && !listing.isJoined() && !listing.isHidden()) {
                    return twin;
                }
            }
        }
        return null;
    }

    // ---------- Listings ----------

    /** Hidden listings and joined copies, the last hidden first. */
    public List<ListingRecord> findNotShown(User administrator)
            throws InvalidInputException, DataStorageException {
        List<ModerationRecord> decisions = moderation.findHistory(administrator);
        List<Opportunity> all = opportunities.findAll();
        List<ListingRecord> found = new ArrayList<>();
        for (Opportunity each : moderation.findNotShown(administrator)) {
            int place = 0;
            while (place < found.size() && !isLater(each, found.get(place).getListing())) {
                place++;
            }
            found.add(place, makeRecord(each, all, decisions));
        }
        return found;
    }

    /** A copy has no time, so it stands after the hidden ones. */
    private static boolean isLater(Opportunity first, Opportunity second) {
        if (!first.isHidden() || first.getHiddenOn() == null) {
            return false;
        }
        return second.getHiddenOn() == null || !second.isHidden()
                || first.getHiddenOn().isAfter(second.getHiddenOn());
    }

    /** One listing, also when it is hidden. */
    public ListingRecord findListing(User administrator, String id)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        List<Opportunity> all = opportunities.findAll();
        Opportunity listing = findIn(all, id);
        if (listing == null) {
            throw new InvalidInputException("This listing does not exist any more.");
        }
        return makeRecord(listing, all, moderation.findHistory(administrator));
    }

    private static ListingRecord makeRecord(Opportunity listing, List<Opportunity> all,
            List<ModerationRecord> decisions) {
        ListingRecord record = new ListingRecord(listing);
        if (listing.isJoined()) {
            record.setMain(findIn(all, listing.getJoinedTo()));
        }
        for (Opportunity each : all) {
            if (listing.getId().equals(each.getJoinedTo())) {
                record.addCopy(each);
            }
        }
        for (ModerationRecord each : decisions) {
            if (listing.getId().equals(each.getTargetId())) {
                record.addDecision(each);
            }
        }
        return record;
    }

    /** Other listings with these words, for joining. The same as in the console. */
    public List<Opportunity> findOthers(User administrator, String listingId, String words,
            int most) throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        if (words == null || words.isBlank()) {
            throw new InvalidInputException("Please type some words from the title.");
        }
        SearchCriteria criteria = new SearchCriteria();
        criteria.setWords(words);
        criteria.setDatesShown(true, true);
        List<Opportunity> found = new ArrayList<>();
        for (Opportunity each : new SearchService(opportunities).search(criteria)) {
            if (!each.getId().equals(listingId) && found.size() < most) {
                found.add(each);
            }
        }
        if (found.isEmpty()) {
            throw new InvalidInputException("No other listing has these words.");
        }
        return found;
    }

    // ---------- The history ----------

    /** All decisions, the newest first. */
    public List<HistoryItem> findHistory(User administrator)
            throws InvalidInputException, DataStorageException {
        List<Opportunity> all = opportunities.findAll();
        List<ModerationRecord> decisions = moderation.findHistory(administrator);
        List<RawAnnouncement> posts = announcements.findAll();
        List<HistoryItem> items = new ArrayList<>();
        for (ModerationRecord each : decisions) {
            Opportunity listing = findIn(all, each.getTargetId());
            items.add(new HistoryItem(each, listing, kindOf(each, listing, posts)));
        }
        return items;
    }

    private static String kindOf(ModerationRecord decision, Opportunity listing,
            List<RawAnnouncement> posts) {
        ModerationAction action = decision.getAction();
        if (action == ModerationAction.BLOCK_CHANNEL
                || action == ModerationAction.UNBLOCK_CHANNEL) {
            return "Channel";
        }
        if (listing != null || action == ModerationAction.JOIN
                || action == ModerationAction.SEPARATE || action == ModerationAction.RESTORE) {
            return "Listing";
        }
        for (RawAnnouncement each : posts) {
            if (each.getId().equals(decision.getTargetId())) {
                return "Announcement";
            }
        }
        return "Listing or announcement that is gone";
    }

    /** The channels that nobody may forward from at the moment. */
    public List<ModerationRecord> findBlocks(User administrator)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        return moderation.findBlocks();
    }

    private static Opportunity findIn(List<Opportunity> all, String id) {
        for (Opportunity each : all) {
            if (each.getId().equals(id)) {
                return each;
            }
        }
        return null;
    }
}
