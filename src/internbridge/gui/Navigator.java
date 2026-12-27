package internbridge.gui;

import internbridge.model.User;

/**
 * What a screen may ask of the window around it.
 *
 * The screens know only this interface and not the class MainPanel. So a
 * screen can say "go there", but it cannot change the window itself.
 */
public interface Navigator {
    void open(Place place);

    /** After a correct login. The message is shown once on the first page. */
    void logIn(User user, String message);

    void logOut();

    /** Shows the details of one listing. */
    void openListing(String id);

    /** Opens "Saved" or "My applications" with this record chosen. */
    void openRecord(Place place, String opportunityId);

    /** For administrators: one listing with its history and the decisions. */
    void manageListing(String id);

    /** From that page back to the one before. */
    void leaveManaging();

    /** Asks in a small window. True means: yes, do it. */
    boolean confirm(String question, String yes);

    /** After a restore: everybody is logged out, and nothing old is shown. */
    void startAgain(String message);

    /** From the details back to the screen before, with its filters. */
    void goBack();

    /** Asks a guest to log in, and returns to the same place afterwards. */
    void askToLogIn(String reason);

    /** The name or something else of the account is different now. */
    void accountChanged();

    /** A notification was read, so the number in the side bar changes. */
    void countNotices();

    /** The person who is logged in, or null for a guest. */
    User getUser();
}
