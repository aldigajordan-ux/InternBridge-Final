package internbridge.model;

import java.time.LocalDate;

/**
 * One place where an opportunity was announced.
 *
 * The same opportunity can appear in several places, so an Opportunity
 * keeps a list of these. The student can always check the original.
 */
public class SourceReference {
    private String sourceName;
    private String link;       // null when the source gave no link
    private String dateSeen;   // stored as text, for example "2026-12-22"

    /** Used only by Gson when it reads the JSON file. */
    private SourceReference() {
    }

    public SourceReference(String sourceName, String link, LocalDate dateSeen) {
        if (sourceName == null || sourceName.isBlank()) {
            throw new IllegalArgumentException("A source needs a name.");
        }
        this.sourceName = sourceName.trim();
        this.link = link;
        this.dateSeen = (dateSeen == null) ? null : dateSeen.toString();
    }

    public String getSourceName() {
        return sourceName;
    }

    public String getLink() {
        return link;
    }

    public LocalDate getDateSeen() {
        return (dateSeen == null) ? null : LocalDate.parse(dateSeen);
    }

    /** Both Telegram routes write this word into the name, also in older data. */
    public boolean isFromTelegram() {
        return sourceName.contains("Telegram");
    }

    /** Two references are the same place if the name and the link match. */
    public boolean isSamePlaceAs(SourceReference other) {
        if (!sourceName.equalsIgnoreCase(other.sourceName)) {
            return false;
        }
        if (link == null) {
            return other.link == null;
        }
        return link.equals(other.link);
    }
}
