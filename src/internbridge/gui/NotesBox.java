package internbridge.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;

/**
 * A text box with several lines. It remembers which text is stored, so
 * notes that are not saved yet survive when the screen is drawn again.
 */
public class NotesBox extends JPanel {
    private final JTextArea box = new TypingArea();
    private String stored = "";

    /** The page follows the text cursor only while somebody is typing. */
    private static class TypingArea extends JTextArea {
        @Override
        public void scrollRectToVisible(Rectangle place) {
            if (isFocusOwner()) {
                super.scrollRectToVisible(place);
            }
        }
    }

    public NotesBox(String name, int width) {
        super(new BorderLayout(0, 6));
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
        box.setLineWrap(true);
        box.setWrapStyleWord(true);
        box.setRows(4);
        box.setBorder(null);
        box.setOpaque(false);
        box.setFont(Theme.font(15, false));
        box.setForeground(Theme.INK);
        box.setSize(width - 28, 1);
        // The Tab key goes on to the next button, like everywhere else.
        box.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
        box.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);

        RoundPanel frame = new RoundPanel(new BorderLayout(), Color.WHITE, Theme.FIELD_LINE);
        Theme.space(frame, 10, 14, 10, 14);
        frame.add(box);
        JLabel label = Theme.label(name, 15, true, Theme.INK);
        label.setLabelFor(box);
        add(label, BorderLayout.NORTH);
        add(frame, BorderLayout.CENTER);
    }

    /** What is in the file now. A text that is being typed is kept. */
    public void setStored(String text) {
        if (!isChanged()) {
            setText(text);
        }
        stored = text;
    }

    public boolean isChanged() {
        return !box.getText().trim().equals(stored);
    }

    public String getText() {
        return box.getText();
    }

    public void setText(String text) {
        box.setText(text);
        box.setFont(Theme.fontFor(text, 15, false));
    }

    public void undo() {
        setText(stored);
    }

    public void reset() {
        stored = "";
        setText("");
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }
}
