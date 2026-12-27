package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.app.DisplayText;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Application;
import internbridge.model.ApplicationStatus;
import internbridge.model.Notification;
import internbridge.model.Opportunity;
import internbridge.model.Student;
import internbridge.service.ActivityRecord;
import internbridge.service.DashboardSummary;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;

/**
 * The student's records at one glance. DashboardService counts them in the
 * files each time the page is opened. This class only draws the answer.
 */
class Dashboard extends JPanel implements ActionListener {
    private static final int MOST = 4;            // rows in one short list
    private static final int MOST_NOTICES = 3;
    private static final int RIGHT_WIDTH = 320;
    private static final int RIGHT_TEXT = RIGHT_WIDTH - 48;
    private static final int LONGEST_NOTICE = 130;

    private final AppServices services;
    private final Navigator navigator;
    private final JPanel top = Theme.column();
    private final JPanel left = Theme.column();
    private final JPanel right = Theme.column();
    private final JPanel profile = Theme.column();
    private LoadTask newest;   // older answers are ignored
    private boolean empty = true;

    Dashboard(AppServices services, Navigator navigator) {
        super(new BorderLayout(0, 14));
        this.services = services;
        this.navigator = navigator;
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
        JPanel leftSide = Theme.column();
        leftSide.add(left);
        leftSide.add(profile);
        JPanel columns = new JPanel(new BorderLayout(16, 0));
        columns.setOpaque(false);
        columns.add(notStretched(leftSide), BorderLayout.CENTER);
        JPanel rightSide = notStretched(right);
        columns.add(new FixedWidth(rightSide), BorderLayout.EAST);
        add(top, BorderLayout.NORTH);
        add(columns, BorderLayout.CENTER);
    }

    private static JPanel notStretched(JPanel column) {
        JPanel area = new JPanel(new BorderLayout());
        area.setOpaque(false);
        area.add(column, BorderLayout.NORTH);
        return area;
    }

    /** As high as its content, but always equally wide. */
    private static class FixedWidth extends JPanel {
        FixedWidth(JPanel content) {
            super(new BorderLayout());
            setOpaque(false);
            add(content);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(RIGHT_WIDTH, super.getPreferredSize().height);
        }
    }

    void clear() {
        newest = null;
        empty = true;
        top.removeAll();
        left.removeAll();
        right.removeAll();
        profile.removeAll();
    }

    /** The profile is known at once. The records are read in the background. */
    void load(Student student) {
        profile.removeAll();
        JPanel card = Theme.card("My profile");
        card.add(Theme.fact("University", student.getUniversity(), 200));
        card.add(Theme.fact("Field of study", student.getFieldOfStudy(), 200));
        card.add(Theme.fact("Graduated", student.isGraduate() ? "Yes" : "No", 200));
        List<String> skills = new ArrayList<>(student.getSkills());
        Collections.sort(skills);
        card.add(Theme.fact("Skills", String.join(", ", skills), 200));
        addButton(card, "Open my profile", Place.PROFILE);
        profile.add(card);
        if (empty) {
            top.removeAll();
            top.add(Theme.label("Loading ...", 16, false, Theme.GREY));
        }
        newest = new LoadTask(student);
        newest.execute();
    }

    // ---------- Reading ----------

    /** Each part has its own problem, so one damaged file does not hide all. */
    private static class Content {
        private DashboardSummary summary;
        private String recordsProblem;
        private List<Opportunity> published;
        private String publishedProblem;
        private List<Notification> notices;
        private int unread;
        private String noticesProblem;
    }

    private class LoadTask extends BackgroundTask<Content> {
        private final Student student;

        LoadTask(Student student) {
            this.student = student;
        }

        @Override
        protected Content work() {
            Content found = new Content();
            try {
                found.summary = services.getDashboard().summarize(student, LocalDate.now(),
                        MOST);
            } catch (InvalidInputException | DataStorageException e) {
                found.recordsProblem = "Your records cannot be shown. " + e.getMessage();
            }
            try {
                found.published = services.getDashboard().findNewest(MOST);
            } catch (InvalidInputException | DataStorageException e) {
                found.publishedProblem = "The listings cannot be shown. " + e.getMessage();
            }
            try {
                found.notices = services.getNotices().findNotices(student);
                found.unread = services.getNotices().countUnread(student);
            } catch (InvalidInputException | DataStorageException e) {
                found.noticesProblem = "Your notifications cannot be shown. " + e.getMessage();
            }
            return found;
        }

        @Override
        protected void succeeded(Content found) {
            if (this == newest && student == navigator.getUser()) {
                empty = false;
                draw(found);
            }
        }

        @Override
        protected void failed(String problem) {
            if (this == newest) {
                top.removeAll();
                addProblem(top, "The dashboard cannot be shown. " + problem, 500);
                revalidate();
            }
        }
    }

    // ---------- Drawing ----------

    private void draw(Content found) {
        String focused = FocusFinder.nameOfFocused(left, right);
        top.removeAll();
        left.removeAll();
        right.removeAll();
        if (found.summary == null) {
            addProblem(top, found.recordsProblem, 500);
        } else {
            drawNumbers(found);
            addCard(left, deadlinesCard(found.summary));
            addCard(left, savedCard(found.summary));
            addCard(right, applicationsCard(found.summary));
        }
        addCard(left, publishedCard(found));
        addCard(right, noticesCard(found));
        revalidate();
        repaint();
        if (focused != null && FocusFinder.findNamed(this, focused) != null) {
            FocusFinder.findNamed(this, focused).requestFocusInWindow();
        }
    }

    private static void addCard(JPanel column, JPanel card) {
        column.add(card);
        column.add(Box.createVerticalStrut(14));
    }

    private static void addProblem(JPanel place, String problem, int width) {
        place.add(Theme.banner(problem, Theme.PALE_RED, Theme.RED, width));
    }

    private void drawNumbers(Content found) {
        DashboardSummary summary = found.summary;
        top.add(Theme.label("Saved opportunities: " + summary.getSavedCount()
                + ". Applications: " + summary.getApplicationCount() + ".",
                17, true, Theme.INK));
        top.add(Box.createVerticalStrut(12));
        JPanel tiles = new JPanel(new GridLayout(1, 4, 12, 0));
        tiles.setOpaque(false);
        tiles.setAlignmentX(LEFT_ALIGNMENT);
        tiles.add(tile(summary.getClosingSoon(), "Closing within 7 days", Theme.RED));
        tiles.add(tile(summary.countWaiting(), "Waiting for a result", Theme.INK));
        tiles.add(tile(summary.getDocumentsNotReady(), "Documents not ready", Theme.ORANGE));
        if (found.noticesProblem == null) {
            tiles.add(tile(found.unread, "Unread notifications", Theme.GREEN));
        }
        top.add(tiles);
    }

    /** 0 is grey: nothing to do here. */
    private static JPanel tile(int number, String meaning, Color color) {
        RoundPanel tile = new RoundPanel(new BorderLayout(0, 2), Color.WHITE, Theme.LINE);
        Theme.space(tile, 12, 16, 13, 12);
        tile.add(Theme.label("" + number, 28, true, number == 0 ? Theme.GREY : color),
                BorderLayout.NORTH);
        tile.add(Theme.paragraph(meaning, 14, false, Theme.GREY, 130), BorderLayout.CENTER);
        return tile;
    }

    /** One button that leads to a page. actionPerformed reads the place. */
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

    private JPanel deadlinesCard(DashboardSummary summary) {
        JPanel card = Theme.card("Upcoming deadlines");
        card.add(grey("Of saved listings that you have not recorded an application for."));
        card.add(Box.createVerticalStrut(8));
        for (ActivityRecord each : summary.getUpcoming()) {
            Opportunity listing = each.getListing();
            card.add(new EntryRow(listing.getTitle(),
                    new RecordOpener(Place.SAVED, each.getOpportunityId(), navigator),
                    DisplayText.shortDeadlineOf(listing),
                    ListingCard.isSoon(listing) ? Theme.RED : Theme.GREY,
                    DisplayText.longDate(listing.getDeadline()) + ". Documents: "
                    + DisplayText.documentsOf(each.getSaved())));
        }
        if (summary.getUpcoming().isEmpty()) {
            card.add(text("There is no coming deadline."));
        }
        int unknown = summary.getWithoutDeadline();
        if (unknown > 0) {
            card.add(Box.createVerticalStrut(6));
            card.add(grey(unknown + (unknown == 1 ? " saved listing does" : " saved listings do")
                    + " not state a deadline. Please check the original announcement."));
        }
        return card;
    }

    private JPanel savedCard(DashboardSummary summary) {
        JPanel card = Theme.card("Recently saved");
        for (ActivityRecord each : summary.getRecentlySaved()) {
            Opportunity listing = each.getListing();
            String status = DisplayText.statusOf(listing);
            card.add(new EntryRow(DisplayText.titleOf(listing),
                    new RecordOpener(Place.SAVED, each.getOpportunityId(), navigator),
                    status.equals("Active") ? null : status, Theme.RED,
                    "Saved on " + DisplayText.longDate(each.getSaved().getSavedOn())));
        }
        if (summary.getSavedCount() == 0) {
            card.add(text("You have not saved anything yet. Open a listing and press "
                    + "\"Save this opportunity\"."));
        }
        addButton(card, "Open saved opportunities", Place.SAVED);
        return card;
    }

    private JPanel publishedCard(Content found) {
        JPanel card = Theme.card("Recently published");
        if (found.published == null) {
            addProblem(card, found.publishedProblem, 330);
            return card;
        }
        for (Opportunity each : found.published) {
            card.add(new EntryRow(each.getTitle(), new ListingOpener(each.getId(), navigator),
                    DisplayText.shortAnnouncedOn(each), Theme.GREY,
                    (each.getOrganization() == null ? "Organization not stated"
                            : each.getOrganization()) + ", " + DisplayText.placeOf(each)));
        }
        if (found.published.isEmpty()) {
            card.add(text("There are no active listings."));
        }
        return card;
    }

    private JPanel applicationsCard(DashboardSummary summary) {
        JPanel card = Theme.card("Applications by status");
        if (summary.getApplicationCount() == 0) {
            card.add(sideText("No applications yet. After you apply somewhere, record it here. "
                    + "InternBridge does not send applications.", Theme.GREY));
        } else {
            for (ApplicationStatus each : ApplicationStatus.values()) {
                card.add(countLine(each.getLabel(), summary.count(each)));
            }
            Application latest = summary.getLatestChange().getApplication();
            card.add(Box.createVerticalStrut(8));
            card.add(sideText("Last change: "
                    + DisplayText.titleOf(summary.getLatestChange().getListing()) + ", "
                    + DisplayText.statusOf(latest), Theme.GREY));
        }
        addButton(card, "Open my applications", Place.APPLICATIONS);
        return card;
    }

    private static JPanel countLine(String name, int number) {
        JPanel line = new JPanel(new BorderLayout());
        line.setOpaque(false);
        line.setAlignmentX(LEFT_ALIGNMENT);
        Theme.space(line, 4, 0, 4, 0);
        Color color = (number == 0) ? Theme.GREY : Theme.INK;
        line.add(Theme.label(name, 15, false, color), BorderLayout.CENTER);
        line.add(Theme.label("" + number, 15, number > 0, color), BorderLayout.EAST);
        return line;
    }

    private JPanel noticesCard(Content found) {
        JPanel card = Theme.card("Recent notifications");
        if (found.notices == null) {
            addProblem(card, found.noticesProblem, RIGHT_TEXT - 40);
            return card;
        }
        for (int i = 0; i < found.notices.size() && i < MOST_NOTICES; i++) {
            Notification each = found.notices.get(i);
            card.add(Theme.paragraph((each.isRead() ? "" : "Unread: ")
                    + each.getType().getLabel() + ", "
                    + DisplayText.longDate(each.getCreatedOn()), 14, !each.isRead(),
                    each.isRead() ? Theme.GREY : Theme.GREEN, RIGHT_TEXT));
            card.add(Box.createVerticalStrut(2));
            card.add(sideText(shorten(DisplayText.noticeOf(each)), Theme.INK));
            card.add(Box.createVerticalStrut(10));
        }
        if (found.notices.isEmpty()) {
            card.add(sideText("Nothing yet. You get one when a saved listing closes within "
                    + "7 days, and when new listings match your profile.", Theme.GREY));
        }
        addButton(card, "Open notifications", Place.NOTICES);
        return card;
    }

    private static String shorten(String text) {
        return (text.length() <= LONGEST_NOTICE) ? text
                : text.substring(0, LONGEST_NOTICE).trim() + " ...";
    }

    private static JPanel wide(String text, Color color) {
        JPanel area = new JPanel(new BorderLayout());
        area.setOpaque(false);
        area.setAlignmentX(LEFT_ALIGNMENT);
        area.add(Theme.paragraph(text, 14, false, color, 330));
        return area;
    }

    private static JPanel grey(String text) {
        return wide(text, Theme.GREY);
    }

    private static JPanel text(String text) {
        return wide(text, Theme.INK);
    }

    private static JPanel sideText(String text, Color color) {
        JPanel area = new JPanel(new BorderLayout());
        area.setOpaque(false);
        area.setAlignmentX(LEFT_ALIGNMENT);
        area.add(Theme.paragraph(text, 14, false, color, RIGHT_TEXT));
        return area;
    }
}
