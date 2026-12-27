package internbridge.service;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.ModerationAction;
import internbridge.model.ModerationRecord;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.model.SourceState;
import internbridge.model.User;
import internbridge.source.StudentInboxSource;
import internbridge.storage.DataLock;
import internbridge.storage.Repository;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * The decisions of administrators about listings.
 *
 * Every decision follows the same four steps, see begin():
 * 1. check that it is an administrator and that there is a reason,
 * 2. take the lock, so that no collection is running,
 * 3. read the listing again and write the decision into the history,
 * 4. change the listing.
 * Nothing is ever deleted, and the records of students are never touched.
 */
public class ModerationService {
    private static final int MAX_REASON_LENGTH = 300;

    private final AccountService accounts;
    private final Repository<Opportunity> opportunities;
    private final Repository<RawAnnouncement> announcements;
    private final Repository<ModerationRecord> history;
    private final Repository<SourceState> states;
    private final Path lockFile;

    public ModerationService(AccountService accounts,
            Repository<Opportunity> opportunities, Repository<RawAnnouncement> announcements,
            Repository<ModerationRecord> history, Repository<SourceState> states,
            Path lockFile) {
        this.accounts = accounts;
        this.opportunities = opportunities;
        this.announcements = announcements;
        this.history = history;
        this.states = states;
        this.lockFile = lockFile;
    }

    // ---------- What every decision needs ----------

    /** The caller gives the lock back by using try with resources. */
    private DataLock begin(User administrator, String reason)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        if (reason == null || reason.isBlank()) {
            throw new InvalidInputException("Please give a reason. Nothing was changed.");
        }
        if (reason.trim().length() > MAX_REASON_LENGTH) {
            throw new InvalidInputException("The reason is too long (maximum "
                    + MAX_REASON_LENGTH + " characters). Nothing was changed.");
        }
        DataLock lock = DataLock.tryToGet(lockFile);
        if (lock == null) {
            throw new InvalidInputException("A collection or another administrator is working. "
                    + "Nothing was changed. Please try again in a minute.");
        }
        return lock;
    }

    /**
     * The history is written before the change. If the computer stops in
     * between, there is a record too many. The other way round, there would
     * be a change that nobody can explain.
     */
    private void writeHistory(User administrator, ModerationAction action, String targetId,
            String title, String reason) throws DataStorageException {
        history.save(new ModerationRecord(administrator, action, targetId, title,
                reason.trim(), LocalDateTime.now()));
    }

    private Opportunity getListing(String id)
            throws InvalidInputException, DataStorageException {
        Opportunity listing = opportunities.findById(id);
        if (listing == null) {
            throw new InvalidInputException("This listing does not exist any more.");
        }
        return listing;
    }

    private RawAnnouncement getAnnouncement(String id)
            throws InvalidInputException, DataStorageException {
        RawAnnouncement announcement = announcements.findById(id);
        if (announcement == null) {
            throw new InvalidInputException("This announcement does not exist any more.");
        }
        return announcement;
    }

    // ---------- One listing ----------

    /** Students do not find it any more. Their own records stay. */
    public void hide(User administrator, String opportunityId, String reason)
            throws InvalidInputException, DataStorageException {
        try (DataLock lock = begin(administrator, reason)) {
            Opportunity listing = getListing(opportunityId);
            if (listing.isJoined()) {
                throw new InvalidInputException("This listing is a joined copy. Hide the main "
                        + "listing, or separate them first.");
            }
            if (listing.isHidden() && !listing.isHeld()) {
                throw new InvalidInputException("This listing is already hidden.");
            }
            writeHistory(administrator, ModerationAction.HIDE, opportunityId,
                    listing.getTitle(), reason);
            listing.hide(reason.trim(), LocalDateTime.now());
            opportunities.save(listing);
        }
    }

    public void restore(User administrator, String opportunityId, String reason)
            throws InvalidInputException, DataStorageException {
        try (DataLock lock = begin(administrator, reason)) {
            Opportunity listing = getListing(opportunityId);
            if (!listing.isHidden()) {
                throw new InvalidInputException("This listing is not hidden.");
            }
            restore(administrator, listing, reason);
        }
    }

    private void restore(User administrator, Opportunity listing, String reason)
            throws DataStorageException {
        writeHistory(administrator, ModerationAction.RESTORE, listing.getId(),
                listing.getTitle(), reason.trim() + " (it was hidden because: "
                + listing.getHiddenReason() + ")");
        listing.restore(LocalDateTime.now());
        opportunities.save(listing);
    }

    // ---------- Copies of the same opportunity ----------

    /**
     * From now on, only the main listing is shown. The copy stays stored with
     * all its details, and it only gets the ID of the main listing. Saved
     * lists and applications are not touched: they are read through the copy.
     */
    public void join(User administrator, String copyId, String mainId, String reason)
            throws InvalidInputException, DataStorageException {
        try (DataLock lock = begin(administrator, reason)) {
            Opportunity copy = getListing(copyId);
            Opportunity main = getListing(mainId);
            if (copyId.equals(mainId)) {
                throw new InvalidInputException("A listing cannot be joined to itself.");
            }
            if (copy.isJoined() || main.isJoined()) {
                // This also makes a circle impossible: A to B and B to A.
                throw new InvalidInputException("One of them is already joined to another "
                        + "listing. Separate it first.");
            }
            if (copy.isHidden() || main.isHidden()) {
                throw new InvalidInputException("One of them is hidden. Restore it first.");
            }
            writeHistory(administrator, ModerationAction.JOIN, copyId, copy.getTitle(),
                    reason.trim() + " (joined to '" + main + "', " + mainId + ")");
            copy.joinTo(mainId);
            opportunities.save(copy);
        }
    }

    public void separate(User administrator, String copyId, String reason)
            throws InvalidInputException, DataStorageException {
        try (DataLock lock = begin(administrator, reason)) {
            Opportunity copy = getListing(copyId);
            if (!copy.isJoined()) {
                throw new InvalidInputException("This listing is not joined to another one.");
            }
            writeHistory(administrator, ModerationAction.SEPARATE, copyId, copy.getTitle(),
                    reason.trim() + " (it was joined to " + copy.getJoinedTo() + ")");
            copy.separate();
            opportunities.save(copy);
        }
    }

    // ---------- Announcements that need a look ----------

    /** Uncertain and failed announcements that nobody has checked yet. */
    public List<RawAnnouncement> findToReview(User administrator)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        List<RawAnnouncement> found = new ArrayList<>();
        for (RawAnnouncement each : announcements.findAll()) {
            if (each.needsAttention()) {
                found.add(each);
            }
        }
        return found;
    }

    public List<Opportunity> findListingsOf(User administrator, RawAnnouncement announcement)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        List<Opportunity> found = new ArrayList<>();
        for (String id : announcement.getOpportunityIds()) {
            Opportunity listing = opportunities.findById(id);
            if (listing != null) {
                found.add(listing);
            }
        }
        return found;
    }

    /**
     * The note "nobody has checked these details yet" disappears. A listing
     * that the program held back is shown. One that an administrator has
     * hidden stays hidden, because that was a decision.
     */
    public void approve(User administrator, String announcementId, String reason)
            throws InvalidInputException, DataStorageException {
        try (DataLock lock = begin(administrator, reason)) {
            RawAnnouncement announcement = getAnnouncement(announcementId);
            List<Opportunity> listings = findListingsOf(administrator, announcement);
            if (listings.isEmpty()) {
                throw new InvalidInputException("There is no listing to approve. "
                        + "Try it again, or say that it is not an opportunity.");
            }
            writeHistory(administrator, ModerationAction.APPROVE, announcementId,
                    announcement.getFirstLine(), reason);
            for (Opportunity listing : listings) {
                listing.setNeedsReview(false);
                if (listing.isHeld()) {
                    restore(administrator, listing, reason);
                }
                opportunities.save(listing);
            }
            closeReview(announcement);
        }
    }

    /** Hides every listing that was made from this announcement. */
    public void hideAll(User administrator, String announcementId, String reason)
            throws InvalidInputException, DataStorageException {
        hideListings(administrator, announcementId, ModerationAction.HIDE, reason);
    }

    /** For a greeting or an advert. If a listing was made, it is hidden. */
    public void dismiss(User administrator, String announcementId, String reason)
            throws InvalidInputException, DataStorageException {
        hideListings(administrator, announcementId, ModerationAction.DISMISS, reason);
    }

    /** One record for the announcement, and one for each hidden listing. */
    private void hideListings(User administrator, String announcementId,
            ModerationAction action, String reason)
            throws InvalidInputException, DataStorageException {
        try (DataLock lock = begin(administrator, reason)) {
            RawAnnouncement announcement = getAnnouncement(announcementId);
            writeHistory(administrator, action, announcementId,
                    announcement.getFirstLine(), reason);
            for (Opportunity listing : findListingsOf(administrator, announcement)) {
                if (!listing.isJoined() && (!listing.isHidden() || listing.isHeld())) {
                    writeHistory(administrator, action, listing.getId(),
                            listing.getTitle(), reason);
                    listing.hide(reason.trim(), LocalDateTime.now());
                    opportunities.save(listing);
                }
            }
            closeReview(announcement);
        }
    }

    private void closeReview(RawAnnouncement announcement) throws DataStorageException {
        announcement.markAsReviewed();
        announcements.save(announcement);
    }

    /** For example after the program was improved. Returns the new result. */
    public RawAnnouncement tryAgain(User administrator, String announcementId, String reason)
            throws InvalidInputException, DataStorageException {
        try (DataLock lock = begin(administrator, reason)) {
            RawAnnouncement announcement = getAnnouncement(announcementId);
            writeHistory(administrator, ModerationAction.TRY_AGAIN, announcementId,
                    announcement.getFirstLine(), reason);
            announcement.tryAgain();
            announcements.save(announcement);
            new OpportunityProcessor(announcements, opportunities).processWaiting();
            return getAnnouncement(announcementId);
        }
    }

    // ---------- Channels that nobody may forward from ----------

    /**
     * The number of the channel from which a student forwarded a post, or
     * null. Its ID looks like "Telegram inbox#-1001234/77". The channels of
     * partners are not blocked here: they are removed from their list.
     */
    public String findChannel(RawAnnouncement announcement) {
        String start = RawAnnouncement.makeId(StudentInboxSource.NAME, "-");
        int slash = announcement.getId().lastIndexOf('/');
        if (!announcement.getId().startsWith(start) || slash == -1) {
            return null;
        }
        return announcement.getId().substring(start.length() - 1, slash);
    }

    public void blockChannel(User administrator, String announcementId, String reason)
            throws InvalidInputException, DataStorageException {
        try (DataLock lock = begin(administrator, reason)) {
            RawAnnouncement announcement = getAnnouncement(announcementId);
            String channel = findChannel(announcement);
            if (channel == null) {
                throw new InvalidInputException("Only a channel from which a student "
                        + "forwarded a post can be blocked.");
            }
            if (findBlock(channel) != null) {
                throw new InvalidInputException("This channel is already blocked.");
            }
            writeHistory(administrator, ModerationAction.BLOCK_CHANNEL, channel,
                    announcement.getShownSource(), reason);
        }
    }

    public void unblockChannel(User administrator, String channel, String reason)
            throws InvalidInputException, DataStorageException {
        try (DataLock lock = begin(administrator, reason)) {
            ModerationRecord block = findBlock(channel);
            if (block == null) {
                throw new InvalidInputException("This channel is not blocked.");
            }
            writeHistory(administrator, ModerationAction.UNBLOCK_CHANNEL, channel,
                    block.getTargetTitle(), reason);
        }
    }

    private ModerationRecord findBlock(String channel) throws DataStorageException {
        for (ModerationRecord each : findBlocks()) {
            if (each.getTargetId().equals(channel)) {
                return each;
            }
        }
        return null;
    }

    /**
     * The blocks that count now. There is no second list that could be
     * different from the history: we simply go through the history again.
     * The collection needs this too, so no administrator is asked for.
     */
    public List<ModerationRecord> findBlocks() throws DataStorageException {
        List<ModerationRecord> blocks = new ArrayList<>();
        for (ModerationRecord each : history.findAll()) {
            checkNotDamaged(each);
            if (each.getAction() == ModerationAction.BLOCK_CHANNEL) {
                blocks.add(each);
            } else if (each.getAction() == ModerationAction.UNBLOCK_CHANNEL) {
                for (int i = blocks.size() - 1; i >= 0; i--) {
                    if (blocks.get(i).getTargetId().equals(each.getTargetId())) {
                        blocks.remove(i);
                    }
                }
            }
        }
        return blocks;
    }

    // ---------- Lists for the screens ----------

    /** Everything that exists but is not shown: hidden ones and copies. */
    public List<Opportunity> findNotShown(User administrator)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        List<Opportunity> found = new ArrayList<>();
        for (Opportunity each : opportunities.findAll()) {
            if (each.isHidden() || each.isJoined()) {
                found.add(each);
            }
        }
        return found;
    }

    public List<SourceState> findSources(User administrator)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        return new CollectionService(announcements, opportunities, states).findStates();
    }

    /** All decisions, newest first. */
    public List<ModerationRecord> findHistory(User administrator)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        List<ModerationRecord> found = new ArrayList<>();
        for (ModerationRecord each : history.findAll()) {
            checkNotDamaged(each);
            found.add(0, each);   // the file is oldest first
        }
        return found;
    }

    /** Overloaded: only the decisions about one listing. */
    public List<ModerationRecord> findHistory(User administrator, String targetId)
            throws InvalidInputException, DataStorageException {
        List<ModerationRecord> found = new ArrayList<>();
        for (ModerationRecord each : findHistory(administrator)) {
            if (targetId.equals(each.getTargetId())) {
                found.add(each);
            }
        }
        return found;
    }

    private void checkNotDamaged(ModerationRecord record) throws DataStorageException {
        try {
            record.getDecidedOn();
            record.getAction().getLabel();
        } catch (RuntimeException e) {
            throw new DataStorageException("The decision '" + record.getId()
                    + "' is damaged. The file was left unchanged.", e);
        }
    }
}
