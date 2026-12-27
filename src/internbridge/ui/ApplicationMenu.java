package internbridge.ui;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Application;
import internbridge.model.ApplicationStatus;
import internbridge.model.Opportunity;
import internbridge.model.Student;
import internbridge.service.StudentActivityService;
import internbridge.storage.Repository;
import java.util.Scanner;

/** One application record: read it, update the status or notes, remove it. */
public class ApplicationMenu extends Menu {
    private final StudentActivityService activity;
    private final Student student;
    private final Opportunity listing;    // null if it is no longer available
    private Application application;

    public ApplicationMenu(Scanner input, Repository<Opportunity> opportunities,
            StudentActivityService activity, Student student,
            Application application, Opportunity listing) {
        super(input, opportunities);
        this.activity = activity;
        this.student = student;
        this.application = application;
        this.listing = listing;
    }

    @Override
    protected void printChoices() {
        System.out.println("\n=== MY APPLICATION (my own record) ===");
        if (listing == null) {
            System.out.println("Listing:      No longer available");
        } else {
            System.out.println("Listing:      " + markOf(listing)
                    + listing.getTitle());
            System.out.println("Organization: " + orNotStated(listing.getOrganization()));
            System.out.println("Deadline:     " + deadlineOf(listing));
            System.out.println("Apply link:   " + (listing.isHidden()
                    ? "Not shown, because: " + listing.getHiddenReason()
                    : orNotStated(listing.getApplicationLink())));
        }
        System.out.println("Applied on:   " + application.getAppliedOn());
        System.out.println("Status:       " + application.getStatus().getLabel()
                + " (since " + application.getUpdatedOn() + ")");
        System.out.println("Notes:        " + (application.getNotes().isEmpty()
                ? "None" : application.getNotes()));
        System.out.println("Record ID:    " + application.getId());
        System.out.println();
        System.out.println("1      Change status");
        System.out.println("2      Edit notes");
        System.out.println("3      Remove this record");
        System.out.println("Enter  Go back");
    }

    @Override
    protected boolean handle(String choice)
            throws InvalidInputException, DataStorageException {
        switch (choice) {
            case "":
            case "B":
                return false;
            case "1":
                changeStatus();
                return true;
            case "2":
                editNotes();
                return true;
            case "3":
                return !remove();   // close this screen when it was removed
            default:
                throw new InvalidInputException("Please type 1, 2, 3 or press Enter.");
        }
    }

    private void changeStatus() throws InvalidInputException, DataStorageException {
        ApplicationStatus current = application.getStatus();
        ApplicationStatus[] all = ApplicationStatus.values();
        System.out.println();
        for (int i = 0; i < all.length; i++) {
            System.out.println((i + 1) + "  " + all[i].getLabel()
                    + (all[i] == current ? "  (now)" : ""));
        }
        int number = toNumber(ask("New status"));
        if (number < 1 || number > all.length) {
            throw new InvalidInputException("Please choose a number from 1 to "
                    + all.length + ". The status was not changed.");
        }
        ApplicationStatus next = all[number - 1];
        if (next == current || current.canChangeTo(next)) {
            application = activity.changeStatus(student, application.getId(), next);
        } else if (confirm(current.getLabel() + " to " + next.getLabel()
                + " is not a normal next step. Correct the status anyway?")) {
            application = activity.correctStatus(student, application.getId(), next);
        } else {
            System.out.println("\nThe status was not changed.");
            return;
        }
        System.out.println("\nThe status is now " + next.getLabel() + ".");
    }

    private void editNotes() throws InvalidInputException, DataStorageException {
        String text = ask("New notes (they replace the old ones). "
                + "Enter to keep, or - to clear");
        if (text.isEmpty()) {
            System.out.println("\nThe notes were not changed.");
            return;
        }
        application = activity.editNotes(student, application.getId(),
                text.equals("-") ? "" : text);
        System.out.println("\nYour notes were saved.");
    }

    private boolean remove() throws InvalidInputException, DataStorageException {
        System.out.println("\nThis removes only your record in InternBridge. "
                + "The organization is not told.");
        if (!confirm("Remove this record and its notes?")) {
            System.out.println("\nNothing was removed.");
            return false;
        }
        activity.removeApplication(student, application.getId());
        System.out.println("\nThe record was removed.");
        return true;
    }
}
