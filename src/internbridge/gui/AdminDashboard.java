package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.app.SourceRecord;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.SourceState;
import internbridge.model.User;
import internbridge.service.AdminSummary;
import internbridge.service.HistoryItem;
import internbridge.service.ReviewItem;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;

/**
 * What an administrator sees first. AdminService counts everything in the
 * files each time, so no number can be out of date or invented.
 */
class AdminDashboard extends JPanel implements ActionListener {
    private static final int MOST = 4;
    private static final int MOST_EVENTS = 5;
    private static final int WIDTH = 560;

    private final AppServices services;
    private final Navigator navigator;
    private final JPanel column = Theme.column();
    private LoadTask newest;   // older answers are ignored
    private boolean empty = true;

    AdminDashboard(AppServices services, Navigator navigator) {
        super(new BorderLayout());
        this.services = services;
        this.navigator = navigator;
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
        add(column, BorderLayout.NORTH);
    }

    void clear() {
        newest = null;
        empty = true;
        column.removeAll();
    }

    void load(User administrator) {
        if (empty) {
            column.removeAll();
            column.add(Theme.label("Loading ...", 16, false, Theme.GREY));
        }
        newest = new LoadTask(administrator);
        newest.execute();
    }

    // ---------- Reading ----------

    /** Two parts with their own problems, so one damaged file hides only one. */
    private static class Content {
        private AdminSummary summary;
        private String summaryProblem;
        private List<SourceRecord> sources;
        private String sourcesProblem;
    }

    private class LoadTask extends BackgroundTask<Content> {
        private final User person;

        LoadTask(User person) {
            this.person = person;
        }

        @Override
        protected Content work() {
            Content found = new Content();
            try {
                found.summary = services.getAdmin().summarize(person, LocalDate.now(), MOST);
            } catch (InvalidInputException | DataStorageException e) {
                found.summaryProblem = "The listings cannot be counted. " + e.getMessage();
            }
            try {
                found.sources = services.getCollector().findSources(person);
            } catch (InvalidInputException | DataStorageException e) {
                found.sourcesProblem = "The sources cannot be shown. " + e.getMessage();
            }
            return found;
        }

        @Override
        protected void succeeded(Content found) {
            if (this == newest && person == navigator.getUser()) {
                empty = false;
                draw(found);
            }
        }

        @Override
        protected void failed(String problem) {
            if (this == newest) {
                column.removeAll();
                addProblem("The dashboard cannot be shown. " + problem);
                revalidate();
            }
        }
    }

    // ---------- Drawing ----------

    private void draw(Content found) {
        column.removeAll();
        if (found.summary == null) {
            addProblem(found.summaryProblem);
        } else {
            drawNumbers(found.summary);
            addCard(urgentCard(found.summary));
        }
        if (found.sources == null) {
            addProblem(found.sourcesProblem);
        } else {
            addCard(sourcesCard(found.sources));
        }
        if (found.summary != null) {
            addCard(decisionsCard(found.summary));
        }
        revalidate();
        repaint();
    }

    private void addCard(JPanel card) {
        column.add(card);
        column.add(Box.createVerticalStrut(14));
    }

    private void addProblem(String problem) {
        addCard(Theme.banner(problem, Theme.PALE_RED, Theme.RED, WIDTH));
    }

    private void drawNumbers(AdminSummary summary) {
        JPanel tiles = new JPanel(new GridLayout(1, 5, 12, 0));
        tiles.setOpaque(false);
        tiles.setAlignmentX(LEFT_ALIGNMENT);
        tiles.add(tile(summary.getStored(), "Listings stored", Theme.INK));
        tiles.add(tile(summary.getActive(), "Active for students", Theme.GREEN));
        tiles.add(tile(summary.getToReview(), "Waiting for review", Theme.ORANGE));
        tiles.add(tile(summary.getHidden() + summary.getHeld(), "Hidden", Theme.RED));
        tiles.add(tile(summary.getJoined(), "Joined copies", Theme.INK));
        column.add(tiles);
        column.add(Box.createVerticalStrut(10));
        // Every listing is in exactly one group, so this is always the total.
        column.add(Theme.paragraph(summary.getStored() + " stored = " + summary.getActive()
                + " active + " + summary.getOld() + " old without a deadline + "
                + summary.getOver() + " expired or closed + " + summary.getHidden()
                + " hidden by a person + " + summary.getHeld() + " held back + "
                + summary.getJoined() + " joined.", 14, false, Theme.GREY, 640));
        column.add(Box.createVerticalStrut(14));
    }

    /** 0 is grey: nothing to do here. */
    private static JPanel tile(int number, String meaning, Color color) {
        RoundPanel tile = new RoundPanel(new BorderLayout(0, 2), Color.WHITE, Theme.LINE);
        Theme.space(tile, 12, 14, 13, 8);
        tile.add(Theme.label("" + number, 28, true, number == 0 ? Theme.GREY : color),
                BorderLayout.NORTH);
        tile.add(Theme.paragraph(meaning, 14, false, Theme.GREY, 106), BorderLayout.CENTER);
        return tile;
    }

    private JPanel urgentCard(AdminSummary summary) {
        JPanel card = Theme.card("Look at these first");
        if (summary.getToReview() == 0) {
            card.add(grey("Nothing is waiting. Ordinary listings appear by themselves."));
            return card;
        }
        card.add(grey(summary.getPayment() + " about a payment or suspicious, "
                + summary.getFailed() + " failed. Ordinary listings are not here: they appear "
                + "by themselves."));
        card.add(Box.createVerticalStrut(8));
        for (ReviewItem each : summary.getUrgent()) {
            List<String> problems = each.getAnnouncement().getProblems();
            card.add(new EntryRow(ReviewScreen.titleOf(each),
                    new RecordOpener(Place.REVIEW, each.getAnnouncement().getId(), navigator),
                    each.isHeld() ? "Held back" : null, Theme.RED,
                    problems.isEmpty() ? "No reason was stored" : problems.get(0),
                    "From " + each.getAnnouncement().getShownSource()));
        }
        addButton(card, "Open the review list", Place.REVIEW);
        return card;
    }

    private JPanel sourcesCard(List<SourceRecord> sources) {
        LocalDateTime now = LocalDateTime.now();
        JPanel card = Theme.card("Sources");
        List<String> events = new ArrayList<>();
        List<String> current = new ArrayList<>();   // true at this moment
        for (SourceRecord each : sources) {
            SourceState state = each.getState();
            String condition = each.getShortCondition(now);
            String word = condition.equals("OK") ? "Worked last time" : condition;
            boolean off = each.isSwitchedOff();
            card.add(new EntryRow(each.getName(), new PlaceOpener(Place.SOURCES, navigator),
                    off ? "Switched off here" : word,
                    off ? Theme.GREY : AdminParts.conditionColor(condition),
                    state == null ? each.getSetup() : (off ? word + " in this folder. " : "")
                            + "Last success: "
                            + AdminParts.timeOf(state.getLastSuccess()) + ". Last run: "
                            + SourcesScreen.numbersOf(state)));
            if (state != null && !off && !condition.equals("OK")) {
                current.add(each.getName() + ": " + each.getCondition(now));
            }
            if (state != null) {
                for (String event : state.getHistory()) {
                    addByTime(events, event.replaceFirst(" \\| ", " | " + each.getName()
                            + ": "));
                }
            }
        }
        card.add(Box.createVerticalStrut(8));
        card.add(Theme.paragraph("Problems and warnings", 15, true, Theme.INK, WIDTH));
        if (events.isEmpty() && current.isEmpty()) {
            card.add(grey("None was written down."));
        }
        for (String each : current) {
            card.add(grey(each));
        }
        for (int i = 0; i < events.size() && i < MOST_EVENTS; i++) {
            card.add(grey(events.get(i)));
        }
        addButton(card, "Open the sources", Place.SOURCES);
        return card;
    }

    /** They begin with the time, for example 2026-12-26 18:15, so text order is enough. */
    private static void addByTime(List<String> events, String event) {
        int place = 0;
        while (place < events.size() && event.compareTo(events.get(place)) <= 0) {
            place++;
        }
        events.add(place, event);
    }

    private JPanel decisionsCard(AdminSummary summary) {
        JPanel card = Theme.card("Latest decisions");
        if (summary.getDecisions().isEmpty()) {
            card.add(grey("No administrator has decided anything yet."));
        }
        for (HistoryItem each : summary.getDecisions()) {
            card.add(new EntryRow(each.getDecision().getAction().getLabel() + ": "
                    + each.getDecision().getTargetTitle(),
                    new PlaceOpener(Place.HISTORY, navigator), null, Theme.GREY,
                    each.getDecision().getReason(),
                    AdminParts.timeOf(each.getDecision().getDecidedOn()) + ", by "
                    + each.getDecision().getAdministratorName()));
        }
        addButton(card, "Open the history", Place.HISTORY);
        return card;
    }

    private static JPanel grey(String text) {
        JPanel area = new JPanel(new BorderLayout());
        area.setOpaque(false);
        area.setAlignmentX(LEFT_ALIGNMENT);
        area.add(Theme.paragraph(text, 14, false, Theme.GREY, WIDTH));
        return area;
    }

    private void addButton(JPanel card, String text, Place place) {
        StyledButton button = new StyledButton(text, StyledButton.Style.PLAIN);
        button.setActionCommand(place.name());
        button.addActionListener(this);
        card.add(Box.createVerticalStrut(10));
        card.add(button);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        navigator.open(Place.valueOf(e.getActionCommand()));
    }
}
