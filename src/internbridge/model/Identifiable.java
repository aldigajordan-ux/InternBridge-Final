package internbridge.model;

/**
 * A promise made by every object that can be stored: "I have an ID".
 *
 * JsonRepository needs only this one method to find, replace or delete
 * an object, so the same repository class can store any Identifiable type.
 */
public interface Identifiable {
    String getId();
}
