package internbridge.service;

import internbridge.model.Opportunity;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * Decides whether two listings are the same opportunity.
 *
 * A wrong "same" hides a real opportunity from students, but a wrong
 * "different" only shows one twice. So when it is not sure, it says no.
 */
public class DuplicateDetector {
    private static final int MOST_STEPS = 20;
    private static final double EQUAL_TITLE = 1.0;
    private static final double SIMILAR_TITLE = 0.8;
    private static final double PARTLY_SIMILAR_TITLE = 0.6;

    /** Parts of a link that only say where the reader came from. */
    private static final String[] TRACKING = {"utm_", "fbclid", "usp=", "ref="};
    /** Words that do not tell two titles or two organizations apart. */
    private static final String[] UNIMPORTANT = {"a", "an", "and", "at", "for", "in", "of",
        "the", "to", "plc", "sc", "ltd", "inc", "company"};

    /** The known listing that is the same opportunity, or null. */
    public Opportunity findSame(Opportunity candidate, List<Opportunity> known) {
        for (Opportunity each : known) {
            if (isSame(candidate, each)) {
                return each;
            }
        }
        return null;
    }

    /** A known listing that may be the same, but not surely, or null. */
    public Opportunity findPossible(Opportunity candidate, List<Opportunity> known) {
        for (Opportunity each : known) {
            if (!isSame(candidate, each) && mayBeSame(candidate, each)) {
                return each;
            }
        }
        return null;
    }

    /**
     * An administrator can join a copy to a main listing. This follows the
     * way from any listing to the one that students see. The number of steps
     * is limited, in case somebody made a circle in the file by hand.
     */
    public static Opportunity findMain(Opportunity listing, List<Opportunity> all) {
        Opportunity main = listing;
        for (int step = 0; step < MOST_STEPS && main.isJoined(); step++) {
            for (Opportunity each : all) {
                if (each.getId().equals(main.getJoinedTo())) {
                    main = each;
                    break;
                }
            }
        }
        return main;
    }

    /**
     * The same link needs a similar title. Without the same link, the
     * organization must match and the title must have all the same words:
     * "Dutch Speaking Intern" and "Finnish Speaking Intern" are two jobs.
     */
    private boolean isSame(Opportunity one, Opportunity two) {
        if (placesConflict(one, two) || deadlinesConflict(one, two)
                || organizationsConflict(one, two) || areTwoPagesOfOneSite(one, two)) {
            return false;
        }
        double title = similarity(one.getTitle(), two.getTitle());
        if (hasSameLink(one, two)) {
            return title >= SIMILAR_TITLE;
        }
        return hasSameOrganization(one, two) && title == EQUAL_TITLE;
    }

    private boolean mayBeSame(Opportunity one, Opportunity two) {
        if (placesConflict(one, two)) {
            return false;   // the same job in two cities is two jobs
        }
        double title = similarity(one.getTitle(), two.getTitle());
        if (areTwoPagesOfOneSite(one, two)) {
            return hasSameOrganization(one, two) && title == EQUAL_TITLE;
        }
        if (hasSameLink(one, two) || hasSameOrganization(one, two)) {
            // The same title with another deadline may be a second round.
            return title >= SIMILAR_TITLE
                    || (title >= PARTLY_SIMILAR_TITLE && !deadlinesConflict(one, two));
        }
        boolean organizationUnknown =
                one.getOrganization() == null || two.getOrganization() == null;
        return organizationUnknown && title >= SIMILAR_TITLE
                && one.getDeadline() != null && one.getDeadline().equals(two.getDeadline());
    }

    private boolean hasSameOrganization(Opportunity one, Opportunity two) {
        return one.getOrganization() != null && two.getOrganization() != null
                && similarity(one.getOrganization(), two.getOrganization()) >= SIMILAR_TITLE;
    }

    private boolean hasSameLink(Opportunity one, Opportunity two) {
        String link = cleanLink(one.getApplicationLink());
        return link != null && link.equals(cleanLink(two.getApplicationLink()));
    }

    /** A website gives every job its own page: /jobs/17 and /jobs/18. */
    private boolean areTwoPagesOfOneSite(Opportunity one, Opportunity two) {
        String first = cleanLink(one.getApplicationLink());
        String second = cleanLink(two.getApplicationLink());
        if (first == null || second == null || first.equals(second)) {
            return false;
        }
        return first.contains("/") && first.split("/")[0].equals(second.split("/")[0]);
    }

    /**
     * Two companies can share one form, so the link alone is not enough. No
     * common word at all is a conflict: "ABC" and "Addis Bakery" may be one
     * company, but we cannot know that.
     */
    private boolean organizationsConflict(Opportunity one, Opportunity two) {
        return one.getOrganization() != null && two.getOrganization() != null
                && similarity(one.getOrganization(), two.getOrganization()) == 0;
    }

    /** A missing value is never a conflict. */
    private boolean deadlinesConflict(Opportunity one, Opportunity two) {
        LocalDate first = one.getDeadline();
        LocalDate second = two.getDeadline();
        return first != null && second != null && !first.equals(second);
    }

    /** "Bole, Addis Ababa" and "Addis Ababa" are not in conflict. */
    private boolean placesConflict(Opportunity one, Opportunity two) {
        if (one.getCountry() != null && two.getCountry() != null
                && !one.getCountry().equalsIgnoreCase(two.getCountry())) {
            return true;
        }
        if (one.getCity() == null || two.getCity() == null) {
            return false;
        }
        String first = TextTool.simplify(one.getCity());
        String second = TextTool.simplify(two.getCity());
        return !first.contains(second) && !second.contains(first);
    }

    /**
     * How many words two texts share: 1.0 for all, 0.0 for none. "IT Intern"
     * and "Law Intern" share 1 of 3 different words, which is 0.33.
     */
    private double similarity(String one, String two) {
        HashSet<String> first = importantWords(one);
        HashSet<String> second = importantWords(two);
        HashSet<String> all = new HashSet<>(first);
        all.addAll(second);
        if (all.isEmpty()) {
            return 0;
        }
        int shared = 0;
        for (String word : first) {
            if (second.contains(word)) {
                shared++;
            }
        }
        return (double) shared / all.size();
    }

    private HashSet<String> importantWords(String text) {
        HashSet<String> words = new HashSet<>();
        String withoutDots = (text == null) ? null : text.replace(".", "");   // P.L.C.
        for (String word : TextTool.simplify(withoutDots).trim().split(" ")) {
            if (word.isEmpty() || TextTool.containsAny(" " + word + " ", UNIMPORTANT)) {
                continue;
            }
            // "Internship" and "Interns" count as "Intern".
            words.add(word.startsWith("intern") && word.length() <= 11
                    && !word.startsWith("internal") ? "intern" : word);
        }
        return words;
    }

    /**
     * Two forms of one address become equal: http or https, with or without
     * www, a / at the end, or tracking parts. An address without a page, such
     * as example.com, says nothing about one job, so it gives null.
     */
    private String cleanLink(String link) {
        if (link == null || !link.contains("://")) {
            return (link == null) ? null : link.toLowerCase(Locale.ROOT);   // email
        }
        String rest = link.substring(link.indexOf("://") + 3).split("#")[0];
        String[] parts = rest.split("\\?");
        String page = parts[0];
        while (page.endsWith("/")) {
            page = page.substring(0, page.length() - 1);
        }
        int slash = page.indexOf('/');
        String site = (slash == -1 ? page : page.substring(0, slash)).toLowerCase(Locale.ROOT);
        String path = (slash == -1) ? "" : page.substring(slash);   // may be case-sensitive
        String question = "";
        if (parts.length > 1) {
            for (String each : parts[1].split("&")) {
                question += isTracking(each) ? "" : "&" + each;
            }
        }
        if (path.isEmpty() && question.isEmpty()) {
            return null;
        }
        return (site.startsWith("www.") ? site.substring(4) : site) + path + question;
    }

    private boolean isTracking(String part) {
        for (String start : TRACKING) {
            if (part.toLowerCase(Locale.ROOT).startsWith(start)) {
                return true;
            }
        }
        return false;
    }
}
