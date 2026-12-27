package internbridge.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * One notice for one student. A notice about a listing points to it by ID.
 * A system notice has no listing, so its opportunityId is null.
 *
 * The caller chooses the ID, because the ID decides what counts as "the
 * same notice". See NotificationService.
 */
public class Notification implements Identifiable {
    private String id;
    private String studentId;
    private NotificationType type;
    private String opportunityId;
    private String text;
    private String createdOn;
    private boolean read = false;
    /** For a summary: every listing it is about, not only the ones named. */
    private ArrayList<String> includedIds = new ArrayList<>();

    /** Used only by Gson. */
    private Notification() {
    }

    public Notification(String id, String studentId, NotificationType type,
                        String opportunityId, String text, LocalDate createdOn) {
        this.id = id;
        this.studentId = studentId;
        this.type = type;
        this.opportunityId = opportunityId;
        this.text = text;
        this.createdOn = createdOn.toString();
    }

    @Override
    public String getId() {
        return id;
    }

    public String getStudentId() {
        return studentId;
    }

    public NotificationType getType() {
        return type;
    }

    public String getOpportunityId() {
        return opportunityId;
    }

    public String getText() {
        return text;
    }

    public LocalDate getCreatedOn() {
        return LocalDate.parse(createdOn);
    }

    public void setIncludedIds(List<String> includedIds) {
        this.includedIds = new ArrayList<>(includedIds);
    }

    public List<String> getIncludedIds() {
        return new ArrayList<>(includedIds);
    }

    public boolean isRead() {
        return read;
    }

    /** There is no way back to unread, because nothing needs it. */
    public void markAsRead() {
        this.read = true;
    }
}
