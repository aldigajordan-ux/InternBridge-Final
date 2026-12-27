package internbridge.service;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Opportunity;
import internbridge.model.SavedOpportunity;
import internbridge.model.Student;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Counts and sorts the records of one student for the dashboard. It only
 * reads. Nothing here is a guess: every number is counted in the files.
 */
public class DashboardService {
    private final StudentActivityService activity;
    private final SearchService search;

    public DashboardService(StudentActivityService activity, SearchService search) {
        this.activity = activity;
        this.search = search;
    }

    /** At most this many records are in each short list. */
    public DashboardSummary summarize(Student student, LocalDate today, int most)
            throws InvalidInputException, DataStorageException {
        DashboardSummary summary = new DashboardSummary();
        List<String> applied = new ArrayList<>();
        for (ActivityRecord each : activity.findApplicationRecords(student)) {
            summary.applicationCount++;
            summary.statusCounts[each.getApplication().getStatus().ordinal()]++;
            if (summary.latestChange == null || each.getApplication().getUpdatedOn().isAfter(
                    summary.latestChange.getApplication().getUpdatedOn())) {
                summary.latestChange = each;
            }
            if (each.getListing() != null) {
                applied.add(each.getListing().getId());
            }
        }
        // They come with the nearest deadline first.
        for (ActivityRecord each : activity.findSavedRecords(student)) {
            summary.savedCount++;
            addBySavedDay(summary.recentlySaved, each, most);
            // The same rule as for the deadline notices.
            if (isOpen(each.getListing(), today)
                    && !applied.contains(each.getListing().getId())) {
                addToDo(summary, each, today, most);
            }
        }
        return summary;
    }

    private static boolean isOpen(Opportunity listing, LocalDate today) {
        return listing != null && !listing.isHidden() && !listing.isExpired(today);
    }

    private static void addToDo(DashboardSummary summary, ActivityRecord record,
            LocalDate today, int most) {
        SavedOpportunity saved = record.getSaved();
        summary.documentsNotReady += saved.getDocuments().size() - saved.countReady();
        LocalDate deadline = record.getListing().getDeadline();
        if (deadline == null) {
            summary.withoutDeadline++;
            return;
        }
        if (!deadline.isAfter(today.plusDays(NotificationService.DAYS_BEFORE_DEADLINE))) {
            summary.closingSoon++;
        }
        if (summary.upcoming.size() < most) {
            summary.upcoming.add(record);
        }
    }

    /** The newest first. Only the first ones are kept. */
    private static void addBySavedDay(List<ActivityRecord> newest, ActivityRecord record,
            int most) {
        int place = 0;
        while (place < newest.size() && !record.getSaved().getSavedOn().isAfter(
                newest.get(place).getSaved().getSavedOn())) {
            place++;
        }
        newest.add(place, record);
        if (newest.size() > most) {
            newest.remove(most);
        }
    }

    /**
     * The listings that were published last and are still open. If a source
     * states no publication date, the day we found it counts.
     */
    public List<Opportunity> findNewest(int most)
            throws InvalidInputException, DataStorageException {
        List<Opportunity> newest = new ArrayList<>();
        // On the same day, listings from Ethiopia and Telegram come first,
        // because the search already gives them in this order.
        for (Opportunity each : search.search(new SearchCriteria())) {
            LocalDate day = each.getAnnouncedOn();
            if (day == null) {
                continue;
            }
            int place = 0;
            while (place < newest.size() && !day.isAfter(newest.get(place).getAnnouncedOn())) {
                place++;
            }
            newest.add(place, each);
            if (newest.size() > most) {
                newest.remove(most);
            }
        }
        return newest;
    }
}
