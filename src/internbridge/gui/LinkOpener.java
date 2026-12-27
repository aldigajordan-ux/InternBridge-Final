package internbridge.gui;

import internbridge.model.Opportunity;
import internbridge.model.SourceReference;
import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

/**
 * Opens a link in the browser of the computer. Links come from the
 * internet, so only web pages and email addresses are allowed. Anything
 * else could start a program or open a file.
 */
public class LinkOpener {
    private LinkOpener() {
    }

    public static boolean isWebPage(String link) {
        return link != null && link.matches("(?i)https?://[^\\s/]+.*");
    }

    public static boolean isEmail(String link) {
        return link != null && link.matches("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+");
    }

    /** The first web page among the sources, or null. */
    public static String originalLink(Opportunity listing) {
        for (SourceReference source : listing.getSources()) {
            if (isWebPage(source.getLink())) {
                return source.getLink();
            }
        }
        return null;
    }

    /** Returns null when it worked, or what the person can do instead. */
    public static String open(String link) {
        String instead = "It could not be opened here. Please copy the address: " + link;
        try {
            if (!Desktop.isDesktopSupported()) {
                return instead;
            }
            if (isWebPage(link)) {
                Desktop.getDesktop().browse(new URI(link));
            } else if (isEmail(link)) {
                Desktop.getDesktop().mail(new URI("mailto:" + link));
            } else {
                return "This is not a web address. Please read it carefully: " + link;
            }
            return null;
        } catch (IOException | URISyntaxException | UnsupportedOperationException e) {
            return instead;
        }
    }
}
