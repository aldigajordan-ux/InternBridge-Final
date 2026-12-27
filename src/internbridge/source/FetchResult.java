package internbridge.source;

import internbridge.model.RawAnnouncement;
import java.util.ArrayList;
import java.util.List;

/**
 * What a source gives back: the announcements, and a few facts about them.
 * A method can return only one thing, so they are put together here.
 */
public class FetchResult {
    private final List<RawAnnouncement> announcements;
    private final String nextBookmark;
    private final List<String> withdrawnIds = new ArrayList<>();
    private boolean hasMore = false;
    private boolean completeList = false;
    private int unreadable = 0;
    private int hoursKept = 0;
    private final List<String> notices = new ArrayList<>();

    public FetchResult(List<RawAnnouncement> announcements, String nextBookmark) {
        this.announcements = new ArrayList<>(announcements);
        this.nextBookmark = nextBookmark;
    }

    public List<RawAnnouncement> getAnnouncements() {
        return new ArrayList<>(announcements);
    }

    public String getNextBookmark() {
        return nextBookmark;
    }

    /** True when another call would give more announcements right now. */
    public boolean hasMore() {
        return hasMore;
    }

    public void setHasMore(boolean hasMore) {
        this.hasMore = hasMore;
    }

    /**
     * True when this is everything the source offers today. Then an old
     * announcement that is not in it must be closed. A channel never sets
     * this, because it only gives what is new.
     */
    public boolean isCompleteList() {
        return completeList;
    }

    public void setCompleteList(boolean completeList) {
        this.completeList = completeList;
    }

    /** Announcements that the source asks everybody to delete. */
    public void addWithdrawnId(String announcementId) {
        withdrawnIds.add(announcementId);
    }

    public List<String> getWithdrawnIds() {
        return new ArrayList<>(withdrawnIds);
    }

    /** How long the source keeps announcements for us. 0 means always. */
    public int getHoursKept() {
        return hoursKept;
    }

    public void setHoursKept(int hoursKept) {
        this.hoursKept = hoursKept;
    }

    /** Something that a person should know, although nothing failed. */
    public void addNotice(String notice) {
        notices.add(notice);
    }

    public List<String> getNotices() {
        return new ArrayList<>(notices);
    }

    /** How many entries were too damaged to become an announcement. */
    public int getUnreadable() {
        return unreadable;
    }

    public void setUnreadable(int unreadable) {
        this.unreadable = unreadable;
    }
}
