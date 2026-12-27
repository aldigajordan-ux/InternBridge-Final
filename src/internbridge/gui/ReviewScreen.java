package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.app.DisplayText;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.model.User;
import internbridge.service.ListingRecord;
import internbridge.service.ReviewFilter;
import internbridge.service.ReviewItem;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;

/**
 * The announcements that the program was not sure about. Ordinary listings
 * are never here: they are published by themselves and need no approval.
 */
public class ReviewScreen extends ListScreen<ReviewItem> implements DecisionPanel.Host {
    private static final int LIST_WIDTH = 330;
    private static final int WIDTH = 380;
    private static final int MOST = 40;   // the others move up later

    private final ChoiceBox filter = new ChoiceBox("Show", "Everything");
    private final DecisionPanel decisions;
    private ReviewItem chosen;
    private StyledButton original;

    public ReviewScreen(AppServices services, Navigator navigator) {
        super(services, navigator, "Review", "Ordinary listings appear by themselves. Only "
                + "uncertain announcements wait here for a second look.", LIST_WIDTH, 0);
        decisions = new DecisionPanel(services, navigator, this, "Review", WIDTH);
        List<String> labels = new ArrayList<>();
        for (ReviewFilter each : ReviewFilter.values()) {
            labels.add(each.getLabel());
        }
        filter.setChoices(labels);
        filter.setListener(this);
        JPanel line = new JPanel(new BorderLayout());
        line.setOpaque(false);
        line.setAlignmentX(LEFT_ALIGNMENT);
        line.add(filter, BorderLayout.WEST);
        extra.add(line);
    }

    @Override
    protected List<ReviewItem> readItems(User person)
            throws InvalidInputException, DataStorageException {
        return services.getAdmin().findReviewItems(person);
    }

    @Override
    protected String idOf(ReviewItem item) {
        return item.getAnnouncement().getId();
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
        chosen = null;
        filter.reset();
    }

    /** Called from another page: then the item must also be visible. */
    @Override
    public void choose(String id) {
        filter.reset();
        super.choose(id);
    }

    // ---------- The list ----------

    private boolean fits(ReviewItem item) {
        return filter.getChoice() == null
                || filter.getChoice().equals(ReviewFilter.of(item).getLabel());
    }

    @Override
    protected void fillList(JPanel list, List<ReviewItem> items) {
        extra.setVisible(!items.isEmpty());
        if (items.isEmpty()) {
            JPanel card = Theme.card("Nothing to check");
            card.add(Theme.paragraph("No announcement is uncertain at the moment.", 15, false,
                    Theme.GREY, 240));
            list.add(card);
            return;
        }
        int fitting = 0;
        for (ReviewItem each : items) {
            if (fits(each)) {
                fitting++;
                if (fitting <= MOST || isChosen(each)) {
                    list.add(card(each));
                    list.add(Box.createVerticalStrut(10));
                }
            }
        }
        if (fitting == 0) {
            list.add(Theme.paragraph("Nothing fits this choice.", 15, false, Theme.INK, 260));
        } else if (fitting > MOST) {
            list.add(Theme.paragraph("And " + (fitting - MOST) + " more. They move up when "
                    + "you finish some.", 14, false, Theme.GREY, 260));
        }
    }

    private ChoiceCard card(ReviewItem item) {
        RawAnnouncement post = item.getAnnouncement();
        ChoiceCard card = new ChoiceCard(titleOf(item), post.getId(), isChosen(item), this);
        card.addLine(post.getShownSource() + ", " + DisplayText.longDate(
                post.getCollectedOn()), Theme.GREY);
        card.addSigns(kindSign(item));
        return card;
    }

    /** The title of the listing is clearer than the first line of a post. */
    static String titleOf(ReviewItem item) {
        return item.getListings().isEmpty() ? item.getAnnouncement().getFirstLine()
                : item.getListings().get(0).getListing().getTitle();
    }

    static JPanel kindSign(ReviewItem item) {
        switch (ReviewFilter.of(item)) {
            case PAYMENT:
                return Theme.sign(item.isDemand() ? "Asks for money" : "Payment or suspicious",
                        Theme.PALE_RED, Theme.RED);
            case FAILED:
                return Theme.sign("Processing failed", Theme.PALE_RED, Theme.RED);
            case TWIN:
                return Theme.sign("Possible duplicate", Theme.PALE_ORANGE, Theme.ORANGE);
            default:
                return Theme.sign("Uncertain", Theme.PALE_ORANGE, Theme.ORANGE);
        }
    }

    // ---------- The chosen one ----------

    @Override
    protected void fillSide(JPanel side, ReviewItem item) {
        chosen = item;
        RawAnnouncement post = item.getAnnouncement();
        side.add(Theme.paragraph(titleOf(item), 20, true, Theme.INK, WIDTH + 40));
        side.add(Box.createVerticalStrut(10));
        side.add(reasonsCard(item));
        side.add(Box.createVerticalStrut(14));

        List<Decision> possible = new ArrayList<>();
        if (!item.getListings().isEmpty()) {
            possible.add(Decision.approve(post));
            possible.add(Decision.hideAll(post));
        }
        possible.add(Decision.dismiss(post));
        possible.add(Decision.tryAgain(post));
        for (ListingRecord each : item.getListings()) {
            if (each.getTwin() != null) {
                possible.add(Decision.join(each.getListing(), each.getTwin()));
            }
        }
        if (item.getChannel() != null && !item.isChannelBlocked()) {
            possible.add(Decision.block(post));
        }
        decisions.show("Your decision", possible);
        side.add(decisions);
        side.add(Box.createVerticalStrut(14));
        for (ListingRecord each : item.getListings()) {
            side.add(listingCard(each));
            side.add(Box.createVerticalStrut(14));
        }
        side.add(originalCard(post));
        side.add(Box.createVerticalStrut(14));
        side.add(AdminParts.historyCard(item.getDecisions(), WIDTH));
    }

    private static JPanel reasonsCard(ReviewItem item) {
        JPanel card = Theme.card("Why it is here");
        if (item.getPayment() != null) {
            card.add(Theme.banner((item.isDemand() ? "It seems to ask for money: \""
                    : "It names a payment: \"") + item.getPayment() + "\"", Theme.PALE_RED,
                    Theme.RED, WIDTH - 40));
            card.add(Box.createVerticalStrut(8));
        }
        for (String each : item.getAnnouncement().getProblems()) {
            card.add(Theme.paragraph("- " + each, 15, false, Theme.INK, WIDTH));
            card.add(Box.createVerticalStrut(4));
        }
        card.add(Theme.paragraph("The program only asks for a second look. It never decides "
                + "that somebody is dishonest.", 14, false, Theme.GREY, WIDTH));
        return card;
    }

    private JPanel listingCard(ListingRecord record) {
        JPanel card = Theme.card("What the program read");
        card.add(Theme.paragraph(record.getListing().getTitle(), 16, true, Theme.INK, WIDTH));
        card.add(Box.createVerticalStrut(6));
        JPanel signs = new JPanel(new BorderLayout());
        signs.setOpaque(false);
        signs.setAlignmentX(LEFT_ALIGNMENT);
        signs.add(AdminParts.statusSign(record.getListing()), BorderLayout.WEST);
        card.add(signs);
        AdminParts.addFacts(card, record.getListing(), WIDTH);
        if (record.getTwin() != null) {
            Opportunity twin = record.getTwin();
            card.add(Box.createVerticalStrut(8));
            card.add(Theme.paragraph("It may be the same as:", 15, true, Theme.INK, WIDTH));
            card.add(new EntryRow(twin.getTitle(), new ManageOpener(twin.getId(), navigator),
                    AdminParts.statusOf(twin), Theme.GREY, AdminParts.organizationOf(twin) + ", "
                    + DisplayText.placeOf(twin) + ", " + DisplayText.shortDeadlineOf(twin),
                    "Source: " + DisplayText.sourcesOf(twin),
                    twin.getApplicationLink() == null ? "Application link not stated"
                            : twin.getApplicationLink()));
        }
        StyledButton manage = new StyledButton("Manage this listing", StyledButton.Style.PLAIN);
        manage.addActionListener(new ManageOpener(record.getListing().getId(), navigator));
        card.add(Box.createVerticalStrut(8));
        card.add(manage);
        return card;
    }

    private JPanel originalCard(RawAnnouncement post) {
        JPanel card = Theme.card("The original announcement");
        card.add(Theme.fact("Source", post.getShownSource(), WIDTH - 170));
        card.add(Theme.fact("Published", post.getPublishedOn() == null ? null
                : DisplayText.longDate(post.getPublishedOn()), WIDTH - 170));
        card.add(Theme.fact("Collected", DisplayText.longDate(post.getCollectedOn()),
                WIDTH - 170));
        card.add(Theme.fact("Link", post.getLink(), WIDTH - 170));
        for (String each : post.getExtraLinks()) {
            card.add(Theme.fact("More links", each, WIDTH - 170));
        }
        card.add(Box.createVerticalStrut(6));
        card.add(Theme.banner(post.getText().isBlank() ? "(no text)" : post.getText(),
                Theme.GROUND, Theme.INK, WIDTH - 40));
        if (!post.getOlderTexts().isEmpty()) {
            card.add(Box.createVerticalStrut(8));
            card.add(Theme.paragraph("It was edited " + post.getOlderTexts().size()
                    + " time(s). The older texts are kept in the data.", 14, false, Theme.GREY,
                    WIDTH));
        }
        original = null;
        if (LinkOpener.isWebPage(post.getLink())) {
            card.add(Box.createVerticalStrut(10));
            original = addButton(card, "Open the original", StyledButton.Style.PLAIN);
            original.setWide(false);
        }
        return card;
    }

    private StyledButton addButton(JPanel card, String text, StyledButton.Style style) {
        StyledButton button = new StyledButton(text, style);
        button.addActionListener(this);
        card.add(button);
        return button;
    }

    // ---------- What it does ----------

    @Override
    public void actionPerformed(ActionEvent e) {
        if (e.getSource() == original) {
            String problem = LinkOpener.open(chosen.getAnnouncement().getLink());
            showMessage(problem, false);
        } else if (chosen != null) {   // another choice in the filter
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
