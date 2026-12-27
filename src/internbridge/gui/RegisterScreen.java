package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Student;
import internbridge.service.RegistrationField;
import internbridge.service.RegistrationForm;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JTextArea;

/**
 * Creates a student account. The rules are in AccountService. This screen
 * collects what was typed and shows each mistake under its box.
 */
public class RegisterScreen extends Screen implements ActionListener {
    private static final int WIDTH = 300;   // of one box

    // One box for each RegistrationField, in the same order.
    private final FormField[] boxes = {
        new FormField("Full name *", "", false, WIDTH),
        new FormField("Email *", "You log in with it", false, WIDTH),
        new FormField("Password *", "At least 8 characters", true, WIDTH),
        new FormField("Password again *", "", true, WIDTH),
        new FormField("University", "", false, WIDTH),
        new FormField("Field of study", "", false, WIDTH),
        new FormField("Year of study", "A number, for example 3", false, WIDTH),
        new FormField("Skills", "With commas: Java, Excel", false, WIDTH)
    };
    private final JCheckBox graduate = new JCheckBox("I have already graduated");
    private final JTextArea problem = Theme.paragraph("", 15, false, Theme.RED, 2 * WIDTH);
    private final StyledButton create =
            new StyledButton("Create account", StyledButton.Style.MAIN);
    private final StyledButton logIn =
            new StyledButton("I already have one", StyledButton.Style.LINK);

    public RegisterScreen(AppServices services, Navigator navigator) {
        super(services, navigator);
        JPanel column = Theme.column();
        column.add(Theme.label("Create a student account", 26, true, Theme.INK));
        column.add(Box.createVerticalStrut(2));
        column.add(Theme.label("Boxes with * are needed. The others help to find "
                + "listings for you.", 15, false, Theme.GREY));
        column.add(Box.createVerticalStrut(18));
        column.add(formCard());

        Page page = new Page(new BorderLayout(), Theme.GROUND);
        Theme.space(page, 26, 34, 26, 34);
        page.add(column, BorderLayout.NORTH);
        add(page.inScrollArea(), BorderLayout.CENTER);

        create.addActionListener(this);
        logIn.addActionListener(this);
        for (FormField box : boxes) {
            box.addEnterListener(this);
        }
    }

    private JPanel formCard() {
        RoundPanel card = new RoundPanel(null, Color.WHITE, Theme.LINE);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        Theme.space(card, 22, 26, 22, 26);
        for (int i = 0; i < boxes.length; i += 2) {
            card.add(row(boxes[i], boxes[i + 1], 22));
            card.add(Box.createVerticalStrut(14));
        }
        Theme.styleCheckBox(graduate);
        card.add(graduate);
        card.add(Box.createVerticalStrut(14));
        problem.setVisible(false);
        card.add(problem);
        card.add(row(create, logIn, 14));

        JPanel left = new JPanel(new BorderLayout());   // the card is not stretched
        left.setOpaque(false);
        left.setAlignmentX(LEFT_ALIGNMENT);
        left.add(card, BorderLayout.WEST);
        return left;
    }

    private JPanel row(Component left, Component right, int gap) {
        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setOpaque(false);
        row.setAlignmentX(LEFT_ALIGNMENT);
        row.add(left);
        row.add(Box.createHorizontalStrut(gap));
        row.add(right);
        return row;
    }

    // ---------- What it does ----------

    @Override
    public void refresh() {
        boxes[0].startTyping();
    }

    @Override
    public void clear() {
        for (FormField box : boxes) {
            box.reset();
        }
        graduate.setSelected(false);
        showProblem("");
        setBusy(false);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (e.getSource() == logIn) {
            navigator.open(Place.WELCOME);   // what was typed stays in the boxes
        } else if (create.isEnabled()) {
            setBusy(true);
            showProblem("");
            new RegisterTask(readForm()).execute();
        }
    }

    private RegistrationForm readForm() {
        RegistrationForm form = new RegistrationForm();
        for (RegistrationField field : RegistrationField.values()) {
            form.set(field, boxes[field.ordinal()].getText());
        }
        form.setGraduate(graduate.isSelected());
        return form;
    }

    private void showProblems(String[] problems) {
        FormField first = null;
        for (int i = 0; i < boxes.length; i++) {
            if (problems[i] == null) {
                boxes[i].clearError();
            } else {
                boxes[i].showError(problems[i]);
                if (first == null) {
                    first = boxes[i];
                }
            }
        }
        if (first != null) {
            first.startTyping();
        }
    }

    private void showProblem(String text) {
        problem.setText(text);
        problem.setVisible(!text.isEmpty());
        revalidate();
    }

    private void setBusy(boolean busy) {
        create.setEnabled(!busy);
        create.setText(busy ? "Please wait" : "Create account");
        logIn.setEnabled(!busy);
        graduate.setEnabled(!busy);
        for (FormField box : boxes) {
            box.setEnabled(!busy);
        }
    }

    private class RegisterTask extends BackgroundTask<Student> {
        private final RegistrationForm form;
        private String[] problems;

        RegisterTask(RegistrationForm form) {
            this.form = form;
        }

        /** Returns null when the form has mistakes. */
        @Override
        protected Student work() throws InvalidInputException, DataStorageException {
            problems = services.getAccounts().findProblems(form);
            for (String each : problems) {
                if (each != null) {
                    return null;
                }
            }
            return services.getAccounts().registerStudent(form);
        }

        @Override
        protected void succeeded(Student student) {
            setBusy(false);
            if (student == null) {
                showProblems(problems);
            } else {
                navigator.logIn(student, "Your account is ready. You are logged in now.");
            }
        }

        @Override
        protected void failed(String message) {
            setBusy(false);
            showProblem(message);
        }
    }
}
