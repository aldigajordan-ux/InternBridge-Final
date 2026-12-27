package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Student;
import internbridge.service.AccountService;
import internbridge.service.RegistrationForm;
import java.awt.event.ActionEvent;
import javax.swing.Box;
import javax.swing.JCheckBox;
import javax.swing.JTextArea;

/** Name, university, field and year. The rules are in AccountService. */
class AboutCard extends ProfileCard {
    // In the same order as AccountService.PROFILE_FIELDS.
    private final FormField[] boxes = {
        new FormField("Full name", "", false, BOX_WIDTH),
        new FormField("University", "Empty means: not stated", false, BOX_WIDTH),
        new FormField("Field of study", "Empty means: not stated", false, BOX_WIDTH),
        new FormField("Year of study", "A number, for example 3", false, BOX_WIDTH)
    };
    private final String[] stored = {"", "", "", ""};
    private final JCheckBox graduate = new JCheckBox("I have already graduated");
    private boolean storedGraduate = false;
    private final JTextArea email = Theme.paragraph("", 15, false, Theme.INK, TEXT_WIDTH);
    private final StyledButton save =
            new StyledButton("Save changes", StyledButton.Style.MAIN);
    private final StyledButton undo =
            new StyledButton("Undo my changes", StyledButton.Style.LINK);

    AboutCard(AppServices services, Navigator navigator, ProfileScreen screen) {
        super(services, navigator, screen, "About me");
        add(row(boxes[0], boxes[1]));
        add(Box.createVerticalStrut(14));
        add(row(boxes[2], boxes[3]));
        add(Box.createVerticalStrut(14));
        Theme.styleCheckBox(graduate);
        add(graduate);
        add(Box.createVerticalStrut(14));
        add(Theme.label("Email", 15, true, Theme.INK));
        add(email);
        add(Theme.paragraph("You log in with it. It cannot be changed yet.", 14, false,
                Theme.GREY, TEXT_WIDTH));
        add(Box.createVerticalStrut(16));
        add(save);
        add(undo);
        save.addActionListener(this);
        undo.addActionListener(this);
        for (FormField each : boxes) {
            each.addEnterListener(this);
        }
    }

    @Override
    void showStored(Student student) {
        String year = (student.getYearOfStudy() == 0) ? "" : "" + student.getYearOfStudy();
        String[] now = {student.getFullName(), student.getUniversity(),
            student.getFieldOfStudy(), year};
        for (int i = 0; i < boxes.length; i++) {
            String text = (now[i] == null) ? "" : now[i];
            if (!isChanged(i) && !boxes[i].getText().equals(text)) {
                boxes[i].setText(text);
            }
            stored[i] = text;
        }
        if (graduate.isSelected() == storedGraduate) {
            graduate.setSelected(student.isGraduate());
        }
        storedGraduate = student.isGraduate();
        email.setText(student.getEmail());
    }

    private boolean isChanged(int i) {
        return !boxes[i].getText().trim().equals(stored[i]);
    }

    @Override
    String getUnsaved() {
        boolean changed = graduate.isSelected() != storedGraduate;
        for (int i = 0; i < boxes.length; i++) {
            changed = changed || isChanged(i);
        }
        return changed ? "your changes in My profile" : null;
    }

    @Override
    void reset() {
        super.reset();
        for (int i = 0; i < boxes.length; i++) {
            stored[i] = "";
            boxes[i].reset();
        }
        storedGraduate = false;
        graduate.setSelected(false);
        email.setText("");
    }

    @Override
    protected void setBusy(boolean busy) {
        super.setBusy(busy);
        save.setText(busy ? "Please wait" : "Save changes");
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (e.getSource() == undo) {
            for (int i = 0; i < boxes.length; i++) {
                boxes[i].setText(stored[i]);
                boxes[i].clearError();
            }
            graduate.setSelected(storedGraduate);
            showMessage(null, true);
            undone();
            return;
        }
        RegistrationForm form = new RegistrationForm();
        for (int i = 0; i < boxes.length; i++) {
            form.set(AccountService.PROFILE_FIELDS[i], boxes[i].getText());
        }
        form.setGraduate(graduate.isSelected());
        change(new SaveTask(form));
    }

    private class SaveTask extends Change {
        private final RegistrationForm form;
        private String[] problems;

        SaveTask(RegistrationForm form) {
            this.form = form;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            problems = services.getAccounts().findProfileProblems(form);
            for (String each : problems) {
                if (each != null) {
                    return null;
                }
            }
            services.getAccounts().updateProfile(person, form);
            return "Your profile is saved.";
        }

        @Override
        protected void showMistakes() {
            FormField first = null;
            for (int i = 0; i < boxes.length; i++) {
                if (problems[i] != null) {
                    boxes[i].showError(problems[i]);
                    first = (first == null) ? boxes[i] : first;
                }
            }
            first.startTyping();
        }

        /** The boxes show exactly what was stored, for example without blanks. */
        @Override
        protected void stored() {
            for (FormField each : boxes) {
                each.clearError();
            }
            showStored(person);
            for (int i = 0; i < boxes.length; i++) {
                if (!isChanged(i)) {   // or somebody is typing again already
                    boxes[i].setText(stored[i]);
                }
            }
            navigator.accountChanged();   // the name in the side bar
        }
    }
}
