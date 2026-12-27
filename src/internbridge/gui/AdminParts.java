package internbridge.gui;

import internbridge.app.DisplayText;
import internbridge.model.ModerationAction;
import internbridge.model.ModerationRecord;
import internbridge.model.Opportunity;
import internbridge.model.SourceReference;
import java.awt.BorderLayout;
import java.awt.Color;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import javax.swing.Box;
import javax.swing.JPanel;

/** Cards and words that several administrator pages use. */
class AdminParts {
    private AdminParts() {
        // Only static methods.
    }

    /** 26 December 2026, 18:15 */
    static String timeOf(LocalDateTime time) {
        return (time == null) ? "never" : time.format(
                DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH));
    }

    /** "Joined copy" is a word that only administrators see. */
    static String statusOf(Opportunity listing) {
        if (listing.isJoined()) {
            return "Joined copy";
        }
        return listing.isHeld() ? "Held back" : DisplayText.statusOf(listing);
    }

    static JPanel statusSign(Opportunity listing) {
        String status = statusOf(listing);
        if (status.equals("Active")) {
            return Theme.sign(status, Theme.PALE_GREEN, Theme.GREEN_HOVER);
        }
        if (listing.isJoined()) {
            return Theme.sign(status, Theme.PALE_GREY, Theme.INK);
        }
        return listing.isHidden() ? Theme.sign(status, Theme.PALE_RED, Theme.RED)
                : Theme.sign(status, Theme.PALE_ORANGE, Theme.ORANGE);
    }

    static JPanel actionSign(ModerationAction action) {
        switch (action) {
            case HIDE:
            case DISMISS:
            case BLOCK_CHANNEL:
                return Theme.sign(action.getLabel(), Theme.PALE_RED, Theme.RED);
            case RESTORE:
            case APPROVE:
            case UNBLOCK_CHANNEL:
                return Theme.sign(action.getLabel(), Theme.PALE_GREEN, Theme.GREEN_HOVER);
            default:
                return Theme.sign(action.getLabel(), Theme.PALE_GREY, Theme.INK);
        }
    }

    static String organizationOf(Opportunity listing) {
        return (listing.getOrganization() == null) ? "Organization not stated"
                : listing.getOrganization();
    }

    /** What the program read from the announcement, and where it came from. */
    static void addFacts(JPanel card, Opportunity listing, int width) {
        int right = width - 170;   // the names on the left need the rest
        card.add(Theme.fact("Organization", listing.getOrganization(), right));
        card.add(Theme.fact("Type", listing.getType().getLabel(), right));
        card.add(Theme.fact("Place", DisplayText.locationOf(listing), right));
        card.add(Theme.fact("Deadline", DisplayText.deadlineOf(listing), right));
        card.add(Theme.fact("How to apply", listing.getApplicationLink(), right));
        card.add(Theme.fact("Published", DisplayText.publishedOn(listing), right));
        for (SourceReference source : listing.getSources()) {
            card.add(Theme.fact("Source", source.getSourceName() + "\n"
                    + (source.getLink() == null ? "Link not stated" : source.getLink()),
                    right));
        }
    }

    /** Why it is not shown, in a red or grey area. null if it is shown. */
    static JPanel hiddenBanner(Opportunity listing, Opportunity main, int width) {
        if (listing.isJoined()) {
            return Theme.banner("It is a copy of '" + (main == null
                    ? "a listing that is gone" : main.toString())
                    + "'. Students see only that one.", Theme.PALE_GREY, Theme.INK, width);
        }
        if (!listing.isHidden()) {
            return null;
        }
        return Theme.banner((listing.isHeld()
                ? "The program held it back until somebody looks: " : "Hidden: ")
                + listing.getHiddenReason() + (listing.getHiddenOn() == null ? ""
                : "\nSince " + timeOf(listing.getHiddenOn())), Theme.PALE_RED, Theme.RED, width);
    }

    /** All decisions about one listing or announcement, the newest first. */
    static JPanel historyCard(List<ModerationRecord> decisions, int width) {
        JPanel card = Theme.card("Decisions so far");
        if (decisions.isEmpty()) {
            card.add(Theme.paragraph("No administrator has decided anything yet.", 15, false,
                    Theme.GREY, width));
        }
        for (ModerationRecord each : decisions) {
            card.add(Theme.paragraph(each.getAction().getLabel() + ", "
                    + timeOf(each.getDecidedOn()), 15, true, Theme.INK, width));
            card.add(Theme.paragraph(each.getReason() + "\nBy " + each.getAdministratorName(),
                    14, false, Theme.GREY, width));
            card.add(Box.createVerticalStrut(8));
        }
        return card;
    }

    /** Keeps a part at the top instead of stretching it. */
    static JPanel atTop(JPanel part) {
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(part, BorderLayout.NORTH);
        return holder;
    }

    static Color conditionColor(String condition) {
        if (condition.equals("OK")) {
            return Theme.GREEN_HOVER;
        }
        return condition.equals("LATE") || condition.startsWith("NEVER")
                ? Theme.ORANGE : Theme.RED;
    }

    /** The word itself, because a color alone is not enough. */
    static JPanel conditionSign(String condition) {
        Color color = conditionColor(condition);
        Color ground = color == Theme.RED ? Theme.PALE_RED
                : color == Theme.ORANGE ? Theme.PALE_ORANGE : Theme.PALE_GREEN;
        return Theme.sign(condition.equals("OK") ? "Worked last time"
                : condition.charAt(0) + condition.substring(1).toLowerCase(Locale.ENGLISH),
                ground, color);
    }
}
