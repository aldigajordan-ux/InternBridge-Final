package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.app.StartCheck;
import internbridge.exception.DataStorageException;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Starts InternBridge with a window. The console program (Main) is a second
 * way in, with the same services and the same data.
 *
 * Runnable is an interface with one method, run(). We give this object to
 * Swing, and Swing runs it in the event thread, where windows are made.
 */
public class GuiMain implements Runnable {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(new GuiMain());
    }

    @Override
    public void run() {
        styleDialogs();
        AppServices services = new AppServices(Path.of(""));
        StartCheck start = new StartCheck(services);
        try {
            if (!start.protectData(false)) {
                stop(String.join("\n", start.getWarnings()));
                return;
            }
            start.loadSamplesOnFirstStart();
        } catch (DataStorageException e) {
            stop("InternBridge had to stop: " + e.getMessage()
                    + "\nYour backups are in the folder 'backups'. To use one, start "
                    + "restore-backup.bat.");
            return;
        }
        for (String message : start.getMessages()) {
            System.out.println(message);
        }
        JFrame window = openWindow(services);
        if (!start.getNotes().isEmpty()) {
            JOptionPane.showMessageDialog(window, String.join("\n", start.getNotes()),
                    "InternBridge", start.getWarnings().isEmpty()
                    ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
        }
    }

    /** The small message windows belong to Swing. We only choose the style. */
    private void styleDialogs() {
        UIManager.put("OptionPane.messageFont", Theme.font(15, false));
        UIManager.put("OptionPane.buttonFont", Theme.font(15, true));
        UIManager.put("OptionPane.background", Color.WHITE);
        UIManager.put("Panel.background", Color.WHITE);
        UIManager.put("Button.background", Theme.PALE_GREEN);
        UIManager.put("Button.gradient", null);   // one flat color
        UIManager.put("Button.margin", new Insets(8, 24, 8, 24));
    }

    private void stop(String reason) {
        System.out.println(reason);
        JOptionPane.showMessageDialog(null, reason, "InternBridge",
                JOptionPane.ERROR_MESSAGE);
        System.exit(1);
    }

    private JFrame openWindow(AppServices services) {
        JFrame window = new JFrame("InternBridge");
        window.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);   // see Closer
        window.setIconImage(windowIcon());
        MainPanel content = new MainPanel(services);
        window.add(content);
        content.setQuestioner(new DialogQuestioner(window));
        window.addWindowListener(new Closer(content));
        // Never larger than the screen without the task bar.
        Rectangle free = GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getMaximumWindowBounds();
        window.setMinimumSize(new Dimension(Math.min(1000, free.width),
                Math.min(560, free.height)));
        window.setSize(Math.min(1280, free.width), Math.min(820, free.height));
        window.setLocationRelativeTo(null);   // in the middle
        window.setVisible(true);
        content.open(Place.WELCOME);   // now a box can get the focus
        return window;
    }

    /** Asks before typed text is lost. WindowAdapter works like MouseAdapter. */
    private static class Closer extends WindowAdapter {
        private final MainPanel content;

        Closer(MainPanel content) {
            this.content = content;
        }

        @Override
        public void windowClosing(WindowEvent e) {
            if (content.mayClose()) {
                System.exit(0);
            }
        }
    }

    private static Image windowIcon() {
        BufferedImage picture = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D pen = picture.createGraphics();
        pen.setColor(Theme.DARK_GREEN);
        pen.fillRect(0, 0, 64, 64);
        new LineIcon(LineIcon.Shape.LOGO, 52, Theme.YELLOW).paintIcon(null, pen, 6, 12);
        pen.dispose();
        return picture;
    }
}
