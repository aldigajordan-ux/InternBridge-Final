package internbridge.source;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The two bot tokens and the list of channels we may read.
 *
 * A token is like a password: whoever has it controls the bot. So it is
 * never written in the code, in a file of the project or in a message. The
 * program reads it from the settings of the computer. This class has no
 * getter that other packages can use, and no toString that shows it.
 */
public class TelegramSettings {
    public static final String CHANNEL_TOKEN_NAME = "INTERNBRIDGE_CHANNEL_BOT_TOKEN";
    public static final String INBOX_TOKEN_NAME = "INTERNBRIDGE_INBOX_BOT_TOKEN";

    private final String channelToken;
    private final String inboxToken;
    private final List<String> approvedChannels;

    public TelegramSettings(String channelToken, String inboxToken,
                            List<String> approvedChannels) {
        this.channelToken = clean(channelToken);
        this.inboxToken = clean(inboxToken);
        this.approvedChannels = new ArrayList<>(approvedChannels);
    }

    /** Reads the tokens from Windows, macOS or Linux, and the channels from a file. */
    public static TelegramSettings read(Path channelFile) throws IOException {
        List<String> channels = new ArrayList<>();
        if (Files.exists(channelFile)) {
            for (String line : Files.readAllLines(channelFile, StandardCharsets.UTF_8)) {
                String name = simpleName(line);
                if (!name.isEmpty() && !name.startsWith("#")) {
                    channels.add(name);
                }
            }
        }
        return new TelegramSettings(System.getenv(CHANNEL_TOKEN_NAME),
                System.getenv(INBOX_TOKEN_NAME), channels);
    }

    /** People often copy spaces or quotation marks with a token. */
    private static String clean(String token) {
        return (token == null) ? "" : token.replace("\"", "").trim();
    }

    /** "https://t.me/Example" and "@example" mean the same channel. */
    private static String simpleName(String text) {
        String name = text.replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT);
        String[] starts = {"https://", "http://", "t.me/", "@"};
        for (String start : starts) {
            if (name.startsWith(start)) {
                name = name.substring(start.length());
            }
        }
        return name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
    }

    /** Null when the bot can be used. Otherwise what has to be done. */
    public String getChannelProblem() {
        return problemOf(channelToken, CHANNEL_TOKEN_NAME);
    }

    public String getInboxProblem() {
        return problemOf(inboxToken, INBOX_TOKEN_NAME);
    }

    private String problemOf(String token, String name) {
        if (token.isEmpty()) {
            return "not set up (" + name + " is missing).";
        }
        // For example 123456789:AbCd... The text says only that it is wrong.
        if (!token.matches("[0-9]+:[A-Za-z0-9_-]{20,}")) {
            return "not used, because " + name + " does not look like a bot token.";
        }
        if (channelToken.equals(inboxToken)) {
            return "not used, because both tokens are the same. "
                    + "Each route needs its own bot.";
        }
        return null;
    }

    /** Only classes in this package can read the tokens. */
    String getChannelToken() {
        return channelToken;
    }

    String getInboxToken() {
        return inboxToken;
    }

    /** A channel is approved by its @name or by its number. */
    public boolean isApproved(long channelId, String username) {
        return approvedChannels.contains("" + channelId)
                || (username != null && approvedChannels.contains(simpleName(username)));
    }

    /** Names or numbers of channels. They are public and not secret. */
    public List<String> getApprovedChannels() {
        return new ArrayList<>(approvedChannels);
    }

    public int countApprovedChannels() {
        return approvedChannels.size();
    }
}
