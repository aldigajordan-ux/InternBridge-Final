package internbridge.storage;

import internbridge.exception.DataStorageException;
import internbridge.model.Identifiable;
import java.util.List;

/**
 * What the rest of the program may do with stored objects.
 *
 * T is the type being stored. A Repository of Student can only hold
 * students, and the compiler checks this. Other classes use this interface
 * and never mention JSON, so the storage can change without changing them.
 */
public interface Repository<T extends Identifiable> {

    /** Adds the item, or replaces the stored item that has the same ID. */
    void save(T item) throws DataStorageException;

    /** Saves many items with a single write to the file. */
    void saveAll(List<T> items) throws DataStorageException;

    /** Returns the item with this ID, or null if there is none. */
    T findById(String id) throws DataStorageException;

    /** Returns every stored item, or an empty list. */
    List<T> findAll() throws DataStorageException;

    /** Returns true if something was deleted. */
    boolean delete(String id) throws DataStorageException;
}
