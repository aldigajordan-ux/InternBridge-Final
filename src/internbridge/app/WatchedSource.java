package internbridge.app;

import internbridge.exception.SourceUnavailableException;
import internbridge.model.RawAnnouncement;
import internbridge.source.FetchResult;
import internbridge.source.OpportunitySource;
import java.util.List;

/**
 * A source that tells the window what it is doing. It HAS the real source,
 * passes every call on to it, and changes nothing in the answers. So neither
 * CollectionService nor the sources had to change for the progress.
 */
class WatchedSource implements OpportunitySource {
    private final OpportunitySource real;
    private final CollectionProgress progress;

    WatchedSource(OpportunitySource real, CollectionProgress progress) {
        this.real = real;
        this.progress = progress;
    }

    @Override
    public String getName() {
        return real.getName();
    }

    @Override
    public FetchResult fetch(String bookmark) throws SourceUnavailableException {
        progress.stepStarted(1, "Asking the source for its announcements");
        FetchResult result = real.fetch(bookmark);
        progress.stepStarted(2, "Comparing " + result.getAnnouncements().size()
                + " received with the stored ones");
        return result;
    }

    /** CollectionService calls this when the announcements are stored. */
    @Override
    public void onSaved(List<RawAnnouncement> saved) throws SourceUnavailableException {
        real.onSaved(saved);
        progress.stepStarted(3, "Reading the details of the new ones");
    }
}
