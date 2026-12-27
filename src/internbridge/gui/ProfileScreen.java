package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.model.Student;
import java.awt.BorderLayout;
import java.awt.Color;
import javax.swing.Box;
import javax.swing.JPanel;

/**
 * The student's own data: three cards that work separately. This class does
 * not know what is on them. It only says "show what is stored" to each.
 */
public class ProfileScreen extends Screen {
    private final JPanel messageArea = Theme.column();
    private final ProfileCard[] parts;
    private LoadTask newest;   // older answers are ignored

    public ProfileScreen(AppServices services, Navigator navigator) {
        super(services, navigator);
        parts = new ProfileCard[] {
            new AboutCard(services, navigator, this),
            new SkillsCard(services, navigator, this),
            new PasswordCard(services, navigator, this)
        };
        JPanel column = Theme.column();
        column.add(Theme.label("My profile", 26, true, Theme.INK));
        column.add(Box.createVerticalStrut(3));
        column.add(Theme.paragraph("Your field of study and your skills are used to find new "
                + "listings for you.", 15, false, Theme.GREY, 600));
        column.add(Box.createVerticalStrut(12));
        column.add(messageArea);
        for (ProfileCard each : parts) {
            JPanel notStretched = new JPanel(new BorderLayout());
            notStretched.setOpaque(false);
            notStretched.setAlignmentX(LEFT_ALIGNMENT);
            notStretched.add(each, BorderLayout.WEST);
            column.add(notStretched);
            column.add(Box.createVerticalStrut(14));
        }
        Page page = new Page(new BorderLayout(), Theme.GROUND);
        Theme.space(page, 22, 28, 12, 28);
        page.add(column, BorderLayout.NORTH);
        add(page.inScrollArea(), BorderLayout.CENTER);
    }

    @Override
    public void refresh() {
        showMessage(getUnsaved() == null ? null
                : "This is not saved yet: " + getUnsaved() + ".", Theme.PALE_ORANGE,
                Theme.ORANGE);
        Student student = (Student) navigator.getUser();
        showStored(student);
        newest = new LoadTask(student);
        newest.execute();
    }

    private void showStored(Student student) {
        for (ProfileCard each : parts) {
            each.showStored(student);   // typed text stays
        }
    }

    @Override
    public void clear() {
        setMessage(null);
        newest = null;
        messageArea.removeAll();
        for (ProfileCard each : parts) {
            each.reset();
        }
    }

    @Override
    public String getUnsaved() {
        String all = null;
        for (ProfileCard each : parts) {
            if (each.getUnsaved() != null) {
                all = (all == null) ? each.getUnsaved() : all + ", " + each.getUnsaved();
            }
        }
        return all;
    }

    /** Called after a change. The hint goes when nothing is unsaved. */
    void checkHint() {
        if (getUnsaved() == null) {
            showMessage(null, null, null);
        }
    }

    private void showMessage(String text, Color ground, Color color) {
        messageArea.removeAll();
        if (text != null) {
            messageArea.add(Theme.banner(text, ground, color, 560));
            messageArea.add(Box.createVerticalStrut(12));
        }
        messageArea.revalidate();
        messageArea.repaint();
    }

    /** The console program may have changed the profile meanwhile. */
    private class LoadTask extends BackgroundTask<Student> {
        private final Student student;
        private final String nameBefore;

        LoadTask(Student student) {
            this.student = student;
            this.nameBefore = student.getFullName();
        }

        @Override
        protected Student work() throws DataStorageException {
            services.getAccounts().refresh(student);
            return student;
        }

        @Override
        protected void succeeded(Student now) {
            if (this == newest) {
                showStored(now);
                if (!nameBefore.equals(now.getFullName())) {
                    navigator.accountChanged();
                }
            }
        }

        @Override
        protected void failed(String problem) {
            if (this == newest) {
                showMessage("Your profile cannot be read again. " + problem, Theme.PALE_RED,
                        Theme.RED);
            }
        }
    }
}
