package internbridge.service;

import internbridge.model.NotificationType;

/** The choices above the notifications. No filter at all is null. */
public enum NoticeFilter {
    UNREAD("Unread"),
    NEW_LISTINGS("New opportunities"),
    DEADLINES("Deadlines soon"),
    EXPIRED("Expired or closed"),
    APPLICATIONS("About my applications"),
    WARNINGS("Hidden and visible again"),
    ANNOUNCEMENTS("System notices");

    private final String label;

    NoticeFilter(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean fits(NoticeRecord record) {
        NotificationType type = record.getNotice().getType();
        switch (this) {
            case UNREAD:
                return !record.getNotice().isRead();
            case NEW_LISTINGS:
                return type == NotificationType.NEW_LISTINGS;
            case DEADLINES:
                return type == NotificationType.DEADLINE_SOON;
            case EXPIRED:
                return type == NotificationType.EXPIRED;
            case APPLICATIONS:
                return record.getApplicationId() != null;
            case WARNINGS:
                return type == NotificationType.HIDDEN || type == NotificationType.RESTORED;
            default:
                return type == NotificationType.SYSTEM;
        }
    }
}
