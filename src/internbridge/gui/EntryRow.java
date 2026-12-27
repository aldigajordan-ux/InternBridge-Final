package internbridge.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/** One line of a short list: a title to press, a short word right, details below. */
class EntryRow extends JPanel {

    /** A click anywhere on the row does the same as the title. */
    EntryRow(String title, ListingOpener opener, String right, Color rightColor,
            String... details) {
        super(new BorderLayout());
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.LINE),
                BorderFactory.createEmptyBorder(8, 0, 9, 0)));
        opener.watch(this);

        StyledButton button = new StyledButton(title, StyledButton.Style.TITLE);
        button.setFont(Theme.fontFor(title, 16, true));
        button.addActionListener(opener);
        JPanel first = new JPanel(new BorderLayout(14, 0));
        first.setOpaque(false);
        first.setAlignmentX(LEFT_ALIGNMENT);
        first.add(button, BorderLayout.CENTER);
        if (right != null) {
            JLabel word = Theme.label(right, 14, rightColor != Theme.GREY, rightColor);
            word.setVerticalAlignment(SwingConstants.CENTER);
            first.add(word, BorderLayout.EAST);
        }
        JPanel lines = Theme.column();
        lines.add(first);
        for (String each : details) {
            lines.add(Theme.cutToFit(Theme.label(each, 14, false, Theme.GREY)));
        }
        add(lines, BorderLayout.CENTER);
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }
}
