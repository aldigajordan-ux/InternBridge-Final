package internbridge.service;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Audience;
import internbridge.model.Opportunity;
import internbridge.model.SourceReference;
import internbridge.model.Student;
import internbridge.storage.Repository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Finds listings. It needs no account and no administrator: every listing
 * in storage can be found, unless it is hidden or a copy of another one.
 */
public class SearchService {
    // Little words people type in a sentence: "internship in Addis Ababa".
    private static final String LITTLE_WORDS = " a an and at for in of on or the to ";
    private static final int SHORT_WORD = 3;
    /** Words in the name of a field of study that say too little. */
    private static final String[] GENERAL_WORDS = {"engineering", "science", "sciences",
        "studies", "technology", "and", "of"};

    /** Different ways to write one place. The first one is the usual name. */
    private static final String[][] PLACES = {
        {"addis ababa", "addis abeba", "adis abeba", "adis ababa", "አዲስ አበባ"},
        {"adama", "nazret", "nazreth", "አዳማ", "ናዝሬት"},
        {"hawassa", "awassa", "awasa", "hawasa", "ሀዋሳ", "ሐዋሳ", "ሃዋሳ", "አዋሳ"},
        {"bahir dar", "bahirdar", "bahr dar", "ባህር ዳር", "ባሕር ዳር", "ባህርዳር"},
        {"mekelle", "mekele", "መቀሌ", "መቐለ"}, {"jimma", "jima", "ጅማ"},
        {"dire dawa", "diredawa", "ድሬዳዋ", "ድሬ ዳዋ"}, {"gondar", "gonder", "ጎንደር"},
        {"nekemte", "lekemt", "ነቀምቴ", "ነቀምት"}, {"dessie", "dese", "ደሴ"},
        {"bishoftu", "debre zeit", "debrezeit", "ቢሾፍቱ", "ደብረ ዘይት"},
        {"harar", "ሐረር", "ሀረር"}, {"jijiga", "ጅጅጋ"}, {"ethiopia", "ኢትዮጵያ"}};

    private final Repository<Opportunity> opportunities;

    public SearchService(Repository<Opportunity> opportunities) {
        this.opportunities = opportunities;
    }

    /** The quick way: only words, no filters. */
    public List<Opportunity> search(String words)
            throws InvalidInputException, DataStorageException {
        SearchCriteria criteria = new SearchCriteria();
        criteria.setWords(words);
        return search(criteria);
    }

    /**
     * The full way. A listing must pass ALL the filters. See groupOf and
     * comesBefore for the order.
     */
    public List<Opportunity> search(SearchCriteria criteria)
            throws InvalidInputException, DataStorageException {
        checkHasWord(criteria.getWords());
        checkHasWord(criteria.getLocation());

        List<Opportunity> results = new ArrayList<>();
        for (Opportunity listing : opportunities.findAll()) {
            try {
                if (matches(listing, criteria)) {
                    insertInOrder(results, listing);
                }
            } catch (RuntimeException e) {
                // For example a date in the file that is not a date.
                throw new DataStorageException("The listing '" + listing.getId()
                        + "' is damaged in the data file.", e);
            }
        }
        return results;
    }

    /**
     * Active listings for this student: the field of study or one of the
     * skills is named in the title, the field, the skills or the conditions.
     * The description is left out, because it names too many other things.
     */
    public List<Opportunity> findMatching(Student student)
            throws InvalidInputException, DataStorageException {
        List<Opportunity> matching = new ArrayList<>();
        for (Opportunity listing : search(new SearchCriteria())) {
            if (matchesProfile(listing, student)) {
                matching.add(listing);
            }
        }
        return matching;
    }

    /**
     * "Electrical Engineering" looks for "electrical", because the word
     * "engineering" alone would also find every job in civil engineering.
     */
    private boolean matchesProfile(Opportunity listing, Student student) {
        String text = TextTool.simplify(listing.getTitle()) + TextTool.simplify(listing.getField())
                + TextTool.simplify(listing.getEligibility());
        for (String skill : listing.getRequiredSkills()) {
            text += TextTool.simplify(skill);
        }
        for (String skill : student.getSkills()) {
            // A whole word here: "Java" must not find "JavaScript".
            if (text.contains(TextTool.simplify(skill)) && !TextTool.simplify(skill).isBlank()) {
                return true;
            }
        }
        String field = TextTool.simplify(student.getFieldOfStudy());
        String special = field;
        for (String word : GENERAL_WORDS) {
            special = special.replace(" " + word + " ", " ");
        }
        String wanted = special.isBlank() ? field : special;
        return !wanted.isBlank() && containsAllWords(text, wanted);
    }

    /**
     * Help for an empty result: which single change would find something?
     * It simply tries each change and counts.
     */
    public List<String> suggestChanges(SearchCriteria criteria)
            throws InvalidInputException, DataStorageException {
        List<String> suggestions = new ArrayList<>();
        if (!criteria.isShowActive() || !criteria.isShowExpired()) {
            SearchCriteria allDates = criteria.copy();
            allDates.setDatesShown(true, true);
            int found = search(allDates).size();
            if (found > 0) {
                suggestions.add("Show active and expired: " + found + " found");
            }
        }
        for (String filter : criteria.getUsedFilters()) {
            int found = search(criteria.copyWithout(filter)).size();
            if (found > 0) {
                suggestions.add("Remove the " + filter + ": " + found + " found");
            }
        }
        return suggestions;
    }

    // ---------- What can be chosen ----------

    /** The towns that we know in both scripts, for example "Bahir Dar". */
    public List<String> findTowns() {
        List<String> towns = new ArrayList<>();
        for (String[] names : PLACES) {
            if (names[0].equals("ethiopia")) {
                continue;
            }
            String town = "";
            for (String word : names[0].split(" ")) {
                town += " " + word.substring(0, 1).toUpperCase() + word.substring(1);
            }
            towns.add(town.trim());
        }
        return towns;
    }

    public FilterChoices findChoices() throws DataStorageException {
        List<String> countries = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        List<String> organizations = new ArrayList<>();
        List<String> sources = new ArrayList<>();
        boolean telegram = false;
        for (Opportunity listing : opportunities.findAll()) {
            if (listing.isHidden() || listing.isJoined()) {
                continue;
            }
            addOnce(countries, listing.getCountry());
            addOnce(fields, listing.getField());
            addOnce(organizations, listing.getOrganization());
            for (SourceReference source : listing.getSources()) {
                addOnce(sources, source.getSourceName());
                telegram = telegram || source.isFromTelegram();
            }
        }
        sort(countries);
        sort(fields);
        sort(organizations);
        sort(sources);
        if (telegram) {
            sources.add(0, SearchCriteria.ALL_TELEGRAM);
        }
        return new FilterChoices(countries, fields, organizations, sources);
    }

    /** null is offered as "Not stated". "TikTok" and "TIKTOK" are one choice. */
    private void addOnce(List<String> choices, String value) {
        String text = (value == null) ? SearchCriteria.NOT_STATED : value;
        for (String known : choices) {
            if (known.equalsIgnoreCase(text)) {
                return;
            }
        }
        choices.add(text);
    }

    /** By the alphabet, and "Not stated" at the end. */
    private void sort(List<String> choices) {
        Collections.sort(choices, String.CASE_INSENSITIVE_ORDER);
        if (choices.remove(SearchCriteria.NOT_STATED)) {
            choices.add(SearchCriteria.NOT_STATED);
        }
    }

    // ---------- Filters ----------

    /** Every "return false" is one filter that the listing did not pass. */
    private boolean matches(Opportunity listing, SearchCriteria wanted) {
        if (listing.isHidden() || listing.isJoined()) {
            return false;
        }
        if (wanted.isOnlyLocal() && !listing.isLocal()) {
            return false;
        }
        if (listing.isExpired() && !wanted.isShowExpired()) {
            return false;
        }
        if (!listing.isExpired() && !wanted.isShowActive()) {
            return false;
        }
        if (wanted.getType() != null && listing.getType() != wanted.getType()) {
            return false;
        }
        if (wanted.getArrangement() != null
                && listing.getArrangement() != wanted.getArrangement()) {
            return false;
        }
        if (wanted.getAudience() != null
                && !audienceFits(listing.getAudience(), wanted.getAudience())) {
            return false;
        }
        if (wanted.getLocation() != null
                && !containsAllWords(withUsualNames(locationOf(listing)),
                        withUsualNames(TextTool.simplify(wanted.getLocation())))) {
            return false;
        }
        if (!isSame(listing.getCountry(), wanted.getCountry())
                || !isSame(listing.getField(), wanted.getField())
                || !isSame(listing.getOrganization(), wanted.getOrganization())
                || !isInTown(listing, wanted.getTown())
                || !isFrom(listing, wanted.getSource())) {
            return false;
        }
        if (wanted.getDeadline() != null
                && !wanted.getDeadline().fits(listing, LocalDate.now())) {
            return false;
        }
        return wanted.getWords() == null
                || containsAllWords(withUsualNames(textOf(listing)),
                        withUsualNames(TextTool.simplify(wanted.getWords())));
    }

    /** For filters that are chosen from a list, so there is no typing error. */
    private boolean isSame(String stated, String wanted) {
        if (wanted == null) {
            return true;
        }
        if (stated == null) {
            return wanted.equals(SearchCriteria.NOT_STATED);
        }
        return stated.equalsIgnoreCase(wanted);
    }

    /**
     * The town as the announcement writes it, in both scripts. If a country
     * is stated, it must be Ethiopia. If none is stated, the listing stays in
     * the results, and its country stays "Not stated".
     */
    private boolean isInTown(Opportunity listing, String town) {
        if (town == null) {
            return true;
        }
        if (listing.getCountry() != null && !withUsualNames(
                TextTool.simplify(listing.getCountry())).contains(" ethiopia ")) {
            return false;
        }
        return withUsualNames(TextTool.simplify(listing.getCity()))
                .contains(TextTool.simplify(town));
    }

    private boolean isFrom(Opportunity listing, String wanted) {
        if (wanted == null) {
            return true;
        }
        for (SourceReference source : listing.getSources()) {
            if (source.getSourceName().equals(wanted) || (source.isFromTelegram()
                    && wanted.equals(SearchCriteria.ALL_TELEGRAM))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Many announcements do not say who they are for. Those stay in the
     * results, marked "Not stated", so a student does not miss them.
     */
    private boolean audienceFits(Audience offered, Audience wanted) {
        if (offered == wanted || offered == Audience.NOT_STATED) {
            return true;
        }
        return offered == Audience.STUDENTS_AND_GRADUATES
                && wanted != Audience.NOT_STATED;
    }

    // ---------- Words ----------

    private String locationOf(Opportunity listing) {
        return TextTool.simplify(listing.getCity()) + TextTool.simplify(listing.getCountry());
    }

    /** All the text of a listing in which words are looked for. */
    private String textOf(Opportunity listing) {
        String text = TextTool.simplify(listing.getTitle())
                + TextTool.simplify(listing.getOrganization())
                + TextTool.simplify(listing.getDescription())
                + locationOf(listing)
                + TextTool.simplify(listing.getField())
                + TextTool.simplify(listing.getEligibility())
                + TextTool.simplify(listing.getDuration())
                + TextTool.simplify(listing.getType().getLabel())
                + TextTool.simplify(listing.getArrangement().getLabel());
        for (String skill : listing.getRequiredSkills()) {
            text += TextTool.simplify(skill);
        }
        return text;
    }

    /**
     * Only for comparing: "Hawassa" also finds "ሐዋሳ". The listing itself
     * keeps the words of the announcement.
     */
    private String withUsualNames(String simplified) {
        String text = simplified;
        for (String[] names : PLACES) {
            for (String name : names) {
                text = text.replace(" " + name + " ", " " + names[0] + " ");
            }
        }
        return text;
    }

    private List<String> wordsOf(String typed) {
        List<String> words = new ArrayList<>();
        for (String word : TextTool.simplify(typed).trim().split(" ")) {
            if (!word.isEmpty() && !LITTLE_WORDS.contains(" " + word + " ")) {
                words.add(word);
            }
        }
        return words;
    }

    private boolean containsAllWords(String text, String typed) {
        for (String word : wordsOf(typed)) {
            if (!containsWord(text, word)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Long words are found anywhere, so "intern" finds "internship".
     * Short words must be a whole word. Otherwise "IT" would find "with".
     */
    private boolean containsWord(String text, String word) {
        if (word.length() <= SHORT_WORD) {
            return text.contains(" " + word + " ");
        }
        if (text.contains(word)) {
            return true;
        }
        // "internships" should also find "internship".
        return word.endsWith("s")
                && containsWord(text, word.substring(0, word.length() - 1));
    }

    /** Typing only "???" or "in" would match everything, which is no help. */
    private void checkHasWord(String typed) throws InvalidInputException {
        if (typed != null && wordsOf(typed).isEmpty()) {
            throw new InvalidInputException("'" + typed
                    + "' has no word to search for. Try for example: engineering");
        }
    }

    // ---------- Order ----------

    /**
     * Insertion sort: each new listing is put in its right place. The list
     * is already in order, so we can look in the middle and forget one half
     * each time (binary search). With 740 listings, this needs about 10
     * comparisons for one listing instead of up to 740.
     */
    private void insertInOrder(List<Opportunity> sorted, Opportunity listing) {
        int low = 0;
        int high = sorted.size();
        while (low < high) {
            int middle = (low + high) / 2;
            if (comesBefore(listing, sorted.get(middle))) {
                high = middle;
            } else {
                low = middle + 1;   // also when they are equal: first come, first
            }
        }
        sorted.add(low, listing);
    }

    /**
     * 1. what is close to students in Ethiopia, 2. everything else that is
     * active, 3. old Telegram posts without a deadline, 4. what is over.
     * The window writes a heading above each group.
     */
    public int groupOf(Opportunity listing) {
        if (listing.isExpired()) {
            return 4;
        }
        if (listing.isOld()) {
            return 3;
        }
        return listing.isLocal() ? 1 : 2;
    }

    /** First the group, then the nearest deadline, then the newest. */
    private boolean comesBefore(Opportunity first, Opportunity second) {
        if (groupOf(first) != groupOf(second)) {
            return groupOf(first) < groupOf(second);
        }
        LocalDate firstDay = first.getDeadline();
        LocalDate secondDay = second.getDeadline();
        if (firstDay == null && secondDay == null) {
            return isNewer(first.getDatePublished(), second.getDatePublished());
        }
        if (firstDay == null || secondDay == null) {
            return secondDay == null;
        }
        if (first.isExpired()) {
            return firstDay.isAfter(secondDay);   // the latest one first
        }
        return firstDay.isBefore(secondDay);
    }

    /** If we do not know when it was published, we do not call it new. */
    private boolean isNewer(LocalDate first, LocalDate second) {
        if (first == null || second == null) {
            return first != null && second == null;
        }
        return first.isAfter(second);
    }
}
