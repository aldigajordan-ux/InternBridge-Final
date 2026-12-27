package internbridge.gui;

import internbridge.model.Student;
import internbridge.model.User;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * The green area on the left: where can I go, where am I, and who am I.
 *
 * It offers only screens that exist. Each later stage adds its lines here.
 */
public class SideBar extends JPanel implements ActionListener {
    private static final int WIDTH = 232;
    private static final String LOG_OUT = "LOG OUT";

    private final Navigator navigator;
    private StyledButton notices;   // null when there is no such line
    private StyledButton open;      // the yellow line, or null

    public SideBar(Navigator navigator) {
        super(new BorderLayout());
        this.navigator = navigator;
        setBackground(Theme.DARK_GREEN);
        setPreferredSize(new Dimension(WIDTH, 0));
        Theme.space(this, 24, 14, 24, 14);
    }

    /** Builds the lines again, for this person and this screen. */
    public void show(User user, Place current) {
        removeAll();
        notices = null;
        open = null;
        JPanel top = Theme.column();
        JLabel logo = logo(18);
        Theme.space(logo, 0, 10, 0, 0);
        top.add(logo);
        top.add(Box.createVerticalStrut(22));
        if (user == null) {
            addLine(top, "Discover", LineIcon.Shape.SEARCH, Place.DISCOVER, current);
            addLine(top, "Log in", LineIcon.Shape.PERSON, Place.WELCOME, current);
            addLine(top, "Create account", LineIcon.Shape.FORM, Place.REGISTER, current);
        } else {
            addLine(top, "Dashboard", LineIcon.Shape.HOME, Place.HOME, current);
            addLine(top, "Discover", LineIcon.Shape.SEARCH, Place.DISCOVER, current);
        }
        if (user instanceof Student) {   // administrators have no such lists
            addLine(top, "Saved opportunities", LineIcon.Shape.BOOKMARK, Place.SAVED, current);
            addLine(top, "My applications", LineIcon.Shape.FORM, Place.APPLICATIONS, current);
            notices = addLine(top, "Notifications", LineIcon.Shape.BELL, Place.NOTICES,
                    current);
            addLine(top, "My profile", LineIcon.Shape.PERSON, Place.PROFILE, current);
        }
        if (user != null && user.canAdminister()) {
            addLine(top, "Review", LineIcon.Shape.BOX_CHECKED, Place.REVIEW, current);
            addLine(top, "Hidden and joined", LineIcon.Shape.EYE, Place.NOT_SHOWN, current);
            addLine(top, "Sources", LineIcon.Shape.SOURCE, Place.SOURCES, current);
            addLine(top, "History", LineIcon.Shape.CLOCK, Place.HISTORY, current);
            addLine(top, "Backups", LineIcon.Shape.BACKUP, Place.BACKUPS, current);
        }
        add(top, BorderLayout.NORTH);
        add(person(user), BorderLayout.SOUTH);
        revalidate();
        repaint();
    }

    static JLabel logo(int size) {
        JLabel logo = Theme.label("InternBridge", size, true, Color.WHITE);
        logo.setIcon(new LineIcon(LineIcon.Shape.LOGO, size * 7 / 4, Theme.YELLOW));
        logo.setIconTextGap(10);
        return logo;
    }

    /** Only the number changes, so nobody loses the keyboard. */
    public void setUnread(int unread) {
        if (notices != null) {
            notices.setCount(unread);
        }
    }

    /** The line of the open page takes the keyboard if no part has it. */
    void rescueFocus() {
        FocusFinder.rescue(open);
    }

    private StyledButton addLine(JPanel top, String text, LineIcon.Shape shape, Place place,
            Place current) {
        StyledButton line = new StyledButton(text, place == current
                ? StyledButton.Style.SIDE_CURRENT : StyledButton.Style.SIDE);
        line.setIcon(new LineIcon(shape, 20, null));
        if (place == current) {
            open = line;   // a screen reader cannot see the yellow colour
            line.getAccessibleContext().setAccessibleDescription("This page is open");
        }
        line.setActionCommand(place.name());   // tells actionPerformed where to go
        line.addActionListener(this);
        top.add(line);
        top.add(Box.createVerticalStrut(4));
        return line;
    }

    private JPanel person(User user) {
        JPanel person = Theme.column();
        person.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.CARD_GREEN),
                BorderFactory.createEmptyBorder(16, 12, 0, 0)));
        String name = (user == null) ? "You are a guest" : user.getFullName();
        String kind = "Not logged in";
        if (user != null) {
            kind = user.canAdminister() ? "Administrator" : "Student";
        }
        person.add(Theme.cutToFit(Theme.label(name, 15, true, Color.WHITE)));
        person.add(Box.createVerticalStrut(6));
        person.add(Theme.cutToFit(Theme.label(kind, 14, false, Theme.ON_GREEN)));
        if (user != null) {
            StyledButton out = new StyledButton("Log out", StyledButton.Style.LOG_OUT);
            Theme.space(out, 0, 0, 0, 0);
            out.setActionCommand(LOG_OUT);
            out.addActionListener(this);
            person.add(Box.createVerticalStrut(8));
            person.add(out);
        }
        return person;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (e.getActionCommand().equals(LOG_OUT)) {
            navigator.logOut();
        } else {
            navigator.open(Place.valueOf(e.getActionCommand()));
        }
    }
}
