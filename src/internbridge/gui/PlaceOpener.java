package internbridge.gui;

/** Opens a page and not one listing. A ListingOpener with another end. */
class PlaceOpener extends ListingOpener {
    private final Place place;

    PlaceOpener(Place place, Navigator navigator) {
        super(null, navigator);
        this.place = place;
    }

    @Override
    protected void open() {
        navigator.open(place);
    }
}
