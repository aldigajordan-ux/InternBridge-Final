package internbridge.model;

/**
 * One line of a checklist, for example "CV - ready". It holds only the
 * name, never the file. It lives inside a SavedOpportunity and has no
 * meaning without it (composition), so it needs no ID of its own.
 */
public class RequiredDocument {
    private String name;
    private boolean ready = false;

    /** Used only by Gson. */
    private RequiredDocument() {
    }

    public RequiredDocument(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    void setName(String name) {   // only SavedOpportunity may change it
        this.name = name;
    }

    public boolean isReady() {
        return ready;
    }

    void setReady(boolean ready) {   // only SavedOpportunity may change it
        this.ready = ready;
    }
}
