package internbridge.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents an internship, job, scholarship, or other opportunity
 * available to students through the InternBridge platform.
 *
 * Stores essential opportunity information, including its title,
 * organization, description, location, eligibility, application deadline,
 * required skills, and source references. Missing information remains
 * unspecified rather than being filled with assumed values.
 *
 * Opportunity categories are managed through an enum to maintain a
 * consistent data structure across different types of listings.
 */
public class Opportunity implements Identifiable {
    private static final String HOME_COUNTRY = "Ethiopia";
    private static final int DAYS_UNTIL_OLD = 45;

    private String id;
    private String title;
    private String organization;
    private String description;
    private String field;             // for example "Engineering"
    private String city;              // for example "Hawassa"
    private String country;
    private String duration;          // for example "3 months"
    private String eligibility;
    private String applicationLink;

    private OpportunityType type = OpportunityType.OTHER;
    private WorkArrangement arrangement = WorkArrangement.NOT_STATED;
    private Audience audience = Audience.NOT_STATED;

    // Dates are stored as text ("2026-12-28") so the JSON file is easy to
    // read. The getters and setters use LocalDate, so other classes never
    // have to deal with the text.
    private String deadline;
    private String deadlineAsWritten;   // the words of the announcement, or null
    private String datePublished;
    private String dateCollected;
    private String closedOn;          // the source stopped offering it, or null

    private ArrayList<String> requiredSkills = new ArrayList<>();
    private ArrayList<SourceReference> sources = new ArrayList<>();

    private boolean needsReview;      // an administrator should check it

    // What administrators decided. See keepDecisionsOf.
    private boolean hidden;           // removed from the student's view
    private String hiddenReason;
    private String hiddenOn;          // date and time, or null
    private String restoredOn;        // the last time, or null
    private boolean held;             // hidden by the program, until somebody looks
    private String approvedReason;    // what the program found, but it was fine
    private String joinedTo;          // the ID of the listing shown instead, or null

    /** Used only by Gson. It lets the default values above take effect. */
    private Opportunity() {
    }

    public Opportunity(String id, String title) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("An opportunity needs an ID.");
        }
        this.id = id;
        setTitle(title);
    }

    // ---------- Behaviour ----------

    /** Is it over today? */
    public boolean isExpired() {
        return isExpired(LocalDate.now());
    }

    /**
     * The same question for any date. Tests use this version because
     * they must not depend on the day they are run.
     * An opportunity can still be used on the deadline day itself.
     * It is also over when its source does not offer it any more.
     */
    public boolean isExpired(LocalDate day) {
        if (closedOn != null && !day.isBefore(getClosedOn())) {
            return true;
        }
        LocalDate lastDay = getDeadline();
        if (lastDay == null) {
            return false;   // not stated, so we cannot call it expired
        }
        return day.isAfter(lastDay);
    }

    /**
     * Is it probably close to a student in Ethiopia? Either the country is
     * stated, or it was announced in the Telegram channels that students
     * here read. This is used only for the order of a list. It never says
     * that the job is in Ethiopia, and the country stays "Not stated".
     */
    public boolean isLocal() {
        if (HOME_COUNTRY.equals(country)) {
            return true;
        }
        for (SourceReference source : sources) {
            if (source.isFromTelegram()) {
                return true;
            }
        }
        return false;
    }

    /** The day of the announcement, or the day on which we first saw it. */
    public LocalDate getAnnouncedOn() {
        return (datePublished == null) ? getDateCollected() : getDatePublished();
    }

    /**
     * Telegram does not tell us when an offer is over. So one without a
     * deadline is "old" after 45 days, unless it was announced again. Other
     * sources close their listings themselves. Nothing is stored or hidden.
     */
    public boolean isOld(LocalDate day) {
        LocalDate latest = getAnnouncedOn();
        if (deadline != null || latest == null || sources.isEmpty()) {
            return false;
        }
        for (int i = 0; i < sources.size(); i++) {
            LocalDate seen = sources.get(i).getDateSeen();
            if (!sources.get(i).isFromTelegram()) {
                return false;
            }
            if (i > 0 && seen != null && seen.isAfter(latest)) {
                latest = seen;
            }
        }
        return day.isAfter(latest.plusDays(DAYS_UNTIL_OLD));
    }

    public boolean isOld() {
        return isOld(LocalDate.now());
    }

    /** Adds a place where this was announced, unless we already have it. */
    public void addSource(SourceReference newSource) {
        if (newSource == null) {
            return;
        }
        for (SourceReference known : sources) {
            if (known.isSamePlaceAs(newSource)) {
                return;
            }
        }
        sources.add(newSource);
    }

    public void removeSource(String sourceName, String link) {
        SourceReference unwanted = new SourceReference(sourceName, link, null);
        for (int i = sources.size() - 1; i >= 0; i--) {
            if (sources.get(i).isSamePlaceAs(unwanted)) {
                sources.remove(i);
            }
        }
    }

    /** It stays stored, but students do not find it any more. */
    public void hide(String reason, LocalDateTime now) {
        hidden = true;
        held = false;
        hiddenReason = reason;
        hiddenOn = now.toString();
    }

    /** Hidden by the program itself, only until an administrator looks. */
    public void hold(String reason, LocalDateTime now) {
        hide(reason, now);
        held = true;
    }

    /** What the program found is remembered, so it does not ask again. */
    public void restore(LocalDateTime now) {
        if (held) {
            approvedReason = hiddenReason;
        }
        hidden = false;
        held = false;
        hiddenReason = null;
        restoredOn = now.toString();
    }

    /**
     * This listing is a copy of another one. Nothing is moved or deleted.
     * It only points to the main listing, so taking the ID away again brings
     * back exactly what was there before.
     */
    public void joinTo(String mainId) {
        joinedTo = mainId;
    }

    public void separate() {
        joinedTo = null;
    }

    /** An edited post gives a new object, but the decisions still count. */
    public void keepDecisionsOf(Opportunity old) {
        hidden = old.hidden;
        hiddenReason = old.hiddenReason;
        hiddenOn = old.hiddenOn;
        restoredOn = old.restoredOn;
        held = old.held;
        approvedReason = old.approvedReason;
        joinedTo = old.joinedTo;
    }

    public void addRequiredSkill(String skill) {
        if (skill == null || skill.isBlank()) {
            return;
        }
        requiredSkills.add(skill.trim());
    }

    /** Blank text means the same as "not stated", so both become null. */
    private static String clean(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return text.trim();
    }

    // ---------- Getters and setters ----------

    @Override
    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("An opportunity needs a title.");
        }
        this.title = title.trim();
    }

    public String getOrganization() {
        return organization;
    }

    public void setOrganization(String organization) {
        this.organization = clean(organization);
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = clean(description);
    }

    public String getField() {
        return field;
    }

    public void setField(String field) {
        this.field = clean(field);
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = clean(city);
    }

    public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = clean(country);
    }

    public String getDuration() {
        return duration;
    }

    public void setDuration(String duration) {
        this.duration = clean(duration);
    }

    public String getEligibility() {
        return eligibility;
    }

    public void setEligibility(String eligibility) {
        this.eligibility = clean(eligibility);
    }

    public String getApplicationLink() {
        return applicationLink;
    }

    public void setApplicationLink(String applicationLink) {
        this.applicationLink = clean(applicationLink);
    }

    public OpportunityType getType() {
        // Gson gives null if the file holds a word that is not in the enum.
        return (type == null) ? OpportunityType.OTHER : type;
    }

    public void setType(OpportunityType type) {
        this.type = type;
    }

    public WorkArrangement getArrangement() {
        return (arrangement == null) ? WorkArrangement.NOT_STATED : arrangement;
    }

    public void setArrangement(WorkArrangement arrangement) {
        this.arrangement = arrangement;
    }

    public Audience getAudience() {
        return (audience == null) ? Audience.NOT_STATED : audience;
    }

    public void setAudience(Audience audience) {
        this.audience = audience;
    }

    public LocalDate getDeadline() {
        return (deadline == null) ? null : LocalDate.parse(deadline);
    }

    public void setDeadline(LocalDate deadline) {
        this.deadline = (deadline == null) ? null : deadline.toString();
    }

    /**
     * Only set when the deadline was converted from the Ethiopian calendar
     * or is not clear. Then the student sees the original words too.
     */
    public String getDeadlineAsWritten() {
        return deadlineAsWritten;
    }

    public void setDeadlineAsWritten(String text) {
        this.deadlineAsWritten = clean(text);
    }

    public LocalDate getDatePublished() {
        return (datePublished == null) ? null : LocalDate.parse(datePublished);
    }

    public void setDatePublished(LocalDate date) {
        this.datePublished = (date == null) ? null : date.toString();
    }

    public LocalDate getDateCollected() {
        return (dateCollected == null) ? null : LocalDate.parse(dateCollected);
    }

    public void setDateCollected(LocalDate date) {
        this.dateCollected = (date == null) ? null : date.toString();
    }

    public LocalDate getClosedOn() {
        return (closedOn == null) ? null : LocalDate.parse(closedOn);
    }

    /** Null opens it again. */
    public void setClosedOn(LocalDate day) {
        this.closedOn = (day == null) ? null : day.toString();
    }

    /** A copy, so other classes cannot change our list by accident. */
    public List<String> getRequiredSkills() {
        return new ArrayList<>(requiredSkills);
    }

    /** A copy, for the same reason. Use addSource to add one. */
    public List<SourceReference> getSources() {
        return new ArrayList<>(sources);
    }

    public boolean isNeedsReview() {
        return needsReview;
    }

    public void setNeedsReview(boolean needsReview) {
        this.needsReview = needsReview;
    }

    public String getHiddenReason() {
        return (hiddenReason == null) ? "Not stated" : hiddenReason;
    }

    /** True while it is hidden and waits for an administrator. */
    public boolean isHeld() {
        return held;
    }

    public String getApprovedReason() {
        return approvedReason;
    }

    public String getJoinedTo() {
        return joinedTo;
    }

    /** True when another listing is shown instead of this one. */
    public boolean isJoined() {
        return joinedTo != null;
    }

    public LocalDateTime getHiddenOn() {
        return (hiddenOn == null) ? null : LocalDateTime.parse(hiddenOn);
    }

    public LocalDateTime getRestoredOn() {
        return (restoredOn == null) ? null : LocalDateTime.parse(restoredOn);
    }

    public boolean isHidden() {
        return hidden;
    }

    public void setHidden(boolean hidden) {
        this.hidden = hidden;
    }

    @Override
    public String toString() {
        String place = (organization == null) ? "Organization not stated" : organization;
        return title + " - " + place;
    }
}
