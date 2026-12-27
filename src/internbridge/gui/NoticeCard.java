package internbridge.gui;

import internbridge.app.DisplayText;
import internbridge.model.Notification;
import internbridge.model.NotificationType;
import internbridge.model.Opportunity;
import internbridge.service.NoticeRecord;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;

/** One notification, with buttons for the listing and the records behind it. */
class NoticeCard extends RoundPanel implements ActionListener {
    private static final int MOST_LISTINGS = 50;

    private final NoticeRecord record;
    private final NoticesScreen screen;
    private final Navigator navigator;
    private final JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    private StyledButton listing;
    private StyledButton saved;
    private StyledButton application;
    private StyledButton summary;
    private StyledButton read;

    NoticeCard(NoticeRecord record, NoticesScreen screen, boolean showListings) {
        super(new BorderLayout(), Color.WHITE,
                record.getNotice().isRead() ? Theme.LINE : Theme.GREEN);
        this.record = record;
        this.screen = screen;
        this.navigator = screen.getNavigator();
        Theme.space(this, 13, 18, 8, 18);
        Notification notice = record.getNotice();
        JPanel column = Theme.column();
        column.add(firstLine(notice));
        column.add(Box.createVerticalStrut(8));
        column.add(Theme.paragraph(DisplayText.noticeOf(notice), 15, !notice.isRead(),
                Theme.INK, 600));
        if (notice.getOpportunityId() != null && record.getListings().isEmpty()) {
            column.add(Box.createVerticalStrut(4));
            column.add(Theme.paragraph("The listing cannot be opened any more.", 14, false,
                    Theme.GREY, 600));
        }
        buttons.setOpaque(false);
        buttons.setAlignmentX(LEFT_ALIGNMENT);
        addButtons(notice, showListings);
        if (buttons.getComponentCount() > 0) {
            column.add(buttons);
        } else {
            column.add(Box.createVerticalStrut(6));
        }
        if (showListings) {
            addListings(column);
        }
        add(column);
    }

    private JPanel firstLine(Notification notice) {
        JPanel signs = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        signs.setOpaque(false);
        signs.add(typeSign(notice.getType()));
        if (!notice.isRead()) {
            signs.add(Box.createHorizontalStrut(6));
            signs.add(Theme.sign("Unread", Theme.GREEN, Color.WHITE));
        }
        JPanel line = new JPanel(new BorderLayout());
        line.setOpaque(false);
        line.setAlignmentX(LEFT_ALIGNMENT);
        line.add(signs, BorderLayout.WEST);
        line.add(Theme.label(DisplayText.longDate(notice.getCreatedOn()), 14, false,
                Theme.GREY), BorderLayout.EAST);
        return line;
    }

    private static JPanel typeSign(NotificationType type) {
        switch (type) {
            case DEADLINE_SOON:
                return Theme.sign(type.getLabel(), Theme.PALE_ORANGE, Theme.ORANGE);
            case EXPIRED:
            case HIDDEN:
                return Theme.sign(type.getLabel(), Theme.PALE_RED, Theme.RED);
            case NEW_LISTINGS:
            case RESTORED:
                return Theme.sign(type.getLabel(), Theme.PALE_GREEN, Theme.GREEN_HOVER);
            default:
                return Theme.sign(type.getLabel(), Theme.PALE_GREY, Theme.INK);
        }
    }

    private void addButtons(Notification notice, boolean showListings) {
        int size = record.getListings().size();
        if (notice.getType() == NotificationType.NEW_LISTINGS && size > 0) {
            summary = addButton(showListings ? "Hide the listings"
                    : size == 1 ? "Show the listing" : "Show the " + size + " listings");
        } else if (size > 0) {
            listing = addButton("Open the listing");
        }
        if (record.getSavedId() != null) {
            saved = addButton("My saved record");
        }
        if (record.getApplicationId() != null) {
            application = addButton("My application");
        }
        if (!notice.isRead()) {
            read = addButton("Mark as read");
        }
    }

    /** Many cards have the same buttons, so a screen reader hears more. */
    private StyledButton addButton(String text) {
        StyledButton button = new StyledButton(text, StyledButton.Style.LINK);
        button.addActionListener(this);
        button.getAccessibleContext().setAccessibleName(
                text + ": " + DisplayText.noticeOf(record.getNotice()));
        buttons.add(button);
        buttons.add(Box.createHorizontalStrut(22));
        return button;
    }

    private void addListings(JPanel column) {
        List<Opportunity> all = record.getListings();
        for (int i = 0; i < all.size() && i < MOST_LISTINGS; i++) {
            Opportunity each = all.get(i);
            String status = DisplayText.statusOf(each);
            boolean active = status.equals("Active");
            column.add(new EntryRow(each.getTitle(), new ReadingOpener(each.getId()),
                    active ? DisplayText.shortDeadlineOf(each) : status,
                    active ? Theme.GREY : Theme.RED,
                    (each.getOrganization() == null ? "Organization not stated"
                            : each.getOrganization()) + ", " + DisplayText.placeOf(each)));
        }
        if (all.size() > MOST_LISTINGS) {
            column.add(Theme.paragraph("And " + (all.size() - MOST_LISTINGS)
                    + " more. You find them in Discover.", 14, false, Theme.GREY, 600));
        }
    }

    /** Opens one listing of a summary, and the summary is read then. */
    private class ReadingOpener extends ListingOpener {
        ReadingOpener(String listingId) {
            super(listingId, NoticeCard.this.navigator);
        }

        @Override
        protected void open() {
            screen.readAndOpen(record, new ListingOpener(listingId, navigator));
        }
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Object pressed = e.getSource();
        if (pressed == listing) {
            screen.readAndOpen(record,
                    new ListingOpener(record.getListings().get(0).getId(), navigator));
        } else if (pressed == saved) {
            screen.readAndOpen(record,
                    new RecordOpener(Place.SAVED, record.getSavedId(), navigator));
        } else if (pressed == application) {
            screen.readAndOpen(record, new RecordOpener(Place.APPLICATIONS,
                    record.getApplicationId(), navigator));
        } else if (pressed == read) {
            screen.markAsRead(record);
        } else if (pressed == summary) {
            screen.switchSummary(record.getNotice().getId());
        }
    }
}
