package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import internbridge.gui.Place;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import internbridge.model.SourceReference;
import internbridge.model.Student;
import java.awt.Component;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import org.junit.Before;
import org.junit.Test;

/** Discover and Details, used like a guest, a student and an administrator. */
public class DiscoverTest extends ScreenTester {
    private static final String TELEGRAM = "Demo Jobs, Telegram";
    private static final String WORDS =
            "Search in title, organization, place, skills and field";
    private static final LocalDate TODAY = LocalDate.now();

    private Student sara;

    @Before
    public void prepare() throws Exception {
        openProgram();
        sara = services.getAccounts().registerStudent("Sara Bekele", "sara@example.com",
                PASSWORD);
        Opportunity power = make("power", "Electrical Intern", TELEGRAM);
        power.setOrganization("Example Power");
        power.setCity("Hawassa");
        power.setField("Engineering");
        power.setEligibility("Third year or higher");
        power.setDescription("Help the maintenance team.");
        power.addRequiredSkill("AutoCAD");
        power.setType(OpportunityType.INTERNSHIP);
        power.setDatePublished(LocalDate.of(2026, 12, 1));
        power.setDeadline(TODAY.plusDays(5));
        power.setDeadlineAsWritten("ታህሳስ 19, 2019");
        power.setApplicationLink("https://example.com/apply");
        services.getOpportunities().save(power);
        Opportunity berlin = make("berlin", "Software Intern", "OpenIntern");
        berlin.setCity("Berlin");
        berlin.setCountry("Germany");
        services.getOpportunities().save(berlin);
        go(Place.WELCOME);
    }

    private Opportunity make(String id, String title, String source) throws Exception {
        Opportunity listing = new Opportunity(id, title);
        listing.addSource(new SourceReference(source, "https://example.com/" + id, TODAY));
        services.getOpportunities().save(listing);
        return listing;
    }

    private void explore(String result) throws Exception {
        press("Explore without an account");
        waitFor(result);
    }

    private void openPower() throws Exception {
        waitFor("Electrical Intern");
        press("Electrical Intern");
        waitFor("Third year or higher");
    }

    // ---------- Discover ----------

    @Test
    public void aGuestExploresWithoutAnAccount() throws Exception {
        explore("2 listings");
        assertNull(panel.getUser());
        String all = read();
        assertTrue(all.indexOf("Ethiopia and Telegram\nElectrical Intern")
                < all.indexOf("Other listings\nSoftware Intern"));
        assertTrue(all.contains("Example Power, Hawassa (country not stated)"));
        assertTrue(all.contains("Organization not stated, Berlin, Germany"));
        assertTrue(all.contains("5 days left"));
        assertTrue(all.contains("Deadline not stated"));
        assertTrue(all.contains("Source: Demo Jobs, Telegram"));
        assertTrue(all.contains("Internship"));
    }

    @Test
    public void wordsAndFiltersWorkTogether() throws Exception {
        explore("2 listings");
        type(WORDS, "intern");
        choose("Country", "Germany");
        waitFor("1 listing.");
        see("Software Intern");
        doNotSee("Electrical Intern");
        choose("Source", "Telegram (all)");
        waitFor("Nothing matches your search");
        see("Remove the country: 1 found");
        see("Remove the source: 1 found");
        press("Clear all filters");
        waitFor("2 listings");
        assertEquals("", box(WORDS).getText());
        assertNull(filter("Country").getChoice());
    }

    @Test
    public void eachFilterReachesTheSearch() throws Exception {
        explore("2 listings");
        String[][] tries = {{"Town in Ethiopia", "Hawassa"}, {"Type", "Internship"},
            {"Field of study", "Engineering"}, {"Organization", "Example Power"},
            {"Deadline", "In the next 7 days"}, {"Source", "Demo Jobs, Telegram"}};
        for (String[] each : tries) {
            choose(each[0], each[1]);
            waitFor("1 listing.");
            see("Electrical Intern");
            choose(each[0], null);
            waitFor("2 listings");
        }
        choose("Deadline", "Not stated or not clear");
        waitFor("1 listing.");
        see("Software Intern");
    }

    /** The last German listing is gone, but the filter must not jump. */
    @Test
    public void aChosenFilterStaysEvenWithoutAListing() throws Exception {
        explore("2 listings");
        choose("Country", "Germany");
        waitFor("1 listing.");
        services.getOpportunities().delete("berlin");
        press("Search");
        waitFor("Nothing matches your search");
        assertEquals("Germany", filter("Country").getChoice());
    }

    @Test
    public void onlyLocalListingsAndNoNewCountry() throws Exception {
        explore("2 listings");
        press("Only Ethiopia and Telegram");
        waitFor("1 listing.");
        see("Hawassa (country not stated)");
        assertNull(services.getOpportunities().findById("power").getCountry());
    }

    @Test
    public void activeOldExpiredAndClosedLookDifferent() throws Exception {
        Opportunity old = make("old", "Old Post", TELEGRAM);
        old.setDatePublished(TODAY.minusDays(80));
        services.getOpportunities().save(old);
        Opportunity over = make("over", "Late Post", TELEGRAM);
        over.setDeadline(TODAY.minusDays(1));
        services.getOpportunities().save(over);
        explore("3 listings");
        see("Old Telegram posts, may be over\nOld Post");
        doNotSee("Late Post");
        choose("Show", "Expired only");
        waitFor("1 listing.");
        see("Expired or closed\nLate Post");
        see("\nExpired\n");
        choose("Show", "Active and expired");
        waitFor("4 listings");
    }

    @Test
    public void hiddenListingsAreNotFound() throws Exception {
        Opportunity bad = make("bad", "Bad Offer", TELEGRAM);
        bad.hide("It asks for a fee", LocalDateTime.now());
        services.getOpportunities().save(bad);
        explore("2 listings");
        doNotSee("Bad Offer");
    }

    @Test
    public void aSearchWithoutAWordKeepsTheResults() throws Exception {
        explore("2 listings");
        type(WORDS, "???");
        press("Search");
        waitFor("has no word to search for");
        see("Electrical Intern");
        type(WORDS, "software");
        press("Search");
        waitFor("1 listing.");
        doNotSee("has no word");
    }

    @Test
    public void damagedListingsAreExplained() throws Exception {
        Files.writeString(data("opportunities.json"), "[{");
        press("Explore without an account");
        waitFor("The search did not work.");
        see("Storage problem:");
        assertEquals("[{", file("opportunities.json"));
    }

    @Test
    public void manyListingsComeInPages() throws Exception {
        for (int i = 10; i < 33; i++) {
            make("n" + i, "Number " + i, "OpenIntern");
        }
        explore("25 listings");
        see("Page 1 of 3");
        assertFalse(button("Previous").isEnabled());
        press("Next");
        press("Next");
        see("Page 3 of 3");
        assertFalse(button("Next").isEnabled());
        press("Previous");
        see("Page 2 of 3");
        choose("Country", "Germany");
        waitFor("1 listing.");
        doNotSee("Page");
    }

    /** The most important comfort: nothing is lost by looking at details. */
    @Test
    public void comingBackKeepsWordsFiltersAndPage() throws Exception {
        for (int i = 10; i < 35; i++) {
            make("n" + i, "Number " + i, "OpenIntern");
        }
        explore("27 listings");
        type(WORDS, "number");
        choose("Source", "OpenIntern");
        waitFor("25 listings");
        press("Next");
        see("Number 20");
        String before = read();
        press("Number 20");
        waitFor("My records");
        press("Back");
        assertEquals(Place.DISCOVER, panel.getCurrent());
        waitFor("25 listings");
        assertEquals(before, read());
        assertEquals("OpenIntern", filter("Source").getChoice());
        Thread.sleep(700);   // the listings are read again behind the window
        assertEquals(before, read());
    }

    @Test
    public void thePageStaysWhenSomethingChangedMeanwhile() throws Exception {
        for (int i = 10; i < 35; i++) {
            make("n" + i, "Number " + i, "OpenIntern");
        }
        explore("27 listings");
        press("Next");
        press("Number 20");
        waitFor("My records");
        services.getOpportunities().delete("n34");
        press("Back");
        waitFor("26 listings");
        see("Page 2 of 3");
        choose("Source", "OpenIntern");   // a new search begins at the first page
        waitFor("25 listings");
        see("Page 1 of 3");
    }

    @Test
    public void namesAreNeverReadAsAWebPage() throws Exception {
        Opportunity odd = make("odd", "<html><b>Win</b>", "<html>Source, Telegram");
        odd.setOrganization("<html><img src='http://example.com/x.png'>");
        services.getOpportunities().save(odd);
        explore("3 listings");
        press("<html><b>Win</b>");
        waitFor("My records");
        press("Back");
        waitFor("3 listings");
        for (Component each : visible()) {
            if (each instanceof JLabel) {
                assertNull(((JLabel) each).getClientProperty("html"));
            } else if (each instanceof AbstractButton) {
                assertNull(((AbstractButton) each).getClientProperty("html"));
            }
        }
    }

    // ---------- Details ----------

    @Test
    public void theDetailsShowWhatIsStatedAndWhatIsNot() throws Exception {
        explore("2 listings");
        clickCard("Electrical Intern");
        waitFor("Third year or higher");
        see("Country\nNot stated");
        see("Location\nHawassa");
        see("Published\n1 December 2026");
        see("Required skills\nAutoCAD");
        see("Description\nHelp the maintenance team.");
        see("Duration\nNot stated");
        see("Documents\nNot collected by InternBridge.");
        see("5 days left");
        see("E.C. (calculated)");
        see("In the announcement: ታህሳስ 19, 2019");
        see("Demo Jobs, Telegram\nhttps://example.com/power");
        see("Open the application page");
        doNotSee("Nobody has checked");
    }

    @Test
    public void uncertainListingsHaveAWarning() throws Exception {
        Opportunity unclear = make("unclear", "Trainee", TELEGRAM);
        unclear.setNeedsReview(true);
        unclear.setDeadlineAsWritten("05/04/2019");
        services.getOpportunities().save(unclear);
        explore("3 listings");
        see("Please check");
        see("Deadline not clear");
        press("Trainee");
        waitFor("Nobody has checked these details yet.");
        see("Not clear");
        see("In the announcement: 05/04/2019");
        see("How to apply is not stated.");
        doNotSee("days left");
        doNotSee("calculated");
    }

    @Test
    public void aListingThatWasHiddenMeanwhileShowsNoLinks() throws Exception {
        explore("2 listings");
        Opportunity power = services.getOpportunities().findById("power");
        power.hide("It asks for a fee", LocalDateTime.now());
        services.getOpportunities().save(power);
        press("Electrical Intern");
        waitFor("This listing is hidden: It asks for a fee.");
        doNotSee("Open the application page");
        doNotSee("https://");
        doNotSee("Save this opportunity");
    }

    @Test
    public void aListingThatIsGoneIsExplained() throws Exception {
        explore("2 listings");
        services.getOpportunities().delete("power");
        press("Electrical Intern");
        waitFor("This listing is no longer in InternBridge.");
        press("Back");
        waitFor("1 listing.");
    }

    @Test
    public void anEmailAddressIsNotAWebPage() throws Exception {
        Opportunity mail = make("mail", "Assistant", TELEGRAM);
        mail.setApplicationLink("jobs@example.com");
        services.getOpportunities().save(mail);
        explore("3 listings");
        press("Assistant");
        waitFor("By email: jobs@example.com");
        see("Write an email");
        doNotSee("Open the application page");
    }

    // ---------- Students ----------

    @Test
    public void aGuestIsAskedOnlyWhenAnAccountIsNeededAndComesBack() throws Exception {
        explore("2 listings");
        openPower();
        press("Save this opportunity");
        assertEquals(Place.WELCOME, panel.getCurrent());
        see("Saving a listing needs a student account.");
        assertEquals("", file("saved.json"));
        logIn("sara@example.com");
        waitFor("Third year or higher");
        assertEquals(Place.DETAILS, panel.getCurrent());
        press("Save this opportunity");
        waitFor("Saved. This is only a bookmark, not an application.");
        press("Back");
        waitFor("2 listings");   // and the results are still there
    }

    @Test
    public void aNewStudentComesBackToTheListingToo() throws Exception {
        explore("2 listings");
        openPower();
        press("I have applied: track it");
        see("Tracking an application needs a student account.");
        press("Create a student account");
        type("Full name *", "Hana Girma");
        type("Email *", "hana@example.com");
        type("Password *", PASSWORD);
        type("Password again *", PASSWORD);
        press("Create account");
        waitFor("Your account is ready.");
        waitFor("Third year or higher");
        assertEquals(Place.DETAILS, panel.getCurrent());
    }

    @Test
    public void whoGoesOnElsewhereIsNotSentBack() throws Exception {
        explore("2 listings");
        openPower();
        press("Save this opportunity");
        press("Explore without an account");
        waitFor("2 listings");
        press("Log in");
        doNotSee("needs a student account");
        logIn("sara@example.com");
        waitFor("Welcome, Sara Bekele");
        assertEquals(Place.HOME, panel.getCurrent());
    }

    @Test
    public void savingAndRemovingIsStored() throws Exception {
        logIn("sara@example.com");
        waitFor("Find opportunities");
        press("Find opportunities");
        openPower();
        press("Save this opportunity");
        waitFor("Remove from saved");
        see("Documents: no list yet.");
        assertEquals("power", services.getActivity().findSaved(sara).get(0)
                .getOpportunityId());
        assertTrue(services.getActivity().findApplications(sara).isEmpty());
        press("Remove from saved");
        waitFor("Removed from your saved list.");
        see("Save this opportunity");
        assertTrue(services.getActivity().findSaved(sara).isEmpty());
    }

    @Test
    public void aChecklistIsNotRemovedWithoutAsking() throws Exception {
        services.getActivity().save(sara, "power");
        services.getActivity().addDocuments(sara, "power", "CV, Transcript");
        logIn("sara@example.com");
        waitFor("Find opportunities");
        press("Find opportunities");
        openPower();
        see("Documents: 0 of 2 ready.");
        press("Remove from saved");
        see("Your document checklist will be removed too.");
        press("Keep it saved");
        see("Remove from saved");
        assertEquals(2, services.getActivity().findSaved(sara, "power").getDocuments().size());
        press("Remove from saved");
        press("Remove both");
        waitFor("Removed from your saved list.");
        assertNull(services.getActivity().findSaved(sara, "power"));
    }

    @Test
    public void anApplicationIsRecordedOnce() throws Exception {
        logIn("sara@example.com");
        waitFor("Find opportunities");
        press("Find opportunities");
        openPower();
        press("I have applied: track it");
        assertEquals(TODAY.toString(), box("Date you applied").getText());
        type("Date you applied", "yesterday");
        press("Record my application");
        waitFor("'yesterday' is not a date.");
        type("Date you applied", TODAY.plusDays(1).toString());
        type("Notes", "By email");
        press("Record my application");
        waitFor("The application date cannot be in the future.");
        assertEquals("By email", box("Notes").getText());   // nothing typed is lost
        type("Date you applied", TODAY.minusDays(1).toString());
        press("Record my application");
        waitFor("Your application is recorded with the status Applied.");
        see("Application: Applied");
        see("Notes: By email");
        doNotSee("I have applied: track it");
        assertEquals(1, services.getActivity().findApplications(sara).size());
        assertEquals(TODAY.minusDays(1),
                services.getActivity().findApplications(sara).get(0).getAppliedOn());
        assertTrue(services.getActivity().findSaved(sara).isEmpty());
    }

    @Test
    public void damagedRecordsDoNotHideTheListing() throws Exception {
        Files.writeString(data("saved.json"), "{oops");
        logIn("sara@example.com");
        waitFor("Find opportunities");
        press("Find opportunities");
        openPower();
        see("Your records cannot be used now.");
        doNotSee("Save this opportunity");
        assertEquals("{oops", file("saved.json"));
    }

    @Test
    public void anAdministratorReadsButHasNoSavedList() throws Exception {
        services.getAccounts().registerAdministrator(null, "Abel", "a@example.com", PASSWORD);
        logIn("a@example.com");
        waitFor("Find opportunities");
        press("Find opportunities");
        openPower();
        doNotSee("My records");
        see("Open the application page");
    }

    /** The next person must not see the search or the records of this one. */
    @Test
    public void logoutForgetsTheSearchAndTheListing() throws Exception {
        services.getActivity().save(sara, "power");
        logIn("sara@example.com");
        waitFor("Find opportunities");
        press("Find opportunities");
        waitFor("2 listings");
        type(WORDS, "electrical");
        press("Search");
        waitFor("1 listing.");
        openPower();
        see("Saved on");
        press("Log out");
        explore("2 listings");
        assertEquals("", box(WORDS).getText());
        openPower();
        doNotSee("Saved on");
        see("Save this opportunity");
    }

    /** Reading, filtering and going back write nothing. */
    @Test
    public void lookingAroundChangesNoFile() throws Exception {
        String before = file("opportunities.json") + file("students.json");
        explore("2 listings");
        choose("Country", "Germany");
        waitFor("1 listing.");
        press("Clear all filters");
        openPower();
        press("Back");
        waitFor("2 listings");
        assertEquals(before, file("opportunities.json") + file("students.json"));
        assertEquals("", file("saved.json") + file("applications.json"));
    }
}
