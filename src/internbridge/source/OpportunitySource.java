package internbridge.source;

import internbridge.exception.SourceUnavailableException;
import internbridge.model.RawAnnouncement;
import java.util.List;

/**
 * What every source promises, whether it is a website, a channel or a file.
 *
 * CollectionService knows only this interface. So a new source needs no
 * change in the collection, the processing or the student screens.
 */
public interface OpportunitySource {

    /** The name that students see, for example "OpenIntern". */
    String getName();

    /**
     * Gets the next announcements.
     *
     * @param bookmark what this source returned the last time, to say how
     *                 far we have read. Null at the very first time. Only
     *                 the source itself understands what is in it.
     */
    FetchResult fetch(String bookmark) throws SourceUnavailableException;

    /**
     * Called after the announcements and the bookmark are safely stored. A
     * source can use it to tell the other side "we have them".
     */
    void onSaved(List<RawAnnouncement> saved) throws SourceUnavailableException;
}
