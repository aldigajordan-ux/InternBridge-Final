package internbridge.gui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.plaf.basic.BasicScrollBarUI;

/**
 * Draws a scroll bar without arrows. The Swing class it extends does the
 * scrolling. We only override how the parts look.
 */
class ThinScrollBar extends BasicScrollBarUI {
    private final Color ground;

    ThinScrollBar(Color ground) {
        this.ground = ground;
    }

    @Override
    protected void paintTrack(Graphics g, JComponent bar, Rectangle place) {
        g.setColor(ground);
        g.fillRect(place.x, place.y, place.width, place.height);
    }

    @Override
    protected void paintThumb(Graphics g, JComponent bar, Rectangle place) {
        Graphics2D pen = RoundPanel.smoothCopy(g);
        pen.setColor(Theme.FIELD_LINE);
        pen.fillRoundRect(place.x + 2, place.y + 2, place.width - 4, place.height - 4, 8, 8);
        pen.dispose();
    }

    @Override
    protected JButton createDecreaseButton(int orientation) {
        return noButton();
    }

    @Override
    protected JButton createIncreaseButton(int orientation) {
        return noButton();
    }

    private static JButton noButton() {
        JButton button = new JButton();
        button.setPreferredSize(new Dimension(0, 0));
        return button;
    }
}
