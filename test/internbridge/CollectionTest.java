package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.SourceTest.FakeOpenIntern;
import internbridge.exception.DataStorageException;
import internbridge.exception.SourceUnavailableException;
import internbridge.model.Administrator;
import internbridge.model.Application;
import internbridge.model.Notification;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import internbridge.model.RawAnnouncement;
import internbridge.model.SavedOpportunity;
import internbridge.model.SourceReference;
import internbridge.model.SourceState;
import internbridge.model.Student;
import internbridge.service.AccountService;
import internbridge.service.CollectionService;
import internbridge.service.NotificationService;
import internbridge.service.SearchCriteria;
import internbridge.service.SearchService;
import internbridge.service.StudentActivityService;
import internbridge.source.FetchResult;
import internbridge.source.OpportunitySource;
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

/** The whole way from a source to the search, without the internet. */
public class CollectionTest {
    private static final String DAY_2 = "2026-12-23T19:00:00Z";
    private static final String DAY_3 = "2026-12-24T19:00:00Z";

    private Path folder;
    private Repository<RawAnnouncement> announcements;
    private Repository<Opportunity> opportunities;
    private Repository<SourceState> states;
    private CollectionService collection;
    private FakeOpenIntern openIntern;

    @Before
    public void setUp() throws Exception {
        folder = Files.createTempDirectory("internbridge-collection");
        openIntern = new FakeOpenIntern();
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
        states = new JsonRepository<>(folder.resolve("sources.json"), SourceState[].class);
        collection = new CollectionService(announcements, opportunities, states);
    }

    /** A source that is not OpenIntern: it gives one batch after another. */
    private static class ChannelSource implements OpportunitySource {
        private final List<String> texts = new ArrayList<>();
        private final List<String> events = new ArrayList<>();
        private int failAt = -1;

        @Override
        public String getName() {
            return "Test channel";
        }

        @Override
        public FetchResult fetch(String bookmark) throws SourceUnavailableException {
            int next = (bookmark == null) ? 0 : Integer.parseInt(bookmark);
            events.add("fetch " + next);
            if (next == failAt) {
                throw new SourceUnavailableException("The channel broke off.");
            }
            List<RawAnnouncement> batch = new ArrayList<>();
            if (next < texts.size()) {
                batch.add(new RawAnnouncement(getName(), "" + next, texts.get(next),
                        LocalDate.now()));
                next++;
            }
            FetchResult result = new FetchResult(batch, "" + next);
            result.setHasMore(next < texts.size());
            return result;
        }

        @Override
        public void onSaved(List<RawAnnouncement> saved) {
            events.add("saved " + saved.size());
        }
    }

    private static String post(String title, String link) {
        return "Position: " + title + "\nCompany: Example PLC\nLocation: Adama\n"
                + "Apply: https://example.com/" + link;
    }

    private int listings() throws Exception {
        return opportunities.findAll().size();
    }

    private void addToState(String field, String oldText, String newText) throws Exception {
        Path file = folder.resolve("sources.json");
        String text = Files.readString(file);
        assertTrue(field, text.contains(oldText));
        Files.writeString(file, text.replace(oldText, newText));
        restart();
    }

    // ---------- Successful collection ----------

    @Test
    public void aCollectedJobCanBeFoundWithoutAnAdministrator() throws Exception {
        SourceState state = collection.collect(openIntern);
        assertNull(state.getProblem());
        assertEquals(1, state.getReceived());
        assertEquals(1, state.getProcessed());
        assertEquals(0, state.getSkipped() + state.getFlagged() + state.getFailed());
        assertNotNull(state.getLastSuccess());

        Opportunity found = new SearchService(opportunities).search("software kenya").get(0);
        assertEquals("Software Intern", found.getTitle());
        assertEquals("Example Robotics", found.getOrganization());
        assertEquals("Nairobi", found.getCity());
        assertEquals(OpportunityType.INTERNSHIP, found.getType());
        assertEquals("OpenIntern", found.getSources().get(0).getSourceName());
        assertEquals("https://jobs.example.com/id-1", found.getApplicationLink());
        assertNull("OpenIntern states no deadline", found.getDeadline());
        assertNull("nor who may apply", found.getEligibility());
        assertFalse(found.isNeedsReview());
    }

    @Test
    public void collectingAgainDownloadsAndAddsNothing() throws Exception {
        collection.collect(openIntern);
        restart();
        openIntern.opened.clear();
        SourceState state = collection.collect(openIntern);
        assertEquals("[MANIFEST.json]", openIntern.opened.toString());
        assertEquals(0, state.getReceived());
        assertEquals(1, listings());
        assertNull("nothing was closed", opportunities.findAll().get(0).getClosedOn());
    }

    @Test
    public void aNewFileAddsOnlyWhatIsNew() throws Exception {
        collection.collect(openIntern);
        openIntern.newDay(DAY_2, SourceTest.job("id-1", "Software Intern", "Example Robotics"),
                SourceTest.job("id-2", "Law Intern", "Example Law"));
        SourceState state = collection.collect(openIntern);
        assertEquals(2, state.getReceived());
        assertEquals(1, state.getSkipped());
        assertEquals(1, state.getProcessed());
        assertEquals(2, listings());
        assertEquals(2, announcements.findAll().size());
    }

    @Test
    public void uncertainAndUnreadableEntriesAreCounted() throws Exception {
        openIntern.newDay(DAY_2, SourceTest.job("id-1", "12345", "A"),
                SourceTest.job("id-2", "Law Intern", "B"), "{\"id\":\"bad\"}");
        SourceState state = collection.collect(openIntern);
        assertEquals(2, state.getReceived());
        assertEquals(1, state.getFlagged());
        assertEquals(1, state.getProcessed());
        assertEquals(1, state.getUnreadable());
    }

    // ---------- Failures ----------

    @Test
    public void withoutInternetEverythingStays() throws Exception {
        collection.collect(openIntern);
        String before = Files.readString(folder.resolve("opportunities.json"));
        SourceState good = states.findById("OpenIntern");
        openIntern.offline = true;
        SourceState state = collection.collect(openIntern);
        assertTrue(state.getProblem().contains("No internet"));
        assertEquals(good.getBookmark(), state.getBookmark());
        assertEquals(good.getLastSuccess(), state.getLastSuccess());
        assertEquals(before, Files.readString(folder.resolve("opportunities.json")));
        assertEquals(1, new SearchService(opportunities).search("software").size());
        openIntern.offline = false;
        assertNull(collection.collect(openIntern).getProblem());
    }

    @Test
    public void aBadFileChangesNothingAndIsAskedForAgain() throws Exception {
        collection.collect(openIntern);
        openIntern.newDay(DAY_2);                      // an empty list
        SourceState state = collection.collect(openIntern);
        assertTrue(state.getProblem().contains("not complete"));
        assertNull(opportunities.findAll().get(0).getClosedOn());
        openIntern.newDay(DAY_2, SourceTest.job("id-2", "Law Intern", "B"),
                SourceTest.job("id-1", "Software Intern", "Example Robotics"));
        assertEquals(1, collection.collect(openIntern).getProcessed());
        assertEquals(2, listings());
    }

    @Test
    public void oneBrokenSourceDoesNotStopTheNext() throws Exception {
        openIntern.offline = true;
        ChannelSource broken = new ChannelSource() {
            @Override
            public FetchResult fetch(String bookmark) {
                throw new IllegalStateException("a programming mistake");
            }

            @Override
            public String getName() {
                return "Broken";
            }
        };
        ChannelSource good = new ChannelSource();
        good.texts.add(post("Bank Intern", "1"));
        List<OpportunitySource> sources = new ArrayList<>();
        sources.add(openIntern);
        sources.add(broken);
        sources.add(good);
        List<SourceState> reports = collection.collectAll(sources);
        assertNotNull(reports.get(0).getProblem());
        assertTrue(reports.get(1).getProblem().contains("mistake in this source"));
        assertNull(reports.get(2).getProblem());
        assertEquals(1, listings());
    }

    // ---------- Progress and restart ----------

    @Test
    public void aBrokenOffCollectionGoesOnWhereItStopped() throws Exception {
        ChannelSource channel = new ChannelSource();
        channel.texts.add(post("Bank Intern", "1"));
        channel.texts.add(post("Law Intern", "2"));
        channel.texts.add(post("IT Intern", "3"));
        channel.failAt = 2;
        SourceState state = collection.collect(channel);
        assertNotNull(state.getProblem());
        assertNull(state.getLastSuccess());
        assertEquals("2", state.getBookmark());
        assertEquals("the first two are safe", 2, listings());

        restart();
        channel.failAt = -1;
        channel.events.clear();
        state = collection.collect(channel);
        assertEquals("[fetch 2, saved 1]", channel.events.toString());
        assertEquals(1, state.getReceived());
        assertEquals(3, listings());
        assertNull(state.getProblem());
    }

    @Test
    public void aLostBookmarkCausesNoCopies() throws Exception {
        ChannelSource channel = new ChannelSource();
        channel.texts.add(post("Bank Intern", "1"));
        channel.texts.add(post("Law Intern", "2"));
        collection.collect(channel);
        Files.delete(folder.resolve("sources.json"));   // as if we stopped before saving it
        restart();
        SourceState state = collection.collect(channel);
        assertEquals(2, state.getSkipped());
        assertEquals(2, listings());
    }

    @Test
    public void theSourceIsToldOnlyAfterEverythingIsStored() throws Exception {
        ChannelSource channel = new ChannelSource() {
            @Override
            public void onSaved(List<RawAnnouncement> saved) {
                try {
                    assertNotNull(announcements.findById(saved.get(0).getId()));
                    assertEquals("1", states.findById("Test channel").getBookmark());
                    super.onSaved(saved);
                } catch (DataStorageException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
        channel.texts.add(post("Bank Intern", "1"));
        assertNull(collection.collect(channel).getProblem());
        assertEquals("[fetch 0, saved 1]", channel.events.toString());
    }

    @Test
    public void aSourceWithoutAnEndIsStopped() throws Exception {
        ChannelSource endless = new ChannelSource() {
            @Override
            public FetchResult fetch(String bookmark) {
                FetchResult result = new FetchResult(new ArrayList<>(), "x");
                result.setHasMore(true);
                return result;
            }
        };
        assertNull(collection.collect(endless).getProblem());
    }

    // ---------- Damaged files ----------

    @Test
    public void aDamagedStateFileIsReportedAndNeverOverwritten() throws Exception {
        collection.collect(openIntern);
        Path file = folder.resolve("sources.json");
        String[] damaged = {"[{ broken", "", "[{\"sourceName\":\"OpenIntern\",\"lastTry\":\"soon\"}]"};
        for (String text : damaged) {
            Files.writeString(file, text);
            openIntern.opened.clear();
            try {
                collection.collect(openIntern);
                fail("This should be reported: " + text);
            } catch (DataStorageException e) {
                assertEquals(text, Files.readString(file));
                assertTrue("no download without a place to store the result",
                        openIntern.opened.isEmpty());
            }
        }
        assertEquals("students still search", 1,
                new SearchService(opportunities).search("software").size());
    }

    @Test
    public void aDamagedListingFileLosesNoAnnouncement() throws Exception {
        Files.writeString(folder.resolve("opportunities.json"), "[{ broken");
        ChannelSource channel = new ChannelSource();
        channel.texts.add(post("Bank Intern", "1"));
        try {
            collection.collect(channel);
            fail("The damaged file should be reported.");
        } catch (DataStorageException e) {
            assertEquals(1, announcements.findAll().size());
        }
        Files.delete(folder.resolve("opportunities.json"));
        restart();
        assertEquals("processed later without asking again", 1,
                collection.collect(channel).getProcessed());
        assertEquals(1, listings());
    }

    // ---------- Duplicates from two sources ----------

    @Test
    public void theSameJobFromTwoSourcesIsOneListing() throws Exception {
        collection.collect(openIntern);
        ChannelSource channel = new ChannelSource();
        channel.texts.add("Position: Software Intern\nCompany: Example Robotics\n"
                + "Deadline: " + LocalDate.now().plusDays(9)
                + "\nApply: https://jobs.example.com/id-1");
        collection.collect(channel);
        assertEquals(1, listings());
        Opportunity listing = opportunities.findAll().get(0);
        assertEquals(2, listing.getSources().size());
        assertEquals(LocalDate.now().plusDays(9), listing.getDeadline());
    }

    // ---------- Jobs that are over ----------

    private String[] threeJobs() {
        String[] jobs = {SourceTest.job("id-1", "Software Intern", "Example Robotics"),
            SourceTest.job("id-2", "Law Intern", "B"), SourceTest.job("id-3", "Lab Intern", "C")};
        return jobs;
    }

    @Test
    public void aJobThatDisappearsIsClosedAndOneThatReturnsIsOpened() throws Exception {
        String[] jobs = threeJobs();
        openIntern.newDay("2026-12-22T01:00:00Z", jobs);
        collection.collect(openIntern);
        openIntern.newDay(DAY_2, jobs[1], jobs[2]);
        assertEquals(1, collection.collect(openIntern).getClosed());

        SearchService search = new SearchService(opportunities);
        assertTrue("no longer in the normal search", search.search("software").isEmpty());
        SearchCriteria criteria = new SearchCriteria();
        criteria.setDatesShown(false, true);
        assertEquals(LocalDate.now(), search.search(criteria).get(0).getClosedOn());

        openIntern.newDay(DAY_3, jobs);
        assertEquals(0, collection.collect(openIntern).getClosed());
        assertEquals(1, search.search("software").size());
    }

    @Test
    public void whenMostJobsDisappearAtOnceNothingIsClosed() throws Exception {
        String[] jobs = threeJobs();
        openIntern.newDay("2026-12-22T01:00:00Z", jobs);
        collection.collect(openIntern);
        openIntern.newDay(DAY_2, jobs[0]);
        SourceState state = collection.collect(openIntern);
        assertEquals(0, state.getClosed());
        assertTrue(state.getProblem().contains("2 listings are missing at once"));
        for (Opportunity each : opportunities.findAll()) {
            assertNull(each.getClosedOn());
        }
    }

    @Test
    public void aListingFromAnotherSourceIsNotClosed() throws Exception {
        String[] jobs = threeJobs();
        openIntern.newDay("2026-12-22T01:00:00Z", jobs);
        collection.collect(openIntern);
        Opportunity shared = opportunities.findById("OpenIntern#id-1-1");
        shared.addSource(new SourceReference("Test channel", "https://t.example/1", null));
        opportunities.save(shared);
        ChannelSource channel = new ChannelSource();
        channel.texts.add(post("Bank Intern", "1"));
        collection.collect(channel);

        openIntern.newDay(DAY_2, jobs[1], jobs[2]);
        assertEquals(0, collection.collect(openIntern).getClosed());
        assertEquals(4, new SearchService(opportunities).search("").size());
    }

    @Test
    public void aWithdrawnJobIsDeletedAndStaysAway() throws Exception {
        String[] jobs = threeJobs();
        openIntern.newDay("2026-12-22T01:00:00Z", jobs);
        collection.collect(openIntern);
        openIntern.newDay(DAY_2, jobs);                 // still in the list, but denied
        openIntern.denylist = "{\"generatedAt\":\"" + DAY_2
                + "\",\"jobs\":[{\"id\":\"id-1\"},{\"id\":\"never-seen\"}]}";
        assertEquals(1, collection.collect(openIntern).getWithdrawn());
        assertNull(opportunities.findById("OpenIntern#id-1-1"));
        assertNull(announcements.findById("OpenIntern#id-1"));
        assertEquals(2, listings());
    }

    @Test
    public void aJobThatIsWithdrawnFromTheStartIsNotReceived() throws Exception {
        openIntern.newDay(DAY_2, threeJobs());
        openIntern.denylist = "{\"generatedAt\":\"" + DAY_2 + "\",\"jobs\":[{\"id\":\"id-1\"}]}";
        SourceState state = collection.collect(openIntern);
        assertEquals(2, state.getReceived());
        assertEquals("nothing had to be deleted", 0, state.getWithdrawn());
        assertEquals(2, announcements.findAll().size());
    }

    @Test
    public void aStudentKeepsAClosedListingAndGetsOneNotice() throws Exception {
        String[] jobs = threeJobs();
        openIntern.newDay("2026-12-22T01:00:00Z", jobs);
        collection.collect(openIntern);
        Student sara = new Student("student-1", "Sara", "sara@example.com", "hash");
        StudentActivityService activity = new StudentActivityService(opportunities,
                new JsonRepository<>(folder.resolve("saved.json"), SavedOpportunity[].class),
                new JsonRepository<>(folder.resolve("applications.json"), Application[].class));
        NotificationService notices = new NotificationService(new JsonRepository<>(
                folder.resolve("notifications.json"), Notification[].class), activity,
                new AccountService(new JsonRepository<>(folder.resolve("students.json"),
                        Student[].class), new JsonRepository<>(
                        folder.resolve("administrators.json"), Administrator[].class)));
        activity.save(sara, "OpenIntern#id-1-1");
        notices.checkDeadlines(sara);
        assertTrue(notices.findNotices(sara).isEmpty());

        openIntern.newDay(DAY_2, jobs[1], jobs[2]);
        collection.collect(openIntern);
        notices.checkDeadlines(sara);
        notices.checkDeadlines(sara);
        assertEquals(1, notices.findNotices(sara).size());
        assertTrue(notices.findNotices(sara).get(0).getText().contains("not offered"));
        assertEquals(1, activity.findSaved(sara).size());
    }

    // ---------- What we remember ----------

    @Test
    public void theStateSurvivesARestart() throws Exception {
        collection.collect(openIntern);
        restart();
        SourceState state = collection.findStates().get(0);
        assertEquals("OpenIntern", state.getId());
        assertEquals("2026-12-22T19:09:00.420Z", state.getBookmark());
        assertEquals(1, state.getReceived());
        assertNotNull(state.getLastTry());
        addToState("bookmark", "2026-12-22T19:09:00.420Z", "older");
        assertEquals("an old bookmark only means asking again", 1,
                collection.collect(openIntern).getSkipped());
    }
}
