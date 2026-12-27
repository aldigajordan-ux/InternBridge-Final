package internbridge.service;

import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.model.SourceReference;
import internbridge.model.WorkArrangement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * Turns the text of an announcement into Opportunity objects.
 *
 * It works line by line and looks for labels, such as "Deadline:". What it
 * cannot find stays null, which means "not stated". What it finds but cannot
 * understand also stays null, and is written down as a problem.
 */
public class OpportunityExtractor {
    public static final String TYPE_LINE = "Type: ";
    public static final String APPLY_LINE = "How to apply: ";

    // ---------- The labels, written in simplified form ----------

    private static final String[] TITLE = {"title", "job title", "position", "positions",
        "open positions", "job position", "vacancy", "vacancies", "role", "roles",
        "internship title", "scholarship title", "የስራ መደብ", "የሥራ መደብ",
        "የስራ መደቡ መጠሪያ", "የሥራ መደቡ መጠሪያ", "የመደቡ መጠሪያ"};
    private static final String[] ORGANIZATION = {"organization", "organisation",
        "organization name", "company", "company name", "employer", "institution",
        "host university", "ድርጅት", "የድርጅቱ ስም", "የድርጅት ስም", "ተቋም"};
    private static final String[] LOCATION = {"location", "job location", "work location",
        "place of work", "workplace", "duty station", "place", "city",
        "የስራ ቦታ", "የሥራ ቦታ"};
    private static final String[] DEADLINE = {"deadline", "application deadline",
        "closing date", "last date", "last date to apply", "apply before", "apply by",
        "expiry date", "submission deadline", "registration deadline",
        "application closing date", "last date of application",
        "የማመልከቻ ማብቂያ ቀን", "የማመልከቻ ማብቂያ", "ማብቂያ ቀን", "የምዝገባ ማብቂያ ቀን",
        "የምዝገባ ማብቂያ", "የመጨረሻ ቀን", "የማመልከቻ የመጨረሻ ቀን", "የማመልከቻ ቀነ ገደብ", "ቀነ ገደብ"};
    private static final String[] TYPE = {"type", "job type", "employment type",
        "opportunity type", "contract type"};
    private static final String[] ARRANGEMENT = {"work arrangement", "work mode",
        "work type", "workplace type"};
    private static final String[] FIELD = {"field", "category", "job category", "sector",
        "department"};
    private static final String[] DURATION = {"duration", "period", "contract period"};
    private static final String[] ELIGIBILITY = {"requirement", "requirements",
        "job requirements", "qualification", "qualifications", "eligibility",
        "who can apply", "education", "education level", "experience",
        "የትምህርት ደረጃ", "ተፈላጊ ችሎታ", "የስራ ልምድ", "የሥራ ልምድ", "መስፈርት", "መስፈርቶች"};
    private static final String[] SKILLS = {"skills", "required skills", "key skills"};
    private static final String[] DESCRIPTION = {"description", "job description",
        "job summary", "summary", "about the job", "about the internship",
        "about the role", "responsibilities", "duties and responsibilities", "details"};
    private static final String[] APPLY = {"apply", "how to apply", "apply here",
        "apply now", "apply link", "application link", "apply via", "apply at", "link",
        "send your cv to", "email", "ለማመልከት", "የማመልከቻ ሊንክ"};
    // Not used, but they show where the part before them ends.
    private static final String[] OTHER = {"salary", "number of positions", "quantity",
        "gender", "note", "contact", "phone", "date posted", "posted on", "benefits",
        "reference", "about the company", "about us", "required no", "required number",
        "number required", "no of positions", "exp", "ደመወዝ", "ብዛት", "ተፈላጊ ብዛት", "ፆታ", "ስልክ"};

    private static final String[][] SHORT_LABELS = {TITLE, ORGANIZATION, LOCATION, DEADLINE,
        TYPE, ARRANGEMENT, FIELD, DURATION, OTHER};
    /** The text of these goes on over several lines, until the next label. */
    private static final String[][] LONG_LABELS = {ELIGIBILITY, SKILLS, DESCRIPTION, APPLY};

    // ---------- Other words ----------

    private static final String[] DEADLINE_PHRASES = {"deadline", "apply before", "apply by",
        "apply until", "no later than", "closes on"};
    /** A line with one of these and a number probably names a deadline. */
    private static final String[] DEADLINE_SIGNS = {"deadline", "closing date", "last date",
        "last day", "ማብቂያ", "ቀነ ገደብ", "የመጨረሻ ቀን"};
    private static final String[] NO_FIXED_DEADLINE = {"until filled", "open until", "rolling"};
    private static final String[] EMPTY_VALUES = {"", "n a", "na", "none", "not stated",
        "not specified", "unknown", "tbd"};
    private static final String[] ETHIOPIAN_CALENDAR = {"e c", "ec", "ዓ ም", "ዓም"};
    private static final String[] OTHER_CALENDAR = {"g c", "gc", "gregorian"};
    private static final int MAX_DEADLINE_TEXT = 100;
    private static final String[] HEADINGS = {"vacancy", "vacancy announcement", "new vacancy",
        "job vacancy", "job alert", "new job", "we are hiring", "internship opportunity",
        "internship", "new internship", "opportunity", "announcement"};
    private static final String[] PLACE_WORDS = {"remote", "fully remote", "hybrid", "online",
        "work from home", "on site", "onsite", "in person", "office based"};
    /** Other names of countries, each followed by the official one. */
    private static final String[] COUNTRY_NAMES = {"usa", "United States",
        "us", "United States", "united states of america", "United States",
        "uk", "United Kingdom", "uae", "United Arab Emirates"};

    // ---------- The main method ----------

    /**
     * Usually finds one opportunity, sometimes several, sometimes none.
     * The ID is made from the announcement and a number. Doing the same
     * announcement again gives the same IDs, so it never creates copies.
     */
    public List<Opportunity> extract(RawAnnouncement raw) {
        List<String> lines = cleanLines(raw.getText());
        int closing = findClosingPart(lines, findParagraphs(raw.getText()));
        List<List<String>> parts = split(lines, closing);
        List<Opportunity> found = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            String id = raw.getId() + "-" + (i + 1);
            Opportunity opportunity = read(raw, parts.get(i), id, parts.size() == 1);
            if (opportunity != null) {
                doubtNumberedList(raw, opportunity, lines, closing, i);
                found.add(opportunity);
            }
        }
        if (raw.getText().isBlank()) {
            raw.addProblem("No opportunity was recognized. There is no text, "
                    + "perhaps only a picture.");
        } else if (found.isEmpty()) {
            raw.addProblem("No opportunity was recognized. It may be a greeting, "
                    + "an advert or an unusual format.");
        }
        return found;
    }

    /** Fills one Opportunity, one field after another. Null means no title. */
    private Opportunity read(RawAnnouncement raw, List<String> lines, String id,
                             boolean isAlone) {
        String title = findValue(lines, TITLE);
        boolean guessed = (title == null);
        title = guessed ? guessTitle(lines) : withoutNumber(title);
        if (title == null || (guessed && !looksLikeOpportunity(lines))) {
            return null;
        }
        Opportunity opportunity = new Opportunity(id, title);
        if (guessed) {
            doubt(raw, opportunity, "the title was guessed from the first line");
        }
        opportunity.setOrganization(findValue(lines, ORGANIZATION));
        if (countLabels(lines, ORGANIZATION) > 1) {
            doubt(raw, opportunity, "more than one organization is named");
        }
        opportunity.setField(findValue(lines, FIELD));
        opportunity.setDuration(findValue(lines, DURATION));
        opportunity.setEligibility(findValue(lines, ELIGIBILITY));
        readPlace(opportunity, lines);
        readSkills(opportunity, lines);
        readDeadline(raw, opportunity, lines);
        readApplicationLink(raw, opportunity, lines, isAlone);
        readDescription(opportunity, lines, guessed);

        opportunity.setDatePublished(raw.getPublishedOn());
        opportunity.setDateCollected(raw.getCollectedOn());
        opportunity.addSource(new SourceReference(raw.getShownSource(), raw.getLink(),
                raw.getCollectedOn()));
        return opportunity;
    }

    private void doubt(RawAnnouncement raw, Opportunity opportunity, String reason) {
        opportunity.setNeedsReview(true);
        raw.addProblem(opportunity.getTitle() + ": " + reason);
    }

    // ---------- Lines and labels ----------

    /** Removes empty lines, bullets, emoji at the start, and channel adverts. */
    private List<String> cleanLines(String text) {
        List<String> lines = new ArrayList<>();
        for (String line : text.split("\n")) {
            String cleaned = cleanLine(line);
            if (!cleaned.isEmpty()) {
                lines.add(cleaned);
            }
        }
        return lines;
    }

    /** The positions, in the clean lines, of lines that follow an empty line. */
    private List<Integer> findParagraphs(String text) {
        List<Integer> starts = new ArrayList<>();
        int position = 0;
        boolean afterEmptyLine = true;
        for (String line : text.split("\n")) {
            if (!cleanLine(line).isEmpty()) {
                if (afterEmptyLine) {
                    starts.add(position);
                }
                afterEmptyLine = false;
                position++;
            } else if (line.isBlank()) {
                afterEmptyLine = true;
            }
        }
        return starts;
    }

    /** Returns "" for a line that is empty or only an advert. */
    private String cleanLine(String line) {
        // The key emoji for 1 is the digit 1 plus two invisible signs.
        String cleaned = line.replace("\uFE0F\u20E3", ". ").replace("\u20E3", ". ")
                .replace("**", "").replace('\u00A0', ' ');
        int start = 0;
        while (start < cleaned.length() && isDecoration(cleaned.codePointAt(start))) {
            start += Character.charCount(cleaned.codePointAt(start));
        }
        cleaned = cleaned.substring(start).trim();
        String simplified = TextTool.simplify(cleaned);
        boolean advert = cleaned.startsWith("#") || cleaned.startsWith("@")
                || simplified.startsWith(" join ") || simplified.startsWith(" follow us ");
        return advert ? "" : cleaned;
    }

    private boolean isDecoration(int character) {
        return !Character.isLetterOrDigit(character) && "#@+(".indexOf(character) == -1;
    }

    /** The label of a line in simplified form, or "" if it has none. */
    private String labelOf(String line) {
        String text = withoutNumber(line);
        int end = endOfLabel(text);
        if (end != -1) {
            return TextTool.simplify(text.substring(0, end)).trim();
        }
        String whole = TextTool.simplify(text).trim();   // "Requirements" alone
        return isIn(whole, LONG_LABELS) ? whole : "";
    }

    private String valueOf(String line) {
        String text = withoutNumber(line);
        int end = endOfLabel(text);
        return (end == -1) ? "" : text.substring(end + 1).trim();
    }

    /** Position of the : or - after a label that we know, or -1. */
    private int endOfLabel(String text) {
        int[] ends = {text.indexOf(':'), text.indexOf('-'), text.indexOf('\u2013')};
        for (int end : ends) {
            if (end > 0) {
                String label = TextTool.simplify(text.substring(0, end)).trim();
                if (isIn(label, SHORT_LABELS) || isIn(label, LONG_LABELS)) {
                    return end;
                }
            }
        }
        return -1;
    }

    private boolean isIn(String label, String[][] groups) {
        for (String[] group : groups) {
            if (isIn(label, group)) {
                return true;
            }
        }
        return false;
    }

    /** Overloaded: the same question for one group of labels. */
    private boolean isIn(String label, String[] group) {
        for (String known : group) {
            if (known.equals(label)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The value after one of these labels, or null. A short value is on the
     * same line or on the next one. A long one goes on until the next label.
     */
    private String findValue(List<String> lines, String[] labels) {
        String text = "";
        for (int i = 0; i < lines.size(); i++) {
            String label = labelOf(lines.get(i));
            if (!isIn(label, labels)) {
                continue;
            }
            boolean isLong = isIn(label, LONG_LABELS);
            text = join(text, valueOf(lines.get(i)));
            int next = i + 1;
            while (next < lines.size() && labelOf(lines.get(next)).isEmpty()
                    && (isLong || text.isEmpty())) {
                text = join(text, lines.get(next));
                next++;
            }
            if (!isLong && !text.isEmpty()) {
                break;
            }
        }
        // "Location: N/A" says nothing, just like a missing line.
        return isIn(TextTool.simplify(text).trim(), EMPTY_VALUES) ? null : text;
    }

    private String join(String first, String second) {
        if (first.isEmpty() || second.isEmpty()) {
            return first + second;
        }
        return first + "; " + second;
    }

    // ---------- Several jobs in one announcement ----------

    /**
     * Returns the lines of each job. Details that belong to all of them, such
     * as one shared deadline, are copied to every part.
     */
    private List<List<String>> split(List<String> lines, int closing) {
        List<List<String>> parts = new ArrayList<>();
        List<Integer> starts = findJobStarts(lines);
        if (starts.isEmpty()) {
            parts.add(lines);
            return parts;
        }
        List<String> shared = lines.subList(0, starts.get(0));
        int last = starts.get(starts.size() - 1);
        // "1. A / 2. B / Deadline" is a plain list: what follows is for all.
        boolean plainList = (last - starts.get(0) == starts.size() - 1);
        for (int i = 0; i < starts.size(); i++) {
            int start = starts.get(i);
            int end = (i + 1 < starts.size()) ? starts.get(i + 1)
                    : (plainList ? lines.size() : closing);
            List<String> own = plainList ? lines.subList(last + 1, lines.size())
                    : lines.subList(start + 1, end);
            List<String> part = new ArrayList<>();
            boolean startsWithTitle = !isIn(labelOf(lines.get(start)), ORGANIZATION);
            part.add(startsWithTitle ? "Title: " + jobName(lines.get(start))
                    : lines.get(start));
            part.addAll(own);
            part.add("Note:");   // ends the last long part before the shared lines
            addShared(part, own, shared);
            if (!plainList) {
                addShared(part, own, lines.subList(closing, lines.size()));
            }
            parts.add(part);
        }
        return parts;
    }

    /** What a job says itself always counts more than what is for all jobs. */
    private void addShared(List<String> part, List<String> own, List<String> shared) {
        boolean leaveOut = false;
        for (String line : shared) {
            String label = labelOf(line);
            if (!label.isEmpty()) {
                leaveOut = isIn(label, TITLE) || hasLabel(own, label);
            }
            if (!leaveOut) {
                part.add(line);   // a line without a label belongs to the label above it
            }
        }
    }

    // ---------- Details after a numbered list ----------

    /**
     * "1. Engineer / 2. Accountant / (empty line) / Company: X / Deadline: Y".
     * Where does the part begin that is for all jobs? Details of different
     * jobs must never be mixed, so all of this must be true:
     * - the jobs are numbered, and each one is a single paragraph,
     * - after the last job there is an empty line, and then the company,
     * - no job names a company, or another detail that comes in this part.
     * Otherwise the answer is the end of the text, so nothing is shared.
     */
    private int findClosingPart(List<String> lines, List<Integer> paragraphs) {
        List<Integer> starts = findJobStarts(lines);
        if (!isNumberedWithDetails(lines, starts)) {
            return lines.size();
        }
        int first = starts.get(0);
        int last = starts.get(starts.size() - 1);
        int closing = lines.size();
        for (int paragraph : paragraphs) {
            if (paragraph > first && !starts.contains(paragraph)) {
                closing = paragraph;
                break;
            }
        }
        if (closing <= last || closing == lines.size()
                || !isIn(labelOf(lines.get(closing)), ORGANIZATION)) {
            return lines.size();
        }
        List<String> before = lines.subList(0, closing);
        for (String line : lines.subList(closing, lines.size())) {
            if (hasSameKind(before, labelOf(line))) {
                return lines.size();
            }
        }
        return closing;
    }

    /** "Employer" and "Company" are different labels, but the same kind. */
    private boolean hasSameKind(List<String> lines, String label) {
        for (String[][] groups : new String[][][] {SHORT_LABELS, LONG_LABELS}) {
            for (String[] group : groups) {
                // OTHER holds many kinds, such as the salary and a phone number.
                if (group != OTHER && isIn(label, group) && countLabels(lines, group) > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Not for a plain list "1. A / 2. B", which has always been shared. */
    private boolean isNumberedWithDetails(List<String> lines, List<Integer> starts) {
        if (starts.isEmpty()) {
            return false;
        }
        int last = starts.get(starts.size() - 1);
        return last - starts.get(0) > starts.size() - 1
                && numberOf(lines.get(last)) == starts.size();
    }

    /**
     * If only the last job has a deadline, nobody can know for sure whether
     * it is for the others too. We do not copy it, but we show the words.
     */
    private void doubtNumberedList(RawAnnouncement raw, Opportunity opportunity,
                                   List<String> lines, int closing, int position) {
        List<Integer> starts = findJobStarts(lines);
        if (!isNumberedWithDetails(lines, starts) || closing < lines.size()
                || position == starts.size() - 1 || opportunity.getDeadline() != null
                || opportunity.getDeadlineAsWritten() != null) {
            return;
        }
        String text = findDeadlineText(
                lines.subList(starts.get(starts.size() - 1), lines.size()));
        if (text != null) {
            doubt(raw, opportunity, "only the last job of the list states a deadline: '"
                    + text + "'. It may be for this one too");
            opportunity.setDeadlineAsWritten(shorten(text));
        }
    }

    private String jobName(String line) {
        return isIn(labelOf(line), TITLE) ? valueOf(line) : withoutNumber(line);
    }

    private boolean hasLabel(List<String> lines, String label) {
        for (String line : lines) {
            if (!label.isEmpty() && labelOf(line).equals(label)) {
                return true;
            }
        }
        return false;
    }

    /** The lines where a job begins. Empty when there is only one job. */
    private List<Integer> findJobStarts(List<String> lines) {
        List<Integer> titles = new ArrayList<>();
        List<Integer> organizations = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (isIn(labelOf(lines.get(i)), TITLE) && !valueOf(lines.get(i)).isEmpty()) {
                titles.add(i);
            }
            if (isIn(labelOf(lines.get(i)), ORGANIZATION)) {
                organizations.add(i);
            }
        }
        if (titles.size() > 1) {
            // "Company: A, Position: X, Company: B, Position: Y": each job
            // begins with its company, not with its title.
            boolean companyFirst = organizations.size() == titles.size()
                    && organizations.get(0) < titles.get(0);
            return companyFirst ? organizations : titles;
        }
        List<Integer> numbered = new ArrayList<>();
        boolean inLongPart = false;
        boolean partHasNumbers = false;   // "Requirements: 1. ... 2. ..."
        for (int i = 0; i < lines.size(); i++) {
            String label = labelOf(lines.get(i));
            if (!label.isEmpty()) {
                inLongPart = isIn(label, LONG_LABELS);
                partHasNumbers = false;
                continue;
            }
            int number = numberOf(lines.get(i));
            if (inLongPart && number == 1) {
                partHasNumbers = true;
            }
            boolean canBeJob = !inLongPart || (number > 1 && !partHasNumbers);
            if (canBeJob && number == numbered.size() + 1) {
                numbered.add(i);
                inLongPart = false;
            }
        }
        return (numbered.size() > 1) ? numbered : new ArrayList<>();
    }

    /** 2 for "2. Accountant" or "2) Accountant", and 0 for other lines. */
    private int numberOf(String line) {
        int end = 0;
        while (end < line.length() && end < 2 && Character.isDigit(line.charAt(end))) {
            end++;
        }
        if (end == 0 || end + 1 >= line.length()
                || (line.charAt(end) != '.' && line.charAt(end) != ')')
                || Character.isDigit(line.charAt(end + 1))) {   // "1.5 years"
            return 0;
        }
        return Integer.parseInt(line.substring(0, end));
    }

    private String withoutNumber(String line) {
        if (numberOf(line) == 0) {
            return line;
        }
        String rest = line.substring(2).trim();   // after "1." or "1" of "12."
        return rest.startsWith(".") || rest.startsWith(")") ? rest.substring(1).trim() : rest;
    }

    // ---------- Title ----------

    private String guessTitle(List<String> lines) {
        for (String line : lines) {
            String simplified = TextTool.simplify(line).trim();
            if (labelOf(line).isEmpty() && !isIn(simplified, HEADINGS)
                    && simplified.length() >= 4 && line.length() <= 120
                    && TextTool.linksIn(line).isEmpty()) {
                return line;
            }
        }
        return null;
    }

    /** A guessed title is only trusted when there is more evidence. */
    private boolean looksLikeOpportunity(List<String> lines) {
        String all = String.join(" ", lines);
        return OpportunityClassifier.mentionsOpportunity(all)
                && (findValue(lines, ORGANIZATION) != null || findDeadlineText(lines) != null);
    }

    // ---------- Place, skills, description ----------

    /**
     * "Addis Ababa, Ethiopia (Hybrid)" holds a city, a country and more.
     * Several places are separated by ; signs. A country is chosen only when
     * all of them are in the same one. Otherwise the whole text is shown.
     */
    private void readPlace(Opportunity opportunity, List<String> lines) {
        String place = findValue(lines, LOCATION);
        String cities = "";
        HashSet<String> countries = new HashSet<>();   // "" for a place without one
        if (place != null) {
            for (String one : place.split(";")) {
                String city = "";
                String country = "";
                for (String part : one.split("[,()|]| - ")) {
                    if (part.isBlank() || isIn(TextTool.simplify(part).trim(), PLACE_WORDS)) {
                        continue;
                    }
                    if (countryIn(part.trim()) != null) {
                        country = countryIn(part.trim());
                    } else {
                        city = city.isEmpty() ? part.trim() : city + ", " + part.trim();
                    }
                }
                if (!city.isEmpty() || !country.isEmpty()) {
                    countries.add(country);
                    cities = city.isEmpty() ? cities : join(cities, city);
                }
            }
        }
        if (countries.size() == 1) {
            opportunity.setCity(cities);
            opportunity.setCountry(countries.iterator().next());
        } else if (countries.size() > 1) {
            opportunity.setCity(place);
        }
        String title = opportunity.getTitle();
        int bracket = title.indexOf('(');   // "Editor (Remote)", not "Remote Sensing"
        opportunity.setArrangement(arrangementIn(TextTool.simplify(place)
                + TextTool.simplify(findValue(lines, ARRANGEMENT))
                + TextTool.simplify(findValue(lines, TYPE))
                + TextTool.simplify(bracket == -1 ? null : title.substring(bracket))));
    }

    private WorkArrangement arrangementIn(String simplified) {
        String[] remoteWords = {"remote", "work from home", "online"};
        String[] officeWords = {"on site", "onsite", "in person", "office based"};
        boolean remote = TextTool.containsAny(simplified, remoteWords);
        boolean office = TextTool.containsAny(simplified, officeWords);
        if (simplified.contains(" hybrid ")) {
            return WorkArrangement.HYBRID;
        }
        if (remote == office) {
            return WorkArrangement.NOT_STATED;   // nothing found, or both
        }
        return remote ? WorkArrangement.REMOTE : WorkArrangement.ON_SITE;
    }

    /** The official English name, which Java knows, or null. */
    private String countryIn(String text) {
        for (String code : Locale.getISOCountries()) {
            String name = Locale.of("", code).getDisplayCountry(Locale.ENGLISH);
            if (name.equalsIgnoreCase(text)) {
                return name;
            }
        }
        for (int i = 0; i < COUNTRY_NAMES.length; i += 2) {
            if (COUNTRY_NAMES[i].equals(TextTool.simplify(text).trim())) {
                return COUNTRY_NAMES[i + 1];
            }
        }
        return null;
    }

    private void readSkills(Opportunity opportunity, List<String> lines) {
        String skills = findValue(lines, SKILLS);
        if (skills != null) {
            for (String skill : skills.split("[,;]")) {
                opportunity.addRequiredSkill(skill);
            }
        }
    }

    /**
     * An announcement without labels keeps its whole text as description, so
     * the student can read what this class did not understand.
     */
    private void readDescription(Opportunity opportunity, List<String> lines,
                                 boolean withoutLabels) {
        String type = findValue(lines, TYPE);
        String description = withoutLabels ? String.join("\n", lines)
                : findValue(lines, DESCRIPTION);
        String apply = findValue(lines, APPLY);
        String text = (type == null) ? "" : TYPE_LINE + type;
        if (description != null) {
            text += (text.isEmpty() ? "" : "\n") + description;
        }
        if (!withoutLabels && apply != null && opportunity.getApplicationLink() == null) {
            text += (text.isEmpty() ? "" : "\n") + APPLY_LINE + apply;
        }
        opportunity.setDescription(text);
    }

    // ---------- Application link ----------

    private void readApplicationLink(RawAnnouncement raw, Opportunity opportunity,
                                     List<String> lines, boolean isAlone) {
        String apply = findValue(lines, APPLY);
        String all = String.join(" ", lines);
        List<String> links = TextTool.linksIn(apply);
        if (links.isEmpty()) {
            links = TextTool.linksIn(all);
        }
        if (links.isEmpty() && !raw.getExtraLinks().isEmpty()) {
            if (!isAlone) {
                doubt(raw, opportunity, "the link outside the text may belong to another job");
                return;
            }
            links = TextTool.linksIn(String.join(" ", raw.getExtraLinks()));
        }
        if (links.size() > 1) {
            doubt(raw, opportunity, "there are several links, so none was chosen");
        } else if (links.size() == 1) {
            opportunity.setApplicationLink(links.get(0));
        } else {
            String email = TextTool.emailIn(apply);
            opportunity.setApplicationLink(email == null ? TextTool.emailIn(all) : email);
        }
    }

    // ---------- Deadline ----------

    private void readDeadline(RawAnnouncement raw, Opportunity opportunity,
                              List<String> lines) {
        String text = findDeadlineText(lines);
        if (text == null) {
            findLostDeadline(raw, opportunity, lines);
            return;
        }
        String simplified = TextTool.simplify(text);
        List<LocalDate> dates = TextTool.datesIn(text);
        List<LocalDate> ethiopian = EthiopianDate.findIn(text);
        boolean oneLabel = countLabels(lines, DEADLINE) <= 1;
        if (oneLabel && isOneEthiopianDay(simplified, ethiopian, dates)) {
            opportunity.setDeadline(ethiopian.get(0));
            opportunity.setDeadlineAsWritten(shorten(text));   // show both dates
        } else if (oneLabel && ethiopian.isEmpty() && dates.size() == 1
                && !TextTool.containsAny(simplified, ETHIOPIAN_CALENDAR)) {
            opportunity.setDeadline(dates.get(0));
            LocalDate announced = (raw.getPublishedOn() == null)
                    ? raw.getCollectedOn() : raw.getPublishedOn();
            if (dates.get(0).isBefore(announced)) {
                // For example 30/04/2019, which is probably an Ethiopian year.
                // The validator removes the date, but the words stay.
                opportunity.setDeadlineAsWritten(shorten(text));
            }
        } else if (!dates.isEmpty() || !ethiopian.isEmpty()
                || !TextTool.containsAny(simplified, NO_FIXED_DEADLINE)) {
            // Guessing here could make a student miss the real deadline.
            doubt(raw, opportunity, "the deadline is unclear: '" + text + "'");
            opportunity.setDeadlineAsWritten(shorten(text));
        }
    }

    /**
     * Exactly one Ethiopian date with the name of its month. If a second date
     * is written next to it, such as "Tahsas 30, 2019 E.C. (January 8, 2027)",
     * it must be the same day. Otherwise one of them is wrong.
     */
    private boolean isOneEthiopianDay(String simplified, List<LocalDate> ethiopian,
                                      List<LocalDate> others) {
        if (ethiopian.size() != 1 || others.size() > 1) {
            return false;
        }
        if (others.isEmpty()) {
            return !TextTool.containsAny(simplified, OTHER_CALENDAR);
        }
        return others.get(0).equals(ethiopian.get(0));
    }

    private String shorten(String text) {
        return (text.length() <= MAX_DEADLINE_TEXT)
                ? text : text.substring(0, MAX_DEADLINE_TEXT) + "...";
    }

    /**
     * We found no deadline. But is there a line that looks like one? Then we
     * say so. "Not stated" would be wrong, and the student could be too late.
     */
    private void findLostDeadline(RawAnnouncement raw, Opportunity opportunity,
                                  List<String> lines) {
        for (String line : lines) {
            String simplified = TextTool.simplify(line);
            boolean sign = TextTool.containsAny(simplified, DEADLINE_SIGNS)
                    || EthiopianDate.namesMonth(line);
            if (sign && simplified.matches(".*[0-9].*") && !isIn(labelOf(line), OTHER)
                    && !TextTool.containsAny(simplified, NO_FIXED_DEADLINE)) {
                doubt(raw, opportunity, "a deadline may be named here: '" + line + "'");
                opportunity.setDeadlineAsWritten(shorten(line));
                return;
            }
        }
    }

    private String findDeadlineText(List<String> lines) {
        String text = findValue(lines, DEADLINE);
        if (text != null) {
            return text;
        }
        for (String line : lines) {
            if (TextTool.containsAny(TextTool.simplify(line), DEADLINE_PHRASES)
                    && (!TextTool.datesIn(line).isEmpty()
                    || !EthiopianDate.findIn(line).isEmpty())) {
                return line;
            }
        }
        return null;
    }

    private int countLabels(List<String> lines, String[] labels) {
        int count = 0;
        for (String line : lines) {
            if (isIn(labelOf(line), labels)) {
                count++;
            }
        }
        return count;
    }
}
