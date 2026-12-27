package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.app.DisplayText;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Application;
import internbridge.model.ApplicationStatus;
import internbridge.model.Student;
import internbridge.service.ActivityRecord;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;

/**
 * The applications that a student recorded: status, notes and documents.
 * Everything here is the student's own record. No organization sees it.
 */
public class ApplicationsScreen extends RecordsScreen {
    private final ChoiceBox filter = new ChoiceBox("Show", "All applications");
    private final NotesBox notes = new NotesBox("Notes", SIDE_TEXT);
    private final ChecklistPanel checklist;
    private String checklistProblem;    // why the checklists cannot be read, or null
    private boolean correcting = false;
    private ActivityRecord chosen;
    private List<ApplicationStatus> offered = new ArrayList<>();
    private ChoiceBox nextStatus;

    private StyledButton find;
    private StyledButton change;
    private StyledButton correct;
    private StyledButton stopCorrecting;
    private StyledButton saveNotes;
    private StyledButton undoNotes;
    private StyledButton start;
    private StyledButton remove;
    private StyledButton removeAnyway;
    private StyledButton keep;

    public ApplicationsScreen(AppServices services, Navigator navigator) {
        super(services, navigator, "My applications",
                "Your own record. InternBridge does not send applications and does not "
                + "hear back from organizations.");
        checklist = new ChecklistPanel(this, services.getActivity());
        List<String> labels = new ArrayList<>();
        for (ApplicationStatus each : ApplicationStatus.values()) {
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

    /** If the saved items are damaged, the applications can still be read. */
    @Override
    protected List<ActivityRecord> readRecords(Student student)
            throws InvalidInputException, DataStorageException {
        List<ActivityRecord> records =
                services.getActivity().findApplicationRecords(student);
        checklistProblem = null;
        try {
            services.getActivity().addChecklists(student, records);
        } catch (DataStorageException e) {
            checklistProblem = e.getMessage();
        }
        return records;
    }

    @Override
    protected void forgetTyping() {
        correcting = false;
        notes.reset();
        checklist.reset();
    }

    @Override
    public String getUnsaved() {
        return notes.isChanged() ? "your notes in My applications" : null;
    }

    @Override
    protected String unsavedText() {
        return !notes.isChanged() ? null : "Your notes for this application are not saved "
                + "yet. Press \"Save the notes\" or \"Undo my typing\" first.";
    }

    @Override
    public void clear() {
        super.clear();
        filter.reset();
    }

    /** Called from another screen: then the record must also be visible. */
    @Override
    public void choose(String opportunityId) {
        filter.reset();
        super.choose(opportunityId);
    }

    // ---------- The left side ----------

    @Override
    protected void fillList(JPanel list, List<ActivityRecord> records) {
        extra.setVisible(!records.isEmpty());
        if (records.isEmpty()) {
            JPanel card = Theme.card("No applications yet");
            card.add(Theme.paragraph("After you have applied somewhere, open the listing and "
                    + "press \"I have applied: track it\".", 15, false, Theme.GREY, 320));
            card.add(Box.createVerticalStrut(12));
            find = addButton(card, "Find opportunities", StyledButton.Style.MAIN);
            find.setWide(false);
            list.add(card);
            return;
        }
        list.add(Theme.paragraph(summary(records), 14, false, Theme.GREY, 340));
        list.add(Box.createVerticalStrut(10));
        boolean any = false;
        for (ActivityRecord each : records) {
            String status = each.getApplication().getStatus().getLabel();
            if (filter.getChoice() == null || filter.getChoice().equals(status)) {
                any = true;
                list.add(new RecordCard(each, this));
                list.add(Box.createVerticalStrut(10));
            }
        }
        if (!any) {
            list.add(Theme.paragraph("No application has this status.", 15, false,
                    Theme.INK, 340));
        }
    }

    /** For example "3 applications: 2 Applied, 1 Interview" */
    private static String summary(List<ActivityRecord> records) {
        List<String> parts = new ArrayList<>();
        for (ApplicationStatus status : ApplicationStatus.values()) {
            int count = 0;
            for (ActivityRecord each : records) {
                if (each.getApplication().getStatus() == status) {
                    count++;
                }
            }
            if (count > 0) {
                parts.add(count + " " + status.getLabel());
            }
        }
        return records.size() + (records.size() == 1 ? " application: " : " applications: ")
                + String.join(", ", parts);
    }

    // ---------- The right side ----------

    @Override
    protected void fillSide(JPanel side, ActivityRecord record) {
        chosen = record;
        Application application = record.getApplication();
        JPanel card = Theme.card("Application");
        card.add(sideText(DisplayText.titleOf(record.getListing()), 16, true, Theme.INK));
        if (record.getListing() != null) {
            card.add(sideText(record.getListing().getOrganization() == null
                    ? "Organization not stated" : record.getListing().getOrganization(), 15,
                    false, Theme.GREY));
        }
        card.add(Box.createVerticalStrut(8));
        card.add(sideText("Applied on " + DisplayText.longDate(application.getAppliedOn()),
                15, false, Theme.INK));
        if (record.getListing() != null) {
            card.add(sideText("Deadline: " + DisplayText.windowDeadlineOf(record.getListing()),
                    15, false, Theme.INK));
        }
        addWarning(card, record.getListing());
        addStatus(card, application);
        addLinks(card, record.getListing());
        side.add(card);
        side.add(Box.createVerticalStrut(14));
        side.add(notesCard(application));
        side.add(Box.createVerticalStrut(14));
        side.add(documents(record));
        side.add(Box.createVerticalStrut(14));
        side.add(removeCard());
    }

    /** Only the normal next steps, unless the student corrects a mistake. */
    private void addStatus(JPanel card, Application application) {
        ApplicationStatus now = application.getStatus();
        change = null;
        correct = null;
        stopCorrecting = null;
        card.add(Box.createVerticalStrut(10));
        card.add(sideText("Status: " + now.getLabel() + ", since "
                + DisplayText.longDate(application.getUpdatedOn()), 15, true, Theme.INK));
        card.add(Box.createVerticalStrut(8));
        offered = now.findNext();
        if (correcting) {
            offered = new ArrayList<>(List.of(ApplicationStatus.values()));
            offered.remove(now);
            card.add(sideText("Choose the right status. Use this only for a mistake.", 14,
                    false, Theme.ORANGE));
            card.add(Box.createVerticalStrut(6));
        } else if (offered.isEmpty()) {
            card.add(sideText("This is a final status, so there is no next step.", 14, false,
                    Theme.GREY));
        }
        if (!offered.isEmpty()) {
            List<String> labels = new ArrayList<>();
            for (ApplicationStatus each : offered) {
                labels.add(each.getLabel());
            }
            nextStatus = new ChoiceBox(correcting ? "Right status" : "New status",
                    "Please choose");
            nextStatus.setChoices(labels);
            card.add(nextStatus);
            card.add(Box.createVerticalStrut(8));
            change = addButton(card, correcting ? "Correct the status" : "Change the status",
                    StyledButton.Style.MAIN);
        }
        if (correcting) {
            stopCorrecting = addButton(card, "Cancel", StyledButton.Style.LINK);
        } else {
            correct = addButton(card, "Correct a wrong status", StyledButton.Style.LINK);
        }
    }

    private JPanel notesCard(Application application) {
        JPanel card = Theme.card("Your notes");
        notes.setStored(application.getNotes());
        card.add(notes);
        card.add(Box.createVerticalStrut(8));
        saveNotes = addButton(card, "Save the notes", StyledButton.Style.PLAIN);
        undoNotes = addButton(card, "Undo my typing", StyledButton.Style.LINK);
        return card;
    }

    private JPanel documents(ActivityRecord record) {
        start = null;
        if (record.getSaved() != null) {
            checklist.show(record.getSaved());
            return checklist;
        }
        JPanel card = Theme.card("Documents to prepare");
        if (checklistProblem != null) {
            card.add(sideText("The checklist cannot be shown. " + checklistProblem, 15, false,
                    Theme.RED));
        } else if (record.getListing() == null || record.getListing().isHidden()) {
            card.add(sideText("There is no checklist for this application.", 15, false,
                    Theme.GREY));
        } else {
            card.add(sideText("A checklist belongs to a saved listing. This one is not "
                    + "saved.", 15, false, Theme.GREY));
            card.add(Box.createVerticalStrut(8));
            start = addButton(card, "Save it and start a checklist", StyledButton.Style.PLAIN);
        }
        return card;
    }

    private JPanel removeCard() {
        remove = null;
        removeAnyway = null;
        keep = null;
        JPanel card = Theme.card("This record");
        if (asking) {
            card.add(sideText("This removes only your record and its notes. The organization "
                    + "is not told. Continue?", 15, true, Theme.INK));
            card.add(Box.createVerticalStrut(8));
            removeAnyway = addButton(card, "Remove the record", StyledButton.Style.PLAIN);
            card.add(Box.createVerticalStrut(8));
            keep = addButton(card, "Keep it", StyledButton.Style.MAIN);
        } else {
            remove = addButton(card, "Remove this application", StyledButton.Style.DANGER);
        }
        return card;
    }

    // ---------- What it does ----------

    @Override
    public void actionPerformed(ActionEvent e) {
        Object pressed = e.getSource();
        if (openIfLink(pressed)) {
            return;
        }
        if (pressed == find) {
            navigator.open(Place.DISCOVER);
        } else if (pressed == change) {
            changeStatus();
        } else if (pressed == saveNotes) {
            change(new NotesTask(notes.getText()));
        } else if (pressed == start) {
            change(new StartTask());
        } else if (pressed == removeAnyway) {
            change(new RemoveTask());
        } else {
            changeView(pressed);
        }
    }

    /** These buttons only show something else. Nothing is stored. */
    private void changeView(Object pressed) {
        if (pressed == correct) {
            correcting = true;
            focusNext("Right status");
        } else if (pressed == stopCorrecting) {
            correcting = false;
        } else if (pressed == undoNotes) {
            notes.undo();
        } else if (pressed == remove) {
            asking = true;
            focusNext("Keep it");
        } else if (pressed == keep) {
            asking = false;
        }
        draw();   // also after another choice in the filter
    }

    private void changeStatus() {
        if (nextStatus.getIndex() == 0) {
            showMessage("Please choose a status first. Nothing was changed.", false);
        } else {
            change(new StatusTask(offered.get(nextStatus.getIndex() - 1), correcting));
        }
    }

    /** What the tasks below have in common: the chosen application. */
    private abstract class ApplicationTask extends ChangeTask {
        protected final String applicationId = chosen.getApplication().getId();
        protected final String opportunityId = chosen.getOpportunityId();

        ApplicationTask() {
            super(ApplicationsScreen.this);
        }
    }

    private class StatusTask extends ApplicationTask {
        private final ApplicationStatus status;
        private final boolean correction;

        StatusTask(ApplicationStatus status, boolean correction) {
            this.status = status;
            this.correction = correction;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            if (correction) {
                services.getActivity().correctStatus(student, applicationId, status);
            } else {
                services.getActivity().changeStatus(student, applicationId, status);
            }
            return "Saved. The status is now " + status.getLabel() + ".";
        }

        @Override
        protected void succeeded(String message) {
            correcting = false;
            super.succeeded(message);
        }
    }

    private class NotesTask extends ApplicationTask {
        private final String text;

        NotesTask(String text) {
            this.text = text;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            services.getActivity().editNotes(student, applicationId, text);
            return "Your notes are saved.";
        }
    }

    private class StartTask extends ApplicationTask {
        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            services.getActivity().save(student, opportunityId);
            return "Saved. Now you can write down your documents.";
        }
    }

    private class RemoveTask extends ApplicationTask {
        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            services.getActivity().removeApplication(student, applicationId);
            return "The record was removed.";
        }
    }
}
