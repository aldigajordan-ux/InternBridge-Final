package internbridge.model;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * One line of the moderation history: who decided what, when and why.
 *
 * There are no setters. Undoing a decision adds a new record and never
 * changes an old one, so the history stays complete. The title and the name
 * are copied, so a record can still be read if the listing is gone.
 */
public class ModerationRecord implements Identifiable {
    private String id;
    private String administratorId;
    private String administratorName;
    private ModerationAction action;
    private String targetId;        // a listing or an announcement
    private String targetTitle;
    private String reason;
    private String decidedOn;       // date and time

    /** Used only by Gson. */
    private ModerationRecord() {
    }

    public ModerationRecord(User administrator, ModerationAction action, String targetId,
                            String targetTitle, String reason, LocalDateTime decidedOn) {
        this.id = "decision-" + UUID.randomUUID();
        this.administratorId = administrator.getId();
        this.administratorName = administrator.getFullName();
        this.action = action;
        this.targetId = targetId;
        this.targetTitle = targetTitle;
        this.reason = reason;
        this.decidedOn = decidedOn.truncatedTo(ChronoUnit.SECONDS).toString();
    }

    @Override
    public String getId() {
        return id;
    }

    public String getAdministratorId() {
        return administratorId;
    }

    public String getAdministratorName() {
        return administratorName;
    }

    public ModerationAction getAction() {
        return action;
    }

    public String getTargetId() {
        return targetId;
    }

    public String getTargetTitle() {
        return targetTitle;
    }

    public String getReason() {
        return reason;
    }

    public LocalDateTime getDecidedOn() {
        return LocalDateTime.parse(decidedOn);
    }

    @Override
    public String toString() {
        return decidedOn.replace('T', ' ') + " | " + action.getLabel() + " | " + targetTitle
                + " | by " + administratorName + " | " + reason;
    }
}
