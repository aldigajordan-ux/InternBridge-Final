package internbridge.ui;

import internbridge.app.DisplayText;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Opportunity;
import internbridge.model.SavedOpportunity;
import internbridge.storage.Repository;
import java.io.Console;
import java.util.Scanner;

/**
 * What every screen has in common: showing choices, reading an answer and
 * surviving mistakes.
 *
 * show() is written once here. Each subclass only says which choices it
 * has (printChoices) and what each one does (handle).
 */
public abstract class Menu {
    // One hidden-password reader for all menus. It stays null in tests and
    // in most IDEs, and then passwords are read like normal text.
    private static Console passwordConsole = null;

    protected final Scanner input;
    protected final Repository<Opportunity> opportunities;

    protected Menu(Scanner input, Repository<Opportunity> opportunities) {
        this.input = input;
        this.opportunities = opportunities;
    }

    public static void hidePasswordsWith(Console console) {
        passwordConsole = console;
    }

    /** Prints the title and the list of choices. */
    protected abstract void printChoices();

    /** Does what was chosen. Returns false when this menu should close. */
    protected abstract boolean handle(String choice)
            throws InvalidInputException, DataStorageException;

    /**
     * Repeats until the user leaves. Both exceptions are caught here, in
     * one place, so a mistake in any menu shows a message and never ends
     * the program.
     */
    public void show() {
        boolean open = true;
        while (open) {
            printChoices();
            System.out.print("Your choice: ");
            if (!input.hasNextLine()) {
                return;   // the input was closed
            }
            String choice = input.nextLine().trim().toUpperCase();
            try {
                open = handle(choice);
            } catch (InvalidInputException e) {
                System.out.println("\n>> " + e.getMessage());
            } catch (DataStorageException e) {
                System.out.println("\n>> Storage problem: " + e.getMessage());
            }
        }
    }

    // ---------- Reading ----------

    protected String ask(String question) {
        System.out.print(question + ": ");
        return input.hasNextLine() ? input.nextLine().trim() : "";
    }

    /** Hides the typing when the program runs in a real terminal. */
    protected String askPassword(String question) {
        if (passwordConsole == null) {
            System.out.print(question + " (visible): ");
            return input.hasNextLine() ? input.nextLine() : "";
        }
        char[] typed = passwordConsole.readPassword("%s (hidden): ", question);
        return (typed == null) ? "" : new String(typed);
    }

    /** Asks twice, because a hidden typing mistake cannot be seen. */
    protected String askNewPassword() throws InvalidInputException {
        String password = askPassword("New password, at least 8 characters");
        String repeated = askPassword("Repeat the password");
        if (!password.equals(repeated)) {
            throw new InvalidInputException("The two passwords are different.");
        }
        return password;
    }

    /** Turns text into a whole number, or explains what is wrong. */
    protected int toNumber(String text) throws InvalidInputException {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new InvalidInputException("'" + text + "' is not a whole number.");
        }
    }

    /** Asks for a line of a list. Returns 0 for going back. */
    protected int askListNumber(String what, int highest) throws InvalidInputException {
        String answer = ask("\nNumber to " + what + ", or Enter to go back");
        if (answer.isEmpty()) {
            return 0;
        }
        int number = toNumber(answer);
        if (number < 1 || number > highest) {
            throw new InvalidInputException("There is nothing with that number.");
        }
        return number;
    }

    /** Only a clear Y is a yes. Anything else changes nothing. */
    protected boolean confirm(String question) {
        return ask(question + " Y or N").equalsIgnoreCase("Y");
    }

    // ---------- Shared by several menus ----------
    // The rules are in DisplayText, because the window needs them too.

    /** For example "1 of 3 ready". */
    protected static String documentsOf(SavedOpportunity saved) {
        return DisplayText.documentsOf(saved);
    }

    /** Everyone may browse and search. StudentMenu overrides this. */
    protected void browse() throws InvalidInputException, DataStorageException {
        new SearchMenu(input, opportunities).show();
    }

    protected static String orNotStated(String text) {
        return DisplayText.orNotStated(text);
    }

    protected static String locationOf(Opportunity listing) {
        return DisplayText.locationOf(listing);
    }

    /** What stands before a title when the listing is hidden, over or old. */
    protected static String markOf(Opportunity listing) {
        return DisplayText.markOf(listing);
    }

    /** We say which date it is, because some sources do not state one. */
    protected static String announcedOn(Opportunity listing) {
        return DisplayText.announcedOn(listing);
    }

    /** The date, and the words of the announcement if they are different. */
    protected static String deadlineOf(Opportunity listing) {
        return DisplayText.deadlineOf(listing);
    }
}
