package internbridge.gui;

import java.awt.Component;
import java.awt.Container;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

/**
 * Drawing a list again makes new buttons, and a removed button loses the
 * keyboard. So we remember its name and look for the new one with this name.
 */
class FocusFinder {
    private FocusFinder() {
        // Only static methods.
    }

    /** null if the person works somewhere else. */
    static String nameOfFocused(Container... areas) {
        Component now = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        for (Container area : areas) {
            if (now != null && SwingUtilities.isDescendingFrom(now, area)) {
                String name = now.getAccessibleContext().getAccessibleName();
                return (name == null) ? "" : name;
            }
        }
        return null;
    }

    /**
     * If the part with the keyboard was removed, no part may have it any more,
     * and then the Tab key does nothing. So this part takes it.
     */
    static void rescue(Component part) {
        if (KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() == null
                && part != null) {
            part.requestFocusInWindow();
        }
    }

    /** Scrolls until the part and the space below it can be seen. */
    static void show(JComponent part, int below) {
        part.scrollRectToVisible(new Rectangle(0, 0, part.getWidth(),
                part.getPreferredSize().height + below));
    }

    /** The button, text box or list with this name, or null. */
    static Component findNamed(Container from, String name) {
        for (Component each : from.getComponents()) {
            boolean usable = each instanceof AbstractButton || each instanceof JTextComponent
                    || each instanceof JComboBox;
            if (usable && name.equals(each.getAccessibleContext().getAccessibleName())) {
                return each;
            }
            Component inside = (each instanceof Container)
                    ? findNamed((Container) each, name) : null;
            if (inside != null) {
                return inside;
            }
        }
        return null;
    }
}
