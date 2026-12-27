package internbridge.source;

import com.google.gson.JsonObject;
import internbridge.exception.SourceUnavailableException;
import internbridge.model.RawAnnouncement;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

/**
 * Route B: posts that students forward to our second bot.
 *
 * We remember where a post came from, but never who forwarded it. The number
 * of the student's chat is used only to answer and to count, and it is not
 * stored. One person can fill our list with rubbish, so there is a limit for
 * each collection, and an administrator can block a channel.
 */
public class StudentInboxSource extends TelegramBotSource {
    public static final String NAME = "Telegram inbox";

    private static final int MOST_PER_PERSON = 10;

    /** What we want to answer to one person. It exists only during a run. */
    private static class Answer {
        private final long chatId;
        private int acceptedInRun = 0;    // stays until the run is over
        private int received = 0;         // these three are for one batch
        private int tooMany = 0;
        private int blocked = 0;
        private boolean needsHelp = false;

        private Answer(long chatId) {
            this.chatId = chatId;
        }

        private void startBatch() {
            received = 0;
            tooMany = 0;
            blocked = 0;
            needsHelp = false;
        }

        private String makeText() {
            String text = "";
            if (received > 0) {
                text += "Received: " + received + ". Thank you! InternBridge reads the "
                        + "announcement and shows the facts and the original link, unless "
                        + "somebody must check it first. ";
            }
            if (tooMany > 0) {
                text += "Not accepted: " + tooMany + ", because one person can send "
                        + MOST_PER_PERSON + " posts for each collection. Please forward "
                        + "them again later. ";
            }
            if (blocked > 0) {
                text += "Not accepted: " + blocked + ", because we do not take posts from "
                        + "that channel. ";
            }
            if (text.isEmpty() && needsHelp) {
                text = "Welcome to InternBridge. Please forward an internship, job or "
                        + "scholarship post to me. I can read only forwarded text.";
            }
            return text.trim();
        }
    }

    private final List<Answer> answers = new ArrayList<>();
    private final List<String> blockedChannels;
    private int notDelivered = 0;

    public StudentInboxSource(TelegramSettings settings) {
        this(settings, new ArrayList<>());
    }

    /** Overloaded: with the numbers of the channels that are blocked. */
    public StudentInboxSource(TelegramSettings settings, List<String> blockedChannels) {
        super(settings.getInboxToken());
        this.blockedChannels = blockedChannels;
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    protected String[] getWantedKinds() {
        String[] kinds = {"message"};
        return kinds;
    }

    @Override
    protected RawAnnouncement read(JsonObject update) {
        JsonObject message = update.getAsJsonObject("message");
        if (message == null
                || !"private".equals(stringOf(message.getAsJsonObject("chat"), "type"))) {
            return null;   // we do not read groups
        }
        Answer answer = answerFor(message.getAsJsonObject("chat").get("id").getAsLong());
        RawAnnouncement announcement = readForwarded(message);
        if (announcement == null) {
            if (!message.has("media_group_id")) {
                answer.needsHelp = true;   // /start, a typed question, a sticker ...
            }
            return null;
        }
        if (isBlocked(message)) {
            answer.blocked++;
            return null;
        }
        if (answer.acceptedInRun == MOST_PER_PERSON) {
            answer.tooMany++;
            return null;
        }
        answer.acceptedInRun++;
        answer.received++;
        return announcement;
    }

    private boolean isBlocked(JsonObject message) {
        JsonObject origin = message.getAsJsonObject("forward_origin");
        return "channel".equals(stringOf(origin, "type"))
                && blockedChannels.contains(stringOf(origin.getAsJsonObject("chat"), "id"));
    }

    /**
     * Ten students can forward the same post. Its channel and number are the
     * same each time, so it is stored once. A post from a person has no such
     * number. Then a fingerprint of the text does the same job.
     */
    private RawAnnouncement readForwarded(JsonObject message) {
        JsonObject origin = message.getAsJsonObject("forward_origin");
        if (origin == null) {
            return null;
        }
        boolean isEmpty = textOf(message).isBlank();
        RawAnnouncement announcement;
        if ("channel".equals(stringOf(origin, "type"))) {
            if (isEmpty && (!hasPictureOrFile(message) || message.has("media_group_id"))) {
                return null;
            }
            JsonObject channel = origin.getAsJsonObject("chat");
            long messageId = origin.get("message_id").getAsLong();
            announcement = makeAnnouncement(channel.get("id").getAsLong() + "/" + messageId,
                    message, origin.get("date"));
            announcement.setLink(linkOf(channel, messageId));
            announcement.setPublisher("Forwarded by a student from " + nameOf(channel)
                    + ", Telegram");
        } else {
            if (isEmpty) {
                return null;
            }
            announcement = makeAnnouncement("text-" + fingerprint(textOf(message)),
                    message, origin.get("date"));
            announcement.setPublisher("Forwarded by a student, Telegram");
        }
        announcement.setFactsOnly(true);
        return announcement;
    }

    /** The same text always gives the same 24 signs. */
    private String fingerprint(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(withoutExtraSpaces(text).getBytes(StandardCharsets.UTF_8));
            String signs = "";
            for (int i = 0; i < 12; i++) {
                signs += String.format("%02x", hash[i]);
            }
            return signs;
        } catch (NoSuchAlgorithmException e) {
            // Every Java installation has this algorithm.
            throw new IllegalStateException("SHA-256 is not available.", e);
        }
    }

    private String withoutExtraSpaces(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    // ---------- Answers ----------

    private Answer answerFor(long chatId) {
        for (Answer each : answers) {
            if (each.chatId == chatId) {
                return each;
            }
        }
        Answer answer = new Answer(chatId);
        answers.add(answer);
        return answer;
    }

    /** A batch that could not be stored must not be answered later. */
    @Override
    protected FetchResult parse(String answer, String bookmark)
            throws SourceUnavailableException {
        for (Answer each : answers) {
            each.startBatch();
        }
        FetchResult result = super.parse(answer, bookmark);
        int notAccepted = 0;
        for (Answer each : answers) {
            notAccepted += each.tooMany + each.blocked;
        }
        if (notAccepted > 0) {
            result.addNotice(notAccepted + " forwarded post(s) were not accepted, because one "
                    + "person sent too many or the channel is blocked.");
        }
        if (notDelivered > 0) {
            result.addNotice(notDelivered + " answer(s) could not be sent. "
                    + "The announcements themselves are safe.");
            notDelivered = 0;
        }
        return result;
    }

    /** "Received" is only true after storing, so it is sent only here. */
    @Override
    public void onSaved(List<RawAnnouncement> saved) throws SourceUnavailableException {
        super.onSaved(saved);
        for (Answer each : answers) {
            String text = each.makeText();
            each.startBatch();
            if (text.isEmpty()) {
                continue;
            }
            try {
                download(address("sendMessage") + "?chat_id=" + each.chatId
                        + "&text=" + encode(text));
            } catch (SourceUnavailableException e) {
                notDelivered++;   // for example, the student blocked the bot
            }
        }
    }
}
