package internbridge.source;

import com.google.gson.JsonObject;
import internbridge.exception.SourceUnavailableException;
import internbridge.model.RawAnnouncement;
import java.util.ArrayList;
import java.util.List;

/**
 * Route A: new and edited posts of channels that agreed to work with us.
 *
 * Two permissions are needed. The channel must add our bot, and we must have
 * the channel in our list. Anybody can add a bot to a channel, so without
 * our own list a stranger could fill InternBridge with advertisements.
 */
public class PartnerChannelSource extends TelegramBotSource {
    public static final String NAME = "Telegram channels";

    private final TelegramSettings settings;
    private final List<String> refused = new ArrayList<>();

    public PartnerChannelSource(TelegramSettings settings) {
        super(settings.getChannelToken());
        this.settings = settings;
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    protected String[] getWantedKinds() {
        String[] kinds = {"channel_post", "edited_channel_post"};
        return kinds;
    }

    /** An edited post has the same numbers, so it updates its listing. */
    @Override
    protected RawAnnouncement read(JsonObject update) {
        JsonObject post = update.has("channel_post") ? update.getAsJsonObject("channel_post")
                : update.getAsJsonObject("edited_channel_post");
        if (post == null) {
            return null;
        }
        JsonObject channel = post.getAsJsonObject("chat");
        long channelId = channel.get("id").getAsLong();
        long messageId = post.get("message_id").getAsLong();
        if (!settings.isApproved(channelId, stringOf(channel, "username"))) {
            String name = nameOf(channel) + ", number " + channelId;
            if (!refused.contains(name)) {
                refused.add(name);
            }
            return null;
        }
        boolean isEmpty = textOf(post).isBlank();
        if (isEmpty && (!hasPictureOrFile(post) || post.has("media_group_id"))) {
            return null;   // a service message, or one more picture of an album
        }
        RawAnnouncement announcement =
                makeAnnouncement(channelId + "/" + messageId, post, post.get("date"));
        announcement.setPublisher(nameOf(channel) + ", Telegram");
        announcement.setLink(linkOf(channel, messageId));
        return announcement;
    }

    /** Posts of unknown channels are not stored, but we say so. */
    @Override
    protected FetchResult parse(String answer, String bookmark)
            throws SourceUnavailableException {
        refused.clear();
        FetchResult result = super.parse(answer, bookmark);
        for (String name : refused) {
            result.addNotice("Posts were not collected from " + name
                    + ". This channel is not in telegram-channels.txt.");
        }
        return result;
    }
}
