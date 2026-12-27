package internbridge.gui;

import internbridge.app.DisplayText;
import internbridge.model.Application;
import internbridge.model.ApplicationStatus;
import internbridge.model.Opportunity;
import internbridge.service.ActivityRecord;
import java.awt.Color;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/** One saved listing or one application in the list is on the left . */
class RecordCard extends ChoiceCard {
    private static final Color BLUE = new Color(0x1A427A);
    private static final Color PALE_BLUE = new Color(0xDCE8F6);

    RecordCard(ActivityRecord record, RecordsScreen screen) {
        super(DisplayText.titleOf(record.getListing()), record.getOpportunityId(),
                screen.isChosen(record), screen);
        Opportunity listing = record.getListing();
        if (listing != null) {
            addLine(listing.getOrganization() == null ? "Organization not stated"
                    : listing.getOrganization(), Theme.INK);
        }
        addLine(record.getApplication() == null
                ? "Documents: " + DisplayText.documentsOf(record.getSaved()) + ". Saved on "
                + DisplayText.longDate(record.getSaved().getSavedOn())
                : "Applied on " + DisplayText.longDate(record.getApplication().getAppliedOn()),
                Theme.GREY);
        if (record.getApplication() == null) {
            addSigns(ListingCard.statusSign(listing));
        } else {
            addSigns(statusSign(record.getApplication()), ListingCard.statusSign(listing));
        }
        if (listing != null) {
            JLabel deadline = Theme.label(DisplayText.shortDeadlineOf(listing), 15,
                    listing.getDeadline() != null,
                    ListingCard.isSoon(listing) ? Theme.RED : Theme.GREY);
            deadline.setVerticalAlignment(SwingConstants.TOP);
            addRight(deadline);
        }
    }

    /** The status of the application, which only the student can change. */
    static JPanel statusSign(Application application) {
        ApplicationStatus status = application.getStatus();
        String text = "Application: " + status.getLabel();
        switch (status) {
            case ACCEPTED:
                return Theme.sign(text, Theme.GREEN, Color.WHITE);
            case REJECTED:
                return Theme.sign(text, Theme.PALE_RED, Theme.RED);
            case APPLIED:
            case WITHDRAWN:
                return Theme.sign(text, Theme.PALE_Grey, Theme.INK);
            default:   // still open, so it deserves attention
                return Theme.sign(text, PALE_BLUE, BLUE);
        }
    }
}
