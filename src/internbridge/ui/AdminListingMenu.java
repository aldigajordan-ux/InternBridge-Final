package internbridge.ui;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Administrator;
import internbridge.model.ModerationRecord;
import internbridge.model.Opportunity;
import internbridge.service.ModerationService;
import internbridge.service.SearchCriteria;
import internbridge.service.SearchService;
import internbridge.storage.Repository;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

/**
 * One listing as an administrator sees it: everything from OpportunityMenu,
 * plus the decisions. The details themselves cannot be edited here, because
 * they come from the announcement.
 */
public class AdminListingMenu extends OpportunityMenu {
    private static final int MOST_SHOWN = 10;

    private final ModerationService moderation;
    private final Administrator administrator;

    public AdminListingMenu(Scanner input, Repository<Opportunity> opportunities,
            Opportunity listing, ModerationService moderation, Administrator administrator) {
        super(input, opportunities, listing, null, null);
        this.moderation = moderation;
        this.administrator = administrator;
    }

    @Override
    protected void printChoices() {
        super.printChoices();
        if (listing.isHidden()) {
            System.out.println("R      Restore this listing");
        }
        if (!listing.isHidden() || listing.isHeld()) {
            System.out.println("H      Hide this listing");
        }
        System.out.println(listing.isJoined()
                ? "T      Separate it from " + listing.getJoinedTo()
                : "J      It is a copy: join it to another listing");
        System.out.println("Y      History of this listing");
    }

    @Override
    protected boolean handle(String choice)
            throws InvalidInputException, DataStorageException {
        switch (choice) {
            case "H":
                moderation.hide(administrator, listing.getId(), askReason());
                System.out.println("\nHidden. You can restore it at any time.");
                break;
            case "R":
                moderation.restore(administrator, listing.getId(), askReason());
                System.out.println("\nRestored. Students can find it again.");
                break;
            case "J":
                if (!join()) {
                    return true;
                }
                break;
            case "T":
                moderation.separate(administrator, listing.getId(), ask("Reason"));
                System.out.println("\nSeparated. Both are shown again.");
                break;
            case "Y":
                showHistory();
                return true;
            default:
                return super.handle(choice);
        }
        readAgain();
        return true;
    }

    private String askReason() {
        return ask("Reason (students who saved it see this)");
    }

    /** Returns false when nothing was joined. */
    private boolean join() throws InvalidInputException, DataStorageException {
        SearchCriteria criteria = new SearchCriteria();
        criteria.setWords(ask("Words from the title of the other listing"));
        criteria.setDatesShown(true, true);
        List<Opportunity> found = new ArrayList<>();
        for (Opportunity each : new SearchService(opportunities).search(criteria)) {
            if (!each.getId().equals(listing.getId()) && found.size() < MOST_SHOWN) {
                found.add(each);
            }
        }
        if (found.isEmpty()) {
            throw new InvalidInputException("No other listing has these words.");
        }
        System.out.println();
        for (int i = 0; i < found.size(); i++) {
            System.out.println((i + 1) + "  " + markOf(found.get(i)) + found.get(i) + " | "
                    + locationOf(found.get(i)) + " | Deadline: " + deadlineOf(found.get(i)));
        }
        int number = askListNumber("keep as the main listing", found.size());
        if (number == 0) {
            return false;
        }
        Opportunity main = found.get(number - 1);
        System.out.println("\nStudents will see only '" + main + "'. Nothing is deleted, "
                + "and you can separate them again.");
        if (!confirm("Join them?")) {
            System.out.println("\nNothing was changed.");
            return false;
        }
        moderation.join(administrator, listing.getId(), main.getId(), ask("Reason"));
        System.out.println("\nJoined.");
        return true;
    }

    private void showHistory() throws InvalidInputException, DataStorageException {
        List<ModerationRecord> records =
                moderation.findHistory(administrator, listing.getId());
        System.out.println("\nHISTORY OF THIS LISTING");
        if (records.isEmpty()) {
            System.out.println("No decisions yet.");
        }
        for (ModerationRecord each : records) {
            System.out.println("- " + each);
        }
    }
}
