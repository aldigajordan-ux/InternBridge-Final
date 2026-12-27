package internbridge.app;

import internbridge.model.Application;
import internbridge.model.Notification;
import internbridge.model.Opportunity;
import internbridge.model.SavedOpportunity;
import internbridge.model.SourceReference;
import internbridge.service.NotificationService;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * How facts are written for people: "Not stated", "5 days left" and so on.
 *
 * The console menus and the window use the same methods. So a missing
 * detail can never be shown as missing in one and as something else in the
 * other.
 */
public class DisplayText {
    private DisplayText() {
        // Only static methods, so nobody needs an object of this class.
    }

    public static String orNotStated(String text) {
        return (text == null || text.isBlank()) ? "Not stated" : text;
    }

    /** For example "1 of 3 ready". */
    public static String documentsOf(SavedOpportunity saved) {
        int all = saved.getDocuments().size();
        return (all == 0) ? "no list yet" : saved.countReady() + " of " + all + " ready";
    }

    public static String locationOf(Opportunity listing) {
        if (listing.getCity() == null) {
            return orNotStated(listing.getCountry());
        }
        if (listing.getCountry() == null) {
            return listing.getCity();
        }
        return listing.getCity() + ", " + listing.getCountry();
    }

    /** For the window: it says so when only one of the two is stated. */
    public static String placeOf(Opportunity listing) {
        if (listing.getCity() == null && listing.getCountry() == null) {
            return "Location not stated";
        }
        if (listing.getCountry() == null) {
            return listing.getCity() + " (country not stated)";
        }
        return locationOf(listing);
    }

    /** For the lists of a student, where a listing can be gone. */
    public static String titleOf(Opportunity listing) {
        return (listing == null) ? "This listing is no longer available" : listing.getTitle();
    }

    /** A word for a small sign. The long explanation is in warningOf. */
    public static String statusOf(Opportunity listing) {
        if (listing == null) {
            return "Not available";
        }
        if (listing.isHidden()) {
            return "Hidden";
        }
        if (listing.getClosedOn() != null && listing.isExpired()) {
            return "Closed";
        }
        if (listing.isExpired()) {
            return "Expired";
        }
        return listing.isOld() ? "Old" : "Active";
    }

    /** What a student should know before applying, or null. */
    public static String warningOf(Opportunity listing) {
        if (listing.isHidden()) {
            return "This listing is hidden: " + listing.getHiddenReason() + ". Please be "
                    + "careful if you have contact with the organization.";
        }
        if (listing.getClosedOn() != null && listing.isExpired()) {
            return "Closed: the source has not offered it any more since "
                    + longDate(listing.getClosedOn()) + ".";
        }
        if (listing.isExpired()) {
            return "Expired: the deadline has passed.";
        }
        if (listing.isOld()) {
            return "Old: it has no deadline and may be over. Please ask before you apply.";
        }
        return null;
    }

    /** 28 December 2026 */
    public static String longDate(LocalDate day) {
        return day.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH));
    }

    /** The publication date. The day we found it is something else. */
    public static String publishedOn(Opportunity listing) {
        if (listing.getDatePublished() != null) {
            return longDate(listing.getDatePublished());
        }
        return (listing.getDateCollected() == null) ? "Not stated"
                : "Not stated. We first saw it on " + longDate(listing.getDateCollected());
    }

    /** Without the hint about keys that only the console program has. */
    public static String noticeOf(Notification notice) {
        return notice.getText().replace(NotificationService.CONSOLE_HINT, "");
    }

    /** For example "Interview since 25 December 2026". */
    public static String statusOf(Application application) {
        return application.getStatus().getLabel() + " since "
                + longDate(application.getUpdatedOn());
    }

    /** For a list of new listings, honest about who says the date. */
    public static String shortAnnouncedOn(Opportunity listing) {
        long days = ChronoUnit.DAYS.between(listing.getAnnouncedOn(), LocalDate.now());
        String ago = (days <= 0) ? "Today" : days + (days == 1 ? " day ago" : " days ago");
        return (listing.getDatePublished() == null)
                ? "Found " + ago.toLowerCase(Locale.ENGLISH) : ago;
    }

    /** What stands before a title when the listing is hidden, over or old. */
    public static String markOf(Opportunity listing) {
        if (listing.isHidden()) {
            return "[HIDDEN] ";
        }
        if (listing.isJoined()) {
            return "[COPY] ";   // only administrators see these
        }
        if (listing.getClosedOn() != null) {
            return "[CLOSED] ";
        }
        if (listing.isExpired()) {
            return "[EXPIRED] ";
        }
        return listing.isOld() ? "[OLD] " : "";
    }

    /** Every source once, so nobody takes sample data for a real listing. */
    public static String sourcesOf(Opportunity listing) {
        List<String> names = new ArrayList<>();
        for (SourceReference source : listing.getSources()) {
            if (!names.contains(source.getSourceName())) {
                names.add(source.getSourceName());
            }
        }
        return names.isEmpty() ? "Not stated" : String.join(", ", names);
    }

    /** We say which date it is, because some sources do not state one. */
    public static String announcedOn(Opportunity listing) {
        if (listing.getAnnouncedOn() == null) {
            return "Not stated";
        }
        long days = ChronoUnit.DAYS.between(listing.getAnnouncedOn(), LocalDate.now());
        String ago = (days <= 0) ? "today" : days + (days == 1 ? " day ago" : " days ago");
        return listing.getAnnouncedOn() + " (" + ago + ")"
                + (listing.getDatePublished() == null ? ", first seen by us" : "");
    }

    /** The date, and the words of the announcement if they are different. */
    public static String deadlineOf(Opportunity listing) {
        String written = listing.getDeadlineAsWritten();
        if (listing.getDeadline() == null) {
            return (written == null) ? "Not stated"
                    : "Not clear. The announcement says: '" + written + "'";
        }
        return listing.getDeadline() + " (" + daysLeft(listing.getDeadline()) + ")"
                + (written == null ? "" : " - in the announcement: '" + written + "'");
    }

    /** The deadline in a few words, for a small card. */
    public static String shortDeadlineOf(Opportunity listing) {
        if (listing.getDeadline() == null) {
            return (listing.getDeadlineAsWritten() == null) ? "Deadline not stated"
                    : "Deadline not clear";
        }
        String left = daysLeft(listing.getDeadline());
        return left.equals("today") ? "Closes today" : left;
    }

    /** For the window: 28 December 2026 (4 days left) */
    public static String windowDeadlineOf(Opportunity listing) {
        if (listing.getDeadline() == null) {
            return deadlineOf(listing);
        }
        return longDate(listing.getDeadline()) + " (" + daysLeft(listing.getDeadline()) + ")";
    }

    private static String daysLeft(LocalDate deadline) {
        long days = ChronoUnit.DAYS.between(LocalDate.now(), deadline);
        if (days < 0) {
            return "passed";
        }
        if (days == 0) {
            return "today";
        }
        return (days == 1) ? "1 day left" : days + " days left";
    }
}
