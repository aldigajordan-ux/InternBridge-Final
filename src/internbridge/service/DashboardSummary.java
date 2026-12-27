package internbridge.service;

import internbridge.model.ApplicationStatus;
import java.util.ArrayList;
import java.util.List;

/**
 * The numbers and short lists of the dashboard. DashboardService fills it
 * from the files each time, and it is never stored. So the numbers cannot
 * become different from the records.
 */
public class DashboardSummary {
    int savedCount;
    int applicationCount;
    int closingSoon;
    int withoutDeadline;
    int documentsNotReady;
    // One place for each status. ordinal() is its position in the enum.
    final int[] statusCounts = new int[ApplicationStatus.values().length];
    final List<ActivityRecord> upcoming = new ArrayList<>();
    final List<ActivityRecord> recentlySaved = new ArrayList<>();
    ActivityRecord latestChange;

    DashboardSummary() {
        // Only DashboardService makes one. The others can only read it.
    }

    public int getSavedCount() {
        return savedCount;
    }

    public int getApplicationCount() {
        return applicationCount;
    }

    public int count(ApplicationStatus status) {
        return statusCounts[status.ordinal()];
    }

    /** Applications without a final status like Accepted or Rejected. */
    public int countWaiting() {
        int waiting = 0;
        for (ApplicationStatus each : ApplicationStatus.values()) {
            waiting += each.isFinal() ? 0 : count(each);
        }
        return waiting;
    }

    /** Saved listings that close within 7 days, without an application. */
    public int getClosingSoon() {
        return closingSoon;
    }

    /** Saved, still open and without an application, but no date is known. */
    public int getWithoutDeadline() {
        return withoutDeadline;
    }

    /** In the checklists of the saved listings that are still to do. */
    public int getDocumentsNotReady() {
        return documentsNotReady;
    }

    /** Still open and without an application, the nearest deadline first. */
    public List<ActivityRecord> getUpcoming() {
        return new ArrayList<>(upcoming);
    }

    public List<ActivityRecord> getRecentlySaved() {
        return new ArrayList<>(recentlySaved);
    }

    /** The application that was changed last, or null. */
    public ActivityRecord getLatestChange() {
        return latestChange;
    }
}
