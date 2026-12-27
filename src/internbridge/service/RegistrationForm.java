package internbridge.service;

/**
 * What a student typed into the registration form, before it was checked.
 * Everything is text here, also the year. AccountService checks it.
 */
public class RegistrationForm {
    // One place for each field. ordinal() is the position in the enum.
    private final String[] texts = new String[RegistrationField.values().length];
    private boolean graduate;

    public void set(RegistrationField field, String text) {
        texts[field.ordinal()] = text;
    }

    /** Never null: an empty box is an empty text. */
    public String get(RegistrationField field) {
        String text = texts[field.ordinal()];
        return (text == null) ? "" : text;
    }

    public boolean isGraduate() {
        return graduate;
    }

    public void setGraduate(boolean graduate) {
        this.graduate = graduate;
    }
}
