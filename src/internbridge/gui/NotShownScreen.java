package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Opportunity;
import internbridge.model.User;
import internbridge.service.ListingRecord;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;

/** Hidden listings and joined copies. Nothing here is ever deleted. */
public class NotShownScreen extends ListScreen<ListingRecord> implements DecisionPanel.Host {
    private static final int LIST_WIDTH = 330;
    private static final int WIDTH = 380;
    private static final String HIDDEN = "Hidden by a person";
    private static final String HELD = "Held back";
    private static final String JOINED = "Joined copies";

    private final ChoiceBox filter = new ChoiceBox("Show", "Everything");
    private final DecisionPanel decisions;
    private List<ListingRecord> all;   // what the list shows now

    public NotShownScreen(AppServices services, Navigator navigator) {
        super(services, navigator, "Hidden and joined", "Students do not find these listings. "
                + "They stay stored, and every step can be undone.", LIST_WIDTH, 0);
        decisions = new DecisionPanel(services, navigator, this, "Hidden and joined", WIDTH);
        filter.setChoices(Arrays.asList(HIDDEN, HELD, JOINED));
        filter.setListener(this);
        JPanel line = new JPanel(new BorderLayout());
        line.setOpaque(false);
        line.setAlignmentX(LEFT_ALIGNMENT);
        line.add(filter, BorderLayout.WEST);
        extra.add(line);
    }

    @Override
    protected List<ListingRecord> readItems(User person)
            throws InvalidInputException, DataStorageException {
        return services.getAdmin().findNotShown(person);
    }

    @Override
    protected String idOf(ListingRecord item) {
        return item.getListing().getId();
    }

    @Override
    protected void forgetTyping() {
        decisions.reset();
    }

    @Override
    public String getUnsaved() {
        return decisions.getUnsaved();
    }

    @Override
    protected String unsavedText() {
        return decisions.getUnsaved() == null ? null : "You typed a reason. Please press "
                + "\"Confirm\" or \"Cancel\" first.";
    }

    @Override
    public void clear() {
        super.clear();
        all = null;
        filter.reset();
    }

    @Override
    public void choose(String id) {
        filter.reset();
        super.choose(id);
    }

    private static String kindOf(Opportunity listing) {
        if (listing.isJoined()) {
            return JOINED;
        }
        return listing.isHeld() ? HELD : HIDDEN;
    }

    @Override
    protected void fillList(JPanel list, List<ListingRecord> items) {
        all = items;
        extra.setVisible(!items.isEmpty());
        if (items.isEmpty()) {
            JPanel card = Theme.card("Nothing is hidden");
            card.add(Theme.paragraph("Open a listing in Discover and press \"Manage this "
                    + "listing\" to hide it or to join it to another one.", 15, false,
                    Theme.GREY, 240));
            list.add(card);
            return;
        }
        boolean any = false;
        for (ListingRecord each : items) {
            Opportunity listing = each.getListing();
            if (filter.getChoice() == null || filter.getChoice().equals(kindOf(listing))) {
                any = true;
                ChoiceCard card = new ChoiceCard(listing.getTitle(), listing.getId(),
                        isChosen(each), this);
                card.addLine(AdminParts.organizationOf(listing), Theme.INK);
                card.addLine(listing.isJoined() ? "The same as: " + (each.getMain() == null
                        ? "a listing that is gone" : each.getMain().getTitle())
                        : listing.getHiddenReason(), Theme.GREY);
                card.addSigns(AdminParts.statusSign(listing));
                list.add(card);
                list.add(Box.createVerticalStrut(10));
            }
        }
        if (!any) {
            list.add(Theme.paragraph("Nothing fits this choice.", 15, false, Theme.INK, 260));
        }
    }

    @Override
    protected void fillSide(JPanel side, ListingRecord item) {
        Opportunity listing = item.getListing();
        side.add(Theme.paragraph(listing.getTitle(), 20, true, Theme.INK, WIDTH + 40));
        side.add(Box.createVerticalStrut(10));
        side.add(AdminParts.hiddenBanner(listing, item.getMain(), WIDTH));
        side.add(Box.createVerticalStrut(14));
        decisions.show("Your decision", decisionsFor(listing));
        side.add(decisions);
        side.add(Box.createVerticalStrut(14));
        if (item.getMain() != null) {
            side.add(mainCard(item.getMain()));
            side.add(Box.createVerticalStrut(14));
        }
        JPanel facts = Theme.card(listing.isJoined() ? "The copy, unchanged"
                : "The listing, unchanged");
        AdminParts.addFacts(facts, listing, WIDTH);
        side.add(facts);
        side.add(Box.createVerticalStrut(14));
        side.add(AdminParts.historyCard(item.getDecisions(), WIDTH));
    }

    /** The same possibilities as in the console. The service checks them. */
    static List<Decision> decisionsFor(Opportunity listing) {
        List<Decision> possible = new ArrayList<>();
        if (listing.isJoined()) {
            possible.add(Decision.separate(listing));
        }
        if (listing.isHidden()) {
            possible.add(Decision.restore(listing));
        }
        if (!listing.isJoined() && (!listing.isHidden() || listing.isHeld())) {
            possible.add(Decision.hide(listing));
        }
        return possible;
    }

    private JPanel mainCard(Opportunity main) {
        JPanel card = Theme.card("The main listing");
        card.add(Theme.paragraph(main.getTitle(), 16, true, Theme.INK, WIDTH));
        AdminParts.addFacts(card, main, WIDTH);
        card.add(Box.createVerticalStrut(8));
        StyledButton open = new StyledButton("Manage the main listing",
                StyledButton.Style.PLAIN);
        open.addActionListener(new ManageOpener(main.getId(), navigator));
        card.add(open);
        return card;
    }

    /** Only the filter has this page as its listener. */
    @Override
    public void actionPerformed(ActionEvent e) {
        if (all != null) {
            draw();
        }
    }

    @Override
    public void decided(String message) {
        load(message);
    }

    @Override
    public void redraw() {
        draw();
    }
}
