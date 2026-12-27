package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import internbridge.model.Audience;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import internbridge.model.RawAnnouncement;
import internbridge.model.WorkArrangement;
import internbridge.service.OpportunityClassifier;
import internbridge.service.OpportunityExtractor;
import internbridge.service.TextTool;
import java.time.LocalDate;
import java.util.List;
import org.junit.Test;

/** Reading announcements: the extractor, the classifier and TextTool. */
public class ExtractionTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);
    private final OpportunityExtractor extractor = new OpportunityExtractor();
    private final OpportunityClassifier classifier = new OpportunityClassifier();
    private RawAnnouncement raw;

    private List<Opportunity> extractAll(String text) {
        raw = new RawAnnouncement("Test source", "1", text, TODAY);
        return extractor.extract(raw);
    }

    private Opportunity extract(String text) {
        List<Opportunity> found = extractAll(text);
        assertEquals("exactly one opportunity", 1, found.size());
        return found.get(0);
    }

    private Opportunity classified(String text) {
        Opportunity opportunity = extract(text);
        classifier.classify(opportunity);
        return opportunity;
    }

    // ---------- One clear announcement ----------

    @Test
    public void everyLabelledFieldIsRead() {
        Opportunity o = extract("📢 Vacancy Announcement\n\n"
                + "🔹 Job Title: Software Development Intern\n"
                + "🏢 Company: Example Tech PLC\n"
                + "📍 Location: Addis Ababa, Ethiopia (Hybrid)\n"
                + "Job Type: Internship\n"
                + "Duration: 3 months\n"
                + "Description: Help the team\ntest the mobile app.\n\n"
                + "Requirements:\n• Third-year student\n• Good English\n"
                + "Skills: Java, SQL\n"
                + "Deadline: December 31st, 2026\n"
                + "Apply: https://example.com/apply/7.\n"
                + "#internship #java\n@examplechannel\nJoin our channel: https://t.me/example");
        assertEquals("Test source#1-1", o.getId());
        assertEquals("Software Development Intern", o.getTitle());
        assertEquals("Example Tech PLC", o.getOrganization());
        assertEquals("Addis Ababa", o.getCity());
        assertEquals("Ethiopia", o.getCountry());
        assertEquals(WorkArrangement.HYBRID, o.getArrangement());
        assertEquals("3 months", o.getDuration());
        assertTrue(o.getDescription().contains("Help the team; test the mobile app."));
        assertEquals("Third-year student; Good English", o.getEligibility());
        assertEquals(2, o.getRequiredSkills().size());
        assertEquals(LocalDate.of(2026, 12, 31), o.getDeadline());
        assertEquals("https://example.com/apply/7", o.getApplicationLink());
        assertEquals("Test source", o.getSources().get(0).getSourceName());
        assertFalse(o.isNeedsReview());
        assertTrue(raw.getProblems().isEmpty());
    }

    @Test
    public void missingDetailsStayNotStated() {
        Opportunity o = extract("Position: Accountant");
        assertNull(o.getOrganization());
        assertNull(o.getCity());
        assertNull(o.getCountry());
        assertNull(o.getDeadline());
        assertNull(o.getApplicationLink());
        assertNull(o.getDescription());
        assertNull(o.getEligibility());
        assertEquals(WorkArrangement.NOT_STATED, o.getArrangement());
    }

    @Test
    public void aCityDoesNotAddACountryThatWasNotStated() {
        Opportunity o = extract("Title: Intern\nLocation: Hawassa");
        assertEquals("Hawassa", o.getCity());
        assertNull(o.getCountry());
    }

    @Test
    public void valuesMayStandOnTheNextLine() {
        Opportunity o = extract("Job Title\n: ignored\nPosition:\nLab Intern\nCompany:\n"
                + "Example University\nDeadline:\n28 December 2026");
        assertEquals("Lab Intern", o.getTitle());
        assertEquals("Example University", o.getOrganization());
        assertEquals(LocalDate.of(2026, 12, 28), o.getDeadline());
    }

    @Test
    public void amharicLabelsAreUnderstood() {
        Opportunity o = classified("የስራ መደብ: የሶፍትዌር ልምምድ\nድርጅት: ምሳሌ ኩባንያ\n"
                + "የስራ ቦታ: አዲስ አበባ\nDeadline: Jan 5, 2027");
        assertEquals("የሶፍትዌር ልምምድ", o.getTitle());
        assertEquals("ምሳሌ ኩባንያ", o.getOrganization());
        assertEquals("አዲስ አበባ", o.getCity());
        assertEquals(OpportunityType.INTERNSHIP, o.getType());
    }

    @Test
    public void windowsLineEndsAndDashesWork() {
        Opportunity o = extract("Position - Bank Intern\r\nCompany - Example Bank\r\n"
                + "Deadline - 2026-12-30\r\n");
        assertEquals("Bank Intern", o.getTitle());
        assertEquals("Example Bank", o.getOrganization());
        assertEquals(LocalDate.of(2026, 12, 30), o.getDeadline());
    }

    // ---------- Announcements without labels ----------

    @Test
    public void aGuessedTitleIsMarkedAndTheTextIsKept() {
        Opportunity o = extract("We are hiring!\nExample Telecom marketing interns\n"
                + "Third-year students are welcome.\n"
                + "Apply before Dec 30, 2026 https://example.com/a/2026/11/05");
        assertEquals("Example Telecom marketing interns", o.getTitle());
        assertTrue(o.isNeedsReview());
        assertTrue(raw.getProblems().get(0).contains("title was guessed"));
        assertEquals("numbers in the link are no date",
                LocalDate.of(2026, 12, 30), o.getDeadline());
        assertTrue(o.getDescription().contains("Third-year students are welcome."));
        assertNull("nobody stated an organization", o.getOrganization());
    }

    @Test
    public void greetingsAdvertsAndEmptyTextsGiveNoListing() {
        String[] texts = {"Happy holidays to all our followers!", "", "   \n \n", "🎉🎉",
            "Join our channel for daily internships https://t.me/example",
            "Good luck to everyone who applied for a job this week.",
            "https://example.com/only-a-link"};
        for (String text : texts) {
            assertTrue(text, extractAll(text).isEmpty());
            assertTrue(raw.getProblems().get(0).contains("No opportunity was recognized"));
            assertEquals("the text is kept", text, raw.getText());
        }
    }

    // ---------- Several jobs in one announcement ----------

    @Test
    public void numberedJobsKeepTheirOwnDetails() {
        List<Opportunity> found = extractAll("Example Research Institute\n"
                + "Company: Example Research Institute\nLocation: Addis Ababa\n\n"
                + "1. Supply Chain Intern\nRequirements:\n- BSc degree\n"
                + "Deadline: Nov 13, 2026\nApply: https://example.com/jobs/1\n\n"
                + "2. Program Accountant\nRequirements:\n1. BA degree\n2. Two years\n"
                + "Deadline: Nov 18, 2026\nApply: https://example.com/jobs/2");
        assertEquals(2, found.size());
        Opportunity first = found.get(0);
        Opportunity second = found.get(1);
        assertEquals("Supply Chain Intern", first.getTitle());
        assertEquals("BSc degree", first.getEligibility());
        assertEquals(LocalDate.of(2026, 11, 13), first.getDeadline());
        assertEquals("https://example.com/jobs/1", first.getApplicationLink());
        assertEquals("Program Accountant", second.getTitle());
        assertEquals(LocalDate.of(2026, 11, 18), second.getDeadline());
        assertEquals("https://example.com/jobs/2", second.getApplicationLink());
        assertEquals("Example Research Institute", second.getOrganization());
        assertEquals("Addis Ababa", second.getCity());
        assertEquals("Test source#1-2", second.getId());
        assertTrue(raw.getProblems().isEmpty());
    }

    @Test
    public void aPlainListSharesTheDetails() {
        List<Opportunity> found = extractAll("Company: Example Foundation\nPositions:\n"
                + "1️⃣ Social Media Intern\n2️⃣ IT Intern\n"
                + "Deadline: November 18, 2026\nApply: https://example.com/form");
        assertEquals(2, found.size());
        for (Opportunity each : found) {
            assertEquals("Example Foundation", each.getOrganization());
            assertEquals(LocalDate.of(2026, 11, 18), each.getDeadline());
            assertEquals("https://example.com/form", each.getApplicationLink());
        }
        assertEquals("IT Intern", found.get(1).getTitle());
    }

    @Test
    public void eachJobKeepsItsOwnCompany() {
        List<Opportunity> found = extractAll("Company: First PLC\nPosition: Law Intern\n\n"
                + "Company: Second PLC\nPosition: IT Intern\nDeadline: Dec 30, 2026");
        assertEquals(2, found.size());
        assertEquals("Law Intern", found.get(0).getTitle());
        assertEquals("First PLC", found.get(0).getOrganization());
        assertNull(found.get(0).getDeadline());
        assertEquals("IT Intern", found.get(1).getTitle());
        assertEquals("Second PLC", found.get(1).getOrganization());
    }

    @Test
    public void numberedRequirementsAreNotJobs() {
        Opportunity o = extract("Position: Accountant\nRequirements:\n1. BA degree\n"
                + "2. 1.5 years of work\n3. Excel\nHow to apply:\n1. Send a CV\n2. Wait\n");
        assertEquals("Accountant", o.getTitle());
        assertTrue(o.getEligibility().contains("BA degree"));
        assertTrue(o.getDescription().contains("Send a CV"));
    }

    // ---------- Deadlines ----------

    @Test
    public void commonDateStylesAreUnderstood() {
        String[] styles = {"December 28, 2026", "Dec 28, 2026", "28 Dec 2026",
            "28th December 2026", "Monday, December 28 2026 at 5:00 PM", "2026-12-28",
            "28/12/2026", "12/28/2026", "28.12.2026"};
        for (String style : styles) {
            assertEquals(style, LocalDate.of(2026, 12, 28),
                    extract("Title: Intern\nDeadline: " + style).getDeadline());
        }
    }

    @Test
    public void unclearDeadlinesAreNeverGuessed() {
        String[] unclear = {"05/06/2027", "December 28", "next Friday", "February 30, 2027",
            "Dec 1, 2026 or Dec 8, 2026", "20/04/2019 E.C.", "ታህሳስ 20"};
        for (String text : unclear) {
            Opportunity o = extract("Title: Intern\nDeadline: " + text);
            assertNull(text, o.getDeadline());
            assertTrue(text, o.isNeedsReview());
            assertTrue(raw.getProblems().get(0).contains(text));
        }
    }

    @Test
    public void openUntilFilledIsNotAProblem() {
        Opportunity o = extract("Title: Intern\nDeadline: Open until filled");
        assertNull(o.getDeadline());
        assertFalse(o.isNeedsReview());
    }

    // ---------- Application links ----------

    @Test
    public void theApplyLinkWinsAndChannelsAreIgnored() {
        Opportunity o = extract("Title: Intern\nAbout us: https://example.com/about\n"
                + "How to apply: https://example.com/form\nMore: https://t.me/jobs");
        assertEquals("https://example.com/form", o.getApplicationLink());
    }

    @Test
    public void severalLinksAreNotGuessed() {
        Opportunity o = extract("Title: Intern\nhttps://example.com/a\nhttps://example.com/b");
        assertNull(o.getApplicationLink());
        assertTrue(raw.getProblems().get(0).contains("several links"));
    }

    @Test
    public void emailAndButtonLinksAreUsed() {
        assertEquals("jobs@example.com", extract("Title: Intern\n"
                + "Send your CV to: jobs@example.com.").getApplicationLink());
        raw = new RawAnnouncement("Test source", "1", "Title: Intern", TODAY);
        raw.addExtraLink("https://example.com/button");
        assertEquals("https://example.com/button",
                extractor.extract(raw).get(0).getApplicationLink());
    }

    @Test
    public void otherWaysToApplyAreKeptInTheDescription() {
        Opportunity o = extract("Title: Intern\nHow to apply: Bring your CV to Bole, room 4");
        assertNull(o.getApplicationLink());
        assertTrue(o.getDescription().contains("How to apply: Bring your CV to Bole, room 4"));
    }

    // ---------- Classification ----------

    @Test
    public void theTitleDecidesTheTypeFirst() {
        assertEquals(OpportunityType.INTERNSHIP, classified("Title: IT Intern").getType());
        assertEquals(OpportunityType.GRADUATE_TRAINEE,
                classified("Title: Graduate Trainee - Production").getType());
        assertEquals(OpportunityType.SCHOLARSHIP, classified(
                "Title: Master's Scholarship\nDescription: includes an internship").getType());
        assertEquals(OpportunityType.TRAINING, classified("Title: Java Bootcamp").getType());
        assertEquals(OpportunityType.FREELANCE, classified("Title: Freelance Writer").getType());
        assertEquals(OpportunityType.ENTRY_LEVEL, classified("Title: Junior Auditor").getType());
        assertEquals(OpportunityType.INTERNSHIP,
                classified("Title: Data Assistant\nJob Type: Internship").getType());
        assertEquals("not every word that begins with intern", OpportunityType.OTHER,
                classified("Title: International Sales Officer").getType());
        assertEquals(OpportunityType.OTHER, classified("Title: Training Officer").getType());
    }

    @Test
    public void aTypeFoundOnlyInTheDescriptionIsUncertain() {
        Opportunity o = extract("Title: Lab Manager\nDescription: You will supervise interns.");
        List<String> doubts = classifier.classify(o);
        assertEquals(1, doubts.size());
        assertTrue(doubts.get(0).contains("guessed"));
    }

    @Test
    public void theFieldComesFromALabelOrTheTitleOrIsNotStated() {
        assertEquals("Health", classified("Title: Nurse\nSector: Health").getField());
        assertEquals("Computer Science", classified("Title: IT Intern").getField());
        assertEquals("Engineering", classified("Title: Civil Engineer").getField());
        assertNull(classified("Title: Office Helper").getField());
    }

    @Test
    public void theAudienceNeedsWordsInTheText() {
        assertEquals(Audience.CURRENT_STUDENTS,
                classified("Title: Intern\nRequirements: third-year students").getAudience());
        assertEquals(Audience.RECENT_GRADUATES,
                classified("Title: Intern\nRequirements: BSc degree completed").getAudience());
        assertEquals(Audience.STUDENTS_AND_GRADUATES, classified(
                "Title: Intern\nRequirements: students or recent graduates").getAudience());
        assertEquals(Audience.NOT_STATED, classified("Title: IT Intern").getAudience());
        assertEquals("a senior job is not for recent graduates", Audience.NOT_STATED,
                classified("Title: Manager\nRequirements: BA degree, 8 years").getAudience());
    }

    @Test
    public void remoteSensingIsNotRemoteWork() {
        assertEquals(WorkArrangement.NOT_STATED,
                extract("Title: Remote Sensing Intern\nDescription: visits to remote areas")
                        .getArrangement());
        assertEquals(WorkArrangement.REMOTE, extract("Title: Editor (Remote)").getArrangement());
        Opportunity o = extract("Title: Editor\nLocation: Remote");
        assertEquals(WorkArrangement.REMOTE, o.getArrangement());
        assertNull(o.getCity());
    }

    // ---------- TextTool ----------

    @Test
    public void textToolHandlesMissingText() {
        assertEquals(" ", TextTool.simplify(null));
        assertEquals(" on site addis ", TextTool.simplify("On-site (Addis)!"));
        assertTrue(TextTool.linksIn(null).isEmpty());
        assertNull(TextTool.emailIn("@channel and me@home"));
    }

    // ---------- Better reading (Stage 9) ----------

    private static final String TWO_JOBS = "Vacancy Announcement\n"
            + "1. Electrical Engineer\n   Required No: 2\n   Exp: 0-2 years\n"
            + "2. Accountant\n   Required No: 1\n";

    @Test
    public void aClosingParagraphIsForAllJobs() {
        String[] posts = {TWO_JOBS + "\n", TWO_JOBS.replace("2. Acc", "\n2. Acc") + "\n"};
        for (String jobs : posts) {
            List<Opportunity> found = extractAll(jobs + "Company: Example Cement\n"
                    + "Location: Derba\nDeadline: January 5, 2027\n"
                    + "Apply: https://example.com/form");
            assertEquals(2, found.size());
            for (Opportunity each : found) {
                assertEquals("Example Cement", each.getOrganization());
                assertEquals("Derba", each.getCity());
                assertNull("a city alone never gives a country", each.getCountry());
                assertEquals(LocalDate.of(2027, 1, 5), each.getDeadline());
                assertEquals("https://example.com/form", each.getApplicationLink());
                assertFalse(each.isNeedsReview());
            }
        }
    }

    @Test
    public void unsureDetailsAreNeverCopiedButReported() {
        String end = "Company: Example Cement\nDeadline: January 5, 2027";
        String[] unsure = {
            TWO_JOBS + end,                                  // no empty line
            TWO_JOBS + "\nDeadline: January 5, 2027",        // no company
            "1. Engineer\nExp: 2 years\n2. Accountant\n" + end,
            // the jobs are more than one paragraph, so an empty line says nothing
            "1. Engineer\n\nExp: 2 years\n\n2. Accountant\n\nExp: 1 year\n\n" + end,
            "1. Engineer\n\nExp: 2 years\n\n2. Accountant\nExp: 1 year\n\n" + end,
            // a job has a place of its own, so the place at the end is not for all
            "1. Engineer\nLocation: Adama\n2. Accountant\nExp: 1\n\n"
                + "Company: Example Cement\nLocation: Jimma\nDeadline: January 5, 2027",
            // the same with other words: a workplace is a location
            "1. Engineer\nWorkplace: Adama\n2. Accountant\nExp: 1\n\n"
                + "Company: Example Cement\nLocation: Jimma\nDeadline: January 5, 2027"};
        for (String text : unsure) {
            List<Opportunity> found = extractAll(text);
            assertEquals(text, 2, found.size());
            assertNull(text, found.get(0).getOrganization());
            assertNull(text, found.get(0).getDeadline());
            assertEquals("the student sees that there is one", "January 5, 2027",
                    found.get(0).getDeadlineAsWritten());
            assertTrue(found.get(0).isNeedsReview());
            assertTrue(raw.getProblems().toString().contains("only the last job of the list"));
            assertEquals(LocalDate.of(2027, 1, 5), found.get(1).getDeadline());
        }
    }

    @Test
    public void anotherEmployerInTheListStopsTheSharing() {
        List<Opportunity> found = extractAll("1. Engineer\nEmployer: First PLC\n"
                + "2. Accountant\nExp: 1\n\nCompany: Second PLC\nLocation: Jimma");
        assertEquals("First PLC", found.get(0).getOrganization());
        assertNull(found.get(0).getCity());
        assertEquals("Second PLC", found.get(1).getOrganization());
    }

    /** If a shared "Requirements" is not used, its lines are not used either. */
    @Test
    public void linesOfAnUnusedSharedPartDoNotGetIntoAnotherPart() {
        List<Opportunity> found = extractAll("Company: Example\nHow to apply:\nBring a CV\n"
                + "Requirements:\n- good English\nLocation: Adama\n"
                + "1. Engineer\nRequirements:\n- BSc degree\nSalary: 1\n"
                + "2. Accountant\nExp: 1");
        assertEquals("BSc degree", found.get(0).getEligibility());
        assertFalse(found.get(0).getDescription(),
                found.get(0).getDescription().contains("English"));
        assertTrue(found.get(0).getDescription().contains("Bring a CV"));
        assertEquals("good English", found.get(1).getEligibility());
    }

    /**
     * 765 announcements with three jobs. Every detail carries the letter of
     * its job, so we see at once if one of them gets into another listing.
     */
    @Test
    public void detailsOfDifferentJobsAreNeverMixed() {
        String[][] orders = {{"C", "L", "D", "R", "A"}, {"L", "R", "C", "D", "A"},
            {"R", "A", "D", "L", "C"}, {"D", "C", "A", "R", "L"}};
        int posts = 0;
        for (String[] order : orders) {
            for (int style = 0; style < 2; style++) {
                for (int missing = 0; missing < 8; missing++) {
                    for (int closing = 0; closing < 3; closing++) {
                        for (int lines = 0; lines < 4; lines++) {
                            // "3 jobs / empty line / Company: X", and no other job
                            // names a company: that IS a closing paragraph.
                            if (style == 0 && missing == 3 && lines == 3
                                    && order[4].equals("C")) {
                                continue;
                            }
                            checkNothingIsMixed(order, style == 0, missing, closing, lines);
                            posts++;
                        }
                    }
                }
            }
        }
        assertEquals(765, posts);
    }

    /**
     * Job number n leaves out its company if bit n of "missing" is set. Empty
     * lines: 0 none, 1 between jobs, 2 between all lines, 3 before a company.
     */
    private void checkNothingIsMixed(String[] order, boolean numbered, int missing,
                                     int closing, int emptyLines) {
        String[] letters = {"qqa", "qqb", "qqc"};
        String text = "";
        for (int i = 0; i < 3; i++) {
            String x = letters[i];
            text += (emptyLines == 1 ? "\n" : "")
                    + (numbered ? (i + 1) + ". Intern " : "Position: Intern ") + x + "\n";
            for (String detail : order) {
                if (detail.equals("C") && (missing >> i) % 2 == 0) {
                    text += (emptyLines == 3 ? "\n" : "") + "Company: Firm " + x + "\n";
                } else if (detail.equals("L")) {
                    text += "Location: Town " + x + "\n";
                } else if (detail.equals("D")) {
                    text += "Deadline: January 1" + (i + 1) + ", 2027\n";
                } else if (detail.equals("R")) {
                    text += "Requirements:\n- degree " + x + "\n- skill " + x + "\n";
                } else if (detail.equals("A")) {
                    text += "Apply: https://example.com/" + x + "\n";
                }
            }
        }
        if (closing == 1) {
            text += "Note: thank you";
        } else if (closing == 2) {
            text += "Contact: 0911";
        }
        if (emptyLines == 2) {
            text = text.replace("\n", "\n\n");
        }
        List<Opportunity> found = extractAll(text);
        assertEquals(text, 3, found.size());
        for (int i = 0; i < 3; i++) {
            Opportunity each = found.get(i);
            String all = each.getTitle() + each.getOrganization() + each.getCity()
                    + each.getEligibility() + each.getApplicationLink() + each.getDescription();
            for (int other = 0; other < 3; other++) {
                boolean allowed = other == i;
                if (!allowed && all.contains(letters[other])) {
                    throw new AssertionError(letters[other] + " is in the listing of "
                            + letters[i] + ": " + all + "\n" + text);
                }
            }
            assertEquals(text, LocalDate.of(2027, 1, 11 + i), each.getDeadline());
        }
    }

    @Test
    public void moreAmharicLabelsAreUnderstood() {
        Opportunity o = classified("የሥራ ማስታወቂያ\n\nየድርጅቱ ስም: ምሳሌ ባንክ\nየሥራ መደብ: ጀማሪ ኦዲተር\n"
                + "የትምህርት ደረጃ: ዲግሪ\nየሥራ ቦታ: አዲስ አበባ\nየማመልከቻ ማብቂያ: ታህሳስ 30/2019\n"
                + "ለማመልከት: https://example.com/a");
        assertEquals("ጀማሪ ኦዲተር", o.getTitle());
        assertEquals("ምሳሌ ባንክ", o.getOrganization());
        assertEquals("ዲግሪ", o.getEligibility());
        assertEquals(LocalDate.of(2027, 1, 8), o.getDeadline());
        assertEquals("ታህሳስ 30/2019", o.getDeadlineAsWritten());
        assertEquals("https://example.com/a", o.getApplicationLink());
        assertNull(o.getCountry());
    }

    /** In Stage 8, this deadline disappeared and nobody was told. */
    @Test
    public void aDeadlineWeCannotReadIsNeverSilent() {
        String[] lines = {"ማመልከቻ የሚቀበለው እስከ ጥር 5 2019 ነው", "Final deadline for all is 5/6",
            "የምዝገባው ማብቂያ 5/5/2019"};
        for (String line : lines) {
            Opportunity o = extract("Position: Intern\nCompany: A\n" + line);
            assertNull(line, o.getDeadline());
            assertEquals(line, line, o.getDeadlineAsWritten());
            assertTrue(line, o.isNeedsReview());
        }
        String[] harmless = {"Date posted: Tahsas 1, 2019", "Able to work under deadline pressure",
            "Deadline: Open until filled", "Salary: 5000"};
        for (String line : harmless) {
            Opportunity o = extract("Position: Intern\nCompany: A\n" + line);
            assertNull(line, o.getDeadlineAsWritten());
            assertFalse(line, o.isNeedsReview());
        }
    }
}
