package internbridge.gui;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.ModerationAction;
import internbridge.model.ModerationRecord;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.model.User;
import internbridge.service.ModerationService;

/**
 * One decision that an administrator can take now: the words on the button,
 * what will happen, and which method of ModerationService does it.
 *
 * The rules are in the service. It checks everything again, so a decision
 * that is not possible any more is refused there.
 */
class Decision {
    private final ModerationAction action;
    private final boolean aboutPost;   // an announcement, not one listing
    private final String targetId;
    private String mainId;             // only for joining
    private final String button;
    private final String explanation;
    private final String done;
    private String question;           // asked in a small window, or null

    private Decision(ModerationAction action, boolean aboutPost, String targetId,
            String button, String explanation, String done) {
        this.action = action;
        this.aboutPost = aboutPost;
        this.targetId = targetId;
        this.button = button;
        this.explanation = explanation;
        this.done = done;
    }

    // ---------- About one listing ----------

    static Decision hide(Opportunity listing) {
        Decision hide = new Decision(ModerationAction.HIDE, false, listing.getId(),
                listing.isHeld() ? "Keep it hidden" : "Hide this listing",
                "Students will not find it any more. Those who saved it or applied see your "
                + "reason. Nothing is deleted, and you can restore it at any time.",
                "It is hidden. You can restore it at any time.");
        hide.question = "Hide '" + listing.getTitle() + "' from all students?";
        return hide;
    }

    static Decision restore(Opportunity listing) {
        return new Decision(ModerationAction.RESTORE, false, listing.getId(),
                "Restore this listing", "Students can find it again. Those who saved it get a "
                + "notification.", "It is restored. Students can find it again.");
    }

    static Decision join(Opportunity copy, Opportunity main) {
        Decision join = new Decision(ModerationAction.JOIN, false, copy.getId(),
                "Join it to '" + main.getTitle() + "'",
                "Students will see only '" + main + "'. '" + copy + "' stays stored with all "
                + "its details, and you can separate them again.",
                "They are joined. You can separate them again.");
        join.mainId = main.getId();
        join.question = "Join '" + copy + "'\nto '" + main + "'?";
        return join;
    }

    static Decision separate(Opportunity copy) {
        return new Decision(ModerationAction.SEPARATE, false, copy.getId(),
                "Separate them", "Both listings are shown again, exactly as before.",
                "They are separated. Both are shown again.");
    }

    // ---------- About an announcement ----------

    static Decision approve(RawAnnouncement post) {
        return new Decision(ModerationAction.APPROVE, true, post.getId(), "It looks fine",
                "The note \"nobody has checked these details\" disappears. A listing that the "
                + "program held back is shown. One that an administrator has hidden stays "
                + "hidden.", "Done. The decision is in the history.");
    }

    static Decision hideAll(RawAnnouncement post) {
        Decision hide = new Decision(ModerationAction.HIDE, true, post.getId(),
                "Hide what was made from it", "Every listing from this announcement is hidden. "
                + "Students who saved one see your reason. Nothing is deleted.",
                "Done. The decision is in the history.");
        hide.question = "Hide every listing that was made from this announcement?";
        return hide;
    }

    static Decision dismiss(RawAnnouncement post) {
        Decision dismiss = new Decision(ModerationAction.DISMISS, true, post.getId(),
                "It is not an opportunity", "For a greeting or an advert. If a listing was made "
                + "from it, the listing is hidden. Nothing is deleted.",
                "Done. The decision is in the history.");
        dismiss.question = "Say that this announcement is not an opportunity?";
        return dismiss;
    }

    static Decision tryAgain(RawAnnouncement post) {
        return new Decision(ModerationAction.TRY_AGAIN, true, post.getId(), "Process it again",
                "The program reads the original text once more, for example after it was "
                + "improved.", "It was processed again. The new result: ");
    }

    static Decision block(RawAnnouncement post) {
        Decision block = new Decision(ModerationAction.BLOCK_CHANNEL, true, post.getId(),
                "Block this channel", "New posts that students forward from '"
                + post.getShownSource() + "' are not accepted any more. Older ones stay, and "
                + "you can allow the channel again on the page Sources.",
                "The channel is blocked for new posts. Please decide about this one too.");
        block.question = "Accept no more posts from '" + post.getShownSource() + "'?";
        return block;
    }

    static Decision unblock(ModerationRecord block) {
        return new Decision(ModerationAction.UNBLOCK_CHANNEL, false, block.getTargetId(),
                "Allow '" + block.getTargetTitle() + "' again",
                "Posts that students forward from this channel are accepted again.",
                "Posts from this channel are accepted again.");
    }

    // ---------- Doing it ----------

    /** Runs in the background. Returns what to tell the administrator. */
    String apply(ModerationService moderation, User administrator, String reason)
            throws InvalidInputException, DataStorageException {
        switch (action) {
            case HIDE:
                if (aboutPost) {
                    moderation.hideAll(administrator, targetId, reason);
                } else {
                    moderation.hide(administrator, targetId, reason);
                }
                return done;
            case RESTORE:
                moderation.restore(administrator, targetId, reason);
                return done;
            case APPROVE:
                moderation.approve(administrator, targetId, reason);
                return done;
            case DISMISS:
                moderation.dismiss(administrator, targetId, reason);
                return done;
            case TRY_AGAIN:
                return done + moderation.tryAgain(administrator, targetId, reason)
                        .getStatus().getLabel() + ".";
            case JOIN:
                moderation.join(administrator, targetId, mainId, reason);
                return done;
            case SEPARATE:
                moderation.separate(administrator, targetId, reason);
                return done;
            case BLOCK_CHANNEL:
                moderation.blockChannel(administrator, targetId, reason);
                return done;
            default:
                moderation.unblockChannel(administrator, targetId, reason);
                return done;
        }
    }

    /** Two decisions with the same key are the same one, drawn again. */
    String getKey() {
        return action + " " + targetId + " " + mainId;
    }

    boolean isDangerous() {
        return question != null;
    }

    String getButton() {
        return button;
    }

    String getExplanation() {
        return explanation;
    }

    String getQuestion() {
        return question;
    }
}
