package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.app.DisplayText;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Opportunity;
import internbridge.model.Student;
import internbridge.model.User;
import internbridge.service.ActivityRecord;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;
import javax.swing.JTextArea;

/**
 * What "Saved opportunities" and "My applications" have in common. The list
 * and the choosing are in ListScreen. Here are the parts about listings.
 */
public abstract class RecordsScreen extends ListScreen<ActivityRecord> {
    protected static final int SIDE_TEXT = 272;
    private static final int SIDE_WIDTH = SIDE_TEXT + 100;

    private final List<StyledButton> linkButtons = new ArrayList<>();

    protected RecordsScreen(AppServices services, Navigator navigator, String title,
            String explanation) {
        super(services, navigator, title, explanation, 0, SIDE_WIDTH);
    }

    /** Runs in the background. */
    protected abstract List<ActivityRecord> readRecords(Student student)
            throws InvalidInputException, DataStorageException;

    @Override
    protected List<ActivityRecord> readItems(User person)
            throws InvalidInputException, DataStorageException {
        return readRecords((Student) person);   // MainPanel lets only students in
    }

    @Override
    protected String idOf(ActivityRecord record) {
        return record.getOpportunityId();
    }

    @Override
    protected String problemStart() {
        return "Your records cannot be shown. ";
    }

    protected Student student() {
        return (navigator.getUser() instanceof Student) ? (Student) navigator.getUser() : null;
    }

    @Override
    protected void draw() {
        linkButtons.clear();
        super.draw();
    }

    // ---------- Parts for both subclasses ----------

    protected StyledButton addButton(JPanel card, String text, StyledButton.Style style) {
        StyledButton button = new StyledButton(text, style);
        button.setWide(style != StyledButton.Style.LINK);
        button.addActionListener(this);
        card.add(button);
        return button;
    }

    protected static JTextArea sideText(String text, int size, boolean bold, Color color) {
        return Theme.paragraph(text, size, bold, color, SIDE_TEXT);
    }

    /** The warning of a listing that is over, hidden or gone. */
    protected static void addWarning(JPanel card, Opportunity listing) {
        String warning = (listing == null)
                ? "The listing is no longer in InternBridge. Your record is still here."
                : DisplayText.warningOf(listing);
        if (warning != null) {
            card.add(Box.createVerticalStrut(8));
            card.add(sideText(warning, 15, false, Theme.RED));
        }
    }

    /** "Listing details", and the page of the organization if it is known. */
    protected void addLinks(JPanel card, Opportunity listing) {
        if (listing == null) {
            return;
        }
        card.add(Box.createVerticalStrut(12));
        StyledButton details = new StyledButton("Listing details", StyledButton.Style.PLAIN);
        details.setWide(true);
        details.addActionListener(new ListingOpener(listing.getId(), navigator));
        card.add(details);
        if (listing.isHidden()) {
            return;   // it may be a false offer
        }
        String link = listing.getApplicationLink();
        if (LinkOpener.isWebPage(link)) {
            addLink(card, "Open the application page", link);
        } else if (LinkOpener.isEmail(link)) {
            addLink(card, "Write an email", link);
        }
        if (LinkOpener.originalLink(listing) != null) {
            addLink(card, "Original announcement", LinkOpener.originalLink(listing));
        }
    }

    private void addLink(JPanel card, String text, String link) {
        card.add(Box.createVerticalStrut(8));
        StyledButton button = addButton(card, text, StyledButton.Style.PLAIN);
        button.setActionCommand(link);   // tells openIfLink where to go
        linkButtons.add(button);
    }

    /** True if this button was a link. The browser opens it. */
    protected boolean openIfLink(Object pressed) {
        for (StyledButton each : linkButtons) {
            if (each == pressed) {
                showMessage(LinkOpener.open(each.getActionCommand()), false);
                return true;
            }
        }
        return false;
    }
}
