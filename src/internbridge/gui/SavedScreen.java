package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.app.DisplayText;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Student;
import internbridge.service.ActivityRecord;
import java.awt.event.ActionEvent;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;

/** The listings that a student saved, and what to prepare for each. */
public class SavedScreen extends RecordsScreen {
    private final ChecklistPanel checklist;
    private ActivityRecord chosen;

    private StyledButton find;
    private StyledButton remove;
    private StyledButton removeAnyway;
    private StyledButton keep;

    public SavedScreen(AppServices services, Navigator navigator) {
        super(services, navigator, "Saved opportunities",
                "Saving is only a bookmark. It does not send an application.");
        checklist = new ChecklistPanel(this, services.getActivity());
    }

    @Override
    protected List<ActivityRecord> readRecords(Student student)
            throws InvalidInputException, DataStorageException {
        return services.getActivity().findSavedRecords(student);
    }

    @Override
    protected void forgetTyping() {
        checklist.reset();
    }

    @Override
    protected void fillList(JPanel list, List<ActivityRecord> records) {
        if (records.isEmpty()) {
            JPanel card = Theme.card("You have not saved anything yet");
            card.add(Theme.paragraph("Open a listing and press \"Save this opportunity\". "
                    + "Here you see its deadline and prepare your documents.", 15, false,
                    Theme.GREY, 320));
            card.add(Box.createVerticalStrut(12));
            find = addButton(card, "Find opportunities", StyledButton.Style.MAIN);
            find.setWide(false);
            list.add(card);
            return;
        }
        for (ActivityRecord each : records) {
            list.add(new RecordCard(each, this));
            list.add(Box.createVerticalStrut(10));
        }
    }

    @Override
    protected void fillSide(JPanel side, ActivityRecord record) {
        chosen = record;
        remove = null;
        removeAnyway = null;
        keep = null;
        JPanel card = Theme.card("Saved opportunity");
        card.add(sideText(DisplayText.titleOf(record.getListing()), 16, true, Theme.INK));
        if (record.getListing() != null) {
            card.add(Box.createVerticalStrut(4));
            card.add(sideText("Deadline: " + DisplayText.windowDeadlineOf(record.getListing()),
                    15, false, Theme.INK));
        }
        addWarning(card, record.getListing());
        addLinks(card, record.getListing());
        card.add(Box.createVerticalStrut(10));
        if (asking) {
            card.add(sideText("Your document checklist will be removed too. Continue?", 15,
                    true, Theme.INK));
            card.add(Box.createVerticalStrut(8));
            removeAnyway = addButton(card, "Remove both", StyledButton.Style.PLAIN);
            card.add(Box.createVerticalStrut(8));
            keep = addButton(card, "Keep it saved", StyledButton.Style.MAIN);
        } else {
            remove = addButton(card, "Remove from saved", StyledButton.Style.DANGER);
        }
        side.add(card);
        side.add(Box.createVerticalStrut(14));
        checklist.show(record.getSaved());
        side.add(checklist);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        Object pressed = e.getSource();
        if (openIfLink(pressed)) {
            return;
        }
        if (pressed == find) {
            navigator.open(Place.DISCOVER);
        } else if (pressed == remove && !chosen.getSaved().getDocuments().isEmpty()) {
            asking = true;
            focusNext("Keep it saved");
            draw();
        } else if (pressed == remove || pressed == removeAnyway) {
            change(new RemoveTask(chosen.getOpportunityId()));
        } else if (pressed == keep) {
            asking = false;
            draw();
        }
    }

    private class RemoveTask extends ChangeTask {
        private final String id;

        RemoveTask(String id) {
            super(SavedScreen.this);
            this.id = id;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            services.getActivity().removeSaved(student, id);
            return "Removed from your saved list.";
        }
    }
}
