package internbridge.model;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * What we remember about one source between two starts of the program: how
 * far we have read, when it last worked, what the last run did, and what
 * went wrong during the last weeks.
 */
public class SourceState implements Identifiable {
    private static final int LONGEST_HISTORY = 20;
    private static final int USUAL_HOURS = 48;

    private String sourceName;
    private String bookmark;       // null before the first success
    private String lastTry;
    private String lastSuccess;    // null when it never worked
    private String problem;        // of the last run, or null
    private ArrayList<String> notices = new ArrayList<>();   // of the last run

    private int hoursKept = 0;         // how long the source keeps posts, 0: always
    private boolean failing = false;   // so we can write down when it works again
    private ArrayList<String> history = new ArrayList<>();   // oldest first

    // The numbers of the last run only.
    private int received;
    private int skipped;           // we had them already
    private int processed;
    private int flagged;
    private int failed;
    private int closed;
    private int withdrawn;
    private int unreadable;

    /** Used only by Gson. */
    private SourceState() {
    }

    public SourceState(String sourceName) {
        this.sourceName = sourceName;
    }

    // ---------- During a run ----------

    /** The numbers start again at zero. The bookmark stays. */
    public void startRun(LocalDateTime now) {
        lastTry = withoutParts(now);
        problem = null;
        notices = new ArrayList<>();
        received = 0;
        skipped = 0;
        processed = 0;
        flagged = 0;
        failed = 0;
        closed = 0;
        withdrawn = 0;
        unreadable = 0;
    }

    public void addReceived(int all, int newOrEdited, int notReadable) {
        received += all;
        skipped += all - newOrEdited;
        unreadable += notReadable;
    }

    public void addClosed(int count) {
        closed += count;
    }

    public void addWithdrawn(int count) {
        withdrawn += count;
    }

    /** Counts one announcement that went through the processing. */
    public void addHandled(ProcessingStatus status) {
        if (status == ProcessingStatus.PROCESSED) {
            processed++;
        } else if (status == ProcessingStatus.NEEDS_REVIEW) {
            flagged++;
        } else {
            failed++;
        }
    }

    public void addNotice(String notice) {
        if (!notices.contains(notice)) {
            notices.add(notice);
        }
    }

    /**
     * Some sources keep announcements only for some hours. If we were away
     * for longer, we say honestly which time may be missing.
     */
    public void checkForLoss(int hoursKept, LocalDateTime now) {
        this.hoursKept = hoursKept;
        if (mayHaveLost(now)) {
            String notice = "POSSIBLE LOSS: posts from "
                    + withoutParts(getLastSuccess()).replace('T', ' ')
                    + " to " + withoutParts(now.minusHours(hoursKept)).replace('T', ' ')
                    + " may be missing. This source keeps them for only "
                    + hoursKept + " hours.";
            addNotice(notice);
            addToHistory(notice);
        }
    }

    private boolean mayHaveLost(LocalDateTime now) {
        LocalDateTime last = getLastSuccess();
        return hoursKept > 0 && last != null && last.isBefore(now.minusHours(hoursKept));
    }

    public void succeed(LocalDateTime now) {
        lastSuccess = withoutParts(now);
        if (failing && problem == null) {
            failing = false;
            addToHistory("It works again.");
        }
    }

    /** The last success and the bookmark stay as they were. */
    public void setProblem(String problem) {
        this.problem = problem;
        this.failing = true;
        addToHistory(problem);
    }

    // ---------- Over a longer time ----------

    /**
     * The notices above are only about the last run, so a possible loss would
     * be forgotten one hour later. The history keeps the last 20 events. The
     * same problem every hour is written down only the first time.
     */
    private void addToHistory(String event) {
        String last = history.isEmpty() ? "" : history.get(history.size() - 1);
        if (last.endsWith(" | " + event)) {
            return;
        }
        String time = (lastTry == null) ? "?" : lastTry.replace('T', ' ');
        history.add(time + " | " + event);
        if (history.size() > LONGEST_HISTORY) {
            history.remove(0);
        }
    }

    /**
     * One word for the administrator, and the reason. A source that keeps
     * posts for 24 hours is late after 12, while there is still time.
     */
    public String describeCondition(LocalDateTime now) {
        LocalDateTime last = getLastSuccess();
        if (last == null) {
            return "PROBLEM: it has never worked. " + (problem == null ? "" : problem);
        }
        if (mayHaveLost(now)) {
            return "POSSIBLE LOSS: it keeps posts for " + hoursKept
                    + " hours, and the last success was longer ago. Please collect now.";
        }
        if (problem != null) {
            return "PROBLEM: " + problem;
        }
        int allowed = (hoursKept > 0) ? hoursKept / 2 : USUAL_HOURS;
        if (last.isBefore(now.minusHours(allowed))) {
            return "LATE: nothing was collected for more than " + allowed + " hours.";
        }
        return "OK";
    }

    /** Newest first. */
    public List<String> getHistory() {
        List<String> newestFirst = new ArrayList<>();
        for (String each : history) {
            newestFirst.add(0, each);
        }
        return newestFirst;
    }

    private String withoutParts(LocalDateTime time) {
        return time.truncatedTo(ChronoUnit.SECONDS).toString();
    }

    // ---------- Getters and setters ----------

    @Override
    public String getId() {
        return sourceName;
    }

    public String getBookmark() {
        return bookmark;
    }

    public void setBookmark(String bookmark) {
        this.bookmark = bookmark;
    }

    public LocalDateTime getLastTry() {
        return (lastTry == null) ? null : LocalDateTime.parse(lastTry);
    }

    public LocalDateTime getLastSuccess() {
        return (lastSuccess == null) ? null : LocalDateTime.parse(lastSuccess);
    }

    public List<String> getNotices() {
        return new ArrayList<>(notices);
    }

    public String getProblem() {
        return problem;
    }

    public int getReceived() {
        return received;
    }

    public int getSkipped() {
        return skipped;
    }

    public int getProcessed() {
        return processed;
    }

    public int getFlagged() {
        return flagged;
    }

    public int getFailed() {
        return failed;
    }

    public int getClosed() {
        return closed;
    }

    public int getWithdrawn() {
        return withdrawn;
    }

    public int getUnreadable() {
        return unreadable;
    }
}
