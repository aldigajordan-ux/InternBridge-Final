package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.app.DisplayText;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Opportunity;
import internbridge.model.User;
import internbridge.service.SearchCriteria;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridBagLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.List;
import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JPanel;

/** The first screen: some listings on the left and the login on the right. */
public class WelcomeScreen extends Screen implements ActionListener {
    private static final int MOST_LISTINGS = 3;
    private static final int LEFT_WIDTH = 440;
    private static final int FORM_WIDTH = 380;

    private final JPanel listings = Theme.column();
    private final JPanel reason = Theme.column();   // why somebody was sent here
    private final StyledButton explore =
            new StyledButton("Explore without an account", StyledButton.Style.YELLOW);
    private final FormField email = new FormField("Email", "", false, FORM_WIDTH);
    private final FormField password = new FormField("Password", "", true, FORM_WIDTH);
    private final StyledButton logIn = new StyledButton("Log in", StyledButton.Style.MAIN);
    private final StyledButton register =
            new StyledButton("Create a student account", StyledButton.Style.LINK);

    public WelcomeScreen(AppServices services, Navigator navigator) {
        super(services, navigator);
        JComponent right = loginArea().inScrollArea();
        right.setPreferredSize(new Dimension(500, 0));
        add(greenArea().inScrollArea(), BorderLayout.CENTER);
        add(right, BorderLayout.EAST);

        explore.addActionListener(this);
        logIn.setWide(true);
        logIn.addActionListener(this);
        register.addActionListener(this);
        email.addEnterListener(this);
        password.addEnterListener(this);
    }

    @Override
    public boolean hasSideBar() {
        return false;
    }

    // ---------- What it looks like ----------

    private Page greenArea() {
        JPanel column = Theme.column();
        column.add(SideBar.logo(22));
        column.add(Box.createVerticalStrut(36));
        column.add(Theme.paragraph("Internships and first jobs for students in Ethiopia",
                38, true, Color.WHITE, LEFT_WIDTH));
        column.add(Box.createVerticalStrut(12));
        column.add(Theme.paragraph("Collected from Telegram channels and OpenIntern. "
                + "Every listing shows where it comes from.", 17, false,
                Theme.ON_GREEN, LEFT_WIDTH));
        column.add(Box.createVerticalStrut(34));
        column.add(Theme.label("From Ethiopia and Telegram", 15, true, Theme.ON_GREEN));
        column.add(Box.createVerticalStrut(12));
        column.add(listings);
        column.add(Box.createVerticalStrut(12));
        column.add(explore);

        Page area = new Page(new BorderLayout(), Theme.DARK_GREEN);
        Theme.space(area, 44, 44, 32, 44);
        area.add(column, BorderLayout.NORTH);   // NORTH: only as high as needed
        return area;
    }

    private Page loginArea() {
        JPanel column = Theme.column();
        column.add(Theme.label("Log in", 28, true, Theme.INK));
        column.add(Box.createVerticalStrut(4));
        column.add(Theme.paragraph("With your InternBridge account, the same as in the "
                + "console program.", 15, false, Theme.GREY, FORM_WIDTH));
        column.add(Box.createVerticalStrut(22));
        column.add(reason);
        column.add(email);
        column.add(Box.createVerticalStrut(18));
        column.add(password);
        column.add(Box.createVerticalStrut(22));
        column.add(logIn);
        column.add(Box.createVerticalStrut(26));
        column.add(Theme.label("New here?", 15, false, Theme.INK));
        column.add(register);

        // GridBagLayout puts a single part in the middle.
        Page area = new Page(new GridBagLayout(), Color.WHITE);
        area.add(column);
        return area;
    }

    private JPanel card(Opportunity listing) {
        JPanel facts = Theme.column();
        facts.add(Theme.cutToFit(Theme.label(listing.getTitle(), 16, true, Color.WHITE)));
        facts.add(Box.createVerticalStrut(2));
        facts.add(Theme.cutToFit(Theme.label(
                DisplayText.orNotStated(listing.getOrganization()) + ", "
                + DisplayText.locationOf(listing), 14, false, Theme.ON_GREEN)));
        facts.add(Theme.cutToFit(Theme.label("Source: " + DisplayText.sourcesOf(listing),
                14, false, Theme.ON_GREEN)));

        RoundPanel card = new RoundPanel(new BorderLayout(16, 0),
                Theme.CARD_GREEN, Theme.CARD_GREEN);
        Theme.space(card, 10, 18, 12, 18);
        new ListingOpener(listing.getId(), navigator).watch(card);
        card.add(facts, BorderLayout.CENTER);
        card.add(Theme.label(DisplayText.shortDeadlineOf(listing), 14, false,
                Theme.PALE_YELLOW), BorderLayout.EAST);
        return card;
    }

    private void showInsteadOfListings(String text) {
        listings.removeAll();
        listings.add(Theme.paragraph(text, 15, false, Color.WHITE, LEFT_WIDTH));
        listings.revalidate();
        listings.repaint();
    }

    // ---------- What it does ----------

    @Override
    public void refresh() {
        new ListingTask().execute();
        String message = takeMessage();
        reason.removeAll();   // a reason counts for one visit only
        if (message != null) {
            reason.add(Theme.banner(message, Theme.PALE_ORANGE, Theme.ORANGE, FORM_WIDTH - 36));
            reason.add(Box.createVerticalStrut(18));
        }
        reason.revalidate();
        reason.repaint();
        email.startTyping();
    }

    @Override
    public void clear() {
        setMessage(null);
        reason.removeAll();
        email.reset();
        password.reset();
        setBusy(false);
    }

    /** All buttons and the Enter key arrive here. */
    @Override
    public void actionPerformed(ActionEvent e) {
        if (e.getSource() == explore) {
            navigator.open(Place.DISCOVER);
        } else if (e.getSource() == register) {
            navigator.open(Place.REGISTER);
        } else {
            tryToLogIn();
        }
    }

    private void tryToLogIn() {
        email.clearError();
        password.clearError();
        if (email.getText().isBlank()) {
            email.showError("Please type your email.");
            email.startTyping();
        } else if (password.getText().isEmpty()) {
            password.showError("Please type your password.");
            password.startTyping();
        } else if (logIn.isEnabled()) {
            setBusy(true);
            new LoginTask(email.getText(), password.getText()).execute();
        }
    }

    /** While we wait, a second click must not start a second login. */
    private void setBusy(boolean busy) {
        logIn.setEnabled(!busy);
        logIn.setText(busy ? "Checking ..." : "Log in");
        register.setEnabled(!busy);
        email.setEnabled(!busy);
        password.setEnabled(!busy);
    }

    /**
     * An inner class: it belongs to this screen and can use its fields.
     * AccountService decides whether the login is correct, not the window.
     */
    private class LoginTask extends BackgroundTask<User> {
        private final String typedEmail;
        private final String typedPassword;

        LoginTask(String typedEmail, String typedPassword) {
            this.typedEmail = typedEmail;
            this.typedPassword = typedPassword;
        }

        @Override
        protected User work() throws InvalidInputException, DataStorageException {
            return services.getAccounts().login(typedEmail, typedPassword);
        }

        @Override
        protected void succeeded(User user) {
            navigator.logIn(user, null);
        }

        @Override
        protected void failed(String message) {
            setBusy(false);
            password.showError(message);
            password.startTyping();
        }
    }

    private class ListingTask extends BackgroundTask<List<Opportunity>> {
        @Override
        protected List<Opportunity> work() throws InvalidInputException, DataStorageException {
            SearchCriteria criteria = new SearchCriteria();
            criteria.setOnlyLocal(true);
            return services.getSearch().search(criteria);
        }

        @Override
        protected void succeeded(List<Opportunity> found) {
            if (found.isEmpty()) {
                showInsteadOfListings("There is nothing from Ethiopia or Telegram yet. "
                        + "New announcements appear here after collecting.");
                return;
            }
            listings.removeAll();
            for (int i = 0; i < found.size() && i < MOST_LISTINGS; i++) {
                listings.add(card(found.get(i)));
                listings.add(Box.createVerticalStrut(10));
            }
            listings.revalidate();
            listings.repaint();
        }

        /** The login still works when only the listings are damaged. */
        @Override
        protected void failed(String message) {
            showInsteadOfListings("The listings cannot be shown. " + message);
        }
    }
}
