package internbridge.gui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;

/** A button in our colors. It works like every JButton. */
public class StyledButton extends JButton {
    /** What the button is for decides how it looks. */
    public enum Style {
        MAIN, YELLOW, PLAIN, LINK, DANGER, TITLE, SHOW, SIDE, SIDE_CURRENT, LOG_OUT
    }

    private static final int CORNER = 14;
    private final Style style;
    private boolean wide;
    private int count = 0;   // a small number on the right, if it is not 0

    public StyledButton(String text, Style style) {
        // A title from the internet must never be read as a web page.
        putClientProperty("html.disable", true);
        setText(text);
        this.style = style;
        this.wide = isInSideBar() || style == Style.TITLE;
        setFont(Theme.font(15, style != Style.SIDE));
        setForeground(textColor());
        setContentAreaFilled(false);   // we draw the background ourselves
        setBorderPainted(false);
        setFocusPainted(false);        // and the sign for the keyboard too
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setAlignmentX(LEFT_ALIGNMENT);
        if (style == Style.TITLE) {
            setHorizontalAlignment(SwingConstants.LEFT);
        }
        if (isInSideBar()) {
            setHorizontalAlignment(SwingConstants.LEFT);
            setIconTextGap(12);
        }
        int side = isWord() ? 0 : isLarge() ? 24 : 12;
        acceptEnterKey();
        setBorder(BorderFactory.createEmptyBorder(0, side, 0, side));
    }

    /** Swing presses a button with the space bar. Many people use Enter. */
    private void acceptEnterKey() {
        getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "pressed");
        getInputMap().put(KeyStroke.getKeyStroke("released ENTER"), "released");
    }

    /** Only words, without any background or line around them. */
    private boolean isWord() {
        return style == Style.LINK || style == Style.DANGER || style == Style.TITLE;
    }

    private boolean isLarge() {
        return style == Style.MAIN || style == Style.YELLOW || style == Style.PLAIN;
    }

    private boolean isInSideBar() {
        return style == Style.SIDE || style == Style.SIDE_CURRENT || style == Style.LOG_OUT;
    }

    private Color textColor() {
        switch (style) {
            case MAIN:
                return Color.WHITE;
            case YELLOW:
            case TITLE:
                return Theme.INK;
            case SIDE:
                return new Color(0xE6F0EC);
            case SIDE_CURRENT:
                return Theme.INK;
            case LOG_OUT:
                return Theme.PALE_YELLOW;
            case DANGER:
                return Theme.RED;
            default:
                return Theme.GREEN;
        }
    }

    /** The background now. null means none. */
    private Color fillColor() {
        boolean mouseIsHere = getModel().isRollover() && isEnabled();
        switch (style) {
            case MAIN:
                if (!isEnabled()) {
                    return Theme.GREY;
                }
                return mouseIsHere ? Theme.GREEN_HOVER : Theme.GREEN;
            case SIDE_CURRENT:
            case YELLOW:
                return mouseIsHere && style == Style.YELLOW ? Theme.PALE_YELLOW : Theme.YELLOW;
            case SIDE:
            case LOG_OUT:
                return mouseIsHere ? Theme.CARD_GREEN : null;
            case PLAIN:
            case SHOW:
                return mouseIsHere ? Theme.PALE_GREEN : null;
            default:
                return null;
        }
    }

    /** High enough to hit it easily. */
    @Override
    public Dimension getPreferredSize() {
        Dimension size = super.getPreferredSize();
        if (style == Style.TITLE) {   // the whole card is large enough to hit
            return new Dimension(60, 26);
        }
        return new Dimension(size.width, isLarge() ? 48 : 44);
    }

    /** For the side bar: how many notifications are unread. */
    public void setCount(int count) {
        this.count = count;
        getAccessibleContext().setAccessibleName(
                count == 0 ? getText() : getText() + ", " + count + " unread");
        repaint();
    }

    public int getCount() {
        return count;
    }

    private void drawCount(Graphics2D pen) {
        String number = (count > 99) ? "99+" : "" + count;
        pen.setFont(Theme.font(13, true));
        int width = Math.max(24, pen.getFontMetrics().stringWidth(number) + 14);
        int left = getWidth() - width - 8;
        pen.setColor(style == Style.SIDE_CURRENT ? Theme.DARK_GREEN : Theme.YELLOW);
        pen.fillRoundRect(left, getHeight() / 2 - 11, width, 22, 22, 22);
        pen.setColor(style == Style.SIDE_CURRENT ? Color.WHITE : Theme.INK);
        pen.drawString(number, left + (width - pen.getFontMetrics().stringWidth(number)) / 2,
                getHeight() / 2 + 5);
    }

    /** A wide button fills the whole width of its column. */
    public void setWide(boolean wide) {
        this.wide = wide;
    }

    @Override
    public Dimension getMaximumSize() {
        Dimension size = getPreferredSize();
        return new Dimension(wide ? Integer.MAX_VALUE : size.width, size.height);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D pen = RoundPanel.smoothCopy(g);
        Color fill = fillColor();
        if (fill != null) {
            pen.setColor(fill);
            pen.fillRoundRect(0, 0, getWidth(), getHeight(), CORNER, CORNER);
        }
        if (style == Style.PLAIN) {   // white with a thin line
            pen.setColor(isEnabled() ? Theme.GREEN : Theme.FIELD_LINE);
            pen.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, CORNER, CORNER);
        }
        boolean mouseIsHere = getModel().isRollover() && isEnabled();
        if (isWord()) {
            if (isFocusOwner() || mouseIsHere) {   // a line under the words
                int width = Math.min(getWidth(), super.getPreferredSize().width);
                pen.setColor(getForeground());
                pen.fillRect(0, getHeight() / 2 + 10, width, 2);
            }
        } else if (isFocusOwner()) {   // for people who use the Tab key
            pen.setColor(style == Style.MAIN || isInSideBar() ? Theme.PALE_YELLOW : Theme.GREEN);
            pen.drawRoundRect(3, 3, getWidth() - 7, getHeight() - 7, CORNER - 4, CORNER - 4);
        }
        super.paintComponent(g);   // JButton draws the text and the icon
        if (count > 0) {
            drawCount(pen);
        }
        pen.dispose();
    }
}
