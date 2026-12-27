package internbridge.service;

import internbridge.model.Audience;
import internbridge.model.OpportunityType;
import internbridge.model.WorkArrangement;
import java.util.ArrayList;
import java.util.List;

/**
 * What a person is looking for: search words and any number of filters.
 *
 * null always means "any", so a new object matches every active listing.
 * This class only holds the choices. SearchService does the searching.
 */
public class SearchCriteria {
    public static final String WORDS = "search words";
    public static final String LOCATION = "location";
    public static final String TYPE = "type";
    public static final String ARRANGEMENT = "work arrangement";
    public static final String AUDIENCE = "audience";
    public static final String LOCAL = "filter for Ethiopia and Telegram";
    public static final String COUNTRY = "country";
    public static final String TOWN = "town in Ethiopia";
    public static final String FIELD = "field of study";
    public static final String ORGANIZATION = "organization";
    public static final String DEADLINE = "deadline filter";
    public static final String SOURCE = "source";

    /** A choice for country, field and organization: the ones without one. */
    public static final String NOT_STATED = "Not stated";
    /** A choice for the source: every channel and every forwarded post. */
    public static final String ALL_TELEGRAM = "Telegram (all)";

    private String words;
    private String location;
    private OpportunityType type;
    private WorkArrangement arrangement;
    private Audience audience;
    private String country;                // exactly this one, or NOT_STATED
    private String town;                   // one of SearchService.findTowns
    private String field;
    private String organization;
    private DeadlineFilter deadline;
    private String source;
    private boolean onlyLocal = false;     // see Opportunity.isLocal
    private boolean showActive = true;
    private boolean showExpired = false;   // hidden unless asked for

    /** A separate object with the same choices. */
    public SearchCriteria copy() {
        SearchCriteria other = new SearchCriteria();
        other.words = words;
        other.location = location;
        other.type = type;
        other.arrangement = arrangement;
        other.audience = audience;
        other.country = country;
        other.town = town;
        other.field = field;
        other.organization = organization;
        other.deadline = deadline;
        other.source = source;
        other.onlyLocal = onlyLocal;
        other.showActive = showActive;
        other.showExpired = showExpired;
        return other;
    }

    /** The names of the filters in use. Active/expired is not counted. */
    public List<String> getUsedFilters() {
        List<String> used = new ArrayList<>();
        if (words != null) {
            used.add(WORDS);
        }
        if (location != null) {
            used.add(LOCATION);
        }
        if (type != null) {
            used.add(TYPE);
        }
        if (arrangement != null) {
            used.add(ARRANGEMENT);
        }
        if (audience != null) {
            used.add(AUDIENCE);
        }
        if (country != null) {
            used.add(COUNTRY);
        }
        if (town != null) {
            used.add(TOWN);
        }
        if (field != null) {
            used.add(FIELD);
        }
        if (organization != null) {
            used.add(ORGANIZATION);
        }
        if (deadline != null) {
            used.add(DEADLINE);
        }
        if (source != null) {
            used.add(SOURCE);
        }
        if (onlyLocal) {
            used.add(LOCAL);
        }
        return used;
    }

    /** A copy in which one filter is switched off. */
    public SearchCriteria copyWithout(String filter) {
        SearchCriteria other = copy();
        switch (filter) {
            case WORDS:
                other.words = null;
                break;
            case LOCATION:
                other.location = null;
                break;
            case TYPE:
                other.type = null;
                break;
            case ARRANGEMENT:
                other.arrangement = null;
                break;
            case AUDIENCE:
                other.audience = null;
                break;
            case COUNTRY:
                other.country = null;
                break;
            case TOWN:
                other.town = null;
                break;
            case FIELD:
                other.field = null;
                break;
            case ORGANIZATION:
                other.organization = null;
                break;
            case DEADLINE:
                other.deadline = null;
                break;
            case SOURCE:
                other.source = null;
                break;
            case LOCAL:
                other.onlyLocal = false;
                break;
            default:
                throw new IllegalArgumentException("Unknown filter: " + filter);
        }
        return other;
    }

    /** One line for the screen, so nobody forgets which filters are on. */
    @Override
    public String toString() {
        String dates = "Active only";
        if (showExpired) {
            dates = showActive ? "Active and expired" : "Expired only";
        }
        String text = dates;
        if (words != null) {
            text += " | Words: " + words;
        }
        if (location != null) {
            text += " | Location: " + location;
        }
        if (type != null) {
            text += " | Type: " + type.getLabel();
        }
        if (arrangement != null) {
            text += " | Work: " + arrangement.getLabel();
        }
        if (audience != null) {
            text += " | For: " + audience.getLabel();
        }
        if (country != null) {
            text += " | Country: " + country;
        }
        if (town != null) {
            text += " | Town: " + town;
        }
        if (field != null) {
            text += " | Field: " + field;
        }
        if (organization != null) {
            text += " | Organization: " + organization;
        }
        if (deadline != null) {
            text += " | Deadline: " + deadline.getLabel();
        }
        if (source != null) {
            text += " | Source: " + source;
        }
        if (onlyLocal) {
            text += " | Only Ethiopia and Telegram";
        }
        return text;
    }

    // ---------- Getters and setters ----------

    private static String clean(String text) {
        return (text == null || text.isBlank()) ? null : text.trim();
    }

    public String getWords() {
        return words;
    }

    public void setWords(String words) {
        this.words = clean(words);
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = clean(location);
    }

    public OpportunityType getType() {
        return type;
    }

    public void setType(OpportunityType type) {
        this.type = type;
    }

    public WorkArrangement getArrangement() {
        return arrangement;
    }

    public void setArrangement(WorkArrangement arrangement) {
        this.arrangement = arrangement;
    }

    public Audience getAudience() {
        return audience;
    }

    public void setAudience(Audience audience) {
        this.audience = audience;
    }

public String getCountry() {
        return country;
    }

    public void setCountry(String country) {
        this.country = clean(country);
    }

    public String getTown() {
        return town;
    }

    public void setTown(String town) {
        this.town = clean(town);
    }

    public String getField() {
        return field;
    }

    public void setField(String field) {
        this.field = clean(field);
    }

    public String getOrganization() {
        return organization;
    }

    public void setOrganization(String organization) {
        this.organization = clean(organization);
    }

    public DeadlineFilter getDeadline() {
        return deadline;
    }

    public void setDeadline(DeadlineFilter deadline) {
        this.deadline = deadline;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = clean(source);
    }

    public boolean isOnlyLocal() {
        return onlyLocal;
    }

    public void setOnlyLocal(boolean onlyLocal) {
        this.onlyLocal = onlyLocal;
    }

    public boolean isShowActive() {
        return showActive;
    }

    public boolean isShowExpired() {
        return showExpired;
    }

    /** Set together, because at least one of them must be shown. */
    public void setDatesShown(boolean active, boolean expired) {
        if (!active && !expired) {
            throw new IllegalArgumentException("Show active, expired or both.");
        }
        this.showActive = active;
        this.showExpired = expired;
    }
}
