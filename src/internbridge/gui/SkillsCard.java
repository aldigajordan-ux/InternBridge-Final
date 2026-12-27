package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Student;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;

/** The skills. A click on one removes it, and it can be added again. */
class SkillsCard extends ProfileCard {
    private static final int SPACE = 8;
    private static final int LONGEST = 40;   // letters on one button

    private final JPanel list = Theme.column();
    private final FormField box =
            new FormField("Add skills", "With commas: Java, Excel", false, BOX_WIDTH);
    private final StyledButton add = new StyledButton("Add", StyledButton.Style.PLAIN);

    SkillsCard(AppServices services, Navigator navigator, ProfileScreen screen) {
        super(services, navigator, screen, "Skills");
        add(list);
        add(Box.createVerticalStrut(12));
        add(box);
        add(Box.createVerticalStrut(10));
        add(add);
        add.addActionListener(this);
        box.addEnterListener(this);
    }

    @Override
    void showStored(Student student) {
        String focused = FocusFinder.nameOfFocused(list);
        list.removeAll();
        List<String> skills = new ArrayList<>(student.getSkills());
        Collections.sort(skills);
        if (skills.isEmpty()) {
            list.add(Theme.paragraph("No skills yet.", 15, false, Theme.GREY, TEXT_WIDTH));
        } else {
            list.add(Theme.paragraph("Press a skill to remove it.", 14, false, Theme.GREY,
                    TEXT_WIDTH));
        }
        // The buttons stand in rows. We begin a new row when one is full.
        JPanel row = null;
        int used = 0;
        for (String each : skills) {
            StyledButton button = skillButton(each);
            int width = button.getPreferredSize().width + SPACE;
            if (row == null || used + width > TEXT_WIDTH + GAP) {
                row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
                row.setOpaque(false);
                row.setAlignmentX(LEFT_ALIGNMENT);
                list.add(Box.createVerticalStrut(SPACE));
                list.add(row);
                used = 0;
            }
            row.add(button);
            row.add(Box.createHorizontalStrut(SPACE));
            used += width;
        }
        revalidate();
        repaint();
        if (focused != null) {
            Component same = FocusFinder.findNamed(list, focused);
            if (same != null) {
                same.requestFocusInWindow();
            } else {
                box.startTyping();   // the skill is gone
            }
        }
    }

    private StyledButton skillButton(String skill) {
        String text = (skill.length() <= LONGEST) ? skill
                : skill.substring(0, LONGEST) + "...";
        StyledButton button = new StyledButton(text + "  \u00D7", StyledButton.Style.PLAIN);
        button.setFont(Theme.fontFor(text, 15, false));
        Theme.space(button, 0, 14, 0, 14);
        button.getAccessibleContext().setAccessibleName("Remove " + skill);
        button.setActionCommand(skill);
        button.addActionListener(new Remover());
        return button;
    }

    @Override
    String getUnsaved() {
        return box.getText().isBlank() ? null : "a skill that you typed but did not add";
    }

    @Override
    void reset() {
        super.reset();
        list.removeAll();
        box.reset();
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        change(new AddTask(box.getText()));
    }

    /** The buttons of the skills. The skill is the action command. */
    private class Remover implements ActionListener {
        @Override
        public void actionPerformed(ActionEvent e) {
            change(new RemoveTask(e.getActionCommand()));
        }
    }

    private class AddTask extends Change {
        private final String text;

        AddTask(String text) {
            this.text = text;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            services.getAccounts().refresh(person);
            int before = person.getSkills().size();
            services.getAccounts().addSkills(person, text);
            int added = person.getSkills().size() - before;
            if (added == 0) {
                return "Nothing new: this is in your profile already.";
            }
            return (added == 1) ? "1 skill is added." : added + " skills are added.";
        }

        @Override
        protected void stored() {
            box.reset();
            showStored(person);
            box.startTyping();
        }

        /** The text stays in the box, so it can be corrected. */
        @Override
        protected void failed(String problem) {
            super.failed(null);
            box.showError(problem);
        }
    }

    private class RemoveTask extends Change {
        private final String skill;

        RemoveTask(String skill) {
            this.skill = skill;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            services.getAccounts().removeSkill(person, skill);
            return "'" + skill + "' is removed.";
        }

        @Override
        protected void stored() {
            showStored(person);
        }
    }
}
