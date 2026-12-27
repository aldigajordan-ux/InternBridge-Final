package internbridge.ui;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Administrator;
import internbridge.model.ModerationRecord;
import internbridge.model.Opportunity;
import internbridge.model.SourceState;
import internbridge.model.Student;
import internbridge.service.AccountService;
import internbridge.service.ModerationService;
import internbridge.service.NotificationService;
import internbridge.storage.Repository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Scanner;

/**
 * What a logged-in administrator can do. Normal listings need no approval,
 * so an administrator looks only at the few that are uncertain.
 */
public class AdminMenu extends Menu {
    private static final int MOST_SHOWN = 30;

    private final AccountService accounts;
    private final NotificationService notices;
    private final ModerationService moderation;
    private final Administrator administrator;

    public AdminMenu(Scanner input, Repository<Opportunity> opportunities,
                     AccountService accounts, NotificationService notices,
                     ModerationService moderation, Administrator administrator) {
        super(input, opportunities);
        this.accounts = accounts;
        this.notices = notices;
        this.moderation = moderation;
        this.administrator = administrator;
    }

    @Override
    protected void printChoices() {
        System.out.println("\n=== ADMINISTRATOR: " + administrator.getFullName() + " ===");
        System.out.println("1  Browse and search opportunities");
        System.out.println("2  List student accounts");
        System.out.println("3  Add another administrator");
        System.out.println("4  Change password");
        System.out.println("5  Send a notice to all students");
        System.out.println("6  Review uncertain announcements");
        System.out.println("7  Hidden and joined listings");
        System.out.println("8  Moderation history");
        System.out.println("9  Blocked channels");
        System.out.println("10 Sources: do they work?");
        System.out.println("L  Log out");
    }

    /** The same screen as for a guest, but listings can also be hidden. */
    @Override
    protected void browse() throws InvalidInputException, DataStorageException {
        new SearchMenu(input, opportunities, moderation, administrator).show();
    }

    @Override
    protected boolean handle(String choice)
            throws InvalidInputException, DataStorageException {
        switch (choice) {
            case "1":
                browse();
                return true;
            case "2":
                listStudents();
                return true;
            case "3":
                addAdministrator();
                return true;
            case "4":
                String current = askPassword("Current password");
                accounts.changePassword(administrator, current, askNewPassword());
                System.out.println("\nYour password was changed.");
                return true;
            case "5":
                sendNotice();
                return true;
            case "6":
                new ReviewMenu(input, opportunities, moderation, administrator).show();
                return true;
            case "7":
                showHidden();
                return true;
            case "8":
                showHistory();
                return true;
            case "9":
                showBlockedChannels();
                return true;
            case "10":
                showSources();
                return true;
            case "L":
                System.out.println("You are logged out.");
                return false;
            default:
                throw new InvalidInputException("Please choose 1 to 10, or L.");
        }
    }

    private void listStudents() throws InvalidInputException, DataStorageException {
        List<Student> students = accounts.listStudents(administrator);
        System.out.println("\nSTUDENT ACCOUNTS: " + students.size());
        for (Student student : students) {
            System.out.println("- " + student + " | "
                    + orNotStated(student.getUniversity()));
        }
    }

    private void showHidden() throws InvalidInputException, DataStorageException {
        List<Opportunity> hidden = moderation.findNotShown(administrator);
        System.out.println("\nHIDDEN AND JOINED LISTINGS: " + hidden.size());
        for (int i = 0; i < hidden.size(); i++) {
            Opportunity each = hidden.get(i);
            String why = each.isHidden() ? each.getHiddenReason()
                    : "the same as " + each.getJoinedTo();
            System.out.println((i + 1) + ". " + markOf(each) + each + " | "
                    + (each.isHeld() ? "[waits for a check] " : "") + why);
        }
        if (hidden.isEmpty()) {
            return;
        }
        int number = askListNumber("open", hidden.size());
        if (number == 0) {
            return;
        }
        new AdminListingMenu(input, opportunities, hidden.get(number - 1),
                moderation, administrator).show();
    }

    private void showSources() throws InvalidInputException, DataStorageException {
        List<SourceState> sources = moderation.findSources(administrator);
        System.out.println("\nSOURCES");
        if (sources.isEmpty()) {
            System.out.println("Nothing was collected yet.");
        }
        for (SourceState each : sources) {
            System.out.println("\n" + each.getId() + ": "
                    + each.describeCondition(LocalDateTime.now()));
            System.out.println("  Last success: " + timeOf(each.getLastSuccess())
                    + " | Last try: " + timeOf(each.getLastTry()));
            System.out.println("  Last run: " + each.getReceived() + " received, "
                    + each.getProcessed() + " processed, " + each.getFlagged()
                    + " uncertain, " + each.getFailed() + " failed, "
                    + each.getUnreadable() + " unreadable");
            for (String event : each.getHistory()) {
                System.out.println("  - " + event);
            }
        }
    }

    private String timeOf(LocalDateTime time) {
        return (time == null) ? "never" : time.toString().replace('T', ' ');
    }

    private void showBlockedChannels() throws InvalidInputException, DataStorageException {
        List<ModerationRecord> blocks = moderation.findBlocks();
        System.out.println("\nBLOCKED CHANNELS: " + blocks.size());
        for (int i = 0; i < blocks.size(); i++) {
            System.out.println((i + 1) + ". " + blocks.get(i));
        }
        if (blocks.isEmpty()) {
            System.out.println("You can block a channel in the review list.");
            return;
        }
        int number = askListNumber("allow again", blocks.size());
        if (number == 0) {
            return;
        }
        moderation.unblockChannel(administrator, blocks.get(number - 1).getTargetId(),
                ask("Reason"));
        System.out.println("\nPosts from this channel are accepted again.");
    }

    private void showHistory() throws InvalidInputException, DataStorageException {
        List<ModerationRecord> records = moderation.findHistory(administrator);
        System.out.println("\nMODERATION HISTORY: " + records.size() + " decisions");
        for (int i = 0; i < records.size() && i < MOST_SHOWN; i++) {
            System.out.println("- " + records.get(i));
        }
        if (records.size() > MOST_SHOWN) {
            System.out.println("Only the newest " + MOST_SHOWN + " are shown. "
                    + "All are kept, and a listing shows its own history.");
        }
    }

    private void sendNotice() throws InvalidInputException, DataStorageException {
        String text = ask("Text of the notice, or Enter to stop");
        if (text.isEmpty() || !confirm("Send it to every current student?")) {
            System.out.println("\nNothing was sent.");
            return;
        }
        int count = notices.sendToAllStudents(administrator, text);
        System.out.println("\nSent to " + count + (count == 1 ? " student." : " students."));
    }

    private void addAdministrator() throws InvalidInputException, DataStorageException {
        String email = ask("Email of the new administrator");
        accounts.checkNewEmail(email);
        String name = ask("Full name");
        accounts.registerAdministrator(administrator, name, email, askNewPassword());
        System.out.println("\nThe administrator was added.");
    }
}
