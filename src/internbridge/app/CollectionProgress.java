package internbridge.app;

import internbridge.model.SourceState;

/** Whoever wants to know how far a collection is, implements this. */
/** this also explain how one part of the collection work*/
public interface CollectionProgress {
    /** Called before each source, for example "OpenIntern", 1, 3. */
    void sourceStarted(String name, int number, int all);

    /**
     * Step 1 to 3 of the present source. This method and the next one are
     * "default": a class that does not need them can leave them out.
     */
    default void stepStarted(int step, String text) {
    }

    /** The numbers of this source are stored now, or its problem. */
    default void sourceFinished(SourceState result) {
    }

    /** For example when the backup of the day could not be made. */
    void warned(String warning);
}
