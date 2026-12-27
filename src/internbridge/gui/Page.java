package internbridge.gui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.LayoutManager;
import java.awt.Rectangle;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;

/**
 * The content of a screen when it may be higher than the window. It is
 * scrolled up and down, but it always fits the width, so nobody has to
 * scroll sideways. Scrollable is the interface that JScrollPane asks.
 */
public class Page extends JPanel implements Scrollable {
    private static final int STEP = 24;   // one turn of the mouse wheel

    public Page(LayoutManager layout, Color ground) {
        super(layout);
        setBackground(ground);
    }

    /** The page in a scroll area. The bar is only there when it is needed. */
    public JScrollPane inScrollArea() {
        JScrollPane scroll = new JScrollPane(this,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(getBackground());
        scroll.getVerticalScrollBar().setUI(new ThinScrollBar(getBackground()));
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(12, 0));
        return scroll;
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    /** A short page is stretched, so its content can stand in the middle. */
    @Override
    public boolean getScrollableTracksViewportHeight() {
        return getParent() != null && getParent().getHeight() > getPreferredSize().height;
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
        return STEP;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
        return (orientation == SwingConstants.VERTICAL)
                ? visible.height - STEP : visible.width;
    }
}
