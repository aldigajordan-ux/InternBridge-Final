package internbridge.gui;

import internbridge.model.SourceState;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * The upper part of the page Sources: how far a running collection is, and
 * afterwards what it did.
 *
 * The Timer of Swing calls actionPerformed once in a second, in the event
 * thread. So the seconds go on, and everybody sees that the program works.
 */
class CollectionPanel extends JPanel implements ActionListener {
    private static final int WIDTH = 560;
    private static final int STEPS = 3;   // see CollectionProgress

    private final Navigator navigator;
    private final Timer timer = new Timer(1000, this);
    private final JLabel time = Theme.label("", 14, false, Theme.GREY);
    private final List<SourceState> results = new ArrayList<>();
    private boolean running = false;
    private long startedAt;
    private String source = "Preparing ...";   // "Collecting from OpenIntern (1 of 3)"
    private String step = "";
    private int done = 0;    // steps of all sources together
    private int all = STEPS;
    private String end;      // the message of the last collection, or null
    private boolean good;

    CollectionPanel(Navigator navigator) {
        this.navigator = navigator;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
    }

    boolean isRunning() {
        return running;
    }

    // ---------- What the collection tells ----------

    void start() {
        running = true;
        startedAt = System.currentTimeMillis();
        source = "Preparing ...";
        step = "";
        done = 0;
        all = STEPS;
        end = null;
        results.clear();
        timer.start();
        draw();
    }

    void sourceStarted(String name, int number, int count) {
        source = "Collecting from " + name + " (" + number + " of " + count + ")";
        step = "";
        done = (number - 1) * STEPS;
        all = count * STEPS;
        draw();
    }

    void stepStarted(int number, String text) {
        step = "Step " + number + " of " + STEPS + ": " + text;
        done = done / STEPS * STEPS + number - 1;
        draw();
    }

    /** Shown at once, also while the next source is still working. */
    void addResult(SourceState result) {
        results.add(result);
        done = done / STEPS * STEPS + STEPS - 1;
        draw();
    }

    void finish(String message, boolean isGood) {
        running = false;
        timer.stop();
        end = message;
        good = isGood;
        draw();
    }

    /** At logout. A running collection goes on, but its results are not shown. */
    void clear() {
        results.clear();
        end = null;
        draw();
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        time.setText(describeTime((System.currentTimeMillis() - startedAt) / 1000));
    }

    /** "8 seconds", "2 minutes 5 seconds" */
    static String describeTime(long seconds) {
        String rest = seconds % 60 + (seconds % 60 == 1 ? " second" : " seconds");
        if (seconds < 60) {
            return rest;
        }
        return seconds / 60 + (seconds / 60 == 1 ? " minute " : " minutes ") + rest;
    }

    // ---------- Drawing ----------

    void draw() {
        removeAll();
        if (running) {
            JPanel card = Theme.card("A collection is running");
            card.add(Theme.paragraph(source + (step.isEmpty() ? "" : "\n" + step), 15, false,
                    Theme.INK, WIDTH));
            card.add(Box.createVerticalStrut(8));
            card.add(new ProgressLine(done, all));
            card.add(Box.createVerticalStrut(8));
            actionPerformed(null);
            card.add(time);
            card.add(Box.createVerticalStrut(4));
            card.add(Theme.paragraph("You can keep using InternBridge. Decisions, backups and "
                    + "a second collection wait until this one ends.", 14, false, Theme.GREY,
                    WIDTH));
            add(card);
            add(Box.createVerticalStrut(14));
        }
        if (end != null) {
            add(Theme.banner(end, good ? Theme.PALE_GREEN : Theme.PALE_RED,
                    good ? Theme.GREEN_HOVER : Theme.RED, WIDTH));
            add(Box.createVerticalStrut(12));
        }
        for (SourceState each : results) {
            add(resultCard(each));
            add(Box.createVerticalStrut(14));
        }
        revalidate();
        repaint();
    }

    private JPanel resultCard(SourceState result) {
        JPanel card = Theme.card("Result: " + result.getId());
        if (result.getProblem() != null) {
            card.add(Theme.banner(result.getProblem() + "\nEverything from before is still "
                    + "there. The next collection asks for the same things again.",
                    Theme.PALE_RED, Theme.RED, WIDTH - 40));
            card.add(Box.createVerticalStrut(6));
        } else if (result.getReceived() == 0) {
            card.add(Theme.paragraph("There is nothing new since the last collection.", 15,
                    true, Theme.INK, WIDTH));
        }
        addNumber(card, "Received", result.getReceived(), "");
        addNumber(card, "Skipped", result.getSkipped(), "we had them already");
        addNumber(card, "Processed", result.getProcessed(), "students can find them now");
        addNumber(card, "Flagged", result.getFlagged(), "uncertain, see the page Review");
        addNumber(card, "Failed", result.getFailed(), "they stay stored, see the page Review");
        if (result.getUnreadable() > 0) {
            addNumber(card, "Unreadable", result.getUnreadable(), "without a usable text");
        }
        if (result.getClosed() > 0) {
            addNumber(card, "Closed", result.getClosed(), "the source does not offer them any "
                    + "more");
        }
        if (result.getWithdrawn() > 0) {
            addNumber(card, "Removed", result.getWithdrawn(), "the source asked for it");
        }
        for (String notice : result.getNotices()) {
            card.add(Theme.fact("Note", notice, WIDTH - 170));
        }
        if (result.getFlagged() + result.getFailed() > 0) {
            StyledButton review = new StyledButton("Open the review list",
                    StyledButton.Style.PLAIN);
            review.addActionListener(new PlaceOpener(Place.REVIEW, navigator));
            card.add(Box.createVerticalStrut(8));
            card.add(review);
        }
        return card;
    }

    private static void addNumber(JPanel card, String name, int number, String meaning) {
        card.add(Theme.fact(name, number + (number == 0 || meaning.isEmpty() ? ""
                : " (" + meaning + ")"), WIDTH - 170));
    }
}
