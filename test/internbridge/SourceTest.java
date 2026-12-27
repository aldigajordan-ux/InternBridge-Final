package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import internbridge.exception.SourceUnavailableException;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.model.SourceState;
import internbridge.model.WorkArrangement;
import internbridge.service.CollectionService;
import internbridge.service.OpportunityExtractor;
import internbridge.source.FetchResult;
import internbridge.source.HttpSource;
import internbridge.source.OpenInternSource;
import internbridge.source.SavedPostSource;
import internbridge.storage.JsonRepository;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * The sources alone. No test uses the internet. The answers have the form of
 * the real OpenIntern files, but the companies and jobs are invented.
 */
public class SourceTest {
    private static final String TIME = "2026-12-22T19:09:00.420Z";

    /** An OpenIntern source that gets its files from the test. */
    static class FakeOpenIntern extends OpenInternSource {
        String manifest = "{\"generatedAt\":\"" + TIME + "\",\"jobs\":1}";
        String denylist = "{\"generatedAt\":\"" + TIME + "\",\"jobs\":[]}";
        String jobs = file(TIME, job("id-1", "Software Intern", "Example Robotics"));
        List<String> opened = new ArrayList<>();
        boolean offline = false;

        @Override
        protected String download(String url) throws SourceUnavailableException {
            opened.add(url.substring(url.lastIndexOf('/') + 1));
            if (offline) {
                throw new SourceUnavailableException("No internet in this test.");
            }
            if (url.endsWith("MANIFEST.json")) {
                return manifest;
            }
            return url.endsWith("denylist.json") ? denylist : jobs;
        }

        /** Changes the time in all three files, like a new day. */
        void newDay(String time, String... entries) {
            manifest = "{\"generatedAt\":\"" + time + "\"}";
            denylist = "{\"generatedAt\":\"" + time + "\",\"jobs\":[]}";
            jobs = file(time, entries);
        }
    }

    static String file(String time, String... jobs) {
        return "{\"generatedAt\":\"" + time + "\",\"count\":" + jobs.length
                + ",\"jobs\":[" + String.join(",", jobs) + "]}";
    }

    static String job(String id, String title, String company) {
        return "{\"id\":\"" + id + "\",\"title\":\"" + title + "\",\"company\":{\"name\":\""
                + company + "\"},\"locations\":[\"Nairobi, Kenya\"],"
                + "\"apply_url\":\"https://jobs.example.com/" + id + "\","
                + "\"excerpt\":\"SECRET EXCERPT\",\"duration_months\":[3,4],"
                + "\"is_remote\":false,\"posted_at\":\"2026-12-20T08:00:00Z\"}";
    }

    private void assertUnavailable(HttpSource source, String expectedText) {
        try {
            source.fetch(null);
            fail("This should be reported: " + expectedText);
        } catch (SourceUnavailableException e) {
            assertTrue(e.getMessage(), e.getMessage().contains(expectedText));
        }
    }

    // ---------- OpenInternSource ----------

    @Test
    public void aJobBecomesAnAnnouncementWithItsOriginalIdAndLink() throws Exception {
        FakeOpenIntern source = new FakeOpenIntern();
        FetchResult result = source.fetch(null);
        assertEquals(1, result.getAnnouncements().size());
        RawAnnouncement raw = result.getAnnouncements().get(0);
        assertEquals("OpenIntern#id-1", raw.getId());
        assertEquals("OpenIntern", raw.getSourceName());
        assertEquals("https://jobs.example.com/id-1", raw.getLink());
        assertEquals(LocalDate.of(2026, 12, 20), raw.getPublishedOn());
        assertEquals("Title: Software Intern\nCompany: Example Robotics\n"
                + "Location: Nairobi, Kenya\nType: Internship\nDuration: 3, 4 months\n"
                + "Apply: https://jobs.example.com/id-1", raw.getText());
        assertEquals(TIME, result.getNextBookmark());
        assertTrue(result.isCompleteList());
        assertFalse(result.hasMore());
    }

    @Test
    public void excerptsAreNeverStored() throws Exception {
        for (RawAnnouncement raw : new FakeOpenIntern().fetch(null).getAnnouncements()) {
            assertFalse(raw.getText().contains("EXCERPT"));
        }
    }

    @Test
    public void onlyTheDailyFilesAreOpenedAndNeverTheApi() throws Exception {
        FakeOpenIntern source = new FakeOpenIntern() {
            @Override
            protected String download(String url) throws SourceUnavailableException {
                assertTrue(url, url.startsWith("https://github.com/dnexdev/openintern/releases/"));
                return super.download(url);
            }
        };
        source.fetch(null);
        assertEquals("[MANIFEST.json, denylist.json, jobs.json]", source.opened.toString());
    }

    @Test
    public void theBigFileIsNotOpenedAgainWhenNothingChanged() throws Exception {
        FakeOpenIntern source = new FakeOpenIntern();
        FetchResult result = source.fetch(TIME);
        assertTrue(result.getAnnouncements().isEmpty());
        assertFalse("nothing may be closed now", result.isCompleteList());
        assertEquals(TIME, result.getNextBookmark());
        assertEquals("[MANIFEST.json]", source.opened.toString());
    }

    @Test
    public void unknownDetailsStayUnknown() throws Exception {
        FakeOpenIntern source = new FakeOpenIntern();
        source.jobs = file(TIME, "{\"id\":\"x\",\"title\":\" Two\\n lines \",\"company\":"
                + "{\"name\":\"A\"},\"locations\":[],\"apply_url\":\"https://a.example.com/x\","
                + "\"excerpt\":null,\"duration_months\":[],\"is_remote\":true,"
                + "\"posted_at\":null}");
        RawAnnouncement raw = source.fetch(null).getAnnouncements().get(0);
        assertEquals("Title: Two lines\nCompany: A\nWork mode: Remote\nType: Internship\n"
                + "Apply: https://a.example.com/x", raw.getText());
        assertNull(raw.getPublishedOn());
    }

    @Test
    public void malformedAnswersAreReported() {
        String[] strange = {"<html>Error</html>", "[]", "{}", "null", "{ broken", "42"};
        for (String text : strange) {
            FakeOpenIntern first = new FakeOpenIntern();
            first.manifest = text;
            assertUnavailable(first, "do not understand");
            FakeOpenIntern second = new FakeOpenIntern();
            second.jobs = text;
            assertUnavailable(second, "do not understand");
            FakeOpenIntern third = new FakeOpenIntern();
            third.denylist = text;
            assertUnavailable(third, "do not understand");
        }
    }

    @Test
    public void emptyAndCutOffFilesAreReported() {
        FakeOpenIntern empty = new FakeOpenIntern();
        empty.jobs = file(TIME);
        assertUnavailable(empty, "not complete");
        FakeOpenIntern cut = new FakeOpenIntern();
        cut.jobs = cut.jobs.replace("\"count\":1", "\"count\":740");
        assertUnavailable(cut, "not complete");
        FakeOpenIntern newForm = new FakeOpenIntern();
        newForm.jobs = file(TIME, "{\"name\":\"other\"}", "{\"name\":\"form\"}");
        assertUnavailable(newForm, "new form");
    }

    @Test
    public void filesFromTwoDifferentTimesAreNotMixed() {
        FakeOpenIntern source = new FakeOpenIntern();
        source.jobs = source.jobs.replace(TIME, "2026-12-21T19:00:00Z");
        assertUnavailable(source, "updating its files");
    }

    @Test
    public void oneBadEntryDoesNotSpoilTheOthers() throws Exception {
        FakeOpenIntern source = new FakeOpenIntern();
        source.jobs = file(TIME, job("id-1", "Law Intern", "A"), "{\"id\":\"bad\"}", "7",
                job("id-3", "", "A"));
        FetchResult result = source.fetch(null);
        assertEquals(1, result.getAnnouncements().size());
        assertEquals(3, result.getUnreadable());
        assertFalse("the list is not surely complete", result.isCompleteList());
    }

    @Test
    public void withdrawnJobsAreNamed() throws Exception {
        FakeOpenIntern source = new FakeOpenIntern();
        source.denylist = "{\"generatedAt\":\"" + TIME
                + "\",\"jobs\":[{\"id\":\"id-9\",\"reason\":\"closed\"}]}";
        assertEquals("OpenIntern#id-9", source.fetch(null).getWithdrawnIds().get(0));
    }

    // ---------- HttpSource with a small web server on this computer ----------

    /** The smallest possible internet source. */
    private static class PageSource extends HttpSource {
        private final String address;

        PageSource(String address) {
            this.address = address;
        }

        @Override
        public String getName() {
            return "Test page";
        }

        @Override
        protected String buildUrl(String bookmark) {
            return address;
        }

        @Override
        protected FetchResult parse(String answer, String bookmark) {
            return new FetchResult(new ArrayList<>(), answer);
        }
    }

    private static void answer(HttpExchange exchange, int code, String text)
            throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(code, bytes.length == 0 ? -1 : bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @Test
    public void downloadsPagesAndReportsEveryFailure() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String start = "http://127.0.0.1:" + server.getAddress().getPort();
        List<String> visitors = new ArrayList<>();
        server.createContext("/good", exchange -> {
            visitors.add(exchange.getRequestHeaders().getFirst("User-Agent"));
            answer(exchange, 200, "ሰላም");
        });
        server.createContext("/moved", exchange -> {
            exchange.getResponseHeaders().add("Location", start + "/good");
            answer(exchange, 302, "");
        });
        server.createContext("/missing", exchange -> answer(exchange, 404, "no"));
        server.createContext("/busy", exchange -> answer(exchange, 503, "later"));
        server.createContext("/limit", exchange -> answer(exchange, 429, "slower"));
        server.createContext("/empty", exchange -> answer(exchange, 200, "  \n"));
        server.start();
        try {
            assertEquals("ሰላም", new PageSource(start + "/good").fetch(null).getNextBookmark());
            assertEquals("ሰላም", new PageSource(start + "/moved").fetch(null).getNextBookmark());
            assertTrue("we say who we are", visitors.get(0).contains("InternBridge"));
            assertUnavailable(new PageSource(start + "/missing"), "404");
            assertUnavailable(new PageSource(start + "/busy"), "503");
            assertUnavailable(new PageSource(start + "/limit"), "429");
            assertUnavailable(new PageSource(start + "/empty"), "empty answer");
        } finally {
            server.stop(0);
        }
        assertUnavailable(new PageSource(start + "/good"), "could not be reached");
        assertUnavailable(new PageSource("http://nobody.invalid/x"), "could not be reached");
    }

    /** Some addresses hold a password. It must never reach a message or a file. */
    @Test
    public void secretsInAnAddressAreNeverShown() throws Exception {
        String[] addresses = {"http://127.0.0.1:1/botSECRET/x", "http://nobody.invalid/botSECRET",
            "https://example.com/botSECRET with a space", "botSECRET", "http://:SECRET^/"};
        Path folder = Files.createTempDirectory("internbridge-secret");
        for (String address : addresses) {
            PageSource source = new PageSource(address);
            try {
                source.fetch(null);
                fail("This address cannot work: " + address);
            } catch (SourceUnavailableException e) {
                for (Throwable each = e; each != null; each = each.getCause()) {
                    assertFalse(address, ("" + each).contains("SECRET"));
                }
            }
            SourceState state = new CollectionService(
                    new JsonRepository<>(folder.resolve("a.json"), RawAnnouncement[].class),
                    new JsonRepository<>(folder.resolve("o.json"), Opportunity[].class),
                    new JsonRepository<>(folder.resolve("s.json"), SourceState[].class))
                    .collect(source);
            assertFalse(address, state.getProblem().contains("SECRET"));
            assertFalse(Files.readString(folder.resolve("s.json")).contains("SECRET"));
        }
        HttpSource mistake = new PageSource("x") {
            @Override
            protected String buildUrl(String bookmark) {
                throw new IllegalStateException("mistake near botSECRET");
            }
        };
        assertFalse(new CollectionService(
                new JsonRepository<>(folder.resolve("a.json"), RawAnnouncement[].class),
                new JsonRepository<>(folder.resolve("o.json"), Opportunity[].class),
                new JsonRepository<>(folder.resolve("s.json"), SourceState[].class))
                .collect(mistake).getProblem().contains("SECRET"));
        Files.delete(folder.resolve("s.json"));
        Files.delete(folder.resolve("writing.lock"));
        Files.delete(folder);
    }

    // ---------- SavedPostSource ----------

    @Test
    public void savedPostsAreReadOnceUntilTheFileChanges() throws Exception {
        SavedPostSource source = new SavedPostSource("Samples",
                Path.of("sample", "sample-announcements.json"));
        FetchResult first = source.fetch(null);
        assertEquals(10, first.getAnnouncements().size());
        assertTrue(source.fetch(first.getNextBookmark()).getAnnouncements().isEmpty());
        for (RawAnnouncement each : first.getAnnouncements()) {
            assertTrue("samples must say that they are samples",
                    each.getSourceName().startsWith("Sample"));
        }
    }

    @Test
    public void aMissingOrDamagedPostFileIsReported() throws Exception {
        Path damaged = Files.createTempFile("posts", ".json");
        Files.writeString(damaged, "[{ broken");
        Path[] files = {Path.of("nowhere.json"), damaged};
        for (Path file : files) {
            try {
                new SavedPostSource("Samples", file).fetch(null);
                fail("This should be reported.");
            } catch (SourceUnavailableException e) {
                assertFalse(e.getMessage().isEmpty());
            }
        }
        Files.delete(damaged);
    }

    // ---------- Places, as sources write them ----------

    private Opportunity placed(String place) {
        return new OpportunityExtractor().extract(new RawAnnouncement("T", "1",
                "Title: Intern\nLocation: " + place, LocalDate.now())).get(0);
    }

    @Test
    public void aRemoteJobKeepsTheCountryItIsLimitedTo() {
        String[] styles = {"United States - Remote", "Remote (USA)", "Remote, US"};
        for (String style : styles) {
            Opportunity o = placed(style);
            assertEquals(style, "United States", o.getCountry());
            assertEquals(style, WorkArrangement.REMOTE, o.getArrangement());
            assertNull(style, o.getCity());
        }
        assertEquals("TWN", placed("TWN - Remote").getCity());
    }

    @Test
    public void severalCountriesAreNotReducedToOne() {
        Opportunity o = placed("London, United Kingdom; Berlin, Germany");
        assertNull(o.getCountry());
        assertEquals("London, United Kingdom; Berlin, Germany", o.getCity());
        Opportunity same = placed("Boston, USA; Denver, United States");
        assertEquals("United States", same.getCountry());
        assertEquals("Boston; Denver", same.getCity());
        Opportunity unclear = placed("London, UK; San Francisco, CA");
        assertNull("one place names no country", unclear.getCountry());
        assertEquals("Paris", placed("Paris, France; Remote").getCity());
    }
}
