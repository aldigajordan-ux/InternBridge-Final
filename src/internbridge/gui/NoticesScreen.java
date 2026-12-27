package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Student;
import internbridge.service.NoticeFilter;
import internbridge.service.NoticeRecord;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/**
 * All notifications of the student. NotificationService makes them, with
 * the same rules as in the console. Nothing is sent outside InternBridge.
 */
public class NoticesScreen extends Screen implements ActionListener {
    private static final int STEP = 30;   // so many are shown at first

    private final JPanel messageArea = Theme.column();
    private final JPanel list = Theme.column();
    private final JScrollPane area;
    private final ChoiceBox filter = new ChoiceBox("Show", "All notifications");
    private final StyledButton markAll =
            new StyledButton("Mark all as read", StyledButton.Style.PLAIN);
    private StyledButton more;

    private List<NoticeRecord> records;   // null until the first loading
    private String openSummary;           // the ID of the one that shows its listings
    private int most = STEP;
    private boolean busy = false;
    private LoadTask newest;              // older answers are ignored

    public NoticesScreen(AppServices services, Navigator navigator) {
        super(services, navigator);
        JPanel head = Theme.column();
        head.add(Theme.label("Notifications", 26, true, Theme.INK));
        head.add(Box.createVerticalStrut(3));
        head.add(Theme.paragraph("They are made when you log in and when you open this page. "
                + "InternBridge sends no email, SMS or phone messages.", 15, false,
                Theme.GREY, 640));
        head.add(Box.createVerticalStrut(10));
        head.add(messageArea);
        List<String> labels = new ArrayList<>();
        for (NoticeFilter each : NoticeFilter.values()) {
            labels.add(each.getLabel());
        }
        filter.setChoices(labels);
        filter.setListener(this);
        markAll.addActionListener(this);
        JPanel line = new JPanel(new BorderLayout());
        line.setOpaque(false);
        line.setAlignmentX(LEFT_ALIGNMENT);
        line.add(filter, BorderLayout.WEST);
        JPanel below = new JPanel(new BorderLayout());
        below.setOpaque(false);
        below.add(markAll, BorderLayout.SOUTH);
        line.add(below, BorderLayout.EAST);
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

    private Student student() {
        return (navigator.getUser() instanceof Student) ? (Student) navigator.getUser() : null;
    }

    // ---------- Loading ----------

    @Override
    public void refresh() {
        showMessage(takeMessage(), true);
        if (records == null) {
            list.removeAll();
            list.add(Theme.label("Loading ...", 16, false, Theme.GREY));
            markAll.setEnabled(false);
        }
        load(null, true);
    }

    private void load(String message, boolean check) {
        newest = new LoadTask(student(), message, check);
        newest.execute();
    }

    @Override
    public void clear() {
        setMessage(null);
        showMessage(null, true);
        records = null;
        openSummary = null;
        most = STEP;
        busy = false;
        newest = null;
        filter.reset();
        list.removeAll();
    }

    private class LoadTask extends BackgroundTask<List<NoticeRecord>> {
        private final Student student;
        private final String message;   // what was changed before, or null
        private final boolean check;
        private String problem;         // the texts can be read, but not more

        LoadTask(Student student, String message, boolean check) {
            this.student = student;
            this.message = message;
            this.check = check;
        }

        @Override
        protected List<NoticeRecord> work() throws InvalidInputException, DataStorageException {
            try {
                if (check) {
                    services.getNotices().checkAll(student);
                }
            } catch (InvalidInputException | DataStorageException e) {
                problem = "New notifications could not be checked. " + e.getMessage();
            }
            List<NoticeRecord> found = services.getNotices().findRecords(student);
            try {
                services.getNotices().connect(student, found);
            } catch (InvalidInputException | DataStorageException e) {
                problem = "The listings behind the notifications cannot be shown. "
                        + e.getMessage();
            }
            return found;
        }

        @Override
        protected void succeeded(List<NoticeRecord> found) {
            if (this == newest) {
                records = found;
                draw();
                if (problem != null) {
                    showMessage(problem, false);
                } else if (message != null) {
                    showMessage(message, true);
                }
                navigator.countNotices();
            }
        }

        @Override
        protected void failed(String reason) {
            if (this == newest) {
                records = null;
                list.removeAll();
                list.add(Theme.banner("Your notifications cannot be shown. " + reason,
                        Theme.PALE_RED, Theme.RED, 600));
                markAll.setEnabled(false);
                revalidate();
                repaint();
            }
        }
    }

    // ---------- Drawing ----------

    private void draw() {
        int place = area.getVerticalScrollBar().getValue();
        String focused = FocusFinder.nameOfFocused(this);
        list.removeAll();
        more = null;
        int fitting = 0;
        boolean unread = false;
        for (NoticeRecord each : records) {
            unread = unread || !each.getNotice().isRead();
            if (filter.getIndex() == 0
                    || NoticeFilter.values()[filter.getIndex() - 1].fits(each)) {
                fitting++;
                if (fitting <= most) {
                    list.add(new NoticeCard(each, this,
                            each.getNotice().getId().equals(openSummary)));
                    list.add(Box.createVerticalStrut(10));
                }
            }
        }
        if (fitting == 0) {
            drawEmpty();
        } else if (fitting > most) {
            more = new StyledButton("Show older ones", StyledButton.Style.PLAIN);
            more.addActionListener(this);
            list.add(more);
        }
        markAll.setEnabled(unread);
        revalidate();
        repaint();
        validate();   // arrange now, because the place below depends on it
        area.getVerticalScrollBar().setValue(place);
        if (focused != null) {
            Component same = FocusFinder.findNamed(this, focused);
            if (same == null || !same.isEnabled()) {   // "Mark as read" is gone now
                same = FocusFinder.findNamed(filter, "Show");
            }
            if (same != null) {
                same.requestFocusInWindow();
            }
        }
    }

    private void drawEmpty() {
        JPanel card = Theme.card(records.isEmpty() ? "No notifications yet"
                : "No notification fits this choice");
        if (records.isEmpty()) {
            card.add(Theme.paragraph("You get one when a saved listing closes within 7 days, "
                    + "is over or is hidden, when new listings match your field or skills, "
                    + "and when an administrator writes to all students.", 15, false,
                    Theme.GREY, 560));
        }
        list.add(card);
    }

    private void showMessage(String text, boolean good) {
        messageArea.removeAll();
        if (text != null) {
            messageArea.add(Theme.banner(text, good ? Theme.PALE_GREEN : Theme.PALE_RED,
                    good ? Theme.GREEN_HOVER : Theme.RED, 600));
            messageArea.add(Box.createVerticalStrut(8));
        }
        messageArea.revalidate();
        messageArea.repaint();
    }

    // ---------- What it does ----------

    @Override
    public void actionPerformed(ActionEvent e) {
        if (records == null) {
            return;
        }
        if (e.getSource() == markAll) {
            change(new MarkTask(null, "All notifications are marked as read."));
        } else if (e.getSource() == more) {
            most += STEP;
            draw();
        } else {   // another choice in the filter
            most = STEP;
            draw();
            area.getVerticalScrollBar().setValue(0);
        }
    }

    /** Called by a card: show or hide the listings of a summary. */
    void switchSummary(String noticeId) {
        openSummary = noticeId.equals(openSummary) ? null : noticeId;
        draw();
    }

    void markAsRead(NoticeRecord record) {
        change(new MarkTask(record.getNotice().getId(), null));
    }

    /** Opening what a notification is about counts as reading it. */
    void readAndOpen(NoticeRecord record, ListingOpener opener) {
        if (!record.getNotice().isRead()) {
            markAsRead(record);
        }
        opener.open();
    }

    Navigator getNavigator() {
        return navigator;
    }

    private void change(MarkTask task) {
        if (!busy) {   // one change after the other
            busy = true;
            task.execute();
        }
    }

    private class MarkTask extends BackgroundTask<String> {
        private final Student student = student();
        private final String noticeId;   // null means all
        private final String message;

        MarkTask(String noticeId, String message) {
            this.noticeId = noticeId;
            this.message = message;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            if (noticeId == null) {
                services.getNotices().markAllAsRead(student);
            } else {
                services.getNotices().markAsRead(student, noticeId);
            }
            return message;
        }

        @Override
        protected void succeeded(String text) {
            if (student == student()) {
                busy = false;
                showMessage(null, true);
                load(text, false);
            }
        }

        @Override
        protected void failed(String problem) {
            if (student == student()) {
                busy = false;
                showMessage(problem, false);
            }
        }
    }
}
