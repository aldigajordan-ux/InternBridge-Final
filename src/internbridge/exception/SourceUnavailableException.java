package internbridge.exception;

/**
 * A source could not be read: no internet, an error page, or an answer that
 * we do not understand.
 *
 * It is important that this is an exception and not an empty list. An empty
 * list means "there is nothing new", which is a completely different thing.
 */
public class SourceUnavailableException extends Exception {
    public SourceUnavailableException(String message) {
        super(message);
    }

    public SourceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
