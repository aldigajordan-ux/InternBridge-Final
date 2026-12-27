package internbridge.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * An announcement exactly as a source gave it, plus what happened to it.
 *
 * It knows nothing about Telegram or any website. Every source, whatever it
 * is, fills in the same few things: a name, an ID, a text and a link.
 */
public class RawAnnouncement implements Identifiable {
    private static final int MAX_ATTEMPTS = 3;
    private static final int LINE_LENGTH = 60;

    private String id;
    private String sourceName;
    private String text;
    private String publisher;       // who wrote it, for example a channel, or null
    private boolean factsOnly = false;   // we may not show the whole text
    private String link;            // where the original can be read, or null
    private String publishedOn;     // null when the source does not say
    private String collectedOn;
    private ArrayList<String> extraLinks = new ArrayList<>();   // e.g. a button
    private ArrayList<String> olderTexts = new ArrayList<>();   // before edits

    private ProcessingStatus status = ProcessingStatus.RECEIVED;
    private int attempts = 0;
    private boolean reviewed = false;       // an administrator has decided
    private ArrayList<String> problems = new ArrayList<>();
    private ArrayList<String> opportunityIds = new ArrayList<>();

    /** Used only by Gson. */
    private RawAnnouncement() {
    }

    /** @param originalId the ID that the source itself uses for this post */
    public RawAnnouncement(String sourceName, String originalId, String text,
                           LocalDate collectedOn) {
        if (sourceName == null || sourceName.isBlank()
                || originalId == null || originalId.isBlank()) {
            throw new IllegalArgumentException("A source name and an ID are needed.");
        }
        this.id = makeId(sourceName, originalId);
        this.sourceName = sourceName.trim();
        this.text = (text == null) ? "" : text;
        this.collectedOn = collectedOn.toString();
    }

    /** The same post always gets the same ID, so we recognize it again. */
    public static String makeId(String sourceName, String originalId) {
        return sourceName.trim() + "#" + originalId.trim();
    }

    // ---------- What happens to it ----------

    /**
     * Takes over the text of a newer version. The old text is kept too.
     * Returns false when nothing is different, so there is nothing to do.
     */
    public boolean updateFrom(RawAnnouncement newer) {
        if (text.equals(newer.text) && extraLinks.equals(newer.extraLinks)) {
            return false;
        }
        olderTexts.add(text);
        text = newer.text;
        extraLinks = new ArrayList<>(newer.extraLinks);
        tryAgain();
        return true;
    }

    /** It waits again, as if it had just arrived. */
    public void tryAgain() {
        status = ProcessingStatus.RECEIVED;
        attempts = 0;
        reviewed = false;   // the new result needs a new look
    }

    /** Uncertain or failed, and no administrator has decided about it. */
    public boolean needsAttention() {
        return !reviewed && (status == ProcessingStatus.NEEDS_REVIEW
                || status == ProcessingStatus.FAILED);
    }

    public void markAsReviewed() {
        reviewed = true;
    }

    /** New ones, and failed ones that have not been tried too often. */
    public boolean isWaiting() {
        return status == ProcessingStatus.RECEIVED
                || (status == ProcessingStatus.FAILED && attempts < MAX_ATTEMPTS);
    }

    public void startAttempt() {
        attempts++;
        problems.clear();
    }

    /** Finished. Any problem on the way means that somebody should look. */
    public void finish(List<String> createdOrUpdatedIds) {
        opportunityIds = new ArrayList<>(createdOrUpdatedIds);
        status = problems.isEmpty()
                ? ProcessingStatus.PROCESSED : ProcessingStatus.NEEDS_REVIEW;
    }

    public void fail(String reason) {
        problems.add(reason);
        status = ProcessingStatus.FAILED;
    }

    public void addProblem(String problem) {
        problems.add(problem);
    }

    // ---------- Getters and setters ----------

    @Override
    public String getId() {
        return id;
    }

    public String getSourceName() {
        return sourceName;
    }

    public void setPublisher(String publisher) {
        this.publisher = publisher;
    }

    /**
     * What students see. A channel can change its name, so the name is not
     * part of the ID.
     */
    public String getShownSource() {
        return (publisher == null) ? sourceName : publisher;
    }

    /** True when only facts and the link are shown, not the author's words. */
    public boolean isFactsOnly() {
        return factsOnly;
    }

    public void setFactsOnly(boolean factsOnly) {
        this.factsOnly = factsOnly;
    }

    public String getText() {
        return text;
    }

    /** A short name for lists: the first line that is not empty. */
    public String getFirstLine() {
        for (String line : text.split("\n")) {
            if (!line.isBlank()) {
                String shown = line.trim();
                return (shown.length() <= LINE_LENGTH)
                        ? shown : shown.substring(0, LINE_LENGTH) + "...";
            }
        }
        return "(no text)";
    }

    public String getLink() {
        return link;
    }

    public void setLink(String link) {
        this.link = link;
    }

    public LocalDate getPublishedOn() {
        return (publishedOn == null) ? null : LocalDate.parse(publishedOn);
    }

    public void setPublishedOn(LocalDate day) {
        this.publishedOn = (day == null) ? null : day.toString();
    }

    public LocalDate getCollectedOn() {
        return LocalDate.parse(collectedOn);
    }

    /** For links that are not in the text, such as a button below a post. */
    public void addExtraLink(String extraLink) {
        extraLinks.add(extraLink);
    }

    public List<String> getExtraLinks() {
        return new ArrayList<>(extraLinks);
    }

    public List<String> getOlderTexts() {
        return new ArrayList<>(olderTexts);
    }

    public ProcessingStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public List<String> getProblems() {
        return new ArrayList<>(problems);
    }

    public List<String> getOpportunityIds() {
        return new ArrayList<>(opportunityIds);
    }
}
