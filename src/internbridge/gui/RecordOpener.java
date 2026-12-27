package internbridge.gui;

/**
 * Opens a saved listing or an application of the student. It IS a
 * ListingOpener, and only the last step is different.
 */
class RecordOpener extends ListingOpener {
    private final Place place;

    RecordOpener(Place place, String opportunityId, Navigator navigator) {
        super(opportunityId, navigator);
        this.place = place;
    }

    @Override
    protected void open() {
        navigator.openRecord(place, listingId);
    }
}
