package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import internbridge.service.DeadlineFilter;
import internbridge.service.FilterChoices;
import internbridge.service.SearchCriteria;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/**
 * Search, filters and results. SearchService finds and sorts. This screen
 * turns the boxes into a SearchCriteria and shows what comes back.
 */
public class DiscoverScreen extends Screen implements ActionListener {
    private static final int PAGE_SIZE = 10;
    /** Above each group. The number comes from SearchService.groupOf. */
    private static final String[] HEADINGS = {"", "Ethiopia and Telegram", "Other listings",
        "Old Telegram posts, may be over", "Expired or closed"};

    private final FormField words = new FormField(
            "Search in title, organization, place, skills and field", "", false, 300);
    private final StyledButton search = new StyledButton("Search", StyledButton.Style.MAIN);
    private final JCheckBox onlyLocal = new JCheckBox("Only Ethiopia and Telegram");
    private final ChoiceBox country = new ChoiceBox("Country", "Any country");
    private final ChoiceBox town = new ChoiceBox("Town in Ethiopia", "Any town");
    private final ChoiceBox type = new ChoiceBox("Type", "Any type");
    private final ChoiceBox field = new ChoiceBox("Field of study", "Any field");
    private final ChoiceBox organization = new ChoiceBox("Organization", "Any organization");
    private final ChoiceBox deadline = new ChoiceBox("Deadline", "Any time");
    private final ChoiceBox source = new ChoiceBox("Source", "Any source");
    private final ChoiceBox status = new ChoiceBox("Show", "Active only");
    private final ChoiceBox[] choices = {status, country, town, type, field, organization,
        deadline, source};
    private final StyledButton clear =
            new StyledButton("Clear all filters", StyledButton.Style.LINK);

    private final JLabel count = Theme.label(" ", 15, true, Theme.INK);
    private final JPanel results = Theme.column();
    private final JScrollPane resultArea;
    private final StyledButton previous =
            new StyledButton("Previous", StyledButton.Style.PLAIN);
    private final StyledButton next = new StyledButton("Next", StyledButton.Style.PLAIN);

    private List<Opportunity> found;   // null until the first search is ready
    private int page = 0;
    private SearchTask newest;         // older searches are ignored

    public DiscoverScreen(AppServices services, Navigator navigator) {
        super(services, navigator);
        fillFixedChoices();
        Page list = new Page(new BorderLayout(), Theme.GROUND);
        Theme.space(list, 0, 20, 24, 28);
        list.add(results, BorderLayout.NORTH);
        resultArea = list.inScrollArea();
        add(searchArea(), BorderLayout.NORTH);
        add(filterArea(), BorderLayout.WEST);
        add(resultArea, BorderLayout.CENTER);

        words.addEnterListener(this);
        search.addActionListener(this);
        onlyLocal.addActionListener(this);
        clear.addActionListener(this);
        previous.addActionListener(this);
        next.addActionListener(this);
        for (ChoiceBox each : choices) {
            each.setListener(this);
        }
    }

    private void fillFixedChoices() {
        List<String> types = new ArrayList<>();
        for (OpportunityType each : OpportunityType.values()) {
            types.add(each.getLabel());
        }
        List<String> times = new ArrayList<>();
        for (DeadlineFilter each : DeadlineFilter.values()) {
            times.add(each.getLabel());
        }
        type.setChoices(types);
        deadline.setChoices(times);
        town.setChoices(services.getSearch().findTowns());
        status.setChoices(List.of("Expired only", "Active and expired"));
    }

    // ---------- What it looks like ----------

    private JPanel searchArea() {
        JPanel bar = new JPanel(new BorderLayout(12, 0));
        bar.setOpaque(false);
        bar.add(words, BorderLayout.CENTER);
        JPanel button = new JPanel(new BorderLayout());
        button.setOpaque(false);
        Theme.space(button, 25, 0, 0, 0);   // beside the box, not beside its name
        button.add(search, BorderLayout.NORTH);
        bar.add(button, BorderLayout.EAST);

        JPanel area = new JPanel(new BorderLayout(0, 6));
        area.setOpaque(false);
        Theme.space(area, 22, 28, 4, 28);
        area.add(Theme.label("Discover opportunities", 26, true, Theme.INK),
                BorderLayout.NORTH);
        area.add(bar, BorderLayout.CENTER);
        JPanel line = new JPanel(new BorderLayout());
        line.setOpaque(false);
        line.add(count, BorderLayout.CENTER);
        line.add(clear, BorderLayout.EAST);
        area.add(line, BorderLayout.SOUTH);
        return area;
    }

    private JScrollPane filterArea() {
        JPanel column = Theme.column();
        onlyLocal.setOpaque(false);
        onlyLocal.setFont(Theme.font(14, false));
        onlyLocal.setForeground(Theme.INK);
        onlyLocal.setIcon(new LineIcon(LineIcon.Shape.BOX, 22, null));
        onlyLocal.setSelectedIcon(new LineIcon(LineIcon.Shape.BOX_CHECKED, 22, null));
        onlyLocal.setIconTextGap(8);
        onlyLocal.setBorder(null);
        onlyLocal.setAlignmentX(LEFT_ALIGNMENT);
        onlyLocal.setMnemonic(KeyEvent.VK_O);   // Alt+O, like the O of the console
        column.add(onlyLocal);
        for (ChoiceBox each : choices) {
            column.add(Box.createVerticalStrut(12));
            column.add(each);
        }

        Page area = new Page(new BorderLayout(), Color.WHITE);
        Theme.space(area, 16, 16, 12, 14);
        area.add(column, BorderLayout.NORTH);
        JScrollPane scroll = area.inScrollArea();
        scroll.setPreferredSize(new Dimension(268, 0));
        return scroll;
    }

    private void showPage() {
        results.removeAll();
        int end = Math.min((page + 1) * PAGE_SIZE, found.size());
        int group = 0;
        for (int i = page * PAGE_SIZE; i < end; i++) {
            Opportunity listing = found.get(i);
            if (services.getSearch().groupOf(listing) != group) {
                group = services.getSearch().groupOf(listing);
                results.add(Theme.label(HEADINGS[group], 17, true, Theme.INK));
                results.add(Box.createVerticalStrut(9));
            }
            results.add(new ListingCard(listing, navigator));
            results.add(Box.createVerticalStrut(11));
        }
        if (found.size() > PAGE_SIZE) {
            JPanel pages = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 0));
            pages.setOpaque(false);
            pages.setAlignmentX(LEFT_ALIGNMENT);
            previous.setEnabled(page > 0);
            next.setEnabled(end < found.size());
            pages.add(previous);
            pages.add(Theme.label("Page " + (page + 1) + " of " + lastPage(), 15, false,
                    Theme.INK));
            pages.add(next);
            results.add(pages);
        }
        redraw();
        resultArea.getVerticalScrollBar().setValue(0);
    }

    private int lastPage() {
        return (found.size() + PAGE_SIZE - 1) / PAGE_SIZE;
    }

    /** Instead of cards: why there is nothing, and what would help. */
    private void showNothing(List<String> suggestions, boolean anyFilter) {
        results.removeAll();
        JPanel card = Theme.card(anyFilter ? "Nothing matches your search"
                : "There are no listings here yet");
        String text = "New announcements appear here after collecting.";
        if (anyFilter) {
            text = suggestions.isEmpty()
                    ? "Try fewer or more general words, or clear all filters."
                    : "One change would help:";
        }
        card.add(Theme.paragraph(text, 15, false, Theme.GREY, 420));
        for (String each : suggestions) {
            card.add(Box.createVerticalStrut(6));
            card.add(Theme.paragraph("- " + each, 15, false, Theme.INK, 420));
        }
        results.add(card);
        redraw();
    }

    private void redraw() {
        results.revalidate();
        results.repaint();
    }

    // ---------- What it does ----------

    /**
     * Coming back from the details, the same words, filters and page are
     * still here. The listings are read again, but the page is only drawn
     * again when something changed.
     */
    @Override
    public void refresh() {
        words.startTyping();
        startSearch(false);
    }

    @Override
    public void clear() {
        resetFilters();
        found = null;
        newest = null;
        results.removeAll();
        count.setText(" ");
    }

    private void resetFilters() {
        words.reset();
        onlyLocal.setSelected(false);
        for (ChoiceBox each : choices) {
            each.reset();
        }
    }

    /** Buttons, the Enter key and every filter arrive here. */
    @Override
    public void actionPerformed(ActionEvent e) {
        if (e.getSource() == previous || e.getSource() == next) {
            page += (e.getSource() == next) ? 1 : -1;
            showPage();
            return;
        }
        if (e.getSource() == clear) {
            resetFilters();
        }
        startSearch(true);
    }

    private SearchCriteria readCriteria() {
        SearchCriteria criteria = new SearchCriteria();
        criteria.setWords(words.getText());
        criteria.setOnlyLocal(onlyLocal.isSelected());
        criteria.setCountry(country.getChoice());
        criteria.setTown(town.getChoice());
        criteria.setField(field.getChoice());
        criteria.setOrganization(organization.getChoice());
        criteria.setSource(source.getChoice());
        if (type.getIndex() > 0) {
            criteria.setType(OpportunityType.values()[type.getIndex() - 1]);
        }
        if (deadline.getIndex() > 0) {
            criteria.setDeadline(DeadlineFilter.values()[deadline.getIndex() - 1]);
        }
        criteria.setDatesShown(status.getIndex() != 1, status.getIndex() != 0);
        return criteria;
    }

    private void startSearch(boolean fromFirstPage) {
        words.clearError();
        if (fromFirstPage || found == null) {
            count.setText("Searching ...");
        }
        newest = new SearchTask(readCriteria(), fromFirstPage);
        newest.execute();
    }

    private static boolean areSame(List<Opportunity> some, List<Opportunity> others) {
        if (some == null || some.size() != others.size()) {
            return false;
        }
        for (int i = 0; i < some.size(); i++) {
            if (!some.get(i).getId().equals(others.get(i).getId())) {
                return false;
            }
        }
        return true;
    }

    private class SearchTask extends BackgroundTask<List<Opportunity>> {
        private final SearchCriteria criteria;
        private final boolean fromFirstPage;
        private FilterChoices available;
        private List<String> suggestions = new ArrayList<>();

        SearchTask(SearchCriteria criteria, boolean fromFirstPage) {
            this.criteria = criteria;
            this.fromFirstPage = fromFirstPage;
        }

        @Override
        protected List<Opportunity> work() throws InvalidInputException, DataStorageException {
            available = services.getSearch().findChoices();
            List<Opportunity> list = services.getSearch().search(criteria);
            if (list.isEmpty()) {
                suggestions = services.getSearch().suggestChanges(criteria);
            }
            return list;
        }

        @Override
        protected void succeeded(List<Opportunity> list) {
            if (this != newest) {
                return;   // the person has already chosen something else
            }
            country.setChoices(available.getCountries());
            field.setChoices(available.getFields());
            organization.setChoices(available.getOrganizations());
            source.setChoices(available.getSources());
            count.setText(list.size() + (list.size() == 1 ? " listing" : " listings")
                    + (list.isEmpty() ? "" : ". Nearest deadline first, then newest."));
            boolean unchanged = !fromFirstPage && areSame(found, list) && !list.isEmpty();
            found = list;
            if (unchanged) {
                return;   // the page and the place on it stay as they were
            }
            page = fromFirstPage ? 0 : Math.max(0, Math.min(page, lastPage() - 1));
            if (list.isEmpty()) {
                showNothing(suggestions, !suggestions.isEmpty()
                        || !criteria.getUsedFilters().isEmpty());
            } else {
                showPage();
            }
        }

        /** The old results stay, so a typing mistake never spoils them. */
        @Override
        protected void failed(String message) {
            if (this != newest) {
                return;
            }
            count.setText("The search did not work.");
            words.showError(message);
        }
    }
}
