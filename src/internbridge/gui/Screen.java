package internbridge.gui;

import internbridge.app.AppServices;
import java.awt.BorderLayout;
import javax.swing.JPanel;

/**
 * What all screens have in common. A screen IS a JPanel, which is an empty
 * area of a window that can hold other components.
 *
 * The class is abstract, because there is no "just a screen". MainPanel
 * calls refresh() and clear() without knowing which screen it has. This is
 * the same idea as Menu in the console program.
 */
public abstract class Screen extends JPanel {
    protected final AppServices services;
    protected final Navigator navigator;
    private String message;   // shown once, for example after registering

    protected Screen(AppServices services, Navigator navigator) {
        super(new BorderLayout());
        this.services = services;
        this.navigator = navigator;
        setBackground(Theme.GROUND);
    }

    /** Called each time the screen is opened. It loads what it shows. */
    public abstract void refresh();

    /** Called at logout: the next person must not see what was typed. */
    public abstract void clear();

    public void setMessage(String message) {
        this.message = message;
    }

    /** The message for this visit, or null. After that it is forgotten. */
    protected String takeMessage() {
        String now = message;
        message = null;
        return now;
    }

    /**
     * What somebody typed here and did not store, for example "your notes in
     * My applications". null means nothing. MainPanel asks before it is lost.
     */
    public String getUnsaved() {
        return null;
    }

    /** Work that would stop if the window closed now, or null. */
    public String getRunningWork() {
        return null;
    }

    /** The welcome screen overrides this, because it fills the window. */
    public boolean hasSideBar() {
        return true;
    }
}
