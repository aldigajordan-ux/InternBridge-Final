package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import internbridge.app.DisplayText;
import internbridge.exception.InvalidInputException;
import internbridge.gui.LinkOpener;
import internbridge.model.Opportunity;
import internbridge.model.SourceReference;
import internbridge.service.DeadlineFilter;
import internbridge.service.EthiopianDate;
import internbridge.service.FilterChoices;
import internbridge.service.SearchCriteria;
import internbridge.service.SearchService;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** The filters of GUI stage 2, without any window. */
public class FilterTest {
    private static final String FORWARDED = "Forwarded by a student, Telegram";
    private static final LocalDate TODAY = LocalDate.now();

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private Repository<Opportunity> opportunities;
    private SearchService service;
    private SearchCriteria criteria;

    @Before
    public void prepare() throws Exception {
        opportunities = new JsonRepository<>(folder.getRoot().toPath()
                .resolve("opportunities.json"), Opportunity[].class);
        service = new SearchService(opportunities);
        criteria = new SearchCriteria();
        add("adama", "Example Tech", "Adama", null, "Computer Science", FORWARDED, 3);
        add("nazret", "Example Bank", "ናዝሬት", "Ethiopia", null, FORWARDED, 20);
        add("ohio", "EXAMPLE TECH", "Adama", "United States", "Engineering", "OpenIntern", 90);
        add("bare", null, null, null, null, "OpenIntern", null);
    }

    private Opportunity add(String id, String organization, String city, String country,
            String field, String source, Integer days) throws Exception {
        Opportunity listing = new Opportunity(id, "Intern " + id);
        listing.setOrganization(organization);
        listing.setCity(city);
        listing.setCountry(country);
        listing.setField(field);
        listing.setDatePublished(TODAY);
        listing.addSource(new SourceReference(source, "https://example.com/" + id, TODAY));
        if (days != null) {
            listing.setDeadline(TODAY.plusDays(days));
        }
        opportunities.save(listing);
        return listing;
    }

    private String find() throws Exception {
        String text = "";
        for (Opportunity each : service.search(criteria)) {
            text += each.getId() + " ";
        }
        return text.trim();
    }

    @Test
    public void theCountryIsTheStatedOneAndNeverGuessed() throws Exception {
        criteria.setCountry("Ethiopia");
        assertEquals("nazret", find());   // Adama alone does not say Ethiopia
        criteria.setCountry("ethiopia");
        assertEquals("nazret", find());
        criteria.setCountry(SearchCriteria.NOT_STATED);
        assertEquals("adama bare", find());
        assertNull(opportunities.findById("adama").getCountry());
    }

    /** Both names of the town, but not the Adama in the United States. */
    @Test
    public void theTownIsFoundInBothScripts() throws Exception {
        criteria.setTown("Adama");
        assertEquals("adama nazret", find());
        criteria.setTown("Jimma");
        assertEquals("", find());
    }

    @Test
    public void aTownIsAWholeWord() throws Exception {
        add("harare", "Example", "Harare", null, null, "OpenIntern", null);
        criteria.setTown("Harar");
        assertEquals("", find());
    }

    @Test
    public void allTownsHaveAReadableName() {
        List<String> towns = service.findTowns();
        assertEquals("Addis Ababa", towns.get(0));
        assertTrue(towns.contains("Nekemte"));
        assertTrue(!towns.contains("Ethiopia"));
        assertEquals(13, towns.size());
    }

    @Test
    public void fieldAndOrganizationAreExact() throws Exception {
        criteria.setField("Engineering");
        assertEquals("ohio", find());
        criteria.setField(null);
        criteria.setOrganization("Example Tech");
        assertEquals("adama ohio", find());   // small and capital letters are equal
        criteria.setOrganization(SearchCriteria.NOT_STATED);
        assertEquals("bare", find());
    }

    @Test
    public void theSourceCanBeOneOrAllOfTelegram() throws Exception {
        criteria.setSource("OpenIntern");
        assertEquals("ohio bare", find());
        criteria.setSource(SearchCriteria.ALL_TELEGRAM);
        assertEquals("adama nazret", find());
        criteria.setSource("Telegram");   // no source has exactly this name
        assertEquals("", find());
    }

    @Test
    public void theDeadlineFilterKnowsItsBorders() throws Exception {
        Opportunity listing = new Opportunity("x", "X");
        assertTrue(DeadlineFilter.NOT_STATED.fits(listing, TODAY));
        assertTrue(!DeadlineFilter.STATED.fits(listing, TODAY));
        assertTrue(!DeadlineFilter.NEXT_7_DAYS.fits(listing, TODAY));
        int[] days = {-1, 0, 7, 8, 30, 31};
        String week = "";
        String month = "";
        for (int each : days) {
            listing.setDeadline(TODAY.plusDays(each));
            week += DeadlineFilter.NEXT_7_DAYS.fits(listing, TODAY) ? "y" : "n";
            month += DeadlineFilter.NEXT_30_DAYS.fits(listing, TODAY) ? "y" : "n";
        }
        assertEquals("nyynnn", week);
        assertEquals("nyyyyn", month);
        criteria.setDeadline(DeadlineFilter.NEXT_7_DAYS);
        assertEquals("adama", find());
        criteria.setDeadline(DeadlineFilter.NOT_STATED);
        assertEquals("bare", find());
    }

    @Test
    public void allFiltersMustFitTogether() throws Exception {
        criteria.setTown("Adama");
        criteria.setSource(SearchCriteria.ALL_TELEGRAM);
        criteria.setField("Computer Science");
        criteria.setOnlyLocal(true);
        assertEquals("adama", find());
        criteria.setDeadline(DeadlineFilter.NOT_STATED);
        assertEquals("", find());
        assertEquals(List.of("Remove the deadline filter: 1 found"),
                service.suggestChanges(criteria));
    }

    @Test
    public void aCopyHasTheSameNewFilters() {
        criteria.setCountry("Ethiopia");
        criteria.setTown("Adama");
        criteria.setField("Health");
        criteria.setOrganization("Example");
        criteria.setSource("OpenIntern");
        criteria.setDeadline(DeadlineFilter.STATED);
        assertEquals("Active only | Country: Ethiopia | Town: Adama | Field: Health | "
                + "Organization: Example | Deadline: Any stated deadline | Source: OpenIntern",
                criteria.copy().toString());
        assertEquals(6, criteria.getUsedFilters().size());
        SearchCriteria rest = criteria;
        for (String each : criteria.getUsedFilters()) {
            rest = rest.copyWithout(each);
        }
        assertEquals("Active only", rest.toString());
    }

    @Test
    public void theChoicesComeFromVisibleListings() throws Exception {
        Opportunity hidden = add("bad", "Bad Offers", "Rome", "Italy", "Law", "Other", 5);
        hidden.hide("It asks for a fee", LocalDateTime.now());
        opportunities.save(hidden);
        FilterChoices choices = service.findChoices();
        assertEquals(List.of("Ethiopia", "United States", "Not stated"),
                choices.getCountries());
        assertEquals(List.of("Computer Science", "Engineering", "Not stated"),
                choices.getFields());
        assertEquals(List.of("Example Bank", "Example Tech", "Not stated"),
                choices.getOrganizations());
        assertEquals(List.of("Telegram (all)", FORWARDED, "OpenIntern"),
                choices.getSources());
    }

    // ---------- Dates, texts and links ----------

    @Test
    public void ourDaysHaveTheRightEthiopianDay() {
        assertEquals("19 Tahsas 2019 E.C.",
                EthiopianDate.of(LocalDate.of(2026, 12, 28)).toString());
        assertEquals("1 Meskerem 2016 E.C.",
                EthiopianDate.of(LocalDate.of(2023, 9, 12)).toString());
        assertEquals("6 Pagume 2015 E.C.",
                EthiopianDate.of(LocalDate.of(2023, 9, 11)).toString());
        assertNull(EthiopianDate.of(LocalDate.of(1850, 1, 1)));
        assertNull(EthiopianDate.of(LocalDate.of(2150, 1, 1)));
    }

    /** There and back again for 100 years. */
    @Test
    public void bothDirectionsOfTheCalendarAgree() {
        LocalDate end = LocalDate.of(2060, 1, 1);
        for (LocalDate day = LocalDate.of(1960, 1, 1); day.isBefore(end);
                day = day.plusDays(1)) {
            assertEquals(day, EthiopianDate.of(day).toLocalDate());
        }
    }

    @Test
    public void statusAndWarningsAreClear() throws Exception {
        Opportunity listing = add("a", "Example", "Adama", null, null, FORWARDED, null);
        assertEquals("Active", DisplayText.statusOf(listing));
        assertNull(DisplayText.warningOf(listing));
        assertEquals("Adama (country not stated)", DisplayText.placeOf(listing));
        listing.setDatePublished(TODAY.minusDays(60));
        assertEquals("Old", DisplayText.statusOf(listing));
        assertTrue(DisplayText.warningOf(listing).startsWith("Old: it has no deadline"));
        listing.setDeadline(TODAY.minusDays(1));
        assertEquals("Expired", DisplayText.statusOf(listing));
        listing.setClosedOn(TODAY);
        assertEquals("Closed", DisplayText.statusOf(listing));
        listing.hide("It asks for a fee", LocalDateTime.now());
        assertTrue(DisplayText.warningOf(listing).contains("It asks for a fee"));
    }

    /** The day on which we found it is never shown as the publication day. */
    @Test
    public void anUnknownPublicationDayStaysNotStated() {
        Opportunity listing = new Opportunity("a", "A");
        assertEquals("Not stated", DisplayText.publishedOn(listing));
        listing.setDateCollected(LocalDate.of(2026, 12, 3));
        assertEquals("Not stated. We first saw it on 3 December 2026",
                DisplayText.publishedOn(listing));
        listing.setDatePublished(LocalDate.of(2026, 12, 1));
        assertEquals("1 December 2026", DisplayText.publishedOn(listing));
    }

    @Test
    public void onlyWebPagesAndEmailsAreOpened() {
        assertTrue(LinkOpener.isWebPage("https://example.com/a?b=1"));
        assertTrue(LinkOpener.isWebPage("HTTP://example.com"));
        for (String bad : new String[] {"file:///C:/Windows/system32/calc.exe",
            "javascript:alert(1)", "calc.exe", "https://", "\\\\server\\x", "", null}) {
            assertTrue("" + bad, !LinkOpener.isWebPage(bad));
        }
        assertTrue(LinkOpener.isEmail("jobs@example.com"));
        assertTrue(!LinkOpener.isEmail("jobs@example.com?attach=C:/secret.txt"));
        assertTrue(!LinkOpener.isEmail("call 0911"));
    }

    @Test(expected = InvalidInputException.class)
    public void aSearchWithoutAWordIsStillExplained() throws Exception {
        criteria.setWords("???");
        criteria.setCountry("Ethiopia");
        service.search(criteria);
    }
}
