package internbridge.service;

import internbridge.model.Audience;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import java.util.ArrayList;
import java.util.List;

/**
 * Decides the type, the field and the audience by looking for words.
 *
 * It is a list of simple rules, not artificial intelligence. So we can
 * always explain why a listing got its category.
 */
public class OpportunityClassifier {
    // The order matters: the first list with a match decides.
    private static final OpportunityType[] TYPES = {
        OpportunityType.INTERNSHIP, OpportunityType.GRADUATE_TRAINEE,
        OpportunityType.SCHOLARSHIP, OpportunityType.TRAINING,
        OpportunityType.FREELANCE, OpportunityType.ENTRY_LEVEL};
    private static final String[][] TYPE_WORDS = {
        {"intern", "interns", "internship", "internships", "ልምምድ"},
        {"graduate trainee", "graduate trainees", "management trainee", "trainee",
            "trainees", "graduate program", "graduate programme"},
        {"scholarship", "scholarships", "fellowship", "fellowships"},
        {"training program", "training programme", "training opportunity",
            "free training", "bootcamp", "short course", "apprenticeship"},
        {"freelance", "freelancer", "freelancers"},
        {"entry level", "junior", "fresh graduate", "fresh graduates",
            "no experience", "0 years", "zero years"}};

    private static final String[] OTHER_WORK_WORDS = {
        "vacancy", "vacancies", "job", "jobs", "hiring", "position", "positions"};

    // The first word of each row is the name of the field.
    private static final String[][] FIELDS = {
        {"Health", "health", "nurse", "nursing", "medical", "pharmacy", "pharmacist"},
        {"Computer Science", "software", "developer", "programmer", "it", "ict",
            "computer", "web", "data", "cybersecurity", "network"},
        {"Engineering", "engineer", "engineering", "electrical", "mechanical", "civil"},
        {"Finance", "finance", "financial", "accountant", "accounting", "audit",
            "auditor", "banking", "banker", "cashier"},
        {"Law", "law", "legal", "lawyer"},
        {"Marketing and communication", "marketing", "sales", "social media",
            "communication", "communications"},
        {"Agriculture", "agriculture", "agricultural", "agronomy", "agronomist"},
        {"Education", "teacher", "teaching", "tutor"},
        {"Supply chain", "supply chain", "procurement", "logistics"},
        {"Administration", "human resource", "human resources", "hr", "secretary",
            "administrative"}};

    private static final String[] STUDENT_WORDS = {
        "student", "students", "undergraduate", "undergraduates", "enrolled", "pursuing"};
    private static final String[] GRADUATE_WORDS = {
        "graduate", "graduates", "graduated"};
    private static final String[] DEGREE_WORDS = {
        "degree", "bachelor", "bachelors", "bsc", "ba", "msc", "diploma"};

    /**
     * Fills in the type, field and audience. Returns what is uncertain,
     * which is an empty list for a clear announcement.
     */
    public List<String> classify(Opportunity opportunity) {
        List<String> doubts = new ArrayList<>();
        chooseType(opportunity, doubts);
        if (opportunity.getField() == null) {
            opportunity.setField(fieldIn(TextTool.simplify(opportunity.getTitle())));
        }
        opportunity.setAudience(audienceOf(opportunity));
        return doubts;
    }

    /** Is this text about work or study at all, or is it only a greeting? */
    public static boolean mentionsOpportunity(String text) {
        String simplified = TextTool.simplify(text);
        return typeIn(simplified) != null
                || TextTool.containsAny(simplified, OTHER_WORK_WORDS);
    }

    /** The title counts first, then a "Type:" line, then the description. */
    private void chooseType(Opportunity opportunity, List<String> doubts) {
        OpportunityType type = typeIn(TextTool.simplify(opportunity.getTitle()));
        String description = opportunity.getDescription();
        if (type == null && description != null
                && description.startsWith(OpportunityExtractor.TYPE_LINE)) {
            type = typeIn(TextTool.simplify(description.split("\n")[0]));
        }
        if (type == null) {
            type = typeIn(TextTool.simplify(description));
            if (type != null) {
                // "You will supervise interns" does not make it an internship.
                doubts.add("the type was guessed from the description");
            }
        }
        opportunity.setType(type == null ? OpportunityType.OTHER : type);
    }

    private static OpportunityType typeIn(String simplified) {
        for (int i = 0; i < TYPES.length; i++) {
            if (TextTool.containsAny(simplified, TYPE_WORDS[i])) {
                return TYPES[i];
            }
        }
        return null;
    }

    private String fieldIn(String simplifiedTitle) {
        for (String[] row : FIELDS) {
            for (int i = 1; i < row.length; i++) {
                if (simplifiedTitle.contains(" " + row[i] + " ")) {
                    return row[0];
                }
            }
        }
        return null;   // not stated
    }

    private Audience audienceOf(Opportunity opportunity) {
        String text = TextTool.simplify(opportunity.getTitle())
                + TextTool.simplify(opportunity.getEligibility())
                + TextTool.simplify(opportunity.getDescription());
        boolean students = TextTool.containsAny(text, STUDENT_WORDS);
        boolean graduates = TextTool.containsAny(text, GRADUATE_WORDS);
        if (students && graduates) {
            return Audience.STUDENTS_AND_GRADUATES;
        }
        if (students) {
            return Audience.CURRENT_STUDENTS;
        }
        if (graduates) {
            return Audience.RECENT_GRADUATES;
        }
        // An internship that asks for a finished degree is for graduates. An
        // ordinary job that asks for a degree may be for experienced people.
        if (opportunity.getType() == OpportunityType.INTERNSHIP
                && TextTool.containsAny(text, DEGREE_WORDS)) {
            return Audience.RECENT_GRADUATES;
        }
        return Audience.NOT_STATED;
    }
}
