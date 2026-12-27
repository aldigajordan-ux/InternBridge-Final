package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.app.DisplayText;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Application;
import internbridge.model.Opportunity;
import internbridge.model.SavedOpportunity;
import internbridge.model.SourceReference;
import internbridge.model.Student;
import internbridge.service.EthiopianDate;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalDate;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

/**
 * Everything we know about one listing, and what a student can do with it.
 * What the announcement does not say is shown as "Not stated".
 */
public class DetailsScreen extends Screen implements ActionListener {
    private static final int FACT_WIDTH = 250;
    private static final int SIDE_WIDTH = 288;
    private static final int SIDE_TEXT = SIDE_WIDTH - 46;

    private final JPanel column = Theme.column();
    private final JScrollPane area;
    private final StyledButton back = new StyledButton("Back", StyledButton.Style.LINK);
    private String listingId;
    private Records shown;             // null while loading
    private LoadTask newest;           // older answers are ignored
    private boolean writing = false;   // is the small form for an application open?
    private boolean asking = false;    // "your checklist will be removed too"

    // Made again for each listing
    private StyledButton apply;
    private StyledButton original;
    private StyledButton save;
    private StyledButton removeAnyway;
    private StyledButton keep;
    private StyledButton track;
    private StyledButton prepare;
    private StyledButton manage;
    private StyledButton record;
    private StyledButton cancel;
    private FormField day;
    private FormField notes;

    /** What one look into the files gives. */
    private static class Records {
        private Opportunity listing;       // null when it is gone
        private SavedOpportunity saved;    // null when it is not saved
        private Application application;   // null when there is no record
        private String problem;            // why the records cannot be read, or null
    }

    public DetailsScreen(AppServices services, Navigator navigator) {
        super(services, navigator);
        back.addActionListener(this);
        Page page = new Page(new BorderLayout(), Theme.GROUND);
        Theme.space(page, 12, 28, 26, 28);
        page.add(column, BorderLayout.NORTH);
        area = page.inScrollArea();
        add(area, BorderLayout.CENTER);
    }

    public void setListing(String id) {
        listingId = id;
        shown = null;
        writing = false;
        asking = false;
        area.getVerticalScrollBar().setValue(0);
    }

    @Override
    public void refresh() {
        if (shown == null) {
            showOnly("Loading ...");
        }
        load(takeMessage());
    }

    private void load(String message) {
        newest = new LoadTask(listingId, student(), message);
        newest.execute();
    }

    @Override
    public String getUnsaved() {
        boolean typed = writing && !(notes.getText().isBlank()
                && day.getText().equals(LocalDate.now().toString()));
        return typed ? "the application that you are recording in the details" : null;
    }

    boolean isShowing(String id) {
        return id.equals(listingId);
    }

    @Override
    public void clear() {
        setMessage(null);
        setListing(null);
        newest = null;
        column.removeAll();
    }

    /** null for guests and administrators, who have no saved list. */
    private Student student() {
        return (navigator.getUser() instanceof Student) ? (Student) navigator.getUser() : null;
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

    private void showListing(String message, String problem) {
        Opportunity listing = shown.listing;
        column.removeAll();
        column.add(back);
        column.add(Box.createVerticalStrut(4));
        column.add(Theme.paragraph(listing.getTitle(), 28, true, Theme.INK, 600));
        column.add(Box.createVerticalStrut(3));
        column.add(Theme.paragraph(listing.getOrganization() == null
                ? "Organization not stated" : listing.getOrganization(), 18, false,
                Theme.GREY, 600));
        column.add(Box.createVerticalStrut(10));
        if (message != null) {
            addBanner(message, Theme.PALE_GREEN, Theme.GREEN_HOVER);
        }
        if (problem != null) {
            addBanner(problem, Theme.PALE_RED, Theme.RED);
        }
        String warning = DisplayText.warningOf(listing);
        if (warning != null) {
            boolean over = listing.isHidden() || listing.isExpired();
            addBanner(warning, over ? Theme.PALE_RED : Theme.PALE_ORANGE,
                    over ? Theme.RED : Theme.ORANGE);
        }
        if (navigator.getUser() != null && navigator.getUser().canAdminister()) {
            StyledButton manage = new StyledButton("Manage this listing",
                    StyledButton.Style.PLAIN);
            manage.addActionListener(new ManageOpener(listing.getId(), navigator));
            column.add(manage);
            column.add(Box.createVerticalStrut(12));
        }
        if (listing.isHidden()) {
            // No link and no way to apply: it may be a false offer.
            addBanner("The other details are not shown while it is hidden.",
                    Color.WHITE, Theme.GREY);
        } else {
            if (listing.isNeedsReview()) {
                addBanner("Nobody has checked these details yet. Please compare them with "
                        + "the original announcement.", Theme.PALE_ORANGE, Theme.ORANGE);
            }
            column.add(signs(listing));
            column.add(Box.createVerticalStrut(12));
            JPanel two = new JPanel(new BorderLayout(18, 0));
            two.setOpaque(false);
            two.setAlignmentX(LEFT_ALIGNMENT);
            two.add(top(factCard(listing)), BorderLayout.CENTER);
            two.add(top(actionColumn(listing)), BorderLayout.EAST);
            column.add(two);
        }
        column.revalidate();
        column.repaint();
    }

    private void addBanner(String text, Color ground, Color color) {
        column.add(Theme.banner(text, ground, color, 560));
        column.add(Box.createVerticalStrut(12));
    }

    /** Keeps a part at the top instead of stretching it. */
    private static JPanel top(JPanel part) {
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(part, BorderLayout.NORTH);
        return holder;
    }

    private static JPanel signs(Opportunity listing) {
        JPanel signs = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        signs.setOpaque(false);
        signs.setAlignmentX(LEFT_ALIGNMENT);
        signs.add(ListingCard.statusSign(listing));
        signs.add(Box.createHorizontalStrut(6));
        signs.add(Theme.sign(listing.getType().getLabel(), Theme.PALE_GREY, Theme.INK));
        return signs;
    }

    private JPanel factCard(Opportunity listing) {
        JPanel card = Theme.card("Details");
        List<String> skills = listing.getRequiredSkills();
        addFact(card, "Location", listing.getCity());
        addFact(card, "Country", listing.getCountry());
        addFact(card, "Work", listing.getArrangement().getLabel());
        addFact(card, "For", listing.getAudience().getLabel());
        addFact(card, "Field of study", listing.getField());
        addFact(card, "Duration", listing.getDuration());
        addFact(card, "Published", DisplayText.publishedOn(listing));
        addFact(card, "Qualifications", listing.getEligibility());
        addFact(card, "Required skills", skills.isEmpty() ? null : String.join(", ", skills));
        // Our data has no place for this, so "Not stated" could be wrong.
        addFact(card, "Documents", "Not collected by InternBridge. Please look into the "
                + "original announcement.");
        addFact(card, "Description", listing.getDescription());
        for (SourceReference source : listing.getSources()) {
            addFact(card, "Source", source.getSourceName() + "\n"
                    + (source.getLink() == null ? "Link not stated" : source.getLink()));
        }
        return card;
    }

    private static void addFact(JPanel card, String name, String value) {
        card.add(Theme.fact(name, value, FACT_WIDTH));
    }

    // ---------- The right side ----------

    private JPanel actionColumn(Opportunity listing) {
        JPanel side = Theme.column();
        side.setPreferredSize(null);
        side.add(deadlineCard(listing));
        side.add(Box.createVerticalStrut(14));
        side.add(applyCard(listing));
        if (navigator.getUser() == null || student() != null) {
            side.add(Box.createVerticalStrut(14));
            side.add(recordCard());
        }
        JPanel fixed = new JPanel(new BorderLayout()) {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(SIDE_WIDTH, super.getPreferredSize().height);
            }
        };
        fixed.setOpaque(false);
        fixed.add(side);
        return fixed;
    }

    private JPanel deadlineCard(Opportunity listing) {
        JPanel card = Theme.card("Deadline");
        LocalDate date = listing.getDeadline();
        String written = listing.getDeadlineAsWritten();
        if (date == null) {
            card.add(sideText(written == null ? "Not stated" : "Not clear", 18, true,
                    written == null ? Theme.GREY : Theme.ORANGE));
        } else {
            card.add(sideText(DisplayText.shortDeadlineOf(listing), 20, true,
                    listing.isExpired() || ListingCard.isSoon(listing) ? Theme.RED
                            : Theme.GREEN));
            card.add(sideText(DisplayText.longDate(date), 16, false, Theme.INK));
            EthiopianDate ethiopian = EthiopianDate.of(date);
            if (ethiopian != null) {
                card.add(sideText(ethiopian + " (calculated)", 14, false, Theme.GREY));
            }
        }
        if (written != null) {
            card.add(Box.createVerticalStrut(6));
            card.add(sideText("In the announcement: " + written, 14, false, Theme.INK));
        }
        return card;
    }

    private JPanel applyCard(Opportunity listing) {
        JPanel card = Theme.card("Apply");
        String link = listing.getApplicationLink();
        apply = null;
        original = null;
        if (LinkOpener.isWebPage(link)) {
            apply = addButton(card, "Open the application page", StyledButton.Style.MAIN);
        } else if (LinkOpener.isEmail(link)) {
            card.add(sideText("By email: " + link, 15, false, Theme.INK));
            card.add(Box.createVerticalStrut(8));
            apply = addButton(card, "Write an email", StyledButton.Style.MAIN);
        } else {
            card.add(sideText(link == null ? "How to apply is not stated." : link, 15, false,
                    link == null ? Theme.GREY : Theme.INK));
        }
        if (LinkOpener.originalLink(listing) != null) {
            card.add(Box.createVerticalStrut(8));
            original = addButton(card, "Original announcement", StyledButton.Style.PLAIN);
        }
        card.add(Box.createVerticalStrut(10));
        card.add(sideText("InternBridge does not send applications. You apply with the "
                + "organization.", 14, false, Theme.GREY));
        return card;
    }

    /** Guests see the same buttons. A click asks them to log in. */
    private JPanel recordCard() {
        JPanel card = Theme.card("My records");
        save = null;
        track = null;
        prepare = null;
        manage = null;
        record = null;
        cancel = null;
        removeAnyway = null;
        keep = null;
        if (shown.problem != null) {
            card.add(sideText("Your records cannot be used now. " + shown.problem, 15, false,
                    Theme.RED));
            return card;
        }
        if (asking) {
            card.add(sideText("Your document checklist will be removed too. Continue?", 15,
                    true, Theme.INK));
            card.add(Box.createVerticalStrut(8));
            removeAnyway = addButton(card, "Remove both", StyledButton.Style.PLAIN);
            card.add(Box.createVerticalStrut(8));
            keep = addButton(card, "Keep it saved", StyledButton.Style.MAIN);
            return card;
        }
        if (shown.saved != null) {
            card.add(sideText("Saved on " + DisplayText.longDate(shown.saved.getSavedOn())
                    + ". Documents: " + DisplayText.documentsOf(shown.saved) + ".", 15, false,
                    Theme.INK));
            card.add(Box.createVerticalStrut(8));
            prepare = addButton(card, "Prepare documents", StyledButton.Style.PLAIN);
            card.add(Box.createVerticalStrut(8));
        }
        save = addButton(card, shown.saved == null ? "Save this opportunity"
                : "Remove from saved", StyledButton.Style.PLAIN);
        card.add(Box.createVerticalStrut(14));
        if (shown.application != null) {
            showApplication(card);
        } else if (writing) {
            showApplicationForm(card);
        } else {
            track = addButton(card, "I have applied: track it", StyledButton.Style.PLAIN);
        }
        return card;
    }

    private void showApplication(JPanel card) {
        Application mine = shown.application;
        card.add(sideText("Application: " + mine.getStatus().getLabel(), 16, true,
                Theme.INK));
        card.add(sideText("Applied on " + DisplayText.longDate(mine.getAppliedOn()), 15,
                false, Theme.INK));
        if (!mine.getNotes().isEmpty()) {
            card.add(Box.createVerticalStrut(6));
            card.add(sideText("Notes: " + mine.getNotes(), 15, false, Theme.INK));
        }
        card.add(Box.createVerticalStrut(8));
        manage = addButton(card, "Open in My applications", StyledButton.Style.PLAIN);
    }

    private void showApplicationForm(JPanel card) {
        card.add(day);
        card.add(Box.createVerticalStrut(12));
        card.add(notes);
        card.add(Box.createVerticalStrut(12));
        record = addButton(card, "Record my application", StyledButton.Style.MAIN);
        cancel = addButton(card, "Cancel", StyledButton.Style.LINK);
    }

    private StyledButton addButton(JPanel card, String text, StyledButton.Style style) {
        StyledButton button = new StyledButton(text, style);
        button.setWide(style != StyledButton.Style.LINK);
        button.addActionListener(this);
        card.add(button);
        return button;
    }

    private static JTextArea sideText(String text, int size, boolean bold, Color color) {
        return Theme.paragraph(text, size, bold, color, SIDE_TEXT);
    }

    // ---------- What it does ----------

    @Override
    public void actionPerformed(ActionEvent e) {
        Object pressed = e.getSource();
        if (pressed == back) {
            navigator.goBack();
        } else if (pressed == apply) {
            openLink(shown.listing.getApplicationLink());
        } else if (pressed == original) {
            openLink(LinkOpener.originalLink(shown.listing));
        } else if (student() == null) {
            navigator.askToLogIn((pressed == save ? "Saving a listing" : "Tracking an application")
                    + " needs a student account. Log in or create one. Then you come back "
                    + "to this listing.");
        } else if (pressed == prepare) {
            navigator.openRecord(Place.SAVED, shown.saved.getOpportunityId());
        } else if (pressed == manage) {
            navigator.openRecord(Place.APPLICATIONS, shown.application.getOpportunityId());
        } else if (pressed == save && shown.saved == null) {
            change(new SaveTask());
        } else if (pressed == save && !shown.saved.getDocuments().isEmpty()) {
            asking = true;
            showListing(null, null);
        } else if (pressed == save || pressed == removeAnyway) {
            change(new RemoveTask());
        } else if (pressed == track) {
            startWriting();
        } else if (pressed == record || pressed == day || pressed == notes) {
            change(new RecordTask(day.getText(), notes.getText()));
        } else {   // Cancel, or Keep it saved
            writing = false;
            asking = false;
            showListing(null, null);
        }
    }

    private void startWriting() {
        day = new FormField("Date you applied", "Year-month-day", false, SIDE_TEXT);
        day.setText(LocalDate.now().toString());
        notes = new FormField("Notes", "", false, SIDE_TEXT);
        writing = true;
        showListing(null, null);
        day.startTyping();
    }

    private void openLink(String link) {
        String problem = LinkOpener.open(link);
        if (problem != null) {
            showListing(null, problem);
            area.getVerticalScrollBar().setValue(0);
        }
    }

    /** All buttons are off until the change is stored. */
    private void change(ChangeTask task) {
        StyledButton[] all = {save, removeAnyway, keep, track, record, cancel,
            prepare, manage};
        for (StyledButton each : all) {
            if (each != null) {
                each.setEnabled(false);
            }
        }
        task.execute();
    }

    // ---------- Background work ----------

    private class LoadTask extends BackgroundTask<Records> {
        private final String id;
        private final Student student;
        private final String message;

        LoadTask(String id, Student student, String message) {
            this.id = id;
            this.student = student;
            this.message = message;
        }

        /** If the records are damaged, the listing itself can still be read. */
        @Override
        protected Records work() throws InvalidInputException, DataStorageException {
            Records records = new Records();
            records.listing = services.getActivity().findListings(List.of(id)).get(0);
            if (student != null && records.listing != null) {
                try {
                    records.saved = services.getActivity().findSaved(student, id);
                    records.application =
                            services.getActivity().findApplicationFor(student, id);
                } catch (DataStorageException e) {
                    records.problem = e.getMessage();
                }
            }
            return records;
        }

        @Override
        protected void succeeded(Records records) {
            if (this != newest) {
                return;   // another listing or person in the meantime
            }
            if (records.listing == null) {
                showOnly("This listing is no longer in InternBridge.");
                return;
            }
            shown = records;
            showListing(message, null);
            back.requestFocusInWindow();
            if (message != null) {
                area.validate();   // arrange it now, then go to the top
                area.getVerticalScrollBar().setValue(0);
            }
        }

        @Override
        protected void failed(String problem) {
            if (this == newest) {
                showOnly("The listing cannot be shown. " + problem);
            }
        }
    }

    /**
     * What saving, removing and recording have in common: do it, then read
     * the records again and say what happened. The rules are in the service.
     */
    private abstract class ChangeTask extends BackgroundTask<String> {
        protected final Student student = student();
        protected final String id = listingId;

        @Override
        protected void succeeded(String message) {
            if (id.equals(listingId)) {
                writing = false;
                asking = false;
                load(message);
            }
        }

        @Override
        protected void failed(String problem) {
            if (id.equals(listingId)) {
                showListing(null, problem);
                area.getVerticalScrollBar().setValue(0);
            }
        }
    }

    private class SaveTask extends ChangeTask {
        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            services.getActivity().save(student, id);
            return "Saved. This is only a bookmark, not an application.";
        }
    }

    private class RemoveTask extends ChangeTask {
        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            services.getActivity().removeSaved(student, id);
            return "Removed from your saved list.";
        }
    }

    private class RecordTask extends ChangeTask {
        private final String typedDay;
        private final String typedNotes;

        RecordTask(String typedDay, String typedNotes) {
            this.typedDay = typedDay;
            this.typedNotes = typedNotes;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            services.getActivity().recordApplication(student, id, typedDay, typedNotes);
            return "Your application is recorded with the status Applied.";
        }
    }
}
