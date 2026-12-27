package internbridge.source;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import internbridge.exception.SourceUnavailableException;
import internbridge.model.RawAnnouncement;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * What both Telegram routes have in common: asking for new messages,
 * confirming them, and reading the parts of a message.
 *
 * How Telegram delivers: messages for a bot wait in a queue, for at most 24
 * hours. Every message has a growing "update number". When we ask for the
 * messages from number 8 on, Telegram deletes everything before 8. So we
 * must not ask like that before the earlier ones are safely stored.
 */
public abstract class TelegramBotSource extends HttpSource {
    private static final String SERVER = "https://api.telegram.org";
    private static final int HOURS_KEPT = 24;

    private final String token;
    private long nextNumber = 0;       // 0: ask for everything not confirmed
    private long waitingNumber = 0;    // becomes nextNumber after storing

    protected TelegramBotSource(String token) {
        this.token = token;
    }

    /** The kinds of messages this route wants, as Telegram calls them. */
    protected abstract String[] getWantedKinds();

    /**
     * Reads one update. Null means that it is not an announcement, for
     * example when a channel only changed its picture.
     */
    protected abstract RawAnnouncement read(JsonObject update);

    // ---------- Asking and confirming ----------

    /**
     * A new run always starts without a number and gets everything that was
     * not confirmed. So it does not matter that Telegram may begin with new
     * random numbers after a quiet week, or that the last run was stopped.
     */
    @Override
    protected String buildUrl(String bookmark) {
        String kinds = "[\"" + String.join("\",\"", getWantedKinds()) + "\"]";
        String url = address("getUpdates") + "?limit=100&timeout=2&allowed_updates="
                + encode(kinds);
        return (nextNumber == 0) ? url : url + "&offset=" + nextNumber;
    }

    protected String address(String method) {
        return SERVER + "/bot" + token + "/" + method;
    }

    protected static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    @Override
    protected FetchResult parse(String answer, String bookmark)
            throws SourceUnavailableException {
        JsonObject root = JsonParser.parseString(answer).getAsJsonObject();
        if (!root.get("ok").getAsBoolean()) {
            throw new SourceUnavailableException(getName() + ": Telegram refused the request.");
        }
        JsonArray updates = root.getAsJsonArray("result");
        List<RawAnnouncement> announcements = new ArrayList<>();
        int unreadable = 0;
        String newBookmark = bookmark;
        for (JsonElement each : updates) {
            JsonObject update = each.getAsJsonObject();
            long number = update.get("update_id").getAsLong();
            if (number >= waitingNumber) {
                waitingNumber = number + 1;
                newBookmark = "update " + number;
            }
            try {
                RawAnnouncement announcement = read(update);
                if (announcement != null) {
                    announcements.add(announcement);
                }
            } catch (RuntimeException e) {
                unreadable++;   // one strange message must not stop the others
            }
        }
        if (unreadable > 0 && unreadable == updates.size()) {
            // Nothing can be read: perhaps Telegram changed its form. We do
            // not confirm, so the messages wait until the program is repaired.
            throw new SourceUnavailableException(getName()
                    + ": no message could be read, so none was confirmed.");
        }
        FetchResult result = new FetchResult(announcements, newBookmark);
        result.setUnreadable(unreadable);
        result.setHoursKept(HOURS_KEPT);
        // Asking once more is what confirms this batch.
        result.setHasMore(!updates.isEmpty());
        return result;
    }

    /** Only now may the next request confirm the messages. */
    @Override
    public void onSaved(List<RawAnnouncement> saved) throws SourceUnavailableException {
        nextNumber = waitingNumber;
    }

    @Override
    protected String explain(int code) {
        switch (code) {
            case 401:
            case 404:
                return "could not log in. Please check the token of this bot.";
            case 409:
                return "is already being read by another program, or has a webhook. "
                        + "Please run only one collection.";
            case 429:
                return "asked us to wait. Please try again in a few minutes.";
            default:
                return super.explain(code);
        }
    }

    // ---------- Parts of a message ----------

    /** Builds the announcement from one post of one chat. */
    protected RawAnnouncement makeAnnouncement(String originalId, JsonObject message,
                                               JsonElement time) {
        RawAnnouncement announcement = new RawAnnouncement(getName(), originalId,
                textOf(message), LocalDate.now());
        announcement.setPublishedOn(LocalDate.ofInstant(
                Instant.ofEpochSecond(time.getAsLong()), ZoneId.systemDefault()));
        addHiddenLinks(announcement, message);
        return announcement;
    }

    /** A post with a picture has a "caption" instead of a "text". */
    protected static String textOf(JsonObject message) {
        String text = stringOf(message, "text");
        String caption = stringOf(message, "caption");
        return (text != null) ? text : (caption == null) ? "" : caption;
    }

    protected static boolean hasPictureOrFile(JsonObject message) {
        return message.has("photo") || message.has("document") || message.has("video");
    }

    /** "Example Jobs (@examplejobs)", or only the title of a private channel. */
    protected static String nameOf(JsonObject chat) {
        String title = stringOf(chat, "title");
        String username = stringOf(chat, "username");
        String name = (title == null) ? "Unnamed channel" : title.replaceAll("\\s+", " ").trim();
        return (username == null) ? name : name + " (@" + username + ")";
    }

    /** Only a public channel has posts that everybody can open. */
    protected static String linkOf(JsonObject chat, long messageId) {
        String username = stringOf(chat, "username");
        return (username == null) ? null : "https://t.me/" + username + "/" + messageId;
    }

    /** Null when the part is missing. */
    protected static String stringOf(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return (value == null || value.isJsonNull()) ? null : value.getAsString();
    }

    /** Links behind words ("Apply here") and on buttons are not in the text. */
    private void addHiddenLinks(RawAnnouncement announcement, JsonObject message) {
        String[] lists = {"entities", "caption_entities"};
        for (String list : lists) {
            if (message.has(list)) {
                for (JsonElement entity : message.getAsJsonArray(list)) {
                    addLink(announcement, entity.getAsJsonObject());
                }
            }
        }
        if (message.has("reply_markup")
                && message.getAsJsonObject("reply_markup").has("inline_keyboard")) {
            for (JsonElement row : message.getAsJsonObject("reply_markup")
                    .getAsJsonArray("inline_keyboard")) {
                for (JsonElement button : row.getAsJsonArray()) {
                    addLink(announcement, button.getAsJsonObject());
                }
            }
        }
    }

    private void addLink(RawAnnouncement announcement, JsonObject holder) {
        String link = stringOf(holder, "url");
        if (link != null && !announcement.getExtraLinks().contains(link)) {
            announcement.addExtraLink(link);
        }
    }
}
