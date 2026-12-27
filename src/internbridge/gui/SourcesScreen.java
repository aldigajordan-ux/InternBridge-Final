package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.app.CollectionProgress;
import internbridge.app.SourceRecord;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.ModerationRecord;
import internbridge.model.SourceState;
import internbridge.model.User;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Where the listings come from, and whether the last collection worked. A
 * source is called working only after a real collection was successful.
 */
public class SourcesScreen extends Screen implements ActionListener, DecisionPanel.Host {
    private static final int WIDTH = 560;
    private static final int MOST_EVENTS = 8;

    private final JPanel messageArea = Theme.column();
    private final JPanel column = Theme.column();
    private final StyledButton collect =
            new StyledButton("Collect now", StyledButton.Style.MAIN);
    private final DecisionPanel unblocking;
    private Content shown;            // null until the first loading
    private LoadTask newest;          // older answers are ignored
    private final CollectionPanel collection;

    /** What one look gives. Each part can have its own problem. */
    private static class Content {
        private boolean telegramOn;
        private List<SourceRecord> sources;
        private List<String> channels;
        private List<ModerationRecord> blocks;
    }

    public SourcesScreen(AppServices services, Navigator navigator) {
        super(services, navigator);
        unblocking = new DecisionPanel(services, navigator, this, "Sources", WIDTH);
        collection = new CollectionPanel(navigator);
        collect.addActionListener(this);
        JPanel words = Theme.column();
        words.add(Theme.label("Sources", 26, true, Theme.INK));
        words.add(Box.createVerticalStrut(3));
        words.add(Theme.paragraph("If one source fails, the others still work, and nothing that "
                + "is stored gets lost.", 15, false, Theme.GREY, 420));
        JPanel head = new JPanel(new BorderLayout(16, 0));
        head.setOpaque(false);
        head.setAlignmentX(LEFT_ALIGNMENT);
        head.add(words, BorderLayout.CENTER);
        head.add(AdminParts.atTop(collectHolder()), BorderLayout.EAST);
        JPanel all = Theme.column();
        all.add(head);
        all.add(Box.createVerticalStrut(12));
        all.add(messageArea);
        all.add(collection);
        all.add(column);
        Page page = new Page(new BorderLayout(), Theme.GROUND);
        Theme.space(page, 22, 28, 26, 28);
        page.add(all, BorderLayout.NORTH);
        add(page.inScrollArea(), BorderLayout.CENTER);
    }

    private JPanel collectHolder() {
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(collect);
        return holder;
    }

    // ---------- Loading ----------

    @Override
    public void refresh() {
        showMessage(takeMessage(), true);
        if (shown == null) {
            column.removeAll();
            column.add(Theme.label("Loading ...", 16, false, Theme.GREY));
        }
        load();
    }

    private void load() {
        newest = new LoadTask();
        newest.execute();
    }

    /** A running collection goes on after the logout. It only stops with the window. */
    @Override
    public void clear() {
        setMessage(null);
        messageArea.removeAll();
        collection.clear();
        shown = null;
        newest = null;
        unblocking.reset();
        column.removeAll();
    }

    @Override
    public String getUnsaved() {
        return unblocking.getUnsaved();
    }

    @Override
    public String getRunningWork() {
        return !collection.isRunning() ? null : "A collection is running. If you close the "
                + "window now, it stops in the middle.\nNothing that is stored gets lost, and the next collection "
                + "continues.";
    }

    private class LoadTask extends BackgroundTask<Content> {
        private final User person = navigator.getUser();

        @Override
        protected Content work() throws InvalidInputException, DataStorageException {
            Content found = new Content();
            found.telegramOn = services.getCollector().isTelegramOn();
            found.sources = services.getCollector().findSources(person);
            found.channels = services.getCollector().findApprovedChannels(person);
            found.blocks = services.getAdmin().findBlocks(person);
            return found;
        }

        @Override
        protected void succeeded(Content found) {
            if (this == newest) {
                shown = found;
                draw();
            }
        }

        @Override
        protected void failed(String problem) {
            if (this == newest) {
                shown = null;
                column.removeAll();
                column.add(Theme.banner("The sources cannot be shown. " + problem,
                        Theme.PALE_RED, Theme.RED, WIDTH));
                revalidate();
                repaint();
            }
        }
    }

    // ---------- Drawing ----------

    private void draw() {
        column.removeAll();
        for (SourceRecord each : shown.sources) {
            addCard(sourceCard(each));
        }
        addCard(channelsCard());
        addCard(blocksCard());
        revalidate();
        repaint();
        FocusFinder.rescue(collect);
    }

    private void addCard(JPanel card) {
        column.add(card);
        column.add(Box.createVerticalStrut(14));
    }

    private static JPanel sourceCard(SourceRecord source) {
        LocalDateTime now = LocalDateTime.now();
        SourceState state = source.getState();
        JPanel card = Theme.card(source.getName());
        JPanel signs = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        signs.setOpaque(false);
        signs.setAlignmentX(LEFT_ALIGNMENT);
        if (source.isSwitchedOff()) {
            signs.add(Theme.sign("Switched off here", Theme.PALE_GREY, Theme.INK));
        } else {
            signs.add(source.isReady() ? Theme.sign("Ready", Theme.PALE_GREY, Theme.INK)
                    : Theme.sign("Not set up", Theme.PALE_ORANGE, Theme.ORANGE));
            signs.add(Box.createHorizontalStrut(6));
            signs.add(AdminParts.conditionSign(source.getShortCondition(now)));
        }
        card.add(signs);
        card.add(Box.createVerticalStrut(8));
        card.add(Theme.paragraph(source.getSetup(), 15, false, Theme.GREY, WIDTH));
        if (state == null) {
            return card;
        }
        String condition = source.getCondition(now);
        // "Please collect now" would be wrong advice for a switched off source.
        if (!condition.equals("OK") && !source.isSwitchedOff()) {
            card.add(Box.createVerticalStrut(8));
            card.add(Theme.paragraph(condition, 15, true,
                    AdminParts.conditionColor(source.getShortCondition(now)), WIDTH));
        }
        card.add(Box.createVerticalStrut(4));
        int right = WIDTH - 170;
        card.add(Theme.fact("Last success", AdminParts.timeOf(state.getLastSuccess()), right));
        card.add(Theme.fact("Last try", AdminParts.timeOf(state.getLastTry()), right));
        card.add(Theme.fact("Last run", numbersOf(state), right));
        for (String notice : state.getNotices()) {
            card.add(Theme.fact("Note", notice, right));
        }
        List<String> events = state.getHistory();
        for (int i = 0; i < events.size() && i < MOST_EVENTS; i++) {
            card.add(Theme.fact(i == 0 ? "What happened" : "", events.get(i), right));
        }
        return card;
    }

    /** Received = known already + the others. The rest is only said if needed. */
    static String numbersOf(SourceState state) {
        String text = state.getReceived() + " received, " + state.getSkipped()
                + " known already, " + state.getProcessed() + " processed, "
                + state.getFlagged() + " uncertain, " + state.getFailed() + " failed";
        if (state.getUnreadable() > 0) {
            text += ", " + state.getUnreadable() + " unreadable";
        }
        if (state.getClosed() > 0) {
            text += ", " + state.getClosed() + " closed";
        }
        return state.getWithdrawn() > 0 ? text + ", " + state.getWithdrawn()
                + " removed because the source asked for it" : text;
    }

    private JPanel channelsCard() {
        JPanel card = Theme.card("Approved Telegram channels");
        if (shown.channels.isEmpty()) {
            card.add(Theme.paragraph("No channel is approved yet.", 15, false, Theme.INK,
                    WIDTH));
        }
        for (String each : shown.channels) {
            card.add(Theme.paragraph("- " + (each.matches("-?[0-9]+") ? each : "@" + each), 15,
                    false, Theme.INK, WIDTH));
        }
        card.add(Box.createVerticalStrut(6));
        card.add(Theme.paragraph("They stand in the file telegram-channels.txt, one in each "
                + "line. " + (shown.telegramOn ? "They are read when a bot token is set on "
                + "this computer. The README explains how."
                : "This folder does not read them. Stage 9 does."), 14, false, Theme.GREY,
                WIDTH));
        return card;
    }

    private JPanel blocksCard() {
        JPanel holder = Theme.column();
        JPanel card = Theme.card("Blocked channels");
        if (shown.blocks.isEmpty()) {
            card.add(Theme.paragraph("No channel is blocked. You can block one on the page "
                    + "Review.", 15, false, Theme.GREY, WIDTH));
            holder.add(card);
            unblocking.reset();
            return holder;
        }
        List<Decision> possible = new ArrayList<>();
        for (ModerationRecord each : shown.blocks) {
            card.add(Theme.paragraph(each.getTargetTitle(), 15, true, Theme.INK, WIDTH));
            card.add(Theme.paragraph("Since " + AdminParts.timeOf(each.getDecidedOn()) + ", by "
                    + each.getAdministratorName() + ". " + each.getReason(), 14, false,
                    Theme.GREY, WIDTH));
            card.add(Box.createVerticalStrut(8));
            possible.add(Decision.unblock(each));
        }
        holder.add(card);
        holder.add(Box.createVerticalStrut(14));
        unblocking.show("Allow a channel again", possible);
        holder.add(unblocking);
        return holder;
    }

    private void showMessage(String text, boolean good) {
        messageArea.removeAll();
        if (text != null) {
            messageArea.add(Theme.banner(text, good ? Theme.PALE_GREEN : Theme.PALE_RED,
                    good ? Theme.GREEN_HOVER : Theme.RED, WIDTH));
            messageArea.add(Box.createVerticalStrut(12));
        }
        messageArea.revalidate();
        messageArea.repaint();
    }

    // ---------- What it does ----------

    @Override
    public void actionPerformed(ActionEvent e) {
        if (collection.isRunning() || shown == null) {
            return;   // one after the other
        }
        if (navigator.confirm(question(), "Collect")) {
            showMessage(null, true);
            collect.setText("Collecting ...");
            collection.start();
            new CollectTask().execute();
        }
    }

    /** Names what will be used, and when it was used the last time. */
    private String question() {
        String names = "";
        for (SourceRecord each : shown.sources) {
            if (each.isReady()) {
                names += "\n- " + each.getName() + ", last success: " + (each.getState() == null
                        ? "never" : AdminParts.timeOf(each.getState().getLastSuccess()));
            }
        }
        return "Collect now from these sources?" + names + "\n\nIt can take some minutes.\n"
                + (shown.telegramOn ? "Please do not do it if another folder or computer uses "
                + "the same Telegram bots." : "Telegram is not used here, because Stage 9 uses "
                + "the same Telegram bots.");
    }

    @Override
    public void decided(String message) {
        showMessage(message, true);
        load();
    }

    @Override
    public void redraw() {
        if (shown != null) {
            draw();
        }
    }

    /** Swing calls run() a bit later, in the event thread. */
    private class Step implements Runnable {
        private final int number;
        private final String text;

        Step(int number, String text) {
            this.number = number;
            this.text = text;
        }

        @Override
        public void run() {
            collection.stepStarted(number, text);
        }
    }

    private class SourceStart implements Runnable {
        private final String name;
        private final int number;
        private final int all;

        SourceStart(String name, int number, int all) {
            this.name = name;
            this.number = number;
            this.all = all;
        }

        @Override
        public void run() {
            collection.sourceStarted(name, number, all);
        }
    }

    private class SourceEnd implements Runnable {
        private final SourceState result;
        private final User person;

        SourceEnd(SourceState result, User person) {
            this.result = result;
            this.person = person;
        }

        @Override
        public void run() {
            if (person == navigator.getUser()) {
                collection.addResult(result);
            }
        }
    }

    /**
     * The collection itself. It runs in the background and must not touch
     * the window, so it hands over small Runnable objects.
     */
    private class CollectTask extends BackgroundTask<List<SourceState>>
            implements CollectionProgress {
        private final User person = navigator.getUser();
        private String warning = "";

        @Override
        public void sourceStarted(String name, int number, int all) {
            SwingUtilities.invokeLater(new SourceStart(name, number, all));
        }

        @Override
        public void stepStarted(int number, String text) {
            SwingUtilities.invokeLater(new Step(number, text));
        }

        @Override
        public void sourceFinished(SourceState result) {
            SwingUtilities.invokeLater(new SourceEnd(result, person));
        }

        @Override
        public void warned(String text) {
            warning += "\n" + text;
        }

        @Override
        protected List<SourceState> work() throws InvalidInputException, DataStorageException {
            return services.getCollector().collect(person, this);
        }

        @Override
        protected void succeeded(List<SourceState> results) {
            String text = "The collection is finished.";
            boolean good = warning.isEmpty();
            for (SourceState each : results) {
                good = good && each.getProblem() == null;
                text += "\n" + each.getId() + ": " + (each.getProblem() == null
                        ? numbersOf(each) : each.getProblem());
            }
            finish(text + warning, good);
        }

        /** The results of the sources before the problem stay on the page. */
        @Override
        protected void failed(String problem) {
            finish("The collection has stopped. " + problem + warning, false);
        }

        private void finish(String text, boolean good) {
            boolean same = person == navigator.getUser();
            collection.finish(same ? text : null, good);
            collect.setText("Collect now");
            if (same) {
                load();
            }
        }
    }
}
