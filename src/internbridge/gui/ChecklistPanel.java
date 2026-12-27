package internbridge.gui;

import internbridge.app.DisplayText;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.RequiredDocument;
import internbridge.model.SavedOpportunity;
import internbridge.service.StudentActivityService;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.Box;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JTextArea;

/**
 * The documents that a student wants to prepare for one saved listing. It
 * holds only names and "ready" marks. No file is ever stored.
 *
 * Both record screens HAVE a ChecklistPanel. It stays the same object, so
 * a name that is half typed survives when the screen is drawn again.
 */
public class ChecklistPanel extends JPanel implements ActionListener {
    private static final int WIDTH = RecordsScreen.SIDE_TEXT;

    private final RecordsScreen screen;
    private final StudentActivityService activity;
    private final FormField newName = new FormField("Add documents",
            "With commas: CV, Transcript", false, WIDTH + 16);
    private final StyledButton add = new StyledButton("Add", StyledButton.Style.PLAIN);
    private final FormField changedName = new FormField("New name", "", false, WIDTH + 16);

    private SavedOpportunity saved;
    private String editing;        // the document that is being changed, or null
    private boolean added;         // the typed name is stored, so empty the box
    private StyledButton rename;
    private StyledButton remove;
    private StyledButton cancel;

    public ChecklistPanel(RecordsScreen screen, StudentActivityService activity) {
        super(new BorderLayout());
        this.screen = screen;
        this.activity = activity;
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
        add.addActionListener(this);
        newName.addEnterListener(this);
        changedName.addEnterListener(this);
    }

    public void reset() {
        saved = null;
        editing = null;
        added = false;
        newName.reset();
        changedName.reset();
    }

    /** Draws the checklist of this saved listing. */
    public void show(SavedOpportunity item) {
        saved = item;
        removeAll();
        int all = saved.getDocuments().size();
        JPanel card = Theme.card("Documents to prepare");
        card.add(text("Your own checklist. InternBridge stores only the names, never "
                + "the documents.", 14));
        card.add(Box.createVerticalStrut(10));
        if (all > 0) {
            card.add(Theme.label(DisplayText.documentsOf(saved), 15, true, Theme.INK));
            card.add(Box.createVerticalStrut(5));
            card.add(new ProgressLine(saved.countReady(), all));
            card.add(Box.createVerticalStrut(8));
        }
        for (RequiredDocument each : saved.getDocuments()) {
            card.add(each.getName().equals(editing) ? editArea() : line(each));
        }
        if (editing == null) {
            card.add(Box.createVerticalStrut(8));
            card.add(newName);
            card.add(Box.createVerticalStrut(8));
            card.add(add);
        }
        add(card, BorderLayout.CENTER);
        if (added) {
            added = false;
            newName.reset();
        }
    }

    private static JTextArea text(String text, int size) {
        return Theme.paragraph(text, size, false, Theme.GREY, WIDTH);
    }

    private JPanel line(RequiredDocument document) {
        JCheckBox ready = new JCheckBox();
        ready.setOpaque(false);
        ready.setBorder(null);
        ready.setIcon(new LineIcon(LineIcon.Shape.BOX, 22, null));
        ready.setSelectedIcon(new LineIcon(LineIcon.Shape.BOX_CHECKED, 22, null));
        ready.setSelected(document.isReady());
        ready.getAccessibleContext().setAccessibleName(document.getName() + " is ready");
        ready.addActionListener(new Switcher(document.getName()));
        ready.setVerticalAlignment(JCheckBox.TOP);

        JTextArea name = Theme.paragraph(document.getName(), 15, false, Theme.INK,
                WIDTH - 90);
        name.addMouseListener(new Presser(ready));
        StyledButton edit = new StyledButton("Edit", StyledButton.Style.SHOW);
        edit.getAccessibleContext().setAccessibleName("Edit " + document.getName());
        edit.addActionListener(new Editor(document.getName()));

        JPanel line = new JPanel(new BorderLayout(10, 0));
        line.setOpaque(false);
        line.setAlignmentX(LEFT_ALIGNMENT);
        JPanel middle = new JPanel(new BorderLayout());
        middle.setOpaque(false);
        Theme.space(middle, 11, 0, 6, 0);
        middle.add(name);
        Theme.space(ready, 11, 0, 0, 0);
        ready.setBorderPainted(true);   // so the space above it counts
        JPanel right = new JPanel(new BorderLayout());
        right.setOpaque(false);
        right.add(edit, BorderLayout.NORTH);
        line.add(ready, BorderLayout.WEST);
        line.add(middle, BorderLayout.CENTER);
        line.add(right, BorderLayout.EAST);
        return line;
    }

    /** Instead of the line: another name, or away with it. */
    private JPanel editArea() {
        JPanel area = Theme.column();
        Theme.space(area, 6, 0, 10, 0);
        area.add(text("Change '" + editing + "'", 14));
        area.add(Box.createVerticalStrut(6));
        area.add(changedName);
        area.add(Box.createVerticalStrut(8));
        rename = screenButton(area, "Save the name", StyledButton.Style.MAIN);
        area.add(Box.createVerticalStrut(8));
        remove = screenButton(area, "Remove from the checklist", StyledButton.Style.PLAIN);
        cancel = screenButton(area, "Cancel", StyledButton.Style.LINK);
        return area;
    }

    private StyledButton screenButton(JPanel area, String text, StyledButton.Style style) {
        StyledButton button = new StyledButton(text, style);
        button.setWide(style != StyledButton.Style.LINK);
        button.addActionListener(this);
        area.add(button);
        return button;
    }

    // ---------- What it does ----------

    /** The buttons of this class. Enter in a box means the main button. */
    @Override
    public void actionPerformed(ActionEvent e) {
        if (e.getSource() == remove) {
            screen.change(new RemoveTask(editing));
        } else if (e.getSource() == cancel) {
            editing = null;
            screen.draw();
        } else if (editing != null) {
            screen.change(new RenameTask(editing, changedName.getText()));
        } else {
            screen.change(new AddTask(newName.getText()));
        }
    }

    /** One checkbox. It knows for which document it stands. */
    private class Switcher implements ActionListener {
        private final String name;

        Switcher(String name) {
            this.name = name;
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            screen.change(new SwitchTask(name));
        }
    }

    private class Editor implements ActionListener {
        private final String name;

        Editor(String name) {
            this.name = name;
        }

        @Override
        public void actionPerformed(ActionEvent e) {
            editing = name;
            changedName.reset();
            changedName.setText(name);
            screen.draw();
            changedName.startTyping();
        }
    }

    /** A click on the name works like a click on the box beside it. */
    private static class Presser extends MouseAdapter {
        private final JCheckBox box;

        Presser(JCheckBox box) {
            this.box = box;
        }

        @Override
        public void mouseClicked(MouseEvent e) {
            box.doClick();
        }
    }

    // ---------- Background work. The rules are in the service ----------

    private class AddTask extends ChangeTask {
        private final String names;
        private final String id = saved.getOpportunityId();

        AddTask(String names) {
            super(screen);
            this.names = names;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            activity.addDocuments(student, id, names);
            return "The checklist is updated.";
        }

        @Override
        protected void succeeded(String message) {
            added = true;
            screen.focusNext("Add documents");   // for the next name
            super.succeeded(message);
        }
    }

    private class SwitchTask extends ChangeTask {
        private final String name;
        private final String id = saved.getOpportunityId();

        SwitchTask(String name) {
            super(screen);
            this.name = name;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            activity.switchDocument(student, id, name);
            boolean ready = false;
            for (RequiredDocument each : activity.findSaved(student, id).getDocuments()) {
                ready = ready || (each.getName().equals(name) && each.isReady());
            }
            return "'" + name + "' is " + (ready ? "ready." : "not ready yet.");
        }
    }

    private class RenameTask extends ChangeTask {
        private final String name;
        private final String newName;
        private final String id = saved.getOpportunityId();

        RenameTask(String name, String newName) {
            super(screen);
            this.name = name;
            this.newName = newName;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            activity.renameDocument(student, id, name, newName);
            return "The name is changed.";
        }

        @Override
        protected void succeeded(String message) {
            editing = null;
            super.succeeded(message);
        }
    }

    private class RemoveTask extends ChangeTask {
        private final String name;
        private final String id = saved.getOpportunityId();

        RemoveTask(String name) {
            super(screen);
            this.name = name;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            activity.removeDocument(student, id, name);
            return "'" + name + "' is removed from the checklist.";
        }

        @Override
        protected void succeeded(String message) {
            editing = null;
            super.succeeded(message);
        }
    }
}
