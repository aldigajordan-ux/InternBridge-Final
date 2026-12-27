package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Student;
import java.awt.event.ActionEvent;
import javax.swing.Box;

/** Changes the password. It never shows or keeps the old one. */
class PasswordCard extends ProfileCard {
    private final FormField[] boxes = {
        new FormField("Current password", "", true, BOX_WIDTH),
        new FormField("New password", "At least 8 characters", true, BOX_WIDTH),
        new FormField("New password again", "", true, BOX_WIDTH)
    };
    private final StyledButton change =
            new StyledButton("Change my password", StyledButton.Style.MAIN);

    PasswordCard(AppServices services, Navigator navigator, ProfileScreen screen) {
        super(services, navigator, screen, "Password");
        add(boxes[0]);
        add(Box.createVerticalStrut(14));
        add(row(boxes[1], boxes[2]));
        add(Box.createVerticalStrut(16));
        add(change);
        change.addActionListener(this);
        for (FormField each : boxes) {
            each.addEnterListener(this);
        }
    }

    @Override
    void showStored(Student student) {
        // A stored password cannot be shown. Only its hash is in the file.
    }

    /** Losing a half typed password does no harm. */
    @Override
    String getUnsaved() {
        return null;
    }

    @Override
    void reset() {
        super.reset();
        emptyBoxes();
    }

    private void emptyBoxes() {
        for (FormField each : boxes) {
            each.reset();
        }
    }

    @Override
    protected void setBusy(boolean busy) {
        super.setBusy(busy);
        change.setText(busy ? "Please wait" : "Change my password");
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        change(new PasswordTask(boxes[0].getText(), boxes[1].getText(), boxes[2].getText()));
    }

    private class PasswordTask extends Change {
        private final String current;
        private final String next;
        private final String repeated;
        private String[] problems;

        PasswordTask(String current, String next, String repeated) {
            this.current = current;
            this.next = next;
            this.repeated = repeated;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            problems = services.getAccounts().findPasswordProblems(person, current, next,
                    repeated);
            for (String each : problems) {
                if (each != null) {
                    return null;
                }
            }
            services.getAccounts().changePassword(person, current, next);
            return "Your password is changed. Use the new one from now on.";
        }

        @Override
        protected void showMistakes() {
            FormField first = null;
            for (int i = 0; i < boxes.length; i++) {
                if (problems[i] == null) {
                    boxes[i].clearError();
                } else {
                    boxes[i].showError(problems[i]);
                    first = (first == null) ? boxes[i] : first;
                }
            }
            first.startTyping();
        }

        @Override
        protected void stored() {
            emptyBoxes();
        }
    }
}
