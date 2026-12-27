package internbridge.exception;

/**
 * The person asked for something that is not allowed, such as moving an
 * application backwards. The message is written for the person to read,
 * and the program continues.
 */
public class InvalidInputException extends Exception {
    private static final long serialVersionUID = 1L;

    public InvalidInputException(String message) {
        super(message);
    }
}
