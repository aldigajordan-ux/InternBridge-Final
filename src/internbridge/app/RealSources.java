package internbridge.app;

import internbridge.exception.DataStorageException;
import internbridge.model.ModerationRecord;
import internbridge.service.ModerationService;
import internbridge.source.OpenInternSource;
import internbridge.source.OpportunitySource;
import internbridge.source.PartnerChannelSource;
import internbridge.source.StudentInboxSource;
import internbridge.source.TelegramSettings;
import java.util.ArrayList;
import java.util.List;

/**
 * Manages the available opportunity sources based on the application's
 * current configuration. Enables or disables Telegram integrations according
 * to their settings while keeping the OpenIntern source available.
 *
 * Shared by both the console and desktop interfaces to maintain consistent
 * source configuration and protect sensitive bot credentials.
 */
public class RealSources {
    private final List<OpportunitySource> sources = new ArrayList<>();
    private final List<String> messages = new ArrayList<>();

    /** With telegramOn false, no Telegram source is even created. */
    public RealSources(TelegramSettings settings, boolean telegramOn,
            ModerationService moderation) {
        sources.add(new OpenInternSource());
        if (settings.getChannelProblem() == null && !telegramOn) {
            messages.add(PartnerChannelSource.NAME + ": not used. " + TelegramSwitch.REASON);
        } else if (settings.getChannelProblem() == null) {
            sources.add(new PartnerChannelSource(settings));
            messages.add(PartnerChannelSource.NAME + ": "
                    + settings.countApprovedChannels() + " approved channel(s).");
        } else {
            messages.add(PartnerChannelSource.NAME + ": " + settings.getChannelProblem());
        }
        if (settings.getInboxProblem() == null && !telegramOn) {
            messages.add(StudentInboxSource.NAME + ": not used. " + TelegramSwitch.REASON);
        } else if (settings.getInboxProblem() == null) {
            addInbox(settings, moderation);
        } else {
            messages.add(StudentInboxSource.NAME + ": " + settings.getInboxProblem());
        }
    }

    private void addInbox(TelegramSettings settings, ModerationService moderation) {
        try {
            List<String> blocked = new ArrayList<>();
            for (ModerationRecord block : moderation.findBlocks()) {
                blocked.add(block.getTargetId());
            }
            sources.add(new StudentInboxSource(settings, blocked));
        } catch (DataStorageException e) {
            // The other sources still work. The posts wait at Telegram.
            messages.add(StudentInboxSource.NAME + ": left out, because we do not "
                    + "know which channels are blocked. " + e.getMessage());
        }
    }

    public List<OpportunitySource> getSources() {
        return new ArrayList<>(sources);
    }

    /** What the console prints about the Telegram routes. */
    public List<String> getMessages() {
        return new ArrayList<>(messages);
    }
}
