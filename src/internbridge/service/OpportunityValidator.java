package internbridge.service;

import internbridge.model.Audience;
import internbridge.model.Opportunity;
import internbridge.model.WorkArrangement;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Checks a listing that was read from an announcement.
 *
 * It makes a difference between a problem, which somebody should look at,
 * and a detail that is simply missing, which is normal.
 */
public class OpportunityValidator {
    private static final int MAX_YEARS_AHEAD = 2;
    private static final int MAX_TITLE_LENGTH = 150;

    /**
     * Returns the problems, or an empty list for a good listing. A value
     * that cannot be right is taken out and becomes "not stated", because a
     * wrong deadline is worse for a student than a missing one.
     *
     * @param announced the day the announcement was published or collected
     */
    public List<String> check(Opportunity opportunity, LocalDate announced) {
        List<String> problems = new ArrayList<>();
        checkTitle(opportunity, problems);
        if (opportunity.getOrganization() == null) {
            problems.add("the organization is not stated");
        }
        checkDeadline(opportunity, announced, problems);
        checkApplication(opportunity, problems);
        return problems;
    }

    private void checkTitle(Opportunity opportunity, List<String> problems) {
        String title = opportunity.getTitle();
        boolean hasLetter = false;
        for (int i = 0; i < title.length(); i++) {
            if (Character.isLetter(title.charAt(i))) {
                hasLetter = true;
            }
        }
        if (!hasLetter || title.length() > MAX_TITLE_LENGTH) {
            problems.add("the title does not look like a title");
        }
    }

    private void checkDeadline(Opportunity opportunity, LocalDate announced,
                               List<String> problems) {
        LocalDate deadline = opportunity.getDeadline();
        if (deadline == null) {
            return;
        }
        if (deadline.isBefore(announced)) {
            // Perhaps a wrong year, or a date in the Ethiopian calendar.
            problems.add("the deadline " + deadline + " is before the announcement");
            opportunity.setDeadline(null);
        } else if (deadline.isAfter(announced.plusYears(MAX_YEARS_AHEAD))) {
            problems.add("the deadline " + deadline + " is too far away");
            opportunity.setDeadline(null);
        }
    }

    private void checkApplication(Opportunity opportunity, List<String> problems) {
        String link = opportunity.getApplicationLink();
        if (link != null && link.contains("://") && !isWebAddress(link)) {
            problems.add("the link '" + link + "' is not a valid address");
            opportunity.setApplicationLink(null);
            link = null;
        }
        String description = opportunity.getDescription();
        boolean explained = description != null
                && description.contains(OpportunityExtractor.APPLY_LINE);
        if (link == null && !explained) {
            problems.add("it is not stated how to apply");
        }
    }

    /** URI is Java's own class for web addresses. We only check the form. */
    private boolean isWebAddress(String link) {
        try {
            URI address = new URI(link);
            boolean web = "http".equalsIgnoreCase(address.getScheme())
                    || "https".equalsIgnoreCase(address.getScheme());
            return web && address.getHost() != null && address.getHost().contains(".");
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /** The names of the details that the announcement does not state. */
    public List<String> findMissing(Opportunity opportunity) {
        List<String> missing = new ArrayList<>();
        addIfNull(missing, "organization", opportunity.getOrganization());
        addIfNull(missing, "city", opportunity.getCity());
        addIfNull(missing, "country", opportunity.getCountry());
        addIfNull(missing, "deadline", opportunity.getDeadline());
        addIfNull(missing, "field", opportunity.getField());
        addIfNull(missing, "duration", opportunity.getDuration());
        addIfNull(missing, "eligibility", opportunity.getEligibility());
        addIfNull(missing, "application link", opportunity.getApplicationLink());
        if (opportunity.getArrangement() == WorkArrangement.NOT_STATED) {
            missing.add("work arrangement");
        }
        if (opportunity.getAudience() == Audience.NOT_STATED) {
            missing.add("audience");
        }
        return missing;
    }

    private void addIfNull(List<String> missing, String name, Object value) {
        if (value == null) {
            missing.add(name);
        }
    }
}
