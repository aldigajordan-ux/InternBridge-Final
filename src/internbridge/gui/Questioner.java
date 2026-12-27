package internbridge.gui;

/**
 * Asks the person before something is lost. The real window shows a small
 * dialog. The tests use their own class, which answers at once.
 */
public interface Questioner {
    boolean isSure(String question);

    /**
     * For another kind of question, with its own word on the button. This is
     * a "default" method: an interface may give a simple answer itself, and
     * a class overrides it only if it knows a better one.
     */
    default boolean confirms(String question, String yes) {
        return isSure(question);
    }
}
