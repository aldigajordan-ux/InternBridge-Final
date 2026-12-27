package internbridge.gui;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.RenderingHints;
import javax.swing.JPanel;

/**
 * A card: a JPanel with round corners and a thin line around it.
 *
 * Every component draws itself in paintComponent. Swing calls it when the
 * window must be drawn. We never call it ourselves. If a color changes, we
 * only ask for a new drawing with repaint().
 */
public class RoundPanel extends JPanel {
    private static final int CORNER = 16;

    private final Color fill;
    private Color line;

    /** Without a line, use the same color for both. */
    public RoundPanel(LayoutManager layout, Color fill, Color line) {
        super(layout);
        this.fill = fill;
        this.line = line;
        setOpaque(false);   // what is behind the round corners stays visible
        setAlignmentX(LEFT_ALIGNMENT);
    }

    public void setLine(Color line) {
        this.line = line;
        repaint();
    }

    public Color getLine() {
        return line;
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D pen = smoothCopy(g);
        pen.setColor(fill);
        pen.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, CORNER, CORNER);
        pen.setColor(line);
        pen.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, CORNER, CORNER);
        pen.dispose();
    }

    /** Smooth edges. We use a copy, so the next component is not changed. */
    static Graphics2D smoothCopy(Graphics g) {
        Graphics2D pen = (Graphics2D) g.create();
        pen.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        pen.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
                RenderingHints.VALUE_STROKE_PURE);
        return pen;
    }
}
