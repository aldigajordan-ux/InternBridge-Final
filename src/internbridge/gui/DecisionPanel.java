package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.User;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;

/**
 * A card with the possible decisions. A click on one opens a small form:
 * what will happen, a box for the reason, and a button that does it. Every
 * decision needs a reason, because it is kept in the history.
 *
 * All pages with decisions HAVE such a panel. It stays the same object, so
 * a reason that is half typed survives when the page is drawn again.
 */
class DecisionPanel extends JPanel implements ActionListener {

    /** The page around the panel. */
    interface Host {
        /** The decision is stored, so the page reads the files again. */
        void decided(String message);

        /** Draws the page again, because the form was opened or closed. */
        void redraw();
    }

    private final AppServices services;
    private final Navigator navigator;
    private final Host host;
    private final String page;       // for "what is not saved yet"
    private final int width;
    private final FormField reason;
    private List<Decision> offered = new ArrayList<>();
    private Decision open;           // the one whose form is shown, or null
    private boolean busy = false;
    private final List<StyledButton> buttons = new ArrayList<>();
    private StyledButton yes;
    private StyledButton cancel;

    DecisionPanel(AppServices services, Navigator navigator, Host host, String page,
            int width) {
        super(new BorderLayout());
        this.services = services;
        this.navigator = navigator;
        this.host = host;
        this.page = page;
        this.width = width;
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
        reason = new FormField("Reason", "It is kept in the history.", false,
                Math.min(width, 420));
        reason.addEnterListener(this);
    }

    void reset() {
        open = null;
        busy = false;
        offered = new ArrayList<>();
        reason.reset();
        removeAll();
    }

    /** Null, or what would be lost. */
    String getUnsaved() {
        return (open == null || reason.getText().isBlank()) ? null
                : "the reason that you typed on the page " + page;
    }

    /** The page can also open a form itself, for example for a found listing. */
    void openForm(Decision decision) {
        open = decision;
        reason.reset();
        host.redraw();
        reason.startTyping();
    }

    boolean isOpen() {
        return open != null;
    }

    /** Draws the card. The open form stays if its decision is still possible. */
    void show(String title, List<Decision> decisions) {
        offered = decisions;
        if (open != null) {
            Decision same = null;
            for (Decision each : decisions) {
                same = each.getKey().equals(open.getKey()) ? each : same;
            }
            open = same;
            if (open == null) {
                reason.reset();
            }
        }
        buttons.clear();
        yes = null;
        cancel = null;
        removeAll();
        JPanel card = Theme.card(open == null ? title : open.getButton());
        if (open == null) {
            for (Decision each : decisions) {
                StyledButton button = new StyledButton(each.getButton(),
                        StyledButton.Style.PLAIN);
                if (each.isDangerous()) {
                    button.setForeground(Theme.RED);
                }
                button.setFont(Theme.fontFor(each.getButton(), 15, true));
                button.setWide(true);
                button.setHorizontalAlignment(StyledButton.LEFT);
                button.addActionListener(this);
                buttons.add(button);
                card.add(button);
                card.add(Box.createVerticalStrut(8));
            }
        } else {
            card.add(Theme.paragraph(open.getExplanation(), 15, false, Theme.INK, width));
            card.add(Box.createVerticalStrut(12));
            card.add(reason);
            card.add(Box.createVerticalStrut(12));
            yes = new StyledButton(busy ? "Please wait" : "Confirm", StyledButton.Style.MAIN);
            yes.addActionListener(this);
            card.add(yes);
            cancel = new StyledButton("Cancel", StyledButton.Style.LINK);
            cancel.addActionListener(this);
            card.add(cancel);
        }
        add(card, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (busy) {
            return;
        }
        if (e.getSource() == cancel) {
            open = null;
            reason.reset();
            host.redraw();
            if (!buttons.isEmpty()) {
                buttons.get(0).requestFocusInWindow();
            }
            return;
        }
        for (int i = 0; i < buttons.size(); i++) {
            if (e.getSource() == buttons.get(i)) {
                openForm(offered.get(i));
                return;
            }
        }
        decide();   // the button Confirm, or Enter in the box
    }

    private void decide() {
        if (reason.getText().isBlank()) {
            reason.showError("Please give a reason. Nothing was changed.");
            reason.startTyping();
            FocusFinder.show(reason, 0);
            return;
        }
        if (open.getQuestion() != null && !navigator.confirm(open.getQuestion()
                + "\n\nReason: " + reason.getText().trim(), "Yes, do it")) {
            return;
        }
        busy = true;
        yes.setText("Please wait");
        new DecisionTask(open, reason.getText()).execute();
    }

    private class DecisionTask extends BackgroundTask<String> {
        private final User person = navigator.getUser();
        private final Decision decision;
        private final String typed;

        DecisionTask(Decision decision, String typed) {
            this.decision = decision;
            this.typed = typed;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            return decision.apply(services.getModeration(), person, typed);
        }

        @Override
        protected void succeeded(String message) {
            if (person == navigator.getUser()) {
                busy = false;
                open = null;
                reason.reset();
                host.decided(message);
            }
        }

        /** The typed reason stays, so nobody has to write it again. */
        @Override
        protected void failed(String problem) {
            if (person == navigator.getUser()) {
                busy = false;
                if (yes != null) {
                    yes.setText("Confirm");
                }
                reason.showError(problem);
                reason.startTyping();
                FocusFinder.show(reason, 0);
            }
        }
    }

    /** For a page that shows nothing to decide. */
    static JPanel note(String text, int width) {
        return Theme.banner(text, Color.WHITE, Theme.GREY, width);
    }
}
