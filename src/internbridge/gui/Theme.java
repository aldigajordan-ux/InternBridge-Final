package internbridge.gui;

import internbridge.app.DisplayText;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;

/**
 * The colors, the fonts and the small parts that every screen uses. To
 * change the look of the whole program, change it here.
 */
public class Theme {
    public static final Color DARK_GREEN = new Color(0x123B36);
    public static final Color CARD_GREEN = new Color(0x1B4E47);
    public static final Color GREEN = new Color(0x0B6B52);
    public static final Color GREEN_HOVER = new Color(0x084C3B);
    public static final Color PALE_GREEN = new Color(0xD8EFE6);
    public static final Color YELLOW = new Color(0xF2B632);
    public static final Color PALE_YELLOW = new Color(0xFFE4A0);
    public static final Color GROUND = new Color(0xF3F6F4);
    public static final Color LINE = new Color(0xD9E1DC);
    public static final Color FIELD_LINE = new Color(0x9DAFA6);
    public static final Color INK = new Color(0x14211D);
    public static final Color GREY = new Color(0x55655E);
    public static final Color ON_GREEN = new Color(0xCFE0DA);   // text on dark green
    public static final Color RED = new Color(0x9B2318);
    public static final Color PALE_RED = new Color(0xFBE6E2);
    public static final Color ORANGE = new Color(0x7A4100);
    public static final Color PALE_ORANGE = new Color(0xFFE9CC);
    public static final Color PALE_GREY = new Color(0xE9EEEB);

    private static final List<String> INSTALLED = Arrays.asList(
            GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
    private static final String FAMILY = firstInstalled("Segoe UI", "Open Sans", "SansSerif");

    private Theme() {
    }

    // ---------- Fonts ----------

    public static Font font(int size, boolean bold) {
        return new Font(FAMILY, bold ? Font.BOLD : Font.PLAIN, size);
    }

    /**
     * Segoe UI has no Amharic letters and would show empty boxes. So we look
     * at the text first, and take a font that can write all of it.
     */
    public static Font fontFor(String text, int size, boolean bold) {
        Font usual = font(size, bold);
        if (canWrite(usual, text)) {
            return usual;
        }
        // Ebrima and Nyala come with Windows, the Noto font with Linux.
        for (String name : new String[] {"Ebrima", "Nyala", "Noto Sans Ethiopic"}) {
            Font other = new Font(name, usual.getStyle(), size);
            if (INSTALLED.contains(name) && canWrite(other, text)) {
                return other;
            }
        }
        for (String name : INSTALLED) {
            Font other = new Font(name, usual.getStyle(), size);
            if (canWrite(other, text)) {
                return other;
            }
        }
        return usual;
    }

    private static boolean canWrite(Font font, String text) {
        return font.canDisplayUpTo(text) == -1;   // -1 means: all of it
    }

    private static String firstInstalled(String... names) {
        for (String name : names) {
            if (INSTALLED.contains(name)) {
                return name;
            }
        }
        return Font.SANS_SERIF;
    }

    // ---------- Texts ----------

    /**
     * One line of text. Swing reads a text that starts with "html" in
     * brackets as a web page. Titles come from the internet, so this is
     * switched off: they are always shown as they are.
     */
    public static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel();
        label.putClientProperty("html.disable", true);
        label.setText(text);
        label.setFont(fontFor(text, size, bold));
        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    /** Lets a long line end with "..." instead of making the window wider. */
    public static JLabel cutToFit(JLabel label) {
        int height = label.getPreferredSize().height;
        label.setPreferredSize(new Dimension(60, height));
        label.setMinimumSize(new Dimension(60, height));
        label.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        return label;
    }

    /**
     * A text area makes the page scroll to its text cursor. Nobody types in
     * a paragraph, so here the page must stay where it is.
     */
    private static class Paragraph extends JTextArea {
        Paragraph(String text) {
            super(text);
        }

        @Override
        public void scrollRectToVisible(Rectangle place) {
            // Nothing, on purpose.
        }
    }

    /** A text of several lines. It wraps at the given width. */
    public static JTextArea paragraph(String text, int size, boolean bold, Color color,
            int width) {
        JTextArea area = new Paragraph(text);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setBorder(null);
        area.setFont(fontFor(text, size, bold));
        area.setForeground(color);
        area.setAlignmentX(Component.LEFT_ALIGNMENT);
        area.setSize(width, 1);   // the height is calculated from this width
        return area;
    }

    /** A small sign with one or two words, for example "Active". */
    public static JPanel sign(String text, Color ground, Color color) {
        RoundPanel sign = new RoundPanel(new BorderLayout(), ground, ground);
        space(sign, 3, 9, 4, 9);
        sign.add(label(text, 13, false, color));
        return sign;
    }

    /** A colored area with a message: good news, a warning or a problem. */
    public static JPanel banner(String text, Color ground, Color color, int width) {
        RoundPanel banner = new RoundPanel(new BorderLayout(), ground, ground);
        space(banner, 13, 18, 13, 18);
        banner.add(paragraph(text, 15, false, color, width));
        return banner;
    }

    /** A white card with a title. The rest is added below it. */
    public static JPanel card(String title) {
        RoundPanel card = new RoundPanel(null, Color.WHITE, LINE);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        space(card, 18, 22, 18, 22);
        card.add(label(title, 18, true, INK));
        card.add(Box.createVerticalStrut(8));
        return card;
    }

    /** One line of a list of facts: the name on the left, the value right. */
    public static JPanel fact(String name, String value, int width) {
        boolean known = value != null && !value.isBlank() && !value.startsWith("Not ");
        JPanel line = new JPanel(new BorderLayout(20, 0));
        line.setOpaque(false);
        line.setAlignmentX(Component.LEFT_ALIGNMENT);
        space(line, 7, 0, 7, 0);
        JLabel left = label(name, 15, false, GREY);
        left.setPreferredSize(new Dimension(150, 20));
        left.setVerticalAlignment(SwingConstants.TOP);
        line.add(left, BorderLayout.WEST);
        line.add(paragraph(DisplayText.orNotStated(value), 15, false,
                known ? INK : GREY, width), BorderLayout.CENTER);
        return line;
    }

    public static void styleCheckBox(JCheckBox box) {
        box.setOpaque(false);
        box.setFont(font(16, false));
        box.setForeground(INK);
        box.setIcon(new LineIcon(LineIcon.Shape.BOX, 22, null));
        box.setSelectedIcon(new LineIcon(LineIcon.Shape.BOX_CHECKED, 22, null));
        box.setIconTextGap(12);
        box.setBorder(null);
        box.setAlignmentX(Component.LEFT_ALIGNMENT);
    }

    // ---------- Arranging ----------

    /** An invisible area whose parts stand under each other. */
    public static JPanel column() {
        JPanel column = new JPanel();
        column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
        column.setOpaque(false);
        column.setAlignmentX(Component.LEFT_ALIGNMENT);
        return column;
    }

    public static void space(JComponent part, int top, int left, int bottom, int right) {
        part.setBorder(BorderFactory.createEmptyBorder(top, left, bottom, right));
    }
}
