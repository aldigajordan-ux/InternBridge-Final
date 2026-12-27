package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.app.DisplayText;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Opportunity;
import internbridge.model.User;
import internbridge.service.ListingRecord;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/**
 * One listing for administrators: all facts, the decisions so far, and what
 * can be decided now. The facts cannot be edited, because they come from the
 * announcement.
 */
public class ManageScreen extends Screen implements ActionListener, DecisionPanel.Host {
    private static final int WIDTH = 560;
    private static final int MOST_FOUND = 10;

    private final JPanel column = Theme.column();
    private final JScrollPane area;
    private final StyledButton back = new StyledButton("Back", StyledButton.Style.LINK);
    private final DecisionPanel decisions;
    private final FormField words = new FormField("Words from the title of the other listing",
            "Then choose the one that students should see.", false, 420);
    private final StyledButton search = new StyledButton("Search", StyledButton.Style.PLAIN);

    private String listingId;
    private ListingRecord shown;       // null while loading
    private List<Opportunity> found = new ArrayList<>();   // for joining
    private Opportunity picked;        // the one to join to, or null
    private LoadTask newest;           // older answers are ignored

    public ManageScreen(AppServices services, Navigator navigator) {
        super(services, navigator);
        decisions = new DecisionPanel(services, navigator, this, "Manage a listing", WIDTH);
        back.addActionListener(this);
        search.addActionListener(this);
        words.addEnterListener(this);
        Page page = new Page(new BorderLayout(), Theme.GROUND);
        Theme.space(page, 12, 28, 26, 28);
        page.add(column, BorderLayout.NORTH);
        area = page.inScrollArea();
        add(area, BorderLayout.CENTER);
    }

    void setListing(String id) {
        if (!isShowing(id)) {
            listingId = id;
            shown = null;
            forgetSearch();
            decisions.reset();
            area.getVerticalScrollBar().setValue(0);
        }
    }

    boolean isShowing(String id) {
        return id != null && id.equals(listingId);
    }

    private void forgetSearch() {
        found = new ArrayList<>();
        picked = null;
        words.reset();
    }

    @Override
    public void refresh() {
        if (shown == null) {
            showOnly("Loading ...");
        }
        load(takeMessage());
    }

    private void load(String message) {
        newest = new LoadTask(listingId, message);
        newest.execute();
    }

    @Override
    public void clear() {
        setMessage(null);
        listingId = null;
        shown = null;
        newest = null;
        forgetSearch();
        decisions.reset();
        column.removeAll();
    }

    @Override
    public String getUnsaved() {
        return decisions.getUnsaved();
    }

    // ---------- What it looks like ----------

    private void showOnly(String text) {
        column.removeAll();
        column.add(back);
        column.add(Box.createVerticalStrut(10));
        column.add(Theme.paragraph(text, 16, false, Theme.GREY, 500));
        column.revalidate();
        column.repaint();
    }

    private void draw(String message, String problem) {
        Opportunity listing = shown.getListing();
        String focused = FocusFinder.nameOfFocused(column);
        column.removeAll();
        column.add(back);
        column.add(Box.createVerticalStrut(4));
        column.add(Theme.paragraph(listing.getTitle(), 26, true, Theme.INK, 620));
        column.add(Box.createVerticalStrut(8));
        JPanel sign = new JPanel(new BorderLayout());
        sign.setOpaque(false);
        sign.setAlignmentX(LEFT_ALIGNMENT);
        sign.add(AdminParts.statusSign(listing), BorderLayout.WEST);
        column.add(sign);
        column.add(Box.createVerticalStrut(12));
        if (message != null) {
            addPart(Theme.banner(message, Theme.PALE_GREEN, Theme.GREEN_HOVER, WIDTH));
        }
        if (problem != null) {
            addPart(Theme.banner(problem, Theme.PALE_RED, Theme.RED, WIDTH));
        }
        JPanel why = AdminParts.hiddenBanner(listing, shown.getMain(), WIDTH);
        if (why != null) {
            addPart(why);
        }
        if (listing.isNeedsReview()) {
            addPart(Theme.banner("Nobody has checked these details yet. The announcement is on "
                    + "the page Review.", Theme.PALE_ORANGE, Theme.ORANGE, WIDTH));
        }
        List<Decision> possible = NotShownScreen.decisionsFor(listing);
        if (picked != null) {
            possible.add(Decision.join(listing, picked));
        }
        decisions.show("Your decision", possible);
        addPart(decisions);
        if (!listing.isHidden() && !listing.isJoined() && !decisions.isOpen()) {
            addPart(joinCard());
        }
        JPanel facts = Theme.card("Details from the announcement");
        AdminParts.addFacts(facts, listing, WIDTH);
        addPart(facts);
        if (shown.getMain() != null) {
            addPart(linksCard("The main listing", List.of(shown.getMain())));
        }
        if (!shown.getCopies().isEmpty()) {
            addPart(linksCard("Joined to this listing", shown.getCopies()));
        }
        addPart(AdminParts.historyCard(shown.getDecisions(), WIDTH));
        column.revalidate();
        column.repaint();
        if (focused != null && FocusFinder.findNamed(column, focused) != null) {
            FocusFinder.findNamed(column, focused).requestFocusInWindow();
        } else if (focused != null && !decisions.isOpen()) {
            back.requestFocusInWindow();   // that part is gone
        } else {
            FocusFinder.rescue(back);
        }
    }

    private void addPart(JPanel part) {
        column.add(part);
        column.add(Box.createVerticalStrut(14));
    }

    private JPanel joinCard() {
        JPanel card = Theme.card("Is it a copy of another listing?");
        card.add(words);
        card.add(Box.createVerticalStrut(10));
        card.add(search);
        card.add(Box.createVerticalStrut(12));
        for (Opportunity each : found) {
            card.add(new EntryRow(each.getTitle(), new Picker(each),
                    AdminParts.statusOf(each), Theme.GREY,
                    AdminParts.organizationOf(each) + ", " + DisplayText.placeOf(each) + ", "
                    + DisplayText.shortDeadlineOf(each)));
        }
        if (found.size() == MOST_FOUND) {
            card.add(Theme.paragraph("These are the first " + MOST_FOUND + ". With more words "
                    + "you find fewer.", 14, false, Theme.GREY, WIDTH));
        }
        return card;
    }

    private JPanel linksCard(String title, List<Opportunity> listings) {
        JPanel card = Theme.card(title);
        for (Opportunity each : listings) {
            card.add(new EntryRow(each.getTitle(), new ManageOpener(each.getId(), navigator),
                    AdminParts.statusOf(each), Theme.GREY, AdminParts.organizationOf(each)
                    + ", source: " + DisplayText.sourcesOf(each)));
        }
        return card;
    }

    /** A click on a found listing opens the form for joining. */
    private class Picker extends ListingOpener {
        private final Opportunity main;

        Picker(Opportunity main) {
            super(main.getId(), ManageScreen.this.navigator);
            this.main = main;
        }

        @Override
        protected void open() {
            picked = main;
            decisions.openForm(Decision.join(shown.getListing(), main));
            area.getVerticalScrollBar().setValue(0);
        }
    }

    // ---------- What it does ----------

    @Override
    public void actionPerformed(ActionEvent e) {
        if (e.getSource() == back) {
            navigator.leaveManaging();
        } else if (shown != null) {
            new SearchTask(words.getText()).execute();
        }
    }

    @Override
    public void decided(String message) {
        forgetSearch();
        load(message);
    }

    @Override
    public void redraw() {
        if (!decisions.isOpen()) {
            picked = null;
        }
        draw(null, null);
    }

    private class LoadTask extends BackgroundTask<ListingRecord> {
        private final User person = navigator.getUser();
        private final String id;
        private final String message;

        LoadTask(String id, String message) {
            this.id = id;
            this.message = message;
        }

        @Override
        protected ListingRecord work() throws InvalidInputException, DataStorageException {
            return services.getAdmin().findListing(person, id);
        }

        @Override
        protected void succeeded(ListingRecord record) {
            if (this == newest) {
                shown = record;
                draw(message, null);
                if (message != null) {
                    area.validate();
                    area.getVerticalScrollBar().setValue(0);
                }
            }
        }

        @Override
        protected void failed(String problem) {
            if (this == newest) {
                shown = null;
                showOnly(problem);
            }
        }
    }

    private class SearchTask extends BackgroundTask<List<Opportunity>> {
        private final User person = navigator.getUser();
        private final String id = listingId;
        private final String typed;

        SearchTask(String typed) {
            this.typed = typed;
        }

        @Override
        protected List<Opportunity> work() throws InvalidInputException, DataStorageException {
            return services.getAdmin().findOthers(person, id, typed, MOST_FOUND);
        }

        @Override
        protected void succeeded(List<Opportunity> listings) {
            if (id.equals(listingId) && shown != null) {
                found = listings;
                draw(null, null);
                area.validate();
                FocusFinder.show(words, 260);   // some of the results
            }
        }

        @Override
        protected void failed(String problem) {
            if (id.equals(listingId) && shown != null) {
                found = new ArrayList<>();
                draw(null, null);
                words.showError(problem);
            }
        }
    }
}
