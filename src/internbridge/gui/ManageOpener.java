package internbridge.gui;

/** Opens the administrator page of a listing. A ListingOpener with another end. */
class ManageOpener extends ListingOpener {
    ManageOpener(String listingId, Navigator navigator) {
        super(listingId, navigator);
    }

    @Override
    protected void open() {
        navigator.manageListing(listingId);
    }
}
