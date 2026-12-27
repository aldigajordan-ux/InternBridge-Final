package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.model.Student;
import internbridge.model.User;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.Box;
import javax.swing.JPanel;

/**
 * The first page after the login. A student sees the dashboard below the
 * welcome, and an administrator sees the overview of the whole program.
 */
public class HomeScreen extends Screen implements ActionListener {
    private static final int TEXT_WIDTH = 460;
    private final JPanel column = Theme.column();
    private final Dashboard dashboard;
    private final AdminDashboard overview;

    public HomeScreen(AppServices services, Navigator navigator) {
        super(services, navigator);
        dashboard = new Dashboard(services, navigator);
        overview = new AdminDashboard(services, navigator);
        Page page = new Page(new BorderLayout(), Theme.GROUND);
        Theme.space(page, 22, 28, 26, 28);
        page.add(column, BorderLayout.NORTH);
        add(page.inScrollArea(), BorderLayout.CENTER);
    }

    @Override
    public void clear() {
        setMessage(null);
        column.removeAll();
        dashboard.clear();
        overview.clear();
    }

    @Override
    public void refresh() {
        User user = navigator.getUser();
        column.removeAll();
        column.add(head(user));
        column.add(Box.createVerticalStrut(14));
        String message = takeMessage();
        if (message != null) {
            column.add(Theme.banner(message, Theme.PALE_GREEN, Theme.GREEN_HOVER, TEXT_WIDTH));
            column.add(Box.createVerticalStrut(14));
        }
        if (user instanceof Student) {
            column.add(dashboard);
            dashboard.load((Student) user);
        } else {
            column.add(overview);
            overview.load(user);
        }
        column.revalidate();
        column.repaint();
    }

    /** The check after the login is over. There may be new notifications. */
    void noticesChecked() {
        if (dashboard.getParent() == column && navigator.getUser() instanceof Student) {
            dashboard.load((Student) navigator.getUser());
        }
    }

    private JPanel head(User user) {
        JPanel head = new JPanel(new BorderLayout(16, 0));
        head.setOpaque(false);
        head.setAlignmentX(LEFT_ALIGNMENT);
        head.add(Theme.cutToFit(Theme.label("Welcome, " + user.getFullName(),
                28, true, Theme.INK)), BorderLayout.CENTER);
        StyledButton discover = new StyledButton("Find opportunities",
                StyledButton.Style.MAIN);
        discover.addActionListener(this);
        head.add(discover, BorderLayout.EAST);
        return head;
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        navigator.open(Place.DISCOVER);
    }
}
