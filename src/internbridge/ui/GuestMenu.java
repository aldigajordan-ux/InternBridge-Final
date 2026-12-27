package internbridge.ui;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Administrator;
import internbridge.model.Opportunity;
import internbridge.model.Student;
import internbridge.model.User;
import internbridge.service.AccountService;
import internbridge.service.ModerationService;
import internbridge.service.NotificationService;
import internbridge.service.StudentActivityService;
import internbridge.storage.Repository;
import java.util.Scanner;

/** The first screen. Browsing needs no account. */
public class GuestMenu extends Menu {
    private final AccountService accounts;
    private final StudentActivityService activity;
    private final NotificationService notices;
    private final ModerationService moderation;

    public GuestMenu(Scanner input, Repository<Opportunity> opportunities,
                     AccountService accounts, StudentActivityService activity,
                     NotificationService notices, ModerationService moderation) {
        super(input, opportunities);
        this.accounts = accounts;
        this.activity = activity;
        this.notices = notices;
        this.moderation = moderation;
    }

    @Override
    protected void printChoices() {
        System.out.println("\n=== INTERNBRIDGE ===");
        System.out.println("1  Browse and search opportunities");
        System.out.println("2  Register as a student");
        System.out.println("3  Log in");
        System.out.println("Q  Quit");
    }

    @Override
    protected boolean handle(String choice)
            throws InvalidInputException, DataStorageException {
        switch (choice) {
            case "1":
                browse();
                return true;
            case "2":
                register();
                return true;
            case "3":
                logIn();
                return true;
            case "Q":
                System.out.println("Goodbye.");
                return false;
            default:
                throw new InvalidInputException("Please choose 1, 2, 3 or Q.");
        }
    }

    private void register() throws InvalidInputException, DataStorageException {
        String email = ask("Email");
        accounts.checkNewEmail(email);   // tell them now, not after the password
        String name = ask("Full name");
        String password = askNewPassword();
        Student student = accounts.registerStudent(name, email, password);
        System.out.println("\nWelcome, " + student.getFullName()
                + ". Your account is ready. Please complete your profile.");
        openMenuFor(student);
    }

    private void logIn() throws InvalidInputException, DataStorageException {
        String email = ask("Email");
        String password = askPassword("Password");
        User user = accounts.login(email, password);
        System.out.println("\nWelcome back, " + user.getFullName() + ".");
        openMenuFor(user);
    }

    /**
     * Used once, when the program is started with the word create-admin.
     * AccountService refuses if there is already an administrator.
     */
    public void createFirstAdministrator()
            throws InvalidInputException, DataStorageException {
        System.out.println("\n=== CREATE THE FIRST ADMINISTRATOR ===");
        if (accounts.hasAdministrator()) {
            throw new InvalidInputException("There is already an administrator. "
                    + "Log in and choose 'Add another administrator'.");
        }
        String email = ask("Email");
        accounts.checkNewEmail(email);
        String name = ask("Full name");
        accounts.registerAdministrator(null, name, email, askNewPassword());
        System.out.println("\nDone. Start the program normally and log in.");
    }

    /** The kind of user decides which menu object is created. */
    private void openMenuFor(User user) {
        Menu next;
        if (user instanceof Student) {
            next = new StudentMenu(input, opportunities, accounts, activity,
                    notices, (Student) user);
        } else {
            next = new AdminMenu(input, opportunities, accounts, notices, moderation,
                    (Administrator) user);
        }
        next.show();
    }
}
