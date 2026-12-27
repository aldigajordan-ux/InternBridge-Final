package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.ModerationAction;
import internbridge.model.User;
import internbridge.service.HistoryItem;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/**
 * Every decision of every administrator, the newest first. A decision is
 * never changed or removed: undoing one adds another line.
 */
public class HistoryScreen extends Screen implements ActionListener {
    private static final int STEP = 30;
    private static final int WIDTH = 560;

    private final ChoiceBox filter = new ChoiceBox("Show", "All decisions");
    private final JPanel list = Theme.column();
    private final JScrollPane area;
    private StyledButton more;
    private List<HistoryItem> items;   // null until the first loading
    private int most = STEP;
    private LoadTask newest;           // older answers are ignored

    public HistoryScreen(AppServices services, Navigator navigator) {
        super(services, navigator);
        JPanel head = Theme.column();
        head.add(Theme.label("History", 26, true, Theme.INK));
        head.add(Box.createVerticalStrut(3));
        head.add(Theme.paragraph("What administrators decided, when and why. Nothing is ever "
                + "removed from this list.", 15, false, Theme.GREY, 640));
        head.add(Box.createVerticalStrut(10));
        List<String> labels = new ArrayList<>();
        for (ModerationAction each : ModerationAction.values()) {
            labels.add(each.getLabel());
        }
        filter.setChoices(labels);
        filter.setListener(this);
        JPanel line = new JPanel(new BorderLayout());
        line.setOpaque(false);
        line.setAlignmentX(LEFT_ALIGNMENT);
        line.add(filter, BorderLayout.WEST);
        head.add(line);
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        Theme.space(top, 22, 28, 10, 28);
        top.add(head);
        Page page = new Page(new BorderLayout(), Theme.GROUND);
        Theme.space(page, 4, 28, 24, 28);
        page.add(list, BorderLayout.NORTH);
        area = page.inScrollArea();
        add(top, BorderLayout.NORTH);
        add(area, BorderLayout.CENTER);
    }

    @Override
    public void refresh() {
        if (items == null) {
            list.removeAll();
            list.add(Theme.label("Loading ...", 16, false, Theme.GREY));
        }
        newest = new LoadTask();
        newest.execute();
    }

    @Override
    public void clear() {
        setMessage(null);
        items = null;
        newest = null;
        most = STEP;
        filter.reset();
        list.removeAll();
    }

    private void draw() {
        int place = area.getVerticalScrollBar().getValue();
        list.removeAll();
        more = null;
        int fitting = 0;
        for (HistoryItem each : items) {
            if (filter.getChoice() == null || filter.getChoice().equals(
                    each.getDecision().getAction().getLabel())) {
                fitting++;
                if (fitting <= most) {
                    list.add(card(each));
                    list.add(Box.createVerticalStrut(10));
                }
            }
        }
        if (fitting == 0) {
            list.add(Theme.card(items.isEmpty() ? "No decisions yet"
                    : "No decision fits this choice"));
        } else if (fitting > most) {
            more = new StyledButton("Show older ones", StyledButton.Style.PLAIN);
            more.addActionListener(this);
            list.add(more);
        }
        revalidate();
        repaint();
        validate();   // arrange now, because the place below depends on it
        area.getVerticalScrollBar().setValue(place);
    }

    private JPanel card(HistoryItem item) {
        RoundPanel card = new RoundPanel(new BorderLayout(), Color.WHITE, Theme.LINE);
        Theme.space(card, 13, 18, 12, 18);
        JPanel first = new JPanel(new BorderLayout());
        first.setOpaque(false);
        first.setAlignmentX(LEFT_ALIGNMENT);
        first.add(AdminParts.actionSign(item.getDecision().getAction()), BorderLayout.WEST);
        first.add(Theme.label(AdminParts.timeOf(item.getDecision().getDecidedOn()), 14, false,
                Theme.GREY), BorderLayout.EAST);
        JPanel column = Theme.column();
        column.add(first);
        column.add(Box.createVerticalStrut(8));
        column.add(Theme.paragraph(item.getDecision().getTargetTitle(), 16, true, Theme.INK,
                WIDTH));
        column.add(Box.createVerticalStrut(3));
        column.add(Theme.paragraph("Reason: " + item.getDecision().getReason(), 15, false,
                Theme.INK, WIDTH));
        column.add(Box.createVerticalStrut(3));
        column.add(Theme.paragraph(item.getKind() + ". By "
                + item.getDecision().getAdministratorName(), 14, false, Theme.GREY, WIDTH));
        if (item.getListing() != null) {
            StyledButton open = new StyledButton("Manage this listing", StyledButton.Style.LINK);
            open.getAccessibleContext().setAccessibleName("Manage this listing: "
                    + item.getListing().getTitle());
            open.addActionListener(new ManageOpener(item.getListing().getId(), navigator));
            column.add(open);
        }
        card.add(column);
        return card;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (items == null) {
            return;
        }
        if (e.getSource() == more) {
            most += STEP;
            draw();
        } else {   // another choice in the filter
            most = STEP;
            draw();
            area.getVerticalScrollBar().setValue(0);
        }
    }

    private class LoadTask extends BackgroundTask<List<HistoryItem>> {
        private final User person = navigator.getUser();

        @Override
        protected List<HistoryItem> work() throws InvalidInputException, DataStorageException {
            return services.getAdmin().findHistory(person);
        }

        @Override
        protected void succeeded(List<HistoryItem> found) {
            if (this == newest) {
                items = found;
                draw();
            }
        }

        @Override
        protected void failed(String problem) {
            if (this == newest) {
                items = null;
                list.removeAll();
                list.add(Theme.banner("The history cannot be shown. " + problem,
                        Theme.PALE_RED, Theme.RED, WIDTH));
                revalidate();
                repaint();
            }
        }
    }
}
