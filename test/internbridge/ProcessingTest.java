package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;
import static org.junit.Assert.fail;

import internbridge.exception.DataStorageException;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import internbridge.model.ProcessingStatus;
import internbridge.model.RawAnnouncement;
import internbridge.model.WorkArrangement;
import internbridge.service.DuplicateDetector;
import internbridge.service.EthiopianDate;
import internbridge.service.OpportunityExtractor;
import internbridge.service.OpportunityProcessor;
import internbridge.service.OpportunityValidator;
import internbridge.service.SearchService;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The validator, the duplicate detector and the whole processing line. */
public class ProcessingTest {
    private static final LocalDate TODAY = LocalDate.now();
    private static final String SOON = TODAY.plusDays(20).toString();
    private static final String LATER = TODAY.plusDays(30).toString();
    private static final String GOOD = "Position: IT Intern\nCompany: Example Tech PLC\n"
            + "Location: Addis Ababa\nDeadline: " + SOON
            + "\nApply: https://example.com/apply/1";

    private Path folder;
    private Repository<RawAnnouncement> announcements;
    private Repository<Opportunity> opportunities;
    private OpportunityProcessor processor;

    @Before
    public void setUp() throws Exception {
        folder = Files.createTempDirectory("internbridge-processing");
        restart();
    }

    @After
    public void deleteFolder() {
        for (File each : folder.toFile().listFiles()) {
            each.delete();
        }
        folder.toFile().delete();
    }

    private void restart() {
        announcements = new JsonRepository<>(
                folder.resolve("announcements.json"), RawAnnouncement[].class);
        opportunities = new JsonRepository<>(
                folder.resolve("opportunities.json"), Opportunity[].class);
        processor = new OpportunityProcessor(announcements, opportunities);
    }

    private RawAnnouncement announcement(String source, String id, String text) {
        RawAnnouncement raw = new RawAnnouncement(source, id, text, TODAY);
        raw.setLink("https://example.com/" + source + "/" + id);
        return raw;
    }

    private int receive(RawAnnouncement... incoming) throws Exception {
        List<RawAnnouncement> list = new ArrayList<>();
        for (RawAnnouncement each : incoming) {
            list.add(each);
        }
        return processor.receive(list);
    }

    /** Receives and processes one announcement and returns it as stored. */
    private RawAnnouncement process(String source, String id, String text) throws Exception {
        receive(announcement(source, id, text));
        processor.processWaiting();
        return announcements.findById(source + "#" + id);
    }

    private int listings() throws Exception {
        return opportunities.findAll().size();
    }

    // ---------- Valid announcements ----------

    @Test
    public void aGoodAnnouncementIsPublishedWithoutAnAdministrator() throws Exception {
        RawAnnouncement raw = process("A", "1", GOOD);
        assertEquals(ProcessingStatus.PROCESSED, raw.getStatus());
        assertTrue(raw.getProblems().isEmpty());
        List<Opportunity> found = new SearchService(opportunities).search("it intern addis");
        assertEquals(1, found.size());
        assertFalse(found.get(0).isNeedsReview());
        assertEquals(OpportunityType.INTERNSHIP, found.get(0).getType());
        assertEquals("https://example.com/A/1", found.get(0).getSources().get(0).getLink());
        assertEquals(found.get(0).getId(), raw.getOpportunityIds().get(0));
    }

    @Test
    public void theOriginalIsStoredBeforeAnythingElse() throws Exception {
        assertEquals(1, receive(announcement("A", "1", GOOD)));
        assertEquals(0, listings());
        restart();
        RawAnnouncement stored = announcements.findById("A#1");
        assertEquals(GOOD, stored.getText());
        assertEquals("A", stored.getSourceName());
        assertEquals(TODAY, stored.getCollectedOn());
        assertEquals(ProcessingStatus.RECEIVED, stored.getStatus());
        assertEquals(1, processor.processWaiting().size());
        assertEquals("the text is still there", GOOD, announcements.findById("A#1").getText());
    }

    @Test
    public void theSourceNameMakesNoDifference() throws Exception {
        process("Telegram", "1", GOOD);
        process("Any website", "x-9", GOOD.replace("IT Intern", "Law Intern")
                .replace("apply/1", "apply/2"));
        List<Opportunity> all = opportunities.findAll();
        assertEquals(2, all.size());
        assertEquals(all.get(0).getOrganization(), all.get(1).getOrganization());
        assertEquals(all.get(0).getDeadline(), all.get(1).getDeadline());
    }

    // ---------- Incomplete and strange announcements ----------

    @Test
    public void anIncompleteAnnouncementIsShownButMarked() throws Exception {
        RawAnnouncement raw = process("A", "1", "Position: Accountant\nDeadline: soon");
        assertEquals(ProcessingStatus.NEEDS_REVIEW, raw.getStatus());
        assertEquals(3, raw.getProblems().size());   // organization, deadline, apply
        Opportunity listing = new SearchService(opportunities).search("accountant").get(0);
        assertTrue(listing.isNeedsReview());
        assertNull(listing.getOrganization());
        assertNull(listing.getDeadline());
        assertTrue(processor.findMissing(listing).contains("city"));
    }

    @Test
    public void aGreetingIsKeptForReviewWithoutAListing() throws Exception {
        RawAnnouncement raw = process("A", "1", "Happy holidays!");
        assertEquals(ProcessingStatus.NEEDS_REVIEW, raw.getStatus());
        assertEquals("Happy holidays!", raw.getText());
        assertTrue(raw.getOpportunityIds().isEmpty());
        assertEquals(0, listings());
        assertTrue("it is not tried again", processor.processWaiting().isEmpty());
    }

    @Test
    public void malformedTextsNeverStopTheProcessing() throws Exception {
        String[] texts = {"", ":::", "Position:", "Deadline:", "1.", "1.\n2.\n3.", "- : -",
            "Position: 🎉", "Apply: http://", "Position: x\nApply: https://", "\u0000\u0007",
            "Position: Intern\nDeadline: 99/99/9999", "Location: ,,,(((|||",
            "Position: Intern\nLocation: ()", "A".repeat(20000), "\uD83C", "12) \n12) x"};
        RawAnnouncement[] all = new RawAnnouncement[texts.length + 1];
        for (int i = 0; i < texts.length; i++) {
            all[i] = announcement("A", "bad" + i, texts[i]);
        }
        all[texts.length] = announcement("A", "good", GOOD);
        receive(all);
        assertEquals(texts.length + 1, processor.processWaiting().size());
        for (RawAnnouncement each : announcements.findAll()) {
            assertFalse(each.getText() + each.getProblems(),
                    each.getStatus() == ProcessingStatus.FAILED);
        }
        assertEquals(ProcessingStatus.PROCESSED,
                announcements.findById("A#good").getStatus());
    }

    // ---------- Failures ----------

    /** Stands for a programming mistake that nobody has found yet. */
    private static class BrokenExtractor extends OpportunityExtractor {
        @Override
        public List<Opportunity> extract(RawAnnouncement raw) {
            if (raw.getText().contains("IT Intern")) {
                throw new IllegalStateException("test failure");
            }
            return super.extract(raw);
        }
    }

    @Test
    public void aFailureKeepsTheAnnouncementAndDoesNotStopTheOthers() throws Exception {
        receive(announcement("A", "1", GOOD),
                announcement("A", "2", GOOD.replace("IT Intern", "Law Intern")));
        OpportunityProcessor broken =
                new OpportunityProcessor(announcements, opportunities, new BrokenExtractor());
        broken.processWaiting();
        RawAnnouncement failed = announcements.findById("A#1");
        assertEquals(ProcessingStatus.FAILED, failed.getStatus());
        assertEquals(GOOD, failed.getText());
        assertTrue(failed.getProblems().get(0).contains("test failure"));
        assertEquals(1, listings());

        restart();                              // the mistake was repaired
        processor.processWaiting();
        assertEquals(ProcessingStatus.PROCESSED, announcements.findById("A#1").getStatus());
        assertEquals(2, listings());
    }

    @Test
    public void afterThreeFailuresItWaitsForAPersonButIsNotDeleted() throws Exception {
        receive(announcement("A", "1", GOOD));
        OpportunityProcessor broken =
                new OpportunityProcessor(announcements, opportunities, new BrokenExtractor());
        for (int i = 1; i <= 3; i++) {
            assertEquals(1, broken.processWaiting().size());
        }
        assertEquals(0, broken.processWaiting().size());
        assertEquals(3, announcements.findById("A#1").getAttempts());
        assertEquals(GOOD, announcements.findById("A#1").getText());
    }

    @Test
    public void aDamagedListingFileLeavesTheAnnouncementsWaiting() throws Exception {
        receive(announcement("A", "1", GOOD));
        String[] damaged = {"[{ broken", "[{\"id\":\"x\",\"title\":\"T\",\"deadline\":\"soon\"}]"};
        for (String text : damaged) {
            Files.writeString(folder.resolve("opportunities.json"), text);
            try {
                processor.processWaiting();
                fail("The damaged file should be reported.");
            } catch (DataStorageException e) {
                assertEquals(text, Files.readString(folder.resolve("opportunities.json")));
                assertEquals(0, announcements.findById("A#1").getAttempts());
            }
        }
        Files.delete(folder.resolve("opportunities.json"));
        processor.processWaiting();
        assertEquals(1, listings());
    }

    @Test
    public void stoppingBetweenTheTwoSavesDoublesNothing() throws Exception {
        receive(announcement("A", "1", GOOD), announcement("B", "9", GOOD));
        String waiting = Files.readString(folder.resolve("announcements.json"));
        processor.processWaiting();
        String listing = Files.readString(folder.resolve("opportunities.json"));
        // As if the power failed before the announcements were marked.
        Files.writeString(folder.resolve("announcements.json"), waiting);
        restart();
        assertEquals(2, processor.processWaiting().size());
        assertEquals(listing, Files.readString(folder.resolve("opportunities.json")));
    }

    // ---------- Received again, or edited ----------

    @Test
    public void theSameAnnouncementIsIgnoredTheSecondTime() throws Exception {
        process("A", "1", GOOD);
        restart();
        assertEquals(0, receive(announcement("A", "1", GOOD)));
        assertTrue(processor.processWaiting().isEmpty());
        assertEquals(1, listings());
    }

    @Test
    public void anEditUpdatesTheListingAndKeepsTheOldText() throws Exception {
        process("A", "1", GOOD);
        process("B", "5", GOOD);                       // a second source
        Opportunity hidden = opportunities.findAll().get(0);
        hidden.setHidden(true);                        // by an administrator
        opportunities.save(hidden);

        RawAnnouncement raw = process("A", "1", GOOD.replace(SOON, LATER));
        assertEquals(1, listings());
        Opportunity listing = opportunities.findAll().get(0);
        assertEquals(LocalDate.parse(LATER), listing.getDeadline());
        assertEquals("the second source stays", 2, listing.getSources().size());
        assertTrue("hidden stays hidden", listing.isHidden());
        assertEquals(GOOD, raw.getOlderTexts().get(0));
    }

    // ---------- Duplicates in the whole line ----------

    @Test
    public void aDuplicateAddsASourceAndOnlyFillsGaps() throws Exception {
        process("A", "1", GOOD);
        RawAnnouncement second = process("B", "7", "Title: IT Internship\nEmployer: Example Tech\n"
                + "Work mode: Hybrid\nCity: Bole, Addis Ababa\nClosing date: " + SOON
                + "\nApply: http://www.example.com/apply/1/?utm_source=b");
        assertEquals(1, listings());
        Opportunity listing = opportunities.findAll().get(0);
        assertEquals(2, listing.getSources().size());
        assertEquals("IT Intern", listing.getTitle());
        assertEquals("Addis Ababa", listing.getCity());
        assertEquals("this was missing before",
                WorkArrangement.HYBRID, listing.getArrangement());
        assertEquals(listing.getId(), second.getOpportunityIds().get(0));
        assertEquals(ProcessingStatus.PROCESSED, second.getStatus());
    }

    /** Stage 9: a deadline that is filled in brings its Ethiopian words along. */
    @Test
    public void aFilledDeadlineKeepsTheWordsOfTheAnnouncement() throws Exception {
        String ethiopian = null;
        for (int month = 1; month <= 12; month++) {
            for (int day = 1; day <= 30; day++) {
                for (int year = TODAY.getYear() - 8; year <= TODAY.getYear() - 7; year++) {
                    EthiopianDate each = new EthiopianDate(year, month, day);
                    if (each.toLocalDate().equals(TODAY.plusDays(15))) {
                        ethiopian = each.toString();
                    }
                }
            }
        }
        assumeTrue("not in the short month Pagume", ethiopian != null);
        process("A", "1", GOOD.replace("Deadline: " + SOON + "\n", ""));
        assertNull(opportunities.findAll().get(0).getDeadline());
        process("B", "2", GOOD.replace(SOON, ethiopian));
        assertEquals(1, listings());
        assertEquals(TODAY.plusDays(15), opportunities.findAll().get(0).getDeadline());
        assertEquals(ethiopian, opportunities.findAll().get(0).getDeadlineAsWritten());
    }

    @Test
    public void duplicatesInTheSameRoundAreFoundToo() throws Exception {
        receive(announcement("A", "1", GOOD), announcement("A", "2", GOOD),
                announcement("B", "1", GOOD));
        processor.processWaiting();
        assertEquals(1, listings());
        assertEquals(3, opportunities.findAll().get(0).getSources().size());
        assertEquals(3, announcements.findAll().size());
    }

    @Test
    public void aPossibleDuplicateIsKeptAndMarked() throws Exception {
        process("A", "1", GOOD);
        RawAnnouncement second = process("A", "2", GOOD.replace(SOON, LATER));
        assertEquals("another deadline may be a second round", 2, listings());
        assertEquals(ProcessingStatus.NEEDS_REVIEW, second.getStatus());
        assertTrue(second.getProblems().get(0).contains("may be the same as 'IT Intern"));
        assertFalse(opportunities.findAll().get(0).isNeedsReview());
        assertTrue(opportunities.findAll().get(1).isNeedsReview());
    }

    // ---------- DuplicateDetector alone ----------

    private Opportunity listing(String title, String organization, String city,
                                Integer days, String link) {
        Opportunity o = new Opportunity("id-" + title, title);
        o.setOrganization(organization);
        o.setCity(city);
        o.setDeadline(days == null ? null : TODAY.plusDays(days));
        o.setApplicationLink(link);
        return o;
    }

    /** "same", "possible" or "different". */
    private String compare(Opportunity one, Opportunity two) {
        DuplicateDetector detector = new DuplicateDetector();
        List<Opportunity> known = new ArrayList<>();
        known.add(two);
        if (detector.findSame(one, known) != null) {
            return "same";
        }
        return detector.findPossible(one, known) != null ? "possible" : "different";
    }

    @Test
    public void similarJobsAreComparedCarefully() {
        String form = "https://docs.google.com/forms/d/e/AbC/viewform";
        Opportunity kilinto = listing("Packaging Operator", "Beer PLC", "Kilinto", 9, null);
        assertEquals("same", compare(kilinto,
                listing("PACKAGING OPERATOR", "Beer P.L.C.", null, null, null)));
        assertEquals("another city", "different", compare(kilinto,
                listing("Packaging Operator", "Beer PLC", "Bedele", 9, null)));
        assertEquals("another company", "different", compare(kilinto,
                listing("Packaging Operator", "Water PLC", "Kilinto", 9, null)));
        assertEquals("three jobs, one form", "different", compare(
                listing("Sales Intern", "Green", null, 9, form),
                listing("Data Clerk", "Green", null, 9, form)));
        assertEquals("one form, two companies", "possible", compare(
                listing("Sales Intern", "First", null, 9, form),
                listing("Sales Intern", "Second", null, 9, form)));
        assertEquals("almost the same title", "possible", compare(kilinto,
                listing("Packaging Operator Assistant", "Beer PLC", null, 9, null)));
        assertEquals("different levels", "different", compare(
                listing("Accountant I", "Bank", null, 9, null),
                listing("Accountant II", "Bank", null, 9, null)));
        assertEquals("company missing, same day", "possible", compare(
                listing("Sales Intern", null, null, 9, null),
                listing("Sales Intern", "Green", null, 9, null)));
        assertEquals("company and deadline missing", "different", compare(
                listing("Accountant", null, null, null, null),
                listing("Accountant", null, null, null, null)));
    }

    /** Found by trying 748 real job titles: these were merged by mistake. */
    @Test
    public void oneDifferentWordMakesADifferentJob() {
        String site = "https://jobs.example.com/search/";
        String[][] titles = {
            {"AI Training Dutch Speaking Project Intern Shop Platform Team 2027 Start",
                "AI Training Finnish Speaking Project Intern Shop Platform Team 2027 Start"},
            {"Nuclear Science and Security Undergraduate Intern Summer 2027",
                "Nuclear Science and Security Graduate Intern Summer 2027"}};
        for (String[] each : titles) {
            assertEquals("different", compare(
                    listing(each[0], "Example", "Dublin", null, site + 1),
                    listing(each[1], "Example", "Dublin", null, site + 2)));
            assertEquals("without links nobody knows", "possible", compare(
                    listing(each[0], "Example", "Dublin", null, null),
                    listing(each[1], "Example", "Dublin", null, null)));
        }
        assertEquals("equal titles on two pages", "possible", compare(
                listing("IT Intern", "Example", null, null, site + 1),
                listing("IT Intern", "Example", null, null, site + 2)));
        assertEquals("the same job on two websites", "same", compare(
                listing("IT Intern", "Example", null, null, site + 1),
                listing("IT Internship", "Example", null, null, "https://other.com/x/9")));
        Opportunity kenya = listing("IT Intern", "Example", null, null, null);
        kenya.setCountry("Kenya");
        Opportunity ethiopia = listing("IT Intern", "Example", null, null, null);
        ethiopia.setCountry("Ethiopia");
        assertEquals("another country", "different", compare(kenya, ethiopia));
    }

    @Test
    public void linksAreComparedByTheirImportantParts() {
        String[][] same = {
            {"https://example.com/a", "http://www.EXAMPLE.com/a/"},
            {"https://example.com/a?id=1&utm_source=x", "https://example.com/a?id=1#top"},
            {"jobs@example.com", "Jobs@Example.com"}};
        for (String[] each : same) {
            assertEquals(each[1], "same", compare(listing("Intern", null, null, null, each[0]),
                    listing("Intern", null, null, null, each[1])));
        }
        String[][] different = {
            {"https://example.com/a?id=1", "https://example.com/a?id=2"},
            {"https://example.com/forms/AbC", "https://example.com/forms/aBc"},
            {"https://example.com", "https://example.com/"}};     // only a home page
        for (String[] each : different) {
            assertEquals(each[1], "different",
                    compare(listing("Intern", null, null, null, each[0]),
                            listing("Intern", null, null, null, each[1])));
        }
    }

    // ---------- Validator alone ----------

    @Test
    public void impossibleValuesAreRemovedAndReported() {
        OpportunityValidator validator = new OpportunityValidator();
        int[] impossible = {-1, 800};
        for (int days : impossible) {
            Opportunity o = listing("Intern", "Example", null, days, "https://example.com/a");
            assertEquals(1, validator.check(o, TODAY).size());
            assertNull(o.getDeadline());
        }
        Opportunity today = listing("Intern", "Example", null, 0, "https://example.com/a");
        assertTrue(validator.check(today, TODAY).isEmpty());
        assertEquals(TODAY, today.getDeadline());

        String[] badLinks = {"https://", "https://nothing", "ftp://example.com/a", "http://a b.c"};
        for (String link : badLinks) {
            Opportunity o = listing("Intern", "Example", null, 5, link);
            assertEquals(link, 2, validator.check(o, TODAY).size());
            assertNull(o.getApplicationLink());
        }
        assertEquals("a title needs letters", 1, validator.check(
                listing("12345", "Example", null, 5, "a@example.com"), TODAY).size());
    }

    @Test
    public void anAnnouncementThatIsAlreadyOverIsStillCorrect() throws Exception {
        RawAnnouncement raw = announcement("A", "1", GOOD.replace(SOON,
                TODAY.minusDays(3).toString()));
        raw.setPublishedOn(TODAY.minusDays(20));
        receive(raw);
        processor.processWaiting();
        Opportunity listing = opportunities.findAll().get(0);
        assertTrue(listing.isExpired());
        assertFalse(listing.isNeedsReview());
    }

    @Test
    public void missingDetailsAreNamed() {
        List<String> missing = new OpportunityValidator()
                .findMissing(new Opportunity("x", "Intern"));
        assertEquals(10, missing.size());
        assertTrue(missing.contains("deadline"));
        assertTrue(missing.contains("audience"));
    }

    // ---------- The sample announcements ----------

    @Test
    public void theSampleAnnouncementsGiveTheExpectedResult() throws Exception {
        Repository<RawAnnouncement> samples = new JsonRepository<>(
                Path.of("sample", "sample-announcements.json"), RawAnnouncement[].class);
        assertEquals(10, processor.receive(samples.findAll()));
        processor.processWaiting();
        assertEquals(9, listings());
        int unsure = 0;
        for (RawAnnouncement each : announcements.findAll()) {
            assertFalse(each.getStatus() == ProcessingStatus.FAILED);
            if (each.getStatus() == ProcessingStatus.NEEDS_REVIEW) {
                unsure++;
            }
        }
        assertEquals(4, unsure);
    }
}
