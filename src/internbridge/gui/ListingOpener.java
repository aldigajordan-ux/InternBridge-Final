package internbridge.gui;

import java.awt.Cursor;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JComponent;

/**
 * Opens one listing, by a click on its card or by its title button.
 *
 * MouseAdapter is a class with empty methods for everything a mouse can
 * do. We override only the one that we need.
 */
class ListingOpener extends MouseAdapter implements ActionListener {
    protected final String listingId;
    protected final Navigator navigator;

    ListingOpener(String listingId, Navigator navigator) {
        this.listingId = listingId;
        this.navigator = navigator;
    }

    /** A subclass can open something else. */
    protected void open() {
        navigator.openListing(listingId);
    }

    void watch(JComponent card) {
        card.addMouseListener(this);
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    @Override
    public void mouseClicked(MouseEvent e) {
        open();
    }

    /** The title is a button, so the card also works without a mouse. */
    @Override
    public void actionPerformed(ActionEvent e) {
        open();
    }
}
