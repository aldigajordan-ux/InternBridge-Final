package internbridge.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * "This student saved that opportunity on this day."
 *
 * It belongs to one student and points to one opportunity by ID. It does
 * not copy the opportunity, so a corrected deadline is seen at once.
 * It also holds this student's own checklist of documents to prepare.
 */
public class SavedOpportunity implements Identifiable {
    private String id;
    private String studentId;
    private String opportunityId;
    private String savedOn;
    private ArrayList<RequiredDocument> documents = new ArrayList<>();

    /** Used only by Gson. */
    private SavedOpportunity() {
    }

    public SavedOpportunity(String studentId, String opportunityId, LocalDate savedOn) {
        this.id = makeId(studentId, opportunityId);
        this.studentId = studentId;
        this.opportunityId = opportunityId;
        this.savedOn = savedOn.toString();
    }

    /**
     * The ID is built from both parts. The same student saving the same
     * opportunity twice gives the same ID, so there is never a second copy.
     */
    public static String makeId(String studentId, String opportunityId) {
        return studentId + "_" + opportunityId;
    }

    // ---------- Documents to prepare ----------

    /** Adds one document as "not ready", unless it is already in the list. */
    public void addDocument(String name) {
        if (name == null || name.isBlank() || findDocument(name) != null) {
            return;
        }
        documents.add(new RequiredDocument(name.trim()));
    }

    /** Ready becomes needed, and needed becomes ready. False if not found. */
    public boolean switchDocument(String name) {
        RequiredDocument document = findDocument(name);
        if (document == null) {
            return false;
        }
        document.setReady(!document.isReady());
        return true;
    }

    /**
     * Gives a document another name. Ready stays ready. False if there is no
     * such document, or if another one already has the new name.
     */
    public boolean renameDocument(String name, String newName) {
        RequiredDocument document = findDocument(name);
        RequiredDocument same = findDocument(newName);
        if (document == null || (same != null && same != document)) {
            return false;
        }
        document.setName(newName.trim());
        return true;
    }

    public int countReady() {
        int ready = 0;
        for (RequiredDocument each : documents) {
            if (each.isReady()) {
                ready++;
            }
        }
        return ready;
    }

    public boolean removeDocument(String name) {
        return documents.remove(findDocument(name));
    }

    private RequiredDocument findDocument(String name) {
        for (RequiredDocument each : documents) {
            if (name != null && each.getName().equalsIgnoreCase(name.trim())) {
                return each;
            }
        }
        return null;
    }

    /** A copy, so other classes cannot change our list by accident. */
    public List<RequiredDocument> getDocuments() {
        return new ArrayList<>(documents);
    }

    @Override
    public String getId() {
        return id;
    }

    public String getStudentId() {
        return studentId;
    }

    public String getOpportunityId() {
        return opportunityId;
    }

    public LocalDate getSavedOn() {
        return LocalDate.parse(savedOn);
    }
}
