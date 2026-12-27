package internbridge.gui;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JComponent;

/** A bar that is filled as far as the work is done, for example 2 of 3. */
class ProgressLine extends JComponent {
    private static final int HEIGHT = 10;
    private final int done;
    private final int all;

    ProgressLine(int done, int all) {
        this.done = done;
        this.all = all;
        setAlignmentX(LEFT_ALIGNMENT);
        setPreferredSize(new Dimension(60, HEIGHT));
        setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D pen = RoundPanel.smoothCopy(g);
        pen.setColor(Theme.PALE_GREY);
        pen.fillRoundRect(0, 0, getWidth(), HEIGHT, HEIGHT, HEIGHT);
        if (done > 0) {
            pen.setColor(Theme.GREEN);
            pen.fillRoundRect(0, 0, getWidth() * done / all, HEIGHT, HEIGHT, HEIGHT);
        }
        pen.dispose();
    }
}
