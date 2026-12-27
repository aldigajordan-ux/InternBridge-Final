package internbridge.ui;

import internbridge.app.DisplayText;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Administrator;
import internbridge.model.Audience;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import internbridge.model.Student;
import internbridge.model.WorkArrangement;
import internbridge.service.ModerationService;
import internbridge.service.SearchCriteria;
import internbridge.service.SearchService;
import internbridge.service.StudentActivityService;
import internbridge.storage.Repository;
import java.util.List;
import java.util.Scanner;

/**
 * Browse, search and filter on one screen. Guests, students and
 * administrators all use this same menu.
 */
public class SearchMenu extends Menu {
    private static final int PAGE_SIZE = 10;

    private final SearchService searchService;
    private final StudentActivityService activity;
    private final Student student;               // null for the others
    private final ModerationService moderation;  // null for the others
    private final Administrator administrator;   // null for the others
    private SearchCriteria criteria = new SearchCriteria();
    private List<Opportunity> results;
    private List<String> suggestions;
    private boolean onlyMyProfile = false;
    private int firstShown = 0;   // position of the first listing on this page

    /** For guests, who only read. */
    public SearchMenu(Scanner input, Repository<Opportunity> opportunities)
            throws InvalidInputException, DataStorageException {
        this(input, opportunities, null, null, null, null);
    }

    /** Overloaded constructor for an administrator, who can also hide. */
    public SearchMenu(Scanner input, Repository<Opportunity> opportunities,
            ModerationService moderation, Administrator administrator)
            throws InvalidInputException, DataStorageException {
        this(input, opportunities, null, null, moderation, administrator);
    }

    /** Overloaded constructor for a student, who can also save. */
    public SearchMenu(Scanner input, Repository<Opportunity> opportunities,
            StudentActivityService activity, Student student)
            throws InvalidInputException, DataStorageException {
        this(input, opportunities, activity, student, null, null);
    }

    private SearchMenu(Scanner input, Repository<Opportunity> opportunities,
            StudentActivityService activity, Student student,
            ModerationService moderation, Administrator administrator)
            throws InvalidInputException, DataStorageException {
        super(input, opportunities);
        this.activity = activity;
        this.student = student;
        this.moderation = moderation;
        this.administrator = administrator;
        this.searchService = new SearchService(opportunities);
        apply(criteria);
    }

    /**
     * Searches with new choices. They replace the old ones only when the
     * search worked, so a mistake never spoils the current results.
     */
    private void apply(SearchCriteria changed)
            throws InvalidInputException, DataStorageException {
        List<Opportunity> found = searchService.search(changed);
        suggestions = found.isEmpty() ? searchService.suggestChanges(changed) : null;
        results = found;
        criteria = changed;
        onlyMyProfile = false;
        firstShown = 0;
    }

    /** The same rule as for the notice "New for you". */
    private void showMatching() throws InvalidInputException, DataStorageException {
        if (student.getFieldOfStudy() == null && student.getSkills().isEmpty()) {
            throw new InvalidInputException("Please add your field of study or your skills "
                    + "to your profile first.");
        }
        apply(new SearchCriteria());
        results = searchService.findMatching(student);
        onlyMyProfile = true;
    }

    // ---------- Choices ----------

    @Override
    protected void printChoices() {
        System.out.println("\n=== OPPORTUNITIES ===");
        System.out.println("Showing: " + (onlyMyProfile
                ? "active, matching my field or skills" : criteria));
        if (results.isEmpty()) {
            printNoResults();
        } else {
            printPage();
        }
        System.out.println("\nS Search words   T Type        L Location   W Work arrangement");
        System.out.println("A Audience       E Expired     C Clear all  B Back");
        System.out.println("O Only Ethiopia and Telegram"
                + (student == null ? "" : "   M Matching my profile"));
        if (results.size() > PAGE_SIZE) {
            System.out.println("N Next page      P Previous page");
        }
        if (!results.isEmpty()) {
            System.out.println("Or type the number of a listing to open it.");
        }
    }

    @Override
    protected boolean handle(String choice)
            throws InvalidInputException, DataStorageException {
        SearchCriteria changed = criteria.copy();
        switch (choice) {
            case "S":
                changed.setWords(ask("Words, or Enter for any"));
                apply(changed);
                return true;
            case "L":
                changed.setLocation(ask("City or country, or Enter for any"));
                apply(changed);
                return true;
            case "T":
                changed.setType(chooseType());
                apply(changed);
                return true;
            case "W":
                changed.setArrangement(chooseArrangement());
                apply(changed);
                return true;
            case "A":
                changed.setAudience(chooseAudience());
                apply(changed);
                return true;
            case "E":
                chooseDates(changed);
                apply(changed);
                return true;
            case "O":
                changed.setOnlyLocal(!criteria.isOnlyLocal());   // on and off
                apply(changed);
                return true;
            case "C":
                apply(new SearchCriteria());
                return true;
            case "M":
                if (student == null) {
                    throw new InvalidInputException("Please log in as a student for this.");
                }
                showMatching();
                return true;
            case "N":
                turnPage(PAGE_SIZE);
                return true;
            case "P":
                turnPage(-PAGE_SIZE);
                return true;
            case "B":
                return false;
            default:
                openListing(choice);
                return true;
        }
    }

    private void openListing(String choice) throws InvalidInputException {
        if (!choice.matches("[0-9]+")) {
            throw new InvalidInputException("Please type one of the letters shown, "
                    + "or the number of a listing. To search for a word, type S first.");
        }
        int number = toNumber(choice);
        if (number < 1 || number > results.size()) {
            throw new InvalidInputException("There is no listing with that number.");
        }
        Opportunity listing = results.get(number - 1);
        Menu screen;
        if (administrator == null) {
            screen = new OpportunityMenu(input, opportunities, listing, activity, student);
        } else {
            screen = new AdminListingMenu(input, opportunities, listing,
                    moderation, administrator);
        }
        screen.show();
    }

    private void turnPage(int step) throws InvalidInputException {
        int next = firstShown + step;
        if (next < 0 || next >= results.size()) {
            throw new InvalidInputException("There are no more pages in that direction.");
        }
        firstShown = next;
    }

    // ---------- Filter questions ----------

    /** Returns null for "any". The enum itself supplies the list. */
    private OpportunityType chooseType() throws InvalidInputException {
        OpportunityType[] all = OpportunityType.values();
        System.out.println("\n0  Any type");
        for (int i = 0; i < all.length; i++) {
            System.out.println((i + 1) + "  " + all[i].getLabel());
        }
        int number = askNumberUpTo(all.length);
        return (number == 0) ? null : all[number - 1];
    }

    private WorkArrangement chooseArrangement() throws InvalidInputException {
        WorkArrangement[] all = WorkArrangement.values();
        System.out.println("\n0  Any arrangement");
        for (int i = 0; i < all.length; i++) {
            System.out.println((i + 1) + "  " + all[i].getLabel());
        }
        int number = askNumberUpTo(all.length);
        return (number == 0) ? null : all[number - 1];
    }

    private Audience chooseAudience() throws InvalidInputException {
        Audience[] all = Audience.values();
        System.out.println("\n0  Anyone");
        for (int i = 0; i < all.length; i++) {
            System.out.println((i + 1) + "  " + all[i].getLabel());
        }
        System.out.println("Listings that do not say who they are for are always included.");
        int number = askNumberUpTo(all.length);
        return (number == 0) ? null : all[number - 1];
    }

    private void chooseDates(SearchCriteria changed) throws InvalidInputException {
        System.out.println("\n0  Active only");
        System.out.println("1  Expired only");
        System.out.println("2  Active and expired");
        int number = askNumberUpTo(2);
        changed.setDatesShown(number != 1, number != 0);
    }

    private int askNumberUpTo(int highest) throws InvalidInputException {
        int number = toNumber(ask("Number"));
        if (number < 0 || number > highest) {
            throw new InvalidInputException("Please choose a number from 0 to "
                    + highest + ". The filter was not changed.");
        }
        return number;
    }

    // ---------- Results ----------

    private void printPage() {
        int end = Math.min(firstShown + PAGE_SIZE, results.size());
        System.out.println("Found " + results.size()
                + (results.size() == 1 ? " listing" : " listings")
                + ". Showing " + (firstShown + 1) + " to " + end + ".");
        System.out.println("Ethiopia and Telegram come first, then the nearest deadline.");
        for (int i = firstShown; i < end; i++) {
            Opportunity listing = results.get(i);
            System.out.println("\n" + (i + 1) + ". "
                    + markOf(listing) + listing.getTitle());
            System.out.println("   Organization: " + orNotStated(listing.getOrganization()));
            System.out.println("   Type: " + listing.getType().getLabel()
                    + " | Work: " + listing.getArrangement().getLabel()
                    + " | For: " + listing.getAudience().getLabel());
            System.out.println("   Location: " + locationOf(listing)
                    + " | Deadline: " + deadlineOf(listing));
            System.out.println("   Source: " + sourcesOf(listing)
                    + " | Announced: " + announcedOn(listing));
        }
    }

    /** Every source once, so nobody takes sample data for a real listing. */
    private String sourcesOf(Opportunity listing) {
        return DisplayText.sourcesOf(listing);
    }

    private void printNoResults() {
        if (onlyMyProfile) {
            System.out.println("\nNothing matches your profile now. Try C to see everything.");
            return;
        }
        if (criteria.getUsedFilters().isEmpty() && suggestions.isEmpty()) {
            System.out.println("\nThere are no listings here yet.");
            return;
        }
        System.out.println("\nNo opportunities match your search.");
        if (suggestions.isEmpty()) {
            System.out.println("Try fewer or more general words, or C to clear everything.");
            return;
        }
        System.out.println("One change would help:");
        for (String suggestion : suggestions) {
            System.out.println("- " + suggestion);
        }
    }
}
