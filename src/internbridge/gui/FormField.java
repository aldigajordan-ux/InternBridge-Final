package internbridge.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * One question of a form: the name, the box to type in, and a line for a
 * hint or a mistake. A password field also has a button to show the text.
 *
 * It is built from other components. This is composition: a FormField HAS a
 * text box and HAS a message.
 */
public class FormField extends JPanel
        implements ActionListener, FocusListener, DocumentListener {
    private static final char DOT = '\u2022';

    private final JTextField box;
    private final RoundPanel frame;
    private final JTextArea message;
    private final StyledButton show;   // null when there is nothing to hide
    private final String hint;
    private boolean wrong = false;

    public FormField(String name, String hint, boolean secret, int width) {
        super(new BorderLayout(0, 6));
        this.hint = hint;
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
        setAlignmentY(TOP_ALIGNMENT);

        box = secret ? new JPasswordField() : new JTextField();
        box.setBorder(null);
        box.setOpaque(false);
        box.setFont(Theme.font(16, false));
        box.setForeground(Theme.INK);
        box.addFocusListener(this);
        box.getDocument().addDocumentListener(this);

        frame = new RoundPanel(new BorderLayout(8, 0), Color.WHITE, Theme.FIELD_LINE);
        Theme.space(frame, 1, 14, 1, secret ? 4 : 14);
        frame.setPreferredSize(new Dimension(width, 46));
        frame.add(box, BorderLayout.CENTER);
        if (secret) {
            ((JPasswordField) box).setEchoChar(DOT);
            show = new StyledButton("Show", StyledButton.Style.SHOW);
            show.addActionListener(this);
            frame.add(show, BorderLayout.EAST);
        } else {
            show = null;
        }

        JLabel label = Theme.label(name, 15, true, Theme.INK);
        label.setLabelFor(box);   // screen readers say the name of the box
        message = Theme.paragraph(hint, 14, false, Theme.GREY, width);
        message.setVisible(!hint.isEmpty());
        add(label, BorderLayout.NORTH);
        add(frame, BorderLayout.CENTER);
        add(message, BorderLayout.SOUTH);
    }

    // ---------- For the screens ----------

    public String getText() {
        if (box instanceof JPasswordField) {
            return new String(((JPasswordField) box).getPassword());
        }
        return box.getText();
    }

    public void setText(String text) {
        box.setText(text);
    }

    public void showError(String text) {
        wrong = true;
        showMessage(text, Theme.RED);
        frame.setLine(Theme.RED);
    }

    public void clearError() {
        wrong = false;
        showMessage(hint, Theme.GREY);
        frame.setLine(box.isFocusOwner() ? Theme.GREEN : Theme.FIELD_LINE);
    }

    /** The mistake that is shown, or null. */
    public String getError() {
        return wrong ? message.getText() : null;
    }

    /** Empty and hidden again, like new. */
    public void reset() {
        setText("");
        clearError();
        hidePassword();
    }

    public void startTyping() {
        box.requestFocusInWindow();
    }

    /** The listener is called when somebody presses Enter in the box. */
    public void addEnterListener(ActionListener listener) {
        box.addActionListener(listener);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        box.setEnabled(enabled);
    }

    /** In a column or row it keeps its size. */
    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    private void showMessage(String text, Color color) {
        message.setText(text);
        message.setForeground(color);
        message.setVisible(!text.isEmpty());
        revalidate();   // the message can need more or less space now
    }

    // ---------- Show and hide ----------

    @Override
    public void actionPerformed(ActionEvent e) {
        JPasswordField secret = (JPasswordField) box;
        if (secret.getEchoChar() == DOT) {
            secret.setEchoChar((char) 0);   // 0 means: show the real letters
            show.setText("Hide");
        } else {
            hidePassword();
        }
    }

    private void hidePassword() {
        if (show != null) {
            ((JPasswordField) box).setEchoChar(DOT);
            show.setText("Show");
        }
    }

    // ---------- The box tells us what happens to it ----------

    @Override
    public void focusGained(FocusEvent e) {
        scrollRectToVisible(new Rectangle(getSize()));   // in a small window
        if (!wrong) {
            frame.setLine(Theme.GREEN);
        }
    }

    @Override
    public void focusLost(FocusEvent e) {
        if (!wrong) {
            frame.setLine(Theme.FIELD_LINE);
        }
    }

    @Override
    public void insertUpdate(DocumentEvent e) {
        textChanged();
    }

    @Override
    public void removeUpdate(DocumentEvent e) {
        textChanged();
    }

    @Override
    public void changedUpdate(DocumentEvent e) {
        // Only for texts with styles. A simple text box never calls it.
    }

    /** The mistake is being corrected, and a name may be in Amharic. */
    private void textChanged() {
        if (wrong) {
            clearError();
        }
        if (show == null) {
            box.setFont(Theme.fontFor(box.getText(), 16, false));
        }
    }
}
