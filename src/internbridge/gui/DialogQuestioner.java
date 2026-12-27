package internbridge.gui;

import java.awt.Component;
import javax.swing.JOptionPane;

/** Asks with a small window in front of ours. */
class DialogQuestioner implements Questioner {
    private final Component window;

    DialogQuestioner(Component window) {
        this.window = window;
    }

    /** Closing the small window means "Go back", so nothing is lost. */
    @Override
    public boolean isSure(String question) {
        return confirms(question, "Continue without saving");
    }

    @Override
    public boolean confirms(String question, String yes) {
        String[] answers = {"Go back", yes};
        int answer = JOptionPane.showOptionDialog(window, question, "InternBridge",
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null,
                answers, answers[0]);
        return answer == 1;
    }
}
