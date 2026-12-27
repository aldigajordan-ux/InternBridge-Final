package internbridge.gui;

import internbridge.app.DisplayText;
import internbridge.model.Opportunity;
import internbridge.service.DeadlineFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import javax.swing.Box;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/** One listing in the results. It shows facts and decides nothing. */
public class ListingCard extends RoundPanel {
    public ListingCard(Opportunity listing, Navigator navigator) {
        super(new BorderLayout(16, 0), Color.WHITE, Theme.LINE);
        Theme.space(this, 14, 20, 14, 20);
        ListingOpener opener = new ListingOpener(listing.getId(), navigator);
        opener.watch(this);
        addMouseListener(new Highlighter());

        StyledButton title = new StyledButton(listing.getTitle(), StyledButton.Style.TITLE);
        title.setFont(Theme.fontFor(listing.getTitle(), 17, true));
        title.addActionListener(opener);
        title.setMinimumSize(new Dimension(60, 26));

        JPanel facts = Theme.column();
        facts.add(title);
        facts.add(Box.createVerticalStrut(3));
        facts.add(line((listing.getOrganization() == null ? "Organization not stated"
                : listing.getOrganization()) + ", " + DisplayText.placeOf(listing),
                15, Theme.INK));
        facts.add(Box.createVerticalStrut(3));
        facts.add(line("Source: " + DisplayText.sourcesOf(listing), 14, Theme.GREY));
        facts.add(line("Announced: " + DisplayText.announcedOn(listing), 14, Theme.GREY));
        facts.add(Box.createVerticalStrut(9));
        facts.add(signs(listing));
        add(facts, BorderLayout.CENTER);

        JLabel deadline = Theme.label(DisplayText.shortDeadlineOf(listing), 15,
                listing.getDeadline() != null, isSoon(listing) ? Theme.RED : Theme.GREY);
        deadline.setVerticalAlignment(SwingConstants.TOP);
        add(deadline, BorderLayout.EAST);
    }

    static boolean isSoon(Opportunity listing) {
        return DeadlineFilter.NEXT_7_DAYS.fits(listing, LocalDate.now());
    }

    private static Component line(String text, int size, Color color) {
        return Theme.cutToFit(Theme.label(text, size, false, color));
    }

    private static JPanel signs(Opportunity listing) {
        JPanel signs = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        signs.setOpaque(false);
        signs.setAlignmentX(LEFT_ALIGNMENT);
        signs.add(statusSign(listing));
        signs.add(Box.createHorizontalStrut(6));
        signs.add(Theme.sign(listing.getType().getLabel(), Theme.PALE_GREY, Theme.INK));
        if (listing.isNeedsReview()) {
            signs.add(Box.createHorizontalStrut(6));
            signs.add(Theme.sign("Please check", Theme.PALE_ORANGE, Theme.ORANGE));
        }
        return signs;
    }

    /** A color and always a word too, for people who do not see the color.
     *  null stands for a listing that is gone. */
    static JPanel statusSign(Opportunity listing) {
        String status = DisplayText.statusOf(listing);
        if (listing == null) {
            return Theme.sign(status, Theme.PALE_GREY, Theme.INK);
        }
        if (listing.isExpired() || listing.isHidden()) {
            return Theme.sign(status, Theme.PALE_RED, Theme.RED);
        }
        return listing.isOld() ? Theme.sign(status, Theme.PALE_ORANGE, Theme.ORANGE)
                : Theme.sign(status, Theme.PALE_GREEN, Theme.GREEN_HOVER);
    }

    /** Green line while the mouse is over the card. */
    private class Highlighter extends MouseAdapter {
        @Override
        public void mouseEntered(MouseEvent e) {
            setLine(Theme.GREEN);
        }

        @Override
        public void mouseExited(MouseEvent e) {
            setLine(Theme.LINE);
        }
    }
}
