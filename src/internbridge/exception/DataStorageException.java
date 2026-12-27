package internbridge.exception;

/**
 * A data file could not be read or written.
 *
 * It is a checked exception, so the compiler makes every caller decide
 * what to do. A storage problem can never be ignored by accident.
 */
public class DataStorageException extends Exception {
    private static final long serialVersionUID = 1L;

    public DataStorageException(String message) {
        super(message);
    }

    /** Keeps the original error as the cause, which helps when debugging. */
    public DataStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
