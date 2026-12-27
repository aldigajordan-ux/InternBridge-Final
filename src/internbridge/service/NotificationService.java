package internbridge.service;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Application;
import internbridge.model.Notification;
import internbridge.model.NotificationType;
import internbridge.model.Opportunity;
import internbridge.model.SavedOpportunity;
import internbridge.model.Student;
import internbridge.model.User;
import internbridge.storage.Repository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/**
 * Creates notices and shows them to the right student.
 *
 * Nothing runs in the background. The program calls checkDeadlines when a
 * student logs in and when the notices screen is opened.
 */
public class NotificationService {
    public static final int DAYS_BEFORE_DEADLINE = 7;
    /** Only the console has these keys, so the window leaves this out. */
    public static final String CONSOLE_HINT = " To see all that match, choose 1 and then M.";
    private static final int MAX_TEXT_LENGTH = 300;
    private static final int MOST_NAMED = 5;

    private final Repository<Notification> notifications;
    private final StudentActivityService activity;
    private final AccountService accounts;

    public NotificationService(Repository<Notification> notifications,
            StudentActivityService activity, AccountService accounts) {
        this.notifications = notifications;
        this.activity = activity;
        this.accounts = accounts;
    }

    // ---------- All checks together ----------

    /**
     * For the window: the same checks in the same order as in the console.
     *
     * "synchronized" means: one at a time. The window can start this twice
     * at almost the same moment. Without it, both would find the same new
     * listings and announce them twice.
     */
    public synchronized void checkAll(Student student)
            throws InvalidInputException, DataStorageException {
        checkDeadlines(student);
        checkHiddenListings(student);
        checkNewListings(student);
    }

    // ---------- Deadline notices ----------

    public void checkDeadlines(Student student)
            throws InvalidInputException, DataStorageException {
        checkDeadlines(student, LocalDate.now());
    }

    /**
     * Looks at every saved listing and creates the notices that are missing.
     * Overloaded with a date, so tests can pretend that time has passed.
     */
    public void checkDeadlines(Student student, LocalDate today)
            throws InvalidInputException, DataStorageException {
        List<SavedOpportunity> saved = activity.findSaved(student);
        List<String> ids = new ArrayList<>();
        for (SavedOpportunity each : saved) {
            ids.add(each.getOpportunityId());
        }
        List<String> applied = findAppliedIds(student);
        List<Opportunity> listings = activity.findListings(ids);   // same order
        List<Notification> own = findNotices(student);
        List<Notification> created = new ArrayList<>();
        for (int i = 0; i < saved.size(); i++) {
            Opportunity listing = listings.get(i);
            if (listing == null || listing.isHidden() || applied.contains(listing.getId())) {
                continue;   // gone, hidden, or the student has already applied
            }
            Notification notice = makeNotice(student, saved.get(i), listing, today);
            if (notice != null && !containsId(own, notice.getId())) {
                created.add(notice);
            }
        }
        if (!created.isEmpty()) {
            notifications.saveAll(created);
        }
    }

    /** The IDs of the listings that are shown, also for joined copies. */
    private List<String> findAppliedIds(Student student)
            throws InvalidInputException, DataStorageException {
        List<String> recorded = new ArrayList<>();
        for (Application each : activity.findApplications(student)) {
            recorded.add(each.getOpportunityId());
        }
        return activity.idsOf(activity.findListings(recorded));
    }

    /** Returns null when there is nothing to say about this listing today. */
    private Notification makeNotice(Student student, SavedOpportunity saved,
            Opportunity listing, LocalDate today) throws DataStorageException {
        LocalDate deadline;
        try {
            deadline = listing.getDeadline();
            listing.getClosedOn();
        } catch (RuntimeException e) {
            throw new DataStorageException("The listing '" + listing.getId()
                    + "' is damaged in the data file.", e);
        }
        NotificationType type;
        String text;
        if (listing.getClosedOn() != null) {
            if (listing.getClosedOn().isBefore(saved.getSavedOn())) {
                return null;   // it was already closed when it was saved
            }
            deadline = listing.getClosedOn();   // the day that belongs in the ID
            type = NotificationType.EXPIRED;
            text = "'" + listing.getTitle() + "' is not offered by its source any more, since "
                    + deadline + ".";
        } else if (deadline == null) {
            return null;
        } else if (listing.isExpired(today)) {
            if (deadline.isBefore(saved.getSavedOn())) {
                return null;   // it was already expired when it was saved
            }
            type = NotificationType.EXPIRED;
            text = "'" + listing.getTitle() + "' closed on " + deadline
                    + " while it was in your saved list.";
        } else if (!deadline.isAfter(today.plusDays(DAYS_BEFORE_DEADLINE))) {
            type = NotificationType.DEADLINE_SOON;
            text = "'" + listing.getTitle() + "' closes on " + deadline
                    + ". You saved it but have not recorded an application.";
        } else {
            return null;
        }
        // The ID is built from what the notice is about. Checking again gives
        // the same ID, so the same notice is never created twice. A new
        // deadline gives a new ID, because that really is news.
        String id = student.getId() + "_" + type + "_" + listing.getId() + "_" + deadline;
        return new Notification(id, student.getId(), type, listing.getId(), text, today);
    }

    // ---------- New listings for the profile ----------

    /**
     * Creates one summary, not a notice for each listing. The summary keeps
     * the ID of every listing that it is about. So the notices themselves are
     * the record of what a student was already told, and each listing is
     * announced to a student only once.
     */
    public void checkNewListings(Student student)
            throws InvalidInputException, DataStorageException {
        List<String> told = new ArrayList<>();
        for (Notification each : findNotices(student)) {
            told.addAll(each.getIncludedIds());
        }
        // The main listing of a copy that we have announced is not new either.
        told.addAll(activity.idsOf(activity.findListings(told)));
        HashSet<String> toldIds = new HashSet<>(told);
        List<Opportunity> fresh = new ArrayList<>();
        for (Opportunity each : activity.findNewMatches(student)) {
            if (!toldIds.contains(each.getId())) {
                fresh.add(each);
            }
        }
        if (fresh.isEmpty()) {
            return;
        }
        String id = student.getId() + "_" + NotificationType.NEW_LISTINGS + "_"
                + UUID.randomUUID();
        Notification summary = new Notification(id, student.getId(),
                NotificationType.NEW_LISTINGS, null, makeSummary(fresh), LocalDate.now());
        summary.setIncludedIds(activity.idsOf(fresh));
        notifications.save(summary);
    }

    private String makeSummary(List<Opportunity> fresh) {
        String text = fresh.size() + (fresh.size() == 1
                ? " listing matches your profile: " : " listings match your profile: ");
        for (int i = 0; i < fresh.size() && i < MOST_NAMED; i++) {
            text += (i == 0 ? "" : "; ") + fresh.get(i);
        }
        if (fresh.size() > MOST_NAMED) {
            text += "; and " + (fresh.size() - MOST_NAMED) + " more";
        }
        return text + "." + CONSOLE_HINT;
    }

    // ---------- Notices about hidden listings ----------

    /**
     * Tells a student when a listing that they saved or applied for was
     * hidden, and when it is back. Each time is told only once, because the
     * time is a part of the ID.
     */
    public void checkHiddenListings(Student student)
            throws InvalidInputException, DataStorageException {
        List<String> ids = new ArrayList<>();
        for (SavedOpportunity each : activity.findSaved(student)) {
            ids.add(each.getOpportunityId());
        }
        for (Application each : activity.findApplications(student)) {
            if (!ids.contains(each.getOpportunityId())) {
                ids.add(each.getOpportunityId());
            }
        }
        List<Notification> own = findNotices(student);
        List<Notification> created = new ArrayList<>();
        for (Opportunity listing : activity.findListings(ids)) {
            Notification notice = (listing == null)
                    ? null : makeHiddenNotice(student, listing, own);
            if (notice != null && !containsId(own, notice.getId())) {
                created.add(notice);
            }
        }
        if (!created.isEmpty()) {
            notifications.saveAll(created);
        }
    }

    private Notification makeHiddenNotice(Student student, Opportunity listing,
                                          List<Notification> own) {
        NotificationType type;
        String text;
        LocalDateTime time;
        if (listing.isHidden()) {
            type = NotificationType.HIDDEN;
            time = listing.getHiddenOn();
            text = "'" + listing.getTitle() + "' was hidden. Reason: "
                    + listing.getHiddenReason() + ". Your own records are still there. "
                    + "Please be careful if you have contact with the organization.";
        } else if (wasWarnedAbout(listing, own)) {
            type = NotificationType.RESTORED;
            time = listing.getRestoredOn();
            text = "'" + listing.getTitle() + "' was checked and is visible again.";
        } else {
            return null;
        }
        String id = student.getId() + "_" + type + "_" + listing.getId() + "_" + time;
        return new Notification(id, student.getId(), type, listing.getId(), text,
                LocalDate.now());
    }

    private boolean wasWarnedAbout(Opportunity listing, List<Notification> own) {
        for (Notification each : own) {
            if (each.getType() == NotificationType.HIDDEN
                    && listing.getId().equals(each.getOpportunityId())) {
                return true;
            }
        }
        return false;
    }

    private boolean containsId(List<Notification> notices, String id) {
        for (Notification each : notices) {
            if (each.getId().equals(id)) {
                return true;
            }
        }
        return false;
    }

    // ---------- Reading ----------

    /** This student's notices, newest first. */
    public List<Notification> findNotices(Student student)
            throws InvalidInputException, DataStorageException {
        if (student == null) {
            throw new InvalidInputException("Please log in as a student first.");
        }
        List<Notification> own = new ArrayList<>();
        for (Notification each : notifications.findAll()) {
            if (student.getId().equals(each.getStudentId())) {
                checkNotDamaged(each);
                own.add(0, each);   // the file is oldest first
            }
        }
        return own;
    }

    public int countUnread(Student student)
            throws InvalidInputException, DataStorageException {
        int unread = 0;
        for (Notification each : findNotices(student)) {
            if (!each.isRead()) {
                unread++;
            }
        }
        return unread;
    }

    /** Only an own notice. Another student's ID is refused like a wrong one. */
    public void markAsRead(Student student, String noticeId)
            throws InvalidInputException, DataStorageException {
        for (Notification each : findNotices(student)) {
            if (each.getId().equals(noticeId)) {
                if (!each.isRead()) {
                    each.markAsRead();
                    notifications.save(each);
                }
                return;
            }
        }
        throw new InvalidInputException("This notification is not in your list.");
    }

    public void markAllAsRead(Student student)
            throws InvalidInputException, DataStorageException {
        List<Notification> changed = new ArrayList<>();
        for (Notification each : findNotices(student)) {
            if (!each.isRead()) {
                each.markAsRead();
                changed.add(0, each);
            }
        }
        if (!changed.isEmpty()) {
            notifications.saveAll(changed);
        }
    }

    // ---------- Notices together with their listings ----------

    /** All notices for the window, the newest first. See connect. */
    public List<NoticeRecord> findRecords(Student student)
            throws InvalidInputException, DataStorageException {
        List<NoticeRecord> records = new ArrayList<>();
        for (Notification each : findNotices(student)) {
            records.add(new NoticeRecord(each));
        }
        return records;
    }

    /**
     * Finds the listings, the saved items and the applications behind the
     * notices. This is separate, because the texts must be readable even if
     * another file is damaged.
     */
    public void connect(Student student, List<NoticeRecord> records)
            throws InvalidInputException, DataStorageException {
        List<String> ids = new ArrayList<>();
        for (NoticeRecord each : records) {
            ids.addAll(each.getListingIds());
        }
        List<Opportunity> found = activity.findListings(ids);   // same order
        List<ActivityRecord> saved = activity.findSavedRecords(student);
        List<ActivityRecord> applied = activity.findApplicationRecords(student);
        int next = 0;
        for (NoticeRecord each : records) {
            int size = each.getListingIds().size();
            each.connect(found.subList(next, next + size), saved, applied);
            next += size;
        }
    }

    private void checkNotDamaged(Notification notice) throws DataStorageException {
        try {
            notice.getCreatedOn();
        } catch (RuntimeException e) {
            throw new DataStorageException("The notice '" + notice.getId()
                    + "' is damaged. The file was left unchanged.", e);
        }
        if (notice.getType() == null || notice.getText() == null) {
            throw new DataStorageException("The notice '" + notice.getId()
                    + "' is damaged. The file was left unchanged.");
        }
    }

    // ---------- System notices ----------

    /**
     * Gives every current student their own copy of one text, so each of
     * them can read it separately. Returns how many received it.
     * listStudents refuses anyone who is not an administrator.
     */
    public int sendToAllStudents(User sender, String text)
            throws InvalidInputException, DataStorageException {
        List<Student> students = accounts.listStudents(sender);
        if (text == null || text.isBlank()) {
            throw new InvalidInputException("The notice needs a text.");
        }
        if (text.trim().length() > MAX_TEXT_LENGTH) {
            throw new InvalidInputException("The notice is too long (maximum "
                    + MAX_TEXT_LENGTH + " characters).");
        }
        if (students.isEmpty()) {
            throw new InvalidInputException("There are no student accounts yet.");
        }
        String number = "system-" + UUID.randomUUID();
        List<Notification> copies = new ArrayList<>();
        for (Student student : students) {
            copies.add(new Notification(number + "_" + student.getId(), student.getId(),
                    NotificationType.SYSTEM, null, text.trim(), LocalDate.now()));
        }
        notifications.saveAll(copies);
        return copies.size();
    }
}
