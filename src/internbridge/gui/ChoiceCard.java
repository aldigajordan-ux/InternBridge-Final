package internbridge.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.Box;
import javax.swing.JPanel;

/**
 * One card in the list of a ListScreen. A click on it chooses the item. The
 * title is a button, so it also works with the keyboard.
 */
class ChoiceCard extends RoundPanel {
    private final boolean chosen;
    private final StyledButton title;
    private final JPanel facts = Theme.column();
    private final JPanel first = new JPanel(new BorderLayout(14, 0));

    ChoiceCard(String name, String id, boolean chosen, ListScreen<?> screen) {
        super(new BorderLayout(14, 0), chosen ? Theme.PALE_GREEN : Color.WHITE,
                chosen ? Theme.GREEN : Theme.LINE);
        this.chosen = chosen;
        Theme.space(this, 13, 18, 13, 18);
        Chooser chooser = new Chooser(id, screen);
        addMouseListener(chooser);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        title = new StyledButton(name, StyledButton.Style.TITLE);
        title.setFont(Theme.fontFor(name, 17, true));
        title.addActionListener(chooser);
        first.setOpaque(false);
        first.setAlignmentX(LEFT_ALIGNMENT);
        first.add(title, BorderLayout.CENTER);
        facts.add(first);
        facts.add(Box.createVerticalStrut(2));
        add(facts, BorderLayout.CENTER);
    }

    boolean isChosen() {
        return chosen;
    }

    StyledButton getTitle() {
        return title;
    }

    /** Something short next to the title, for example "3 days left". */
    protected void addRight(Component part) {
        first.add(part, BorderLayout.EAST);
    }

    void addLine(String text, Color color) {
        facts.add(Theme.cutToFit(Theme.label(text, 14, false, color)));
    }

    /** Small colored words next to each other below the lines. */
    void addSigns(JPanel... signs) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);
        row.setAlignmentX(LEFT_ALIGNMENT);
        for (JPanel each : signs) {
            row.add(each);
            row.add(Box.createHorizontalStrut(6));
        }
        facts.add(Box.createVerticalStrut(8));
        facts.add(row);
    }

    /** Works for a click on the card and for the title button. */
    private static class Chooser extends MouseAdapter implements ActionListener {
        private final String id;
        private final ListScreen<?> screen;

        Chooser(String id, ListScreen<?> screen) {
            this.id = id;
            this.screen = screen;
        }

        @Override
        public void mouseClicked(MouseEvent e) {
            screen.click(id);
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            screen.click(id);
        }
    }
}
