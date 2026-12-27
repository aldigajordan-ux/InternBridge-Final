package internbridge.ui;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Administrator;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.service.ModerationService;
import internbridge.storage.Repository;
import java.util.List;
import java.util.Scanner;

/**
 * The announcements that the program was not sure about. The normal ones are
 * not here: they need no approval. Uncertain listings are already visible
 * with a note. Only those that seem to ask for money are hidden and wait.
 */
public class ReviewMenu extends Menu {
    private static final int MOST_SHOWN = 15;

    private final ModerationService moderation;
    private final Administrator administrator;
    private List<RawAnnouncement> waiting;

    public ReviewMenu(Scanner input, Repository<Opportunity> opportunities,
            ModerationService moderation, Administrator administrator)
            throws InvalidInputException, DataStorageException {
        super(input, opportunities);
        this.moderation = moderation;
        this.administrator = administrator;
        this.waiting = moderation.findToReview(administrator);
    }

    @Override
    protected void printChoices() {
        System.out.println("\n=== REVIEW LIST: " + waiting.size() + " to check ===");
        for (int i = 0; i < waiting.size() && i < MOST_SHOWN; i++) {
            RawAnnouncement each = waiting.get(i);
            System.out.println((i + 1) + "  " + clean(each.getFirstLine()) + " ["
                    + each.getStatus().getLabel() + "] from " + clean(each.getShownSource()));
        }
        if (waiting.size() > MOST_SHOWN) {
            System.out.println("... and " + (waiting.size() - MOST_SHOWN)
                    + " more. They move up when you finish some.");
        }
        System.out.println(waiting.isEmpty() ? "Nothing to check. Press Enter to go back."
                : "Number to open, or Enter to go back");
    }

    @Override
    protected boolean handle(String choice)
            throws InvalidInputException, DataStorageException {
        if (choice.isEmpty() || choice.equals("B")) {
            return false;
        }
        int number = toNumber(choice);
        if (number < 1 || number > waiting.size()) {
            throw new InvalidInputException("There is nothing with that number.");
        }
        review(waiting.get(number - 1));
        waiting = moderation.findToReview(administrator);
        return true;
    }

    private void review(RawAnnouncement announcement)
            throws InvalidInputException, DataStorageException {
        showAnnouncement(announcement);
        System.out.println("\n1  It looks fine (it is shown without a note)");
        System.out.println("2  Hide what was made from it");
        System.out.println("3  It is not an opportunity");
        System.out.println("4  Process it again");
        boolean fromChannel = moderation.findChannel(announcement) != null;
        if (fromChannel) {
            System.out.println("5  Do not accept posts from this channel any more");
        }
        String choice = ask("Your decision, or Enter to decide later");
        if (choice.isEmpty()) {
            return;
        }
        if (!choice.matches(fromChannel ? "[1-5]" : "[1-4]")) {
            throw new InvalidInputException("Please choose one of the numbers shown. "
                    + "Nothing was changed.");
        }
        String reason = ask("Reason (it is kept in the history)");
        String id = announcement.getId();
        switch (choice) {
            case "1":
                moderation.approve(administrator, id, reason);
                break;
            case "2":
                moderation.hideAll(administrator, id, reason);
                break;
            case "3":
                moderation.dismiss(administrator, id, reason);
                break;
            case "5":
                moderation.blockChannel(administrator, id, reason);
                System.out.println("\nBlocked for new posts. Please decide about this one too.");
                return;
            default:
                RawAnnouncement result = moderation.tryAgain(administrator, id, reason);
                System.out.println("\nThe new result: " + result.getStatus().getLabel());
                return;
        }
        System.out.println("\nDone. The decision is in the history.");
    }

    private void showAnnouncement(RawAnnouncement announcement)
            throws InvalidInputException, DataStorageException {
        System.out.println("\nWHY IT IS HERE");
        for (String problem : announcement.getProblems()) {
            System.out.println("- " + clean(problem));
        }
        System.out.println("\nTHE ORIGINAL TEXT (" + clean(announcement.getShownSource())
                + ", " + announcement.getCollectedOn() + ")");
        System.out.println(announcement.getText().isBlank()
                ? "(no text)" : clean(announcement.getText()));
        System.out.println("Link: " + orNotStated(announcement.getLink()));
        System.out.println("\nWHAT WAS MADE FROM IT");
        List<Opportunity> listings = moderation.findListingsOf(administrator, announcement);
        if (listings.isEmpty()) {
            System.out.println("No listing.");
        }
        for (Opportunity each : listings) {
            System.out.println("- " + markOf(each) + each + " | " + each.getType().getLabel()
                    + " | " + locationOf(each) + " | Deadline: " + deadlineOf(each)
                    + " | announced in " + each.getSources().size() + " place(s)");
        }
    }

    /** A strange post must not be able to move or clear the screen. */
    private static String clean(String text) {
        return text.replaceAll("[\\p{Cntrl}&&[^\n]]", " ");
    }
}
