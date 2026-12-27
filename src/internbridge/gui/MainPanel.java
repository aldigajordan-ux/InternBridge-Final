package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Student;
import internbridge.model.User;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Everything inside the window: the side bar and one screen at a time.
 *
 * The screens lie on top of each other like a pack of cards, and CardLayout
 * shows one of them. All screens are created once. So what somebody typed
 * is still there after a visit to another screen.
 */
public class MainPanel extends JPanel implements Navigator {
    private final Screen[] screens = new Screen[Place.values().length];
    private final CardLayout cards = new CardLayout();
    private final JPanel pack = new JPanel(cards);
    private final SideBar sideBar;
    private final DetailsScreen details;
    private final ManageScreen manage;
    private final HomeScreen home;
    private final AppServices services;
    private Place current;
    private Place beforeDetails = Place.DISCOVER;
    private Place beforeManaging = Place.HOME;
    private Place afterLogin;   // where a guest wanted to go, or null
    private User user;   // null for a guest
    private int unread = 0;
    private NoticeTask newest;       // older answers are ignored
    private Questioner questioner;   // null: nobody is asked

    public MainPanel(AppServices services) {
        super(new BorderLayout());
        this.services = services;
        sideBar = new SideBar(this);
        details = new DetailsScreen(services, this);
        put(Place.WELCOME, new WelcomeScreen(services, this));
        put(Place.REGISTER, new RegisterScreen(services, this));
        home = new HomeScreen(services, this);
        put(Place.HOME, home);
        put(Place.DISCOVER, new DiscoverScreen(services, this));
        put(Place.DETAILS, details);
        put(Place.SAVED, new SavedScreen(services, this));
        put(Place.APPLICATIONS, new ApplicationsScreen(services, this));
        put(Place.NOTICES, new NoticesScreen(services, this));
        put(Place.PROFILE, new ProfileScreen(services, this));
        manage = new ManageScreen(services, this);
        put(Place.REVIEW, new ReviewScreen(services, this));
        put(Place.NOT_SHOWN, new NotShownScreen(services, this));
        put(Place.MANAGE, manage);
        put(Place.SOURCES, new SourcesScreen(services, this));
        put(Place.HISTORY, new HistoryScreen(services, this));
        put(Place.BACKUPS, new BackupsScreen(services, this));
        add(sideBar, BorderLayout.WEST);
        add(pack, BorderLayout.CENTER);
        open(Place.WELCOME);
    }

    private void put(Place place, Screen screen) {
        screens[place.ordinal()] = screen;
        pack.add(screen, place.name());
    }

    public Screen getScreen(Place place) {
        return screens[place.ordinal()];
    }

    public Place getCurrent() {
        return current;
    }

    /**
     * The only door to every screen, so it also checks who may go in. Going
     * somewhere never logs anybody out.
     */
    @Override
    public void open(Place place) {
        if (isForGuests(place)) {
            place = (user == null) ? place : Place.HOME;
        } else {
            afterLogin = null;   // the person went on to something else
            if (isForStudents(place) && user == null) {
                askToLogIn("This page needs a student account. Log in or create one. "
                        + "Then it opens.", place);
                return;
            }
            if (isForAdministrators(place) && user == null) {
                askToLogIn("This page is only for administrators.", place);
                return;
            }
            if (!mayOpen(place)) {
                place = (user == null) ? Place.WELCOME : Place.HOME;
            }
        }
        current = place;
        Screen screen = screens[place.ordinal()];
        showSideBar();
        sideBar.setVisible(screen.hasSideBar());
        cards.show(pack, place.name());
        screen.refresh();
        SwingUtilities.invokeLater(new FocusRescue());
    }

    /** Runs a bit later, when Swing has decided where the keyboard goes. */
    private class FocusRescue implements Runnable {
        @Override
        public void run() {
            sideBar.rescueFocus();
        }
    }

    private void showSideBar() {
        sideBar.show(user, lineFor(current));
        sideBar.setUnread(unread);
    }

    private static boolean isForGuests(Place place) {
        return place == Place.WELCOME || place == Place.REGISTER;
    }

    /** Administrators have no records, notifications or profile. */
    private static boolean isForStudents(Place place) {
        return place == Place.SAVED || place == Place.APPLICATIONS
                || place == Place.NOTICES || place == Place.PROFILE;
    }

    /** The services check this again, so this is not the only protection. */
    private static boolean isForAdministrators(Place place) {
        return place.ordinal() >= Place.REVIEW.ordinal();
    }

    private boolean mayOpen(Place place) {
        if (isForAdministrators(place)) {
            return user != null && user.canAdminister();
        }
        if (isForStudents(place)) {
            return user instanceof Student;
        }
        return place != Place.HOME || user != null;
    }

    /** Which line of the side bar is yellow. Details belong to their list. */
    private Place lineFor(Place place) {
        if (place == Place.MANAGE) {
            return beforeManaging == Place.DETAILS ? lineFor(Place.DETAILS) : beforeManaging;
        }
        if (place != Place.DETAILS) {
            return place;
        }
        return isForStudents(beforeDetails) || isForAdministrators(beforeDetails)
                ? beforeDetails : Place.DISCOVER;
    }

    @Override
    public void logIn(User person, String message) {
        user = person;
        if (person instanceof Student) {   // the same moment as in the console
            startNotices((Student) person, true);
        }
        // The typed password is not needed any more. The filters stay.
        getScreen(Place.WELCOME).clear();
        getScreen(Place.REGISTER).clear();
        Place next = (afterLogin == null || !mayOpen(afterLogin)) ? Place.HOME : afterLogin;
        getScreen(next).setMessage(message);
        open(next);
    }

    @Override
    public void openListing(String id) {
        if (!details.isShowing(id) && !mayLose(details)) {
            return;
        }
        if (current != Place.DETAILS) {
            beforeDetails = current;
        }
        if (!details.isShowing(id) || details.getUnsaved() == null) {
            details.setListing(id);   // otherwise the typed text stays there
        }
        open(Place.DETAILS);
    }

    @Override
    public void goBack() {
        open(user != null && beforeDetails == Place.WELCOME ? Place.DISCOVER : beforeDetails);
    }

    @Override
    public void openRecord(Place place, String opportunityId) {
        if (mayOpen(place) && getScreen(place) instanceof ListScreen) {
            ((ListScreen<?>) getScreen(place)).choose(opportunityId);
        }
        open(place);
    }

    @Override
    public void manageListing(String id) {
        if (!manage.isShowing(id) && !mayLose(manage)) {
            return;
        }
        if (current != Place.MANAGE) {
            beforeManaging = current;
        }
        manage.setListing(id);
        open(Place.MANAGE);
    }

    @Override
    public void leaveManaging() {
        open(beforeManaging);
    }

    @Override
    public void askToLogIn(String reason) {
        askToLogIn(reason, current);
    }

    private void askToLogIn(String reason, Place next) {
        getScreen(Place.WELCOME).setMessage(reason);
        afterLogin = next;
        open(Place.WELCOME);
    }

    @Override
    public void logOut() {
        if (mayLose(screens)) {
            leave();
        }
    }

    /** Nobody is asked: the typed text belongs to data that is gone. */
    @Override
    public void startAgain(String message) {
        leave();
        getScreen(Place.WELCOME).setMessage(message);
        open(Place.WELCOME);
    }

    private void leave() {
        user = null;
        unread = 0;
        newest = null;
        afterLogin = null;
        beforeDetails = Place.DISCOVER;
        beforeManaging = Place.HOME;
        clearScreens();
        open(Place.WELCOME);
    }

    // ---------- Nothing typed is lost without a question ----------

    public void setQuestioner(Questioner questioner) {
        this.questioner = questioner;
    }

    /** Called before the window closes. */
    public boolean mayClose() {
        for (Screen screen : screens) {
            if (screen.getRunningWork() != null && questioner != null
                    && !questioner.confirms(screen.getRunningWork(), "Close anyway")) {
                return false;
            }
        }
        return mayLose(screens);
    }

    @Override
    public boolean confirm(String question, String yes) {
        return questioner == null || questioner.confirms(question, yes);
    }

    /** True if nothing is unsaved there, or if the person does not mind. */
    private boolean mayLose(Screen... some) {
        String unsaved = "";
        for (Screen screen : some) {
            if (screen.getUnsaved() != null) {
                unsaved += "\n   - " + screen.getUnsaved();
            }
        }
        return unsaved.isEmpty() || questioner == null
                || questioner.isSure("This is not saved yet:" + unsaved
                        + "\n\nIf you continue, it is lost.");
    }

    // ---------- Account and notifications ----------

    @Override
    public void accountChanged() {
        showSideBar();
    }

    @Override
    public void countNotices() {
        if (user instanceof Student) {
            startNotices((Student) user, false);
        }
    }

    private void startNotices(Student student, boolean checkFirst) {
        newest = new NoticeTask(student, checkFirst);
        newest.execute();
    }

    /** Checks for notifications once after the login, and counts them. */
    private class NoticeTask extends BackgroundTask<Integer> {
        private final Student student;
        private final boolean checkFirst;

        NoticeTask(Student student, boolean checkFirst) {
            this.student = student;
            this.checkFirst = checkFirst;
        }

        @Override
        protected Integer work() throws InvalidInputException, DataStorageException {
            if (checkFirst) {
                try {
                    services.getNotices().checkAll(student);
                } catch (InvalidInputException | DataStorageException e) {
                    // The older ones can still be counted. The dashboard reads
                    // the same files and says what is wrong with them.
                }
            }
            return services.getNotices().countUnread(student);
        }

        @Override
        protected void succeeded(Integer number) {
            if (this == newest) {
                unread = number;
                sideBar.setUnread(unread);
            }
            if (checkFirst && student == user) {
                home.noticesChecked();
            }
        }

        /** The dashboard shows this problem. */
        @Override
        protected void failed(String problem) {
            if (this == newest) {
                unread = 0;
                sideBar.setUnread(0);
            }
        }
    }

    @Override
    public User getUser() {
        return user;
    }

    private void clearScreens() {
        for (Screen screen : screens) {
            screen.clear();
        }
    }
}
