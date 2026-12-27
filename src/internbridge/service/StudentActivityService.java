package internbridge.service;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Application;
import internbridge.model.ApplicationStatus;
import internbridge.model.Opportunity;
import internbridge.model.RequiredDocument;
import internbridge.model.SavedOpportunity;
import internbridge.model.Student;
import internbridge.storage.Repository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * What a student does with listings: saving them and tracking applications.
 *
 * Every method needs the logged-in Student and works only with the records
 * of that student. A guest is null and is refused. An Administrator cannot
 * even be passed in, because the parameter type is Student.
 */
public class StudentActivityService {
    private static final int MAX_NOTES_LENGTH = 1000;
    private static final int MAX_DOCUMENTS = 20;
    private static final int MAX_DOCUMENT_NAME = 60;

    private final Repository<Opportunity> opportunities;
    private final Repository<SavedOpportunity> savedItems;
    private final Repository<Application> applications;

    public StudentActivityService(Repository<Opportunity> opportunities,
                                  Repository<SavedOpportunity> savedItems,
                                  Repository<Application> applications) {
        this.opportunities = opportunities;
        this.savedItems = savedItems;
        this.applications = applications;
    }

    // ---------- Saved opportunities ----------

    /** Stores only the two IDs and the date, never a copy of the listing. */
    public void save(Student student, String opportunityId)
            throws InvalidInputException, DataStorageException {
        requireStudent(student);
        Opportunity listing = requireListing(opportunityId);
        if (listing.isHidden()) {
            throw new InvalidInputException("This listing is hidden and cannot be saved.");
        }
        if (findSaved(student, opportunityId) != null) {
            throw new InvalidInputException("This listing is already in your saved list.");
        }
        savedItems.save(new SavedOpportunity(student.getId(), listing.getId(),
                LocalDate.now()));
    }

    public void removeSaved(Student student, String opportunityId)
            throws InvalidInputException, DataStorageException {
        SavedOpportunity saved = getOwnSaved(student, opportunityId);
        savedItems.delete(saved.getId());
    }

    /** Everything this student saved, oldest first. */
    public List<SavedOpportunity> findSaved(Student student)
            throws InvalidInputException, DataStorageException {
        requireStudent(student);
        List<SavedOpportunity> own = new ArrayList<>();
        for (SavedOpportunity each : savedItems.findAll()) {
            if (student.getId().equals(each.getStudentId())) {
                checkNotDamaged(each);
                own.add(each);
            }
        }
        return own;
    }

    /**
     * Overloaded: one saved item, or null if this listing is not saved. If
     * there is none with this ID, one for a joined copy counts too.
     */
    public SavedOpportunity findSaved(Student student, String opportunityId)
            throws InvalidInputException, DataStorageException {
        List<SavedOpportunity> own = findSaved(student);
        SavedOpportunity exact = findExact(opportunityId, own);
        return (exact != null) ? exact
                : findJoined(opportunityId, own, opportunities.findAll());
    }

    private SavedOpportunity findExact(String opportunityId, List<SavedOpportunity> own) {
        for (SavedOpportunity each : own) {
            if (each.getOpportunityId().equals(opportunityId)) {
                return each;
            }
        }
        return null;
    }

    private SavedOpportunity findJoined(String opportunityId, List<SavedOpportunity> own,
            List<Opportunity> all) {
        for (SavedOpportunity each : own) {
            if (areJoined(each.getOpportunityId(), opportunityId, all)) {
                return each;
            }
        }
        return null;
    }

    private SavedOpportunity getOwnSaved(Student student, String opportunityId)
            throws InvalidInputException, DataStorageException {
        SavedOpportunity saved = findSaved(student, opportunityId);
        if (saved == null) {
            throw new InvalidInputException("This listing is not in your saved list.");
        }
        return saved;
    }

    // ---------- Documents to prepare ----------

    /** Accepts several names at once: "CV, Transcript". */
    public void addDocuments(Student student, String opportunityId, String commaSeparated)
            throws InvalidInputException, DataStorageException {
        SavedOpportunity saved = getOwnSaved(student, opportunityId);
        if (commaSeparated == null || commaSeparated.isBlank()) {
            throw new InvalidInputException("Please type the name of a document.");
        }
        for (String name : commaSeparated.split(",")) {
            checkDocumentName(name);
            saved.addDocument(name);   // blanks and repeats are ignored
        }
        if (saved.getDocuments().size() > MAX_DOCUMENTS) {
            throw new InvalidInputException("A checklist can hold up to "
                    + MAX_DOCUMENTS + " documents.");
        }
        savedItems.save(saved);
    }

    /** Marks a document as ready, or as needed again. */
    public void switchDocument(Student student, String opportunityId, String name)
            throws InvalidInputException, DataStorageException {
        SavedOpportunity saved = getOwnSaved(student, opportunityId);
        if (!saved.switchDocument(name)) {
            throw new InvalidInputException("That document is not in the checklist.");
        }
        savedItems.save(saved);
    }

    /** Repairs a name. The mark "ready" stays as it is. */
    public void renameDocument(Student student, String opportunityId, String name,
            String newName) throws InvalidInputException, DataStorageException {
        SavedOpportunity saved = getOwnSaved(student, opportunityId);
        if (newName == null || newName.isBlank()) {
            throw new InvalidInputException("Please type the name of a document.");
        }
        checkDocumentName(newName);
        if (!saved.renameDocument(name, newName)) {
            throw new InvalidInputException("That document is not in the checklist, "
                    + "or another one has this name already.");
        }
        savedItems.save(saved);
    }

    public void removeDocument(Student student, String opportunityId, String name)
            throws InvalidInputException, DataStorageException {
        SavedOpportunity saved = getOwnSaved(student, opportunityId);
        if (!saved.removeDocument(name)) {
            throw new InvalidInputException("That document is not in the checklist.");
        }
        savedItems.save(saved);
    }

    // ---------- Applications ----------

    /**
     * Records an application the student has already sent themselves.
     * InternBridge never sends one.
     *
     * An existing record is never replaced. The repository would replace it,
     * because the ID is the same, so this check must come first.
     */
    public Application recordApplication(Student student, String opportunityId,
            LocalDate appliedOn, String notes)
            throws InvalidInputException, DataStorageException {
        requireStudent(student);
        Opportunity listing = requireListing(opportunityId);
        if (findApplicationFor(student, opportunityId) != null) {
            throw new InvalidInputException("You already have a record for this listing. "
                    + "Open it under 'My applications' to update it.");
        }
        if (appliedOn == null) {
            throw new InvalidInputException("The application date is needed.");
        }
        if (appliedOn.isAfter(LocalDate.now())) {
            throw new InvalidInputException("The application date cannot be in the future.");
        }
        checkNotes(notes);
        Application application =
                new Application(student.getId(), listing.getId(), appliedOn);
        application.setNotes(notes);
        applications.save(application);
        return application;
    }

    /** Overloaded for the window, where the day is typed as text. */
    public Application recordApplication(Student student, String opportunityId,
            String appliedOn, String notes)
            throws InvalidInputException, DataStorageException {
        LocalDate day;
        try {
            day = LocalDate.parse(appliedOn.trim());
        } catch (DateTimeParseException e) {
            throw new InvalidInputException("'" + appliedOn.trim() + "' is not a date. "
                    + "Write it as year-month-day, like 2026-12-22.");
        }
        return recordApplication(student, opportunityId, day, notes);
    }

    public List<Application> findApplications(Student student)
            throws InvalidInputException, DataStorageException {
        requireStudent(student);
        List<Application> own = new ArrayList<>();
        for (Application each : applications.findAll()) {
            if (student.getId().equals(each.getStudentId())) {
                checkNotDamaged(each);
                own.add(each);
            }
        }
        return own;
    }

    /** The student's record for one listing or its joined copy, or null. */
    public Application findApplicationFor(Student student, String opportunityId)
            throws InvalidInputException, DataStorageException {
        List<Application> own = findApplications(student);
        for (Application each : own) {
            if (each.getOpportunityId().equals(opportunityId)) {
                return each;
            }
        }
        List<Opportunity> all = opportunities.findAll();
        for (Application each : own) {
            if (areJoined(each.getOpportunityId(), opportunityId, all)) {
                return each;
            }
        }
        return null;
    }

    /** The normal next step, for example from Applied to Interview. */
    public Application changeStatus(Student student, String applicationId,
            ApplicationStatus next) throws InvalidInputException, DataStorageException {
        Application application = getOwnApplication(student, applicationId);
        application.changeStatus(next, LocalDate.now());
        applications.save(application);
        return application;
    }

    /** Any other status, to repair a mistake. The screen asks first. */
    public Application correctStatus(Student student, String applicationId,
            ApplicationStatus right) throws InvalidInputException, DataStorageException {
        Application application = getOwnApplication(student, applicationId);
        application.correctStatus(right, LocalDate.now());
        applications.save(application);
        return application;
    }

    public Application editNotes(Student student, String applicationId, String notes)
            throws InvalidInputException, DataStorageException {
        Application application = getOwnApplication(student, applicationId);
        checkNotes(notes);
        application.setNotes(notes);
        applications.save(application);
        return application;
    }

    public void removeApplication(Student student, String applicationId)
            throws InvalidInputException, DataStorageException {
        applications.delete(getOwnApplication(student, applicationId).getId());
    }

    /**
     * Searches only among this student's own records. Somebody else's ID
     * gives the same answer as an ID that does not exist.
     */
    private Application getOwnApplication(Student student, String applicationId)
            throws InvalidInputException, DataStorageException {
        for (Application each : findApplications(student)) {
            if (each.getId().equals(applicationId)) {
                return each;
            }
        }
        throw new InvalidInputException("This application is not in your records.");
    }

    // ---------- Records together with their listings ----------

    /**
     * The saved list for the window: first what is still open, by the
     * nearest deadline. What is over, hidden or gone stands at the end.
     */
    public List<ActivityRecord> findSavedRecords(Student student)
            throws InvalidInputException, DataStorageException {
        List<Opportunity> all = opportunities.findAll();
        List<ActivityRecord> sorted = new ArrayList<>();
        for (SavedOpportunity each : findSaved(student)) {
            ActivityRecord record =
                    new ActivityRecord(each, findMain(each.getOpportunityId(), all));
            int place = 0;
            while (place < sorted.size() && !comesBefore(record, sorted.get(place))) {
                place++;
            }
            sorted.add(place, record);
        }
        return sorted;
    }

    private boolean comesBefore(ActivityRecord one, ActivityRecord other) {
        if (isOpen(one) != isOpen(other)) {
            return isOpen(one);
        }
        LocalDate first = (one.getListing() == null) ? null : one.getListing().getDeadline();
        LocalDate second = (other.getListing() == null) ? null
                : other.getListing().getDeadline();
        if (first == null) {
            return false;   // an unknown deadline is never called near
        }
        return second == null || first.isBefore(second);
    }

    private boolean isOpen(ActivityRecord record) {
        Opportunity listing = record.getListing();
        return listing != null && !listing.isHidden() && !listing.isExpired();
    }

    /** All applications, the newest first. The checklists are not in them. */
    public List<ActivityRecord> findApplicationRecords(Student student)
            throws InvalidInputException, DataStorageException {
        List<Opportunity> all = opportunities.findAll();
        List<ActivityRecord> sorted = new ArrayList<>();
        for (Application each : findApplications(student)) {
            int place = 0;
            while (place < sorted.size() && !each.getAppliedOn().isAfter(
                    sorted.get(place).getApplication().getAppliedOn())) {
                place++;
            }
            sorted.add(place, new ActivityRecord(each, findMain(each.getOpportunityId(), all)));
        }
        return sorted;
    }

    /**
     * Adds the saved items, and so the checklists, to applications. This is
     * separate, because applications must be readable even if the file with
     * the saved items is damaged.
     */
    public void addChecklists(Student student, List<ActivityRecord> records)
            throws InvalidInputException, DataStorageException {
        List<Opportunity> all = opportunities.findAll();
        List<SavedOpportunity> own = findSaved(student);
        for (ActivityRecord record : records) {
            SavedOpportunity exact = findExact(record.getOpportunityId(), own);
            record.setSaved((exact != null) ? exact
                    : findJoined(record.getOpportunityId(), own, all));
        }
    }

    // ---------- Listings behind the records ----------

    /**
     * Finds the listings for several IDs and reads the file only once. The
     * answer has the same length and order as the question. A listing that
     * no longer exists is null, so the record that points to it still works.
     * For a joined copy, the main listing is returned. The record of the
     * student keeps its own ID, so nothing changes when they are separated.
     */
    public List<Opportunity> findListings(List<String> opportunityIds)
            throws DataStorageException {
        List<Opportunity> all = opportunities.findAll();
        List<Opportunity> found = new ArrayList<>();
        for (String id : opportunityIds) {
            found.add(findMain(id, all));
        }
        return found;
    }

    /** Active listings for the profile that are not saved or applied for yet. */
    public List<Opportunity> findNewMatches(Student student)
            throws InvalidInputException, DataStorageException {
        List<String> recorded = new ArrayList<>();
        for (SavedOpportunity each : findSaved(student)) {
            recorded.add(each.getOpportunityId());
        }
        for (Application each : findApplications(student)) {
            recorded.add(each.getOpportunityId());
        }
        List<String> known = idsOf(findListings(recorded));
        List<Opportunity> found = new ArrayList<>();
        for (Opportunity each : new SearchService(opportunities).findMatching(student)) {
            if (!known.contains(each.getId())) {
                found.add(each);
            }
        }
        return found;
    }

    /** Leaves out null, which stands for a listing that is gone. */
    public List<String> idsOf(List<Opportunity> listings) {
        List<String> ids = new ArrayList<>();
        for (Opportunity each : listings) {
            if (each != null) {
                ids.add(each.getId());
            }
        }
        return ids;
    }

    /** The listing that is shown for this ID, or null if there is none. */
    private Opportunity findMain(String id, List<Opportunity> all) {
        for (Opportunity listing : all) {
            if (listing.getId().equals(id)) {
                return DuplicateDetector.findMain(listing, all);
            }
        }
        return null;
    }

    private boolean areJoined(String oneId, String otherId, List<Opportunity> all) {
        Opportunity one = findMain(oneId, all);
        return one != null && one == findMain(otherId, all);
    }

    private Opportunity requireListing(String opportunityId)
            throws InvalidInputException, DataStorageException {
        Opportunity listing = (opportunityId == null)
                ? null : findMain(opportunityId, opportunities.findAll());
        if (listing == null) {
            throw new InvalidInputException("This listing is no longer available.");
        }
        return listing;
    }

    // ---------- Checks ----------

    private void requireStudent(Student student) throws InvalidInputException {
        if (student == null) {
            throw new InvalidInputException("Please log in as a student first.");
        }
    }

    /** A record edited by hand may miss a part. Report it; do not crash. */
    private void checkNotDamaged(SavedOpportunity saved) throws DataStorageException {
        try {
            saved.getSavedOn();
            for (RequiredDocument each : saved.getDocuments()) {
                each.getName().trim();
            }
        } catch (RuntimeException e) {
            throw damaged("saved", saved.getId(), e);
        }
        if (saved.getOpportunityId() == null) {
            throw damaged("saved", saved.getId(), null);
        }
    }

    /** Overloaded: the same check for an application. */
    private void checkNotDamaged(Application application) throws DataStorageException {
        try {
            application.getAppliedOn();
            application.getUpdatedOn();
        } catch (RuntimeException e) {
            throw damaged("application", application.getId(), e);
        }
        if (application.getOpportunityId() == null || application.getStatus() == null
                || application.getNotes() == null) {
            throw damaged("application", application.getId(), null);
        }
    }

    private void checkDocumentName(String name) throws InvalidInputException {
        if (name.trim().length() > MAX_DOCUMENT_NAME) {
            throw new InvalidInputException("A document name is too long (maximum "
                    + MAX_DOCUMENT_NAME + " characters).");
        }
    }

    private void checkNotes(String notes) throws InvalidInputException {
        if (notes != null && notes.length() > MAX_NOTES_LENGTH) {
            throw new InvalidInputException("The notes are too long (maximum "
                    + MAX_NOTES_LENGTH + " characters).");
        }
    }

    private DataStorageException damaged(String kind, String id, Exception cause) {
        return new DataStorageException("Your " + kind + " record '" + id
                + "' is damaged. The file was left unchanged.", cause);
    }
}
