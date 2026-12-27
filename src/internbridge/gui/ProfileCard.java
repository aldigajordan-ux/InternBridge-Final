package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.model.Student;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.event.ActionListener;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JPanel;

/**
 * One card of the profile page, with its own messages. The message stands
 * next to the button that was pressed, so nobody has to look for it.
 */
abstract class ProfileCard extends RoundPanel implements ActionListener {
    protected static final int BOX_WIDTH = 300;
    protected static final int GAP = 22;
    protected static final int TEXT_WIDTH = 2 * BOX_WIDTH;

    protected final AppServices services;
    protected final Navigator navigator;
    private final ProfileScreen screen;
    private final JPanel messageArea = Theme.column();
    private boolean busy = false;

    protected ProfileCard(AppServices services, Navigator navigator, ProfileScreen screen,
            String title) {
        super(null, Color.WHITE, Theme.LINE);
        this.services = services;
        this.navigator = navigator;
        this.screen = screen;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        Theme.space(this, 18, 22, 18, 22);
        add(Theme.label(title, 18, true, Theme.INK));
        add(Box.createVerticalStrut(10));
        add(messageArea);
    }

    /** Shows what is in the file. It must not touch what is being typed. */
    abstract void showStored(Student student);

    /** What is typed and not stored, or null. */
    abstract String getUnsaved();

    /** Everything empty, for the next person. */
    void reset() {
        showMessage(null, true);
        setBusy(false);
    }

    /**
     * The subclass can change the text of its button. It must not switch off
     * anything: the keyboard would jump to the next part, which can be a
     * skill, and the next press of Enter would remove it.
     */
    protected void setBusy(boolean busy) {
        this.busy = busy;
    }

    protected void undone() {
        screen.checkHint();
    }

    protected Student student() {
        return (Student) navigator.getUser();
    }

    protected void showMessage(String text, boolean good) {
        messageArea.removeAll();
        if (text != null) {
            messageArea.add(Theme.banner(text, good ? Theme.PALE_GREEN : Theme.PALE_RED,
                    good ? Theme.GREEN_HOVER : Theme.RED, TEXT_WIDTH - 40));
            messageArea.add(Box.createVerticalStrut(12));
        }
        revalidate();
        repaint();
    }

    /** All cards are equally wide. */
    @Override
    public Dimension getPreferredSize() {
        Dimension size = super.getPreferredSize();
        return new Dimension(Math.max(size.width, 2 * BOX_WIDTH + GAP + 44), size.height);
    }

    /** Two parts next to each other. */
    protected static JPanel row(JPanel left, JPanel right) {
        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setOpaque(false);
        row.setAlignmentX(LEFT_ALIGNMENT);
        row.add(left);
        row.add(Box.createHorizontalStrut(GAP));
        row.add(right);
        return row;
    }

    /** One change after the other. A second click meanwhile does nothing. */
    protected void change(Change task) {
        if (!busy) {
            setBusy(true);
            showMessage(null, true);
            task.execute();
        }
    }

    /** One change of the account. A subclass writes work() and maybe done. */
    protected abstract class Change extends BackgroundTask<String> {
        protected final Student person = student();

        /** null as an answer means: there are mistakes, and see showMistakes. */
        @Override
        protected void succeeded(String message) {
            if (person != navigator.getUser()) {
                return;   // that person has logged out meanwhile
            }
            setBusy(false);
            if (message == null) {
                showMistakes();
            } else {
                stored();
                screen.checkHint();
                showMessage(message, true);
            }
        }

        protected void showMistakes() {
            // Only for forms.
        }

        protected abstract void stored();

        @Override
        protected void failed(String problem) {
            if (person == navigator.getUser()) {
                setBusy(false);
                showMessage(problem, false);
            }
        }
    }
}
