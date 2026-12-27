package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Audience;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import internbridge.model.SourceReference;
import internbridge.model.WorkArrangement;
import internbridge.service.SearchCriteria;
import internbridge.service.SearchService;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class SearchServiceTest {
    private Path folder;
    private Repository<Opportunity> opportunities;
    private SearchService service;
    private SearchCriteria criteria;

    @Before
    public void setUp() throws Exception {
        folder = Files.createTempDirectory("internbridge-search");
        opportunities = new JsonRepository<>(
                folder.resolve("opportunities.json"), Opportunity[].class);
        service = new SearchService(opportunities);
        criteria = new SearchCriteria();

        Opportunity java = new Opportunity("java", "Software Development Intern");
        java.setOrganization("Example Tech Solutions");
        java.setDescription("Work with the IT team on C# and web pages.");
        java.setCity("Addis Ababa");
        java.setCountry("Ethiopia");
        java.addRequiredSkill("Java");
        java.setType(OpportunityType.INTERNSHIP);
        java.setArrangement(WorkArrangement.HYBRID);
        java.setAudience(Audience.STUDENTS_AND_GRADUATES);
        java.setDeadline(LocalDate.now().plusDays(20));
        opportunities.save(java);

        Opportunity bank = new Opportunity("bank", "Graduate Banker");
        bank.setOrganization("Example Bank S.C.");
        bank.setCity("Adama");
        bank.setCountry("Ethiopia");
        bank.setType(OpportunityType.GRADUATE_TRAINEE);
        bank.setArrangement(WorkArrangement.ON_SITE);
        bank.setAudience(Audience.RECENT_GRADUATES);
        bank.setDeadline(LocalDate.now());                 // still open today
        opportunities.save(bank);

        Opportunity old = new Opportunity("old", "Summer Laboratory Internship");
        old.setCity("Jimma");
        old.setType(OpportunityType.INTERNSHIP);
        old.setAudience(Audience.CURRENT_STUDENTS);
        old.setDeadline(LocalDate.now().minusDays(1));     // expired yesterday
        opportunities.save(old);

        // Only an ID and a title. Everything else is missing.
        opportunities.save(new Opportunity("bare", "የሶፍትዌር ልምምድ"));
    }

    @After
    public void deleteFolder() {
        for (File each : folder.toFile().listFiles()) {
            each.delete();
        }
        folder.toFile().delete();
    }

    /** The IDs of the results in order, for example "bank java". */
    private String ids(List<Opportunity> results) {
        String text = "";
        for (Opportunity each : results) {
            text += each.getId() + " ";
        }
        return text.trim();
    }

    private String find(String words) throws Exception {
        return ids(service.search(words));
    }

    private String find() throws Exception {
        return ids(service.search(criteria));
    }

    // ---------- Words ----------

    @Test
    public void anEmptySearchShowsEverythingActive() throws Exception {
        assertEquals("bank java bare", find(""));
        assertEquals("bank java bare", find("   "));
        assertEquals("bank java bare", find((String) null));
    }

    @Test
    public void wordsAreFoundInEveryImportantField() throws Exception {
        assertEquals("title", "java", find("software"));
        assertEquals("organization", "java", find("solutions"));
        assertEquals("description", "java", find("pages"));
        assertEquals("city", "bank", find("adama"));
        assertEquals("country", "bank java", find("ethiopia"));
        assertEquals("skill", "java", find("java"));
        assertEquals("type", "bank", find("trainee"));
        assertEquals("arrangement", "java", find("hybrid"));
    }

    @Test
    public void capitalLettersDoNotMatter() throws Exception {
        assertEquals("java", find("SOFTWARE"));
        assertEquals("java", find("sOfTwArE"));
        criteria.setLocation("ADDIS ababa");
        assertEquals("java", find());
    }

    @Test
    public void allWordsMustMatchButInAnyFieldAndOrder() throws Exception {
        assertEquals("java", find("addis software"));
        assertEquals("java", find("internships in Addis Ababa"));
        assertEquals("", find("software adama"));
    }

    @Test
    public void shortWordsMustBeWholeWords() throws Exception {
        assertEquals("java", find("IT"));     // not "with" or "Capital"
        assertEquals("java", find("C#"));
        assertEquals("", find("ban"));        // too short to find "Bank"
        assertEquals("bank", find("bank"));
    }

    @Test
    public void amharicWordsAreFoundInsideLongerWords() throws Exception {
        assertEquals("bare", find("ሶፍትዌር"));
    }

    @Test
    public void onlySignsOrLittleWordsAreExplained() throws Exception {
        String[] useless = {"???", "in", "- / -", "the in"};
        for (String each : useless) {
            try {
                service.search(each);
                fail("There is no word in: " + each);
            } catch (InvalidInputException e) {
                assertTrue(e.getMessage().contains("no word"));
            }
        }
    }

    // ---------- Filters ----------

    @Test
    public void eachFilterWorksAlone() throws Exception {
        criteria.setType(OpportunityType.GRADUATE_TRAINEE);
        assertEquals("bank", find());

        criteria = new SearchCriteria();
        criteria.setArrangement(WorkArrangement.HYBRID);
        assertEquals("java", find());
        criteria.setArrangement(WorkArrangement.NOT_STATED);
        assertEquals("bare", find());

        criteria = new SearchCriteria();
        criteria.setLocation("Ethiopia");
        assertEquals("bank java", find());
        criteria.setLocation("Addis Ababa, Ethiopia");
        assertEquals("java", find());
    }

    @Test
    public void theLocationFilterLooksOnlyAtTheLocation() throws Exception {
        criteria.setLocation("Software");   // in a title, not in a place
        assertEquals("", find());
    }

    @Test
    public void theAudienceFilterKeepsListingsThatDoNotSay() throws Exception {
        criteria.setAudience(Audience.CURRENT_STUDENTS);
        assertEquals("java bare", find());
        criteria.setAudience(Audience.RECENT_GRADUATES);
        assertEquals("bank java bare", find());
        criteria.setAudience(Audience.NOT_STATED);
        assertEquals("bare", find());
    }

    @Test
    public void combinedFiltersMustAllMatch() throws Exception {
        criteria.setWords("intern");
        criteria.setLocation("addis");
        criteria.setType(OpportunityType.INTERNSHIP);
        criteria.setArrangement(WorkArrangement.HYBRID);
        criteria.setAudience(Audience.CURRENT_STUDENTS);
        assertEquals("java", find());
        assertEquals(5, criteria.getUsedFilters().size());

        criteria.setArrangement(WorkArrangement.REMOTE);   // one wrong is enough
        assertEquals("", find());
    }

    // ---------- Expired and hidden ----------

    @Test
    public void activeExpiredOrBothCanBeChosen() throws Exception {
        assertEquals("bank java bare", find());
        criteria.setDatesShown(false, true);
        assertEquals("old", find());
        criteria.setDatesShown(true, true);
        assertEquals("bank java bare old", find());   // expired ones come last
        assertTrue(service.search(criteria).get(3).isExpired());
    }

    @Test
    public void nearestDeadlineComesFirstAndNoDeadlineAfterIt() throws Exception {
        Opportunity soon = new Opportunity("soon", "Added last");
        soon.setDeadline(LocalDate.now().plusDays(3));
        opportunities.save(soon);
        Opportunity older = new Opportunity("older", "Expired long ago");
        older.setDeadline(LocalDate.now().minusDays(90));
        opportunities.save(older);
        criteria.setDatesShown(true, true);
        // Changed in Stage 9 (before: "bank soon java bare old older").
        // "java" states Ethiopia, and "soon" states no country.
        assertEquals("bank java soon bare old older", find());
    }

    // ---------- Ethiopia first (Stage 9) ----------

    private Opportunity add(String id, String country, String source, Integer daysLeft,
                            int announcedDaysAgo) throws Exception {
        Opportunity listing = new Opportunity(id, "Zebra " + id);
        listing.setCountry(country);
        listing.setDatePublished(LocalDate.now().minusDays(announcedDaysAgo));
        listing.addSource(new SourceReference(source, "https://example.com/" + id,
                LocalDate.now()));
        if (daysLeft != null) {
            listing.setDeadline(LocalDate.now().plusDays(daysLeft));
        }
        opportunities.save(listing);
        return listing;
    }

    private static final String CHANNEL = "Demo Jobs (@demojobs), Telegram";

    @Test
    public void theFourGroupsAndTheOldRuleInsideEachOfThem() throws Exception {
        add("usa", "United States", "OpenIntern", 1, 1);
        add("usaLater", "United States", "OpenIntern", 9, 1);
        add("usaNone", "United States", "OpenIntern", null, 5);
        add("usaNew", null, "OpenIntern", null, 2);
        Opportunity unknown = add("usaUnknown", null, "OpenIntern", null, 0);
        unknown.setDatePublished(null);
        unknown.setDateCollected(LocalDate.now());   // that is only when we saw it
        opportunities.save(unknown);
        add("channelOld", null, CHANNEL, null, 46);
        add("channelNone", null, CHANNEL, null, 45);
        add("channelNew", null, CHANNEL, null, 0);
        add("ethiopiaLater", "Ethiopia", "OpenIntern", 30, 1);
        add("channel", null, CHANNEL, 20, 1);
        add("over", "Ethiopia", CHANNEL, -1, 9);
        criteria.setDatesShown(true, true);
        criteria.setWords("zebra");
        assertEquals("channel ethiopiaLater channelNew channelNone"
                + " usa usaLater usaNew usaNone usaUnknown channelOld over", find());
    }

    /** What went wrong in Stage 8: this listing was on the last page. */
    @Test
    public void aNewLocalPostWithoutADeadlineIsOnTheFirstPage() throws Exception {
        List<Opportunity> many = new ArrayList<>();
        for (int i = 0; i < 740; i++) {
            Opportunity listing = new Opportunity("many" + i, "Zebra " + i);
            listing.setCountry(i % 2 == 0 ? "United States" : null);
            listing.setDatePublished(LocalDate.now().minusDays(i % 90));
            listing.addSource(new SourceReference("OpenIntern", "https://example.com/" + i,
                    LocalDate.now()));
            many.add(listing);
        }
        opportunities.saveAll(many);
        add("adama", null, CHANNEL, null, 0);
        List<Opportunity> found = service.search("zebra");
        assertEquals(741, found.size());
        assertEquals("adama", found.get(0).getId());
        for (int i = 2; i < found.size(); i++) {
            assertFalse("newest first", found.get(i).getAnnouncedOn()
                    .isAfter(found.get(i - 1).getAnnouncedOn()));
        }
    }

    @Test
    public void theOrderNeverChangesTheCountry() throws Exception {
        add("post", null, CHANNEL, null, 0);
        String file = Files.readString(folder.resolve("opportunities.json"));
        assertTrue(service.search("post").get(0).isLocal());
        assertNull(service.search("post").get(0).getCountry());
        assertEquals("searching writes nothing", file,
                Files.readString(folder.resolve("opportunities.json")));
        criteria.setLocation("Ethiopia");
        assertEquals("the filter for a country still needs a stated country",
                "bank java", find());
    }

    @Test
    public void onlyLocalListingsCanBeShown() throws Exception {
        add("usa", "United States", "OpenIntern", 1, 1);
        add("channel", null, CHANNEL, null, 1);
        criteria.setOnlyLocal(true);
        assertEquals("bank java channel", find());
        assertTrue(criteria.toString().contains("Only Ethiopia and Telegram"));
        assertTrue("a copy keeps it", criteria.copy().isOnlyLocal());
        criteria.setWords("usa");
        assertEquals("", find());
        assertTrue(service.suggestChanges(criteria).get(1)
                .contains("filter for Ethiopia and Telegram: 1 found"));
    }

    @Test
    public void onlyTelegramPostsWithoutADeadlineGetOld() throws Exception {
        assertTrue(add("a", null, CHANNEL, null, 46).isOld());
        assertFalse(add("b", null, CHANNEL, null, 45).isOld());
        assertFalse("has a deadline", add("c", null, CHANNEL, 5, 90).isOld());
        assertFalse("OpenIntern closes its own", add("d", null, "OpenIntern", null, 90).isOld());
        Opportunity both = add("e", null, CHANNEL, null, 90);
        assertTrue(both.isOld());
        both.addSource(new SourceReference("Other channel, Telegram", null,
                LocalDate.now().minusDays(3)));
        assertFalse("it was announced again", both.isOld());
        assertFalse("nothing is known", new Opportunity("f", "Intern").isOld());
    }

    @Test
    public void noApprovalIsNeededButHiddenListingsStayHidden() throws Exception {
        Opportunity unchecked = new Opportunity("new", "Unchecked Accountant");
        unchecked.setNeedsReview(true);
        opportunities.save(unchecked);
        assertEquals("new", find("accountant"));

        unchecked.setHidden(true);
        opportunities.save(unchecked);
        assertEquals("", find("accountant"));
    }

    // ---------- Problems ----------

    @Test
    public void noResultsSuggestsTheChangeThatHelps() throws Exception {
        criteria.setWords("software");
        criteria.setLocation("Adama");
        assertEquals("", find());
        List<String> help = service.suggestChanges(criteria);
        assertEquals(2, help.size());
        assertEquals("Remove the search words: 1 found", help.get(0));
        assertEquals("Remove the location: 1 found", help.get(1));
        assertEquals("The question must not change", "Adama", criteria.getLocation());

        criteria = new SearchCriteria();
        criteria.setWords("laboratory");
        assertEquals("Show active and expired: 1 found",
                service.suggestChanges(criteria).get(0));
    }

    @Test
    public void anEmptyStoreGivesAnEmptyList() throws Exception {
        for (Opportunity each : opportunities.findAll()) {
            opportunities.delete(each.getId());
        }
        assertEquals("", find("java"));
        assertTrue(service.suggestChanges(criteria).isEmpty());
    }

    @Test
    public void aDamagedDateIsReportedAndDoesNotCrash() throws IOException {
        Files.writeString(folder.resolve("opportunities.json"),
                "[{\"id\":\"x1\",\"title\":\"Intern\",\"deadline\":\"soon\"}]");
        try {
            service.search("intern");
            fail("The damaged listing should be reported.");
        } catch (DataStorageException e) {
            assertTrue(e.getMessage().contains("x1"));
        } catch (InvalidInputException e) {
            fail("Wrong kind of exception.");
        }
    }

    @Test
    public void criteriaCopiesAreIndependent() {
        criteria.setWords("  java ");
        criteria.setType(OpportunityType.INTERNSHIP);
        SearchCriteria other = criteria.copyWithout(SearchCriteria.WORDS);
        assertNull(other.getWords());
        assertEquals("java", criteria.getWords());
        assertEquals(OpportunityType.INTERNSHIP, other.getType());
        criteria.setWords("   ");
        assertNull(criteria.getWords());
        assertFalse(criteria.getUsedFilters().contains(SearchCriteria.WORDS));
    }

    @Test
    public void placesAreFoundInBothScripts() throws Exception {
        Opportunity listing = new Opportunity("am", "ኦዲተር");
        listing.setCity("አዲስ አበባ");
        opportunities.save(listing);
        criteria.setLocation("Addis Ababa");
        assertEquals("java am", find());
        criteria.setLocation("አዲስ አበባ");
        assertEquals("java am", find());
        criteria.setLocation("Addis Abeba");
        assertEquals("java am", find());
        assertEquals("bank", find("Nazret banker"));
        criteria.setLocation("Addis Ababa, Ethiopia");
        assertEquals("the country must still be stated", "java", find());
        assertEquals("አዲስ አበባ", opportunities.findById("am").getCity());
    }
}
