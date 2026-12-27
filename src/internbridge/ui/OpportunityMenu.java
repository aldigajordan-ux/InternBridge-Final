package internbridge.ui;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Application;
import internbridge.model.Opportunity;
import internbridge.model.RequiredDocument;
import internbridge.model.SavedOpportunity;
import internbridge.model.SourceReference;
import internbridge.model.Student;
import internbridge.service.StudentActivityService;
import internbridge.storage.Repository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Scanner;

/**
 * One listing: all its details, and what a student can do with it.
 * For a guest the student is null, and a guest only reads. The subclass
 * AdminListingMenu adds what an administrator can do.
 */
public class OpportunityMenu extends Menu {
    protected Opportunity listing;        // a subclass may read it again
    private final StudentActivityService activity;
    private final Student student;

    private SavedOpportunity saved;       // null when it is not saved
    private Application application;       // null when there is no record
    private String recordsProblem;        // null when the records can be read
    private boolean detailsShown = false;
    /** The ID in the student's records. For a joined copy it is another one. */
    private final String recordId;

    public OpportunityMenu(Scanner input, Repository<Opportunity> opportunities,
            Opportunity listing, StudentActivityService activity, Student student) {
        this(input, opportunities, listing, listing.getId(), activity, student);
    }

    /** Overloaded: for opening one line of the student's own list. */
    public OpportunityMenu(Scanner input, Repository<Opportunity> opportunities,
            Opportunity listing, String recordId, StudentActivityService activity,
            Student student) {
        super(input, opportunities);
        this.recordId = recordId;
        this.listing = listing;
        this.activity = activity;
        this.student = student;
    }

    /**
     * Reads this student's records again after every change. If their file
     * is damaged, the listing itself can still be read.
     */
    private void readRecords() throws InvalidInputException {
        if (student == null) {
            return;
        }
        try {
            saved = activity.findSaved(student, recordId);
            application = activity.findApplicationFor(student, recordId);
            recordsProblem = null;
        } catch (DataStorageException e) {
            recordsProblem = e.getMessage();
        }
    }

    /** After a decision, the details are read and shown again. */
    protected void readAgain() throws DataStorageException {
        Opportunity stored = opportunities.findById(listing.getId());
        if (stored != null) {
            listing = stored;
            detailsShown = false;
        }
    }

    @Override
    public void show() {
        try {
            readRecords();
        } catch (InvalidInputException e) {
            recordsProblem = e.getMessage();
        }
        super.show();
    }

    @Override
    protected void printChoices() {
        if (!detailsShown) {
            showDetails();
            detailsShown = true;
        } else {
            System.out.println("\n--- " + listing.getTitle() + " ---");
        }
        System.out.println();
        if (student == null) {
            System.out.println("To save this listing, log in as a student.");
        } else if (recordsProblem != null) {
            System.out.println("Your records cannot be used now. " + recordsProblem);
        } else {
            System.out.println("S      " + (saved == null
                    ? "Save this listing" : "Remove it from my saved list"));
            if (saved != null) {
                System.out.println("D      Documents to prepare: " + documentsOf(saved));
            }
            System.out.println("A      " + (application == null
                    ? "I have applied - record it" : "Open my application record"));
        }
        System.out.println("Enter  Go back");
    }

    @Override
    protected boolean handle(String choice)
            throws InvalidInputException, DataStorageException {
        if (choice.isEmpty() || choice.equals("B")) {
            return false;
        }
        if (student == null || recordsProblem != null) {
            throw new InvalidInputException("Please press Enter to go back.");
        }
        switch (choice) {
            case "S":
                saveOrRemove();
                break;
            case "D":
                manageDocuments();
                break;
            case "A":
                recordOrOpenApplication();
                break;
            default:
                throw new InvalidInputException(
                        "Please type one of the letters shown, or press Enter.");
        }
        readRecords();
        return true;
    }

    private void saveOrRemove() throws InvalidInputException, DataStorageException {
        if (saved == null) {
            activity.save(student, recordId);
            System.out.println("\nSaved. You will find it under 'My saved opportunities'.");
        } else if (saved.getDocuments().isEmpty()
                || confirm("Your document checklist will be removed too. Continue?")) {
            activity.removeSaved(student, recordId);
            System.out.println("\nRemoved from your saved list.");
        } else {
            System.out.println("\nNothing was removed.");
        }
    }

    /** A checklist of names. The files stay on the student's computer. */
    private void manageDocuments() throws InvalidInputException, DataStorageException {
        if (saved == null) {
            throw new InvalidInputException("Save this listing first (S). "
                    + "Then you can prepare a list of documents.");
        }
        List<RequiredDocument> documents = saved.getDocuments();
        System.out.println("\nDOCUMENTS TO PREPARE");
        System.out.println("Check the announcement for what is required. "
                + "This list is yours; no files are stored.");
        for (int i = 0; i < documents.size(); i++) {
            System.out.println((i + 1) + "  " + (documents.get(i).isReady()
                    ? "[ready]  " : "[needed] ") + documents.get(i).getName());
        }
        System.out.println("Type names to add them (CV, Transcript), "
                + "a number to switch ready/needed,");
        String answer = ask("- and a number to remove (-1), or Enter to go back");
        if (answer.isEmpty()) {
            return;
        }
        if (!answer.matches("-?[0-9]+")) {
            activity.addDocuments(student, recordId, answer);
            System.out.println("\nThe checklist was updated.");
            return;
        }
        int number = Math.abs(toNumber(answer));
        if (number < 1 || number > documents.size()) {
            throw new InvalidInputException("There is no document with that number.");
        }
        String name = documents.get(number - 1).getName();
        if (answer.startsWith("-")) {
            activity.removeDocument(student, recordId, name);
        } else {
            activity.switchDocument(student, recordId, name);
        }
        System.out.println("\nThe checklist was updated.");
    }

    /** An existing record is opened, never replaced. */
    private void recordOrOpenApplication()
            throws InvalidInputException, DataStorageException {
        if (application == null) {
            System.out.println("\nInternBridge does not send applications. Apply with the "
                    + "organization first,\nthen keep your own record here.");
            String day = ask("Date you applied (like 2026-12-22), Enter for today, "
                    + "or - to stop");
            if (day.equals("-")) {
                System.out.println("\nNothing was recorded.");
                return;
            }
            LocalDate appliedOn = day.isEmpty() ? LocalDate.now() : toDate(day);
            String notes = ask("Notes, or Enter for none");
            application = activity.recordApplication(student, recordId,
                    appliedOn, notes);
            System.out.println("\nRecorded with the status Applied.");
            return;
        }
        new ApplicationMenu(input, opportunities, activity, student,
                application, listing).show();
    }

    private LocalDate toDate(String text) throws InvalidInputException {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new InvalidInputException("'" + text + "' is not a date. "
                    + "Write it as year-month-day, like 2026-12-22.");
        }
    }

    /** Moved here from SearchMenu, because the saved list opens it too. */
    private void showDetails() {
        System.out.println("\n--------------------------------------------");
        System.out.println(listing.getTitle());
        System.out.println("--------------------------------------------");
        if (listing.isHidden()) {
            System.out.println("*** HIDDEN: " + listing.getHiddenReason() + " ***");
            if (student != null) {
                // No link and no "how to apply": it may be a false offer.
                System.out.println("Organization: " + orNotStated(listing.getOrganization()));
                System.out.println("The other details are not shown while it is hidden. "
                        + "Please be careful\nif you have contact with the organization.");
                return;
            }
        }
        if (listing.getClosedOn() != null) {
            System.out.println("*** CLOSED: the source does not offer it any more (since "
                    + listing.getClosedOn() + ") ***");
        } else if (listing.isExpired()) {
            System.out.println("*** EXPIRED: the deadline has passed ***");
        } else if (listing.isOld()) {
            System.out.println("*** OLD: it has no deadline and may be over. "
                    + "Please ask before you apply. ***");
        }
        System.out.println("Organization: " + orNotStated(listing.getOrganization()));
        System.out.println("Type:         " + listing.getType().getLabel());
        System.out.println("Arrangement:  " + listing.getArrangement().getLabel());
        System.out.println("For:          " + listing.getAudience().getLabel());
        System.out.println("Field:        " + orNotStated(listing.getField()));
        System.out.println("Location:     " + locationOf(listing));
        System.out.println("Duration:     " + orNotStated(listing.getDuration()));
        System.out.println("Deadline:     " + deadlineOf(listing));
        System.out.println("Announced:    " + announcedOn(listing));
        System.out.println("Eligibility:  " + orNotStated(listing.getEligibility()));
        System.out.println("Skills:       " + (listing.getRequiredSkills().isEmpty()
                ? "Not stated" : String.join(", ", listing.getRequiredSkills())));
        System.out.println("Apply:        " + orNotStated(listing.getApplicationLink()));
        System.out.println("Description:  " + orNotStated(listing.getDescription()));
        for (SourceReference source : listing.getSources()) {
            System.out.println("Announced by: " + source.getSourceName()
                    + " - " + orNotStated(source.getLink()));
        }
        if (listing.isNeedsReview()) {
            System.out.println("Note: nobody has checked these details yet. "
                    + "Please compare them with the original announcement.");
        }
    }
}
