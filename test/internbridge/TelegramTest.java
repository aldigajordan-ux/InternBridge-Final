package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.sun.net.httpserver.HttpServer;
import internbridge.SourceTest.FakeOpenIntern;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.exception.SourceUnavailableException;
import internbridge.model.Administrator;
import internbridge.model.ModerationRecord;
import internbridge.model.Opportunity;
import internbridge.model.ProcessingStatus;
import internbridge.model.RawAnnouncement;
import internbridge.model.SourceReference;
import internbridge.model.SourceState;
import internbridge.model.Student;
import internbridge.service.AccountService;
import internbridge.service.CollectionService;
import internbridge.service.ModerationService;
import internbridge.service.SearchService;
import internbridge.source.OpportunitySource;
import internbridge.source.PartnerChannelSource;
import internbridge.source.StudentInboxSource;
import internbridge.source.TelegramSettings;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import java.io.File;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/**
 * Both Telegram routes with invented messages. NOTHING here talks to the real
 * Telegram. The messages have the form that its documentation describes.
 */
public class TelegramTest {
    private static final String CHANNEL_TOKEN = "111111:channel-SECRET-channel-SECRET";
    private static final String INBOX_TOKEN = "222222:inbox-SECRET-inbox-SECRET-1";
    private static final long NOW = System.currentTimeMillis() / 1000;
    private static final String SOON = LocalDate.now().plusDays(20).toString();

    /** Keeps messages like the real server: asking from number n deletes the ones before. */
    private static class FakeServer {
        private final List<Integer> numbers = new ArrayList<>();
        private final List<String> updates = new ArrayList<>();
        private final List<String> requests = new ArrayList<>();
        private final List<String> sent = new ArrayList<>();
        private int perRequest = 100;
        private int next = 501;
        private boolean offline = false;
        private boolean refusesAnswers = false;

        void add(String kind, String content) {
            numbers.add(next);
            updates.add("{\"update_id\":" + next + ",\"" + kind + "\":" + content + "}");
            next++;
        }

        String answer(String url) throws SourceUnavailableException {
            if (offline) {
                throw new SourceUnavailableException("Telegram could not be reached.");
            }
            String request = URLDecoder.decode(url.substring(url.lastIndexOf('/') + 1),
                    StandardCharsets.UTF_8);
            requests.add(request);
            if (request.startsWith("sendMessage")) {
                if (refusesAnswers) {
                    throw new SourceUnavailableException("The bot was blocked.");
                }
                sent.add(request);
                return "{\"ok\":true,\"result\":{}}";
            }
            int offset = request.indexOf("&offset=");
            if (offset != -1) {
                int from = Integer.parseInt(request.substring(offset + 8));
                while (!numbers.isEmpty() && numbers.get(0) < from) {
                    numbers.remove(0);
                    updates.remove(0);
                }
            }
            int count = Math.min(perRequest, updates.size());
            return "{\"ok\":true,\"result\":["
                    + String.join(",", updates.subList(0, count)) + "]}";
        }
    }

    private Path folder;
    private Repository<RawAnnouncement> announcements;
    private Repository<Opportunity> opportunities;
    private Repository<SourceState> states;
    private CollectionService collection;
    private FakeServer server;

    @Before
    public void setUp() throws Exception {
        folder = Files.createTempDirectory("internbridge-telegram");
        server = new FakeServer();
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

    private static TelegramSettings settings() {
        List<String> channels = new ArrayList<>();
        channels.add("examplejobs");
        channels.add("-1002");
        return new TelegramSettings(CHANNEL_TOKEN, INBOX_TOKEN, channels);
    }

    private PartnerChannelSource channels() {
        return new PartnerChannelSource(settings()) {
            @Override
            protected String download(String url) throws SourceUnavailableException {
                assertTrue(url.startsWith("https://api.telegram.org/bot" + CHANNEL_TOKEN + "/"));
                return server.answer(url);
            }
        };
    }

    private StudentInboxSource inbox(String... blockedChannels) {
        return new StudentInboxSource(settings(), List.of(blockedChannels)) {
            @Override
            protected String download(String url) throws SourceUnavailableException {
                assertTrue(url.startsWith("https://api.telegram.org/bot" + INBOX_TOKEN + "/"));
                return server.answer(url);
            }
        };
    }

    // ---------- Invented messages ----------

    private static String job(String title) {
        return "Position: " + title + "\\nCompany: Example PLC\\nLocation: Hawassa\\nDeadline: "
                + SOON + "\\nApply: https://example.com/" + title.replace(' ', '-');
    }

    private static final String JOBS = "{\"id\":-1001,\"type\":\"channel\","
            + "\"title\":\"Example Jobs\",\"username\":\"ExampleJobs\"}";
    private static final String PRIVATE = "{\"id\":-1002,\"type\":\"channel\",\"title\":\"Campus\"}";
    private static final String STRANGER = "{\"id\":-1003,\"type\":\"channel\","
            + "\"title\":\"Casino\",\"username\":\"casino\"}";

    private static String post(String channel, int number, String text, String more) {
        return "{\"message_id\":" + number + ",\"date\":" + NOW + ",\"chat\":" + channel
                + (text == null ? "" : ",\"text\":\"" + text + "\"") + more + "}";
    }

    private static String forwarded(int student, String origin, String text) {
        return "{\"message_id\":" + (student * 10) + ",\"date\":" + NOW + ",\"from\":{\"id\":"
                + student + ",\"first_name\":\"PersonName\"},\"chat\":{\"id\":" + student
                + ",\"type\":\"private\",\"first_name\":\"PersonName\"}"
                + (origin == null ? "" : ",\"forward_origin\":" + origin)
                + (text == null ? "" : ",\"text\":\"" + text + "\"") + "}";
    }

    private static String fromChannel(String channel, int number) {
        return "{\"type\":\"channel\",\"date\":" + (NOW - 86400) + ",\"chat\":" + channel
                + ",\"message_id\":" + number + "}";
    }

    private static final String HIDDEN_PERSON = "{\"type\":\"hidden_user\",\"date\":" + NOW
            + ",\"sender_user_name\":\"PersonName\"}";

    private int listings() throws Exception {
        return opportunities.findAll().size();
    }

    private String shownSource(String search) throws Exception {
        return new SearchService(opportunities).search(search).get(0)
                .getSources().get(0).getSourceName();
    }

    // ---------- Route A: partner channels ----------

    @Test
    public void aChannelPostBecomesAListingWithItsChannelAndLink() throws Exception {
        server.add("channel_post", post(JOBS, 45, job("Bank Intern"), ""));
        SourceState state = collection.collect(channels());
        assertNull(state.getProblem());
        assertEquals(1, state.getProcessed());

        RawAnnouncement raw = announcements.findById("Telegram channels#-1001/45");
        assertEquals(job("Bank Intern").replace("\\n", "\n"), raw.getText());
        assertEquals("https://t.me/ExampleJobs/45", raw.getLink());
        assertEquals(ProcessingStatus.PROCESSED, raw.getStatus());

        Opportunity listing = new SearchService(opportunities).search("bank hawassa").get(0);
        assertEquals("Example Jobs (@ExampleJobs), Telegram", shownSource("bank"));
        assertEquals("https://t.me/ExampleJobs/45", listing.getSources().get(0).getLink());
        assertEquals("https://example.com/Bank-Intern", listing.getApplicationLink());
        assertFalse("no administrator is needed", listing.isNeedsReview());
        assertNull("a city alone does not state the country", listing.getCountry());
    }

    @Test
    public void onlyChannelPostsAreAskedFor() throws Exception {
        collection.collect(channels());
        assertEquals("getUpdates?limit=100&timeout=2&allowed_updates="
                + "[\"channel_post\",\"edited_channel_post\"]", server.requests.get(0));
    }

    @Test
    public void anEditedPostUpdatesItsListing() throws Exception {
        server.add("channel_post", post(JOBS, 45, job("Bank Intern"), ""));
        collection.collect(channels());
        String later = LocalDate.now().plusDays(30).toString();
        server.add("edited_channel_post",
                post(JOBS, 45, job("Bank Intern").replace(SOON, later), ""));
        collection.collect(channels());
        assertEquals(1, listings());
        assertEquals(LocalDate.parse(later), opportunities.findAll().get(0).getDeadline());
        assertEquals(1, announcements.findAll().get(0).getOlderTexts().size());
    }

    @Test
    public void aPrivateChannelHasANameButNoInventedLink() throws Exception {
        server.add("channel_post", post(PRIVATE, 7, job("Lab Intern"), ""));
        collection.collect(channels());
        assertEquals("Campus, Telegram", shownSource("lab"));
        assertNull(opportunities.findAll().get(0).getSources().get(0).getLink());
    }

    @Test
    public void anUnapprovedChannelIsReportedAndNotStored() throws Exception {
        server.add("channel_post", post(STRANGER, 1, job("Casino Intern"), ""));
        server.add("channel_post", post(STRANGER, 2, job("Casino Clerk"), ""));
        server.add("channel_post", post(JOBS, 45, job("Bank Intern"), ""));
        SourceState state = collection.collect(channels());
        assertEquals(1, listings());
        assertEquals(1, announcements.findAll().size());
        assertEquals(1, state.getNotices().size());
        assertTrue(state.getNotices().get(0).contains("Casino (@casino), number -1003"));
    }

    @Test
    public void linksBehindWordsAndButtonsAreFound() throws Exception {
        String text = "Position: IT Intern\\nCompany: A\\nApply here";
        server.add("channel_post", post(JOBS, 1, text, ",\"entities\":[{\"type\":\"bold\"},"
                + "{\"type\":\"text_link\",\"url\":\"https://example.com/behind\"}]"));
        server.add("channel_post", post(JOBS, 2, text.replace("IT", "Law"),
                ",\"reply_markup\":{\"inline_keyboard\":[[{\"text\":\"Apply\","
                + "\"url\":\"https://example.com/button\"},{\"text\":\"x\"}]]}"));
        collection.collect(channels());
        assertEquals("https://example.com/behind",
                opportunities.findById("Telegram channels#-1001/1-1").getApplicationLink());
        assertEquals("https://example.com/button",
                opportunities.findById("Telegram channels#-1001/2-1").getApplicationLink());
    }

    @Test
    public void picturesAndServiceMessagesAreHandled() throws Exception {
        server.add("channel_post", post(JOBS, 1, null, ",\"photo\":[{}],\"caption\":\""
                + job("Photo Intern") + "\""));
        server.add("channel_post", post(JOBS, 2, null, ",\"photo\":[{}]"));
        server.add("channel_post", post(JOBS, 3, null,
                ",\"photo\":[{}],\"media_group_id\":\"9\""));
        server.add("channel_post", post(JOBS, 4, null, ",\"new_chat_title\":\"New name\""));
        SourceState state = collection.collect(channels());
        assertEquals("the caption is the text", 1, listings());
        assertEquals(1, state.getFlagged());
        RawAnnouncement picture = announcements.findById("Telegram channels#-1001/2");
        assertTrue(picture.getProblems().get(0).contains("only a picture"));
        assertEquals("https://t.me/ExampleJobs/2", picture.getLink());
        assertEquals(2, announcements.findAll().size());
    }

    // ---------- Route B: forwarded by students ----------

    @Test
    public void aForwardedPostKeepsItsOriginAndIsAnswered() throws Exception {
        server.add("message", forwarded(77, fromChannel(STRANGER, 12), job("Bank Intern")));
        SourceState state = collection.collect(inbox());
        assertEquals(1, state.getProcessed());
        RawAnnouncement raw = announcements.findById("Telegram inbox#-1003/12");
        assertEquals("https://t.me/casino/12", raw.getLink());
        assertEquals(LocalDate.now().minusDays(1), raw.getPublishedOn());
        assertEquals("Forwarded by a student from Casino (@casino), Telegram",
                shownSource("bank"));
        assertEquals(1, server.sent.size());
        assertTrue(server.sent.get(0).startsWith("sendMessage?chat_id=77&text=Received: 1"));
        assertEquals("getUpdates?limit=100&timeout=2&allowed_updates=[\"message\"]",
                server.requests.get(0));
    }

    @Test
    public void theSamePostFromManyStudentsIsStoredOnce() throws Exception {
        for (int student = 1; student <= 10; student++) {
            server.add("message", forwarded(student, fromChannel(JOBS, 12), job("Bank Intern")));
        }
        collection.collect(inbox());
        assertEquals(1, announcements.findAll().size());
        assertEquals(1, listings());
        assertEquals("everybody gets an answer", 10, server.sent.size());
    }

    @Test
    public void aPostFromAPersonIsRecognizedByItsText() throws Exception {
        server.add("message", forwarded(1, HIDDEN_PERSON, job("Bank Intern")));
        server.add("message", forwarded(2, HIDDEN_PERSON,
                job("Bank Intern").replace("\\n", " \\n")));
        server.add("message", forwarded(1, HIDDEN_PERSON, job("Law Intern")));
        collection.collect(inbox());
        assertEquals(2, announcements.findAll().size());
        assertEquals("Forwarded by a student, Telegram", shownSource("bank"));
        assertEquals("one answer for two posts", 2, server.sent.size());
        assertTrue(server.sent.get(0).contains("Received: 2"));
    }

    @Test
    public void nothingAboutTheStudentIsStored() throws Exception {
        server.add("message", forwarded(987654321, HIDDEN_PERSON, job("Bank Intern")));
        server.add("message", forwarded(987654321, fromChannel(JOBS, 3), job("Law Intern")));
        collection.collect(inbox());
        for (File each : folder.toFile().listFiles()) {
            String text = Files.readString(each.toPath());
            assertFalse(each.getName(), text.contains("987654321"));
            assertFalse(each.getName(), text.contains("PersonName"));
        }
    }

    @Test
    public void onlyFactsOfForwardedPostsAreShown() throws Exception {
        String longText = "The authors own words. ".repeat(20);
        String text = job("Bank Intern") + "\\nDescription: " + longText
                + "\\nRequirements: Third-year students. " + longText;
        server.add("message", forwarded(1, fromChannel(JOBS, 3), text));
        collection.collect(inbox());
        Opportunity listing = opportunities.findAll().get(0);
        assertNull(listing.getDescription());
        assertTrue(listing.getEligibility().startsWith("Third-year students."));
        assertTrue(listing.getEligibility().endsWith("(see the original post)"));
        assertTrue(listing.getEligibility().length() < 240);
        assertTrue("we keep the original for ourselves",
                announcements.findAll().get(0).getText().contains(longText.trim()));

        server.add("channel_post", post(JOBS, 4, text.replace("Bank", "Law"), ""));
        collection.collect(channels());
        assertTrue("a partner agreed to more",
                opportunities.findById("Telegram channels#-1001/4-1").getDescription()
                        .contains("own words"));
    }

    @Test
    public void typedTextAndGroupsAreNotAnnouncements() throws Exception {
        server.add("message", forwarded(5, null, "/start"));
        server.add("message", forwarded(5, null, job("Typed Intern")));
        server.add("message", forwarded(6, HIDDEN_PERSON, null));
        server.add("message", forwarded(7, fromChannel(JOBS, 1), job("Group Intern"))
                .replace("\"private\"", "\"group\""));
        collection.collect(inbox());
        assertEquals(0, announcements.findAll().size());
        assertEquals("nobody in the group is answered", 2, server.sent.size());
        assertTrue(server.sent.get(0).contains("Please forward"));
    }

    @Test
    public void aStudentWhoBlockedTheBotCausesNoLoss() throws Exception {
        server.refusesAnswers = true;
        server.add("message", forwarded(1, fromChannel(JOBS, 3), job("Bank Intern")));
        SourceState state = collection.collect(inbox());
        assertNull(state.getProblem());
        assertEquals(1, listings());
        assertTrue(state.getNotices().get(0).contains("1 answer(s) could not be sent"));
        assertTrue("it is confirmed", server.updates.isEmpty());
    }

    @Test
    public void receivedIsNeverSaidWhenStoringFailed() throws Exception {
        server.add("message", forwarded(1, fromChannel(JOBS, 3), job("Bank Intern")));
        Files.writeString(folder.resolve("announcements.json"), "[{ broken");
        StudentInboxSource source = inbox();
        try {
            collection.collect(source);
            fail("The damaged file should be reported.");
        } catch (DataStorageException e) {
            assertTrue(server.sent.isEmpty());
            assertEquals("Telegram still has it", 1, server.updates.size());
        }
        Files.delete(folder.resolve("announcements.json"));
        collection.collect(source);
        assertEquals("one answer, not two", 1, server.sent.size());
        assertTrue(server.sent.get(0).contains("Received: 1"));
    }

    // ---------- Safe storing and confirming ----------

    @Test
    public void messagesAreConfirmedOnlyAfterTheyAreStored() throws Exception {
        server.perRequest = 2;
        for (int i = 1; i <= 5; i++) {
            server.add("channel_post", post(JOBS, i, job("Intern Number" + i), ""));
        }
        PartnerChannelSource source = new PartnerChannelSource(settings()) {
            @Override
            protected String download(String url) throws SourceUnavailableException {
                try {
                    int stored = announcements.findAll().size();
                    int before = server.updates.size();
                    String answer = server.answer(url);
                    int confirmed = 5 - server.updates.size();
                    assertTrue(confirmed + " confirmed, but only " + stored + " stored",
                            confirmed <= stored);
                    assertTrue(before >= server.updates.size());
                    return answer;
                } catch (DataStorageException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
        SourceState state = collection.collect(source);
        assertNull(state.getProblem());
        assertEquals(5, state.getReceived());
        assertEquals("update 505", state.getBookmark());
        assertTrue(server.updates.isEmpty());
        assertEquals(5, listings());
    }

    @Test
    public void whenStoringFailsNothingIsConfirmed() throws Exception {
        server.add("channel_post", post(JOBS, 1, job("Bank Intern"), ""));
        Files.writeString(folder.resolve("announcements.json"), "[{ broken");
        PartnerChannelSource source = channels();
        try {
            collection.collect(source);
            fail("The damaged file should be reported.");
        } catch (DataStorageException e) {
            assertEquals(1, server.updates.size());
            assertNull("no checkpoint without the posts", states.findById("Telegram channels"));
        }
        Files.delete(folder.resolve("announcements.json"));
        assertEquals("even with the same object", 1,
                collection.collect(source).getProcessed());
        assertEquals(1, listings());
    }

    @Test
    public void aStopBeforeConfirmingCausesNoCopies() throws Exception {
        server.add("channel_post", post(JOBS, 1, job("Bank Intern"), ""));
        PartnerChannelSource stopped = new PartnerChannelSource(settings()) {
            @Override
            protected String download(String url) throws SourceUnavailableException {
                if (url.contains("offset")) {
                    throw new SourceUnavailableException("The computer was switched off.");
                }
                return server.answer(url);
            }
        };
        assertNotNull(collection.collect(stopped).getProblem());
        assertEquals("stored, but still waiting at Telegram", 1, server.updates.size());
        assertEquals(1, listings());

        restart();
        SourceState state = collection.collect(channels());
        assertEquals(1, state.getSkipped());
        assertEquals(1, listings());
        assertTrue(server.updates.isEmpty());
    }

    @Test
    public void newRandomNumbersAfterAQuietWeekAreNoProblem() throws Exception {
        server.next = 900000;
        server.add("channel_post", post(JOBS, 1, job("Bank Intern"), ""));
        collection.collect(channels());
        restart();
        server.next = 17;                              // much lower than before
        server.add("channel_post", post(JOBS, 2, job("Law Intern"), ""));
        SourceState state = collection.collect(channels());
        assertEquals(1, state.getProcessed());
        assertEquals("update 17", state.getBookmark());
        assertEquals(2, listings());
    }

    @Test
    public void nothingNewIsNotAnError() throws Exception {
        SourceState state = collection.collect(channels());
        assertNull(state.getProblem());
        assertEquals(0, state.getReceived());
        assertNotNull(state.getLastSuccess());
        assertEquals(1, server.requests.size());
    }

    @Test
    public void aFailedAnnouncementIsKeptAndTriedAgain() throws Exception {
        server.add("channel_post", post(JOBS, 1, job("Bank Intern"), ""));
        collection.collect(channels());
        RawAnnouncement raw = announcements.findAll().get(0);
        raw.startAttempt();
        raw.fail("a mistake in the program");
        announcements.save(raw);
        opportunities.delete("Telegram channels#-1001/1-1");
        restart();
        assertEquals("Telegram does not need to send it again", 1,
                collection.collect(channels()).getProcessed());
        assertEquals(1, listings());
    }

    // ---------- Failures ----------

    @Test
    public void withoutInternetTheMessagesWait() throws Exception {
        server.add("channel_post", post(JOBS, 1, job("Bank Intern"), ""));
        server.offline = true;
        SourceState state = collection.collect(channels());
        assertTrue(state.getProblem().contains("could not be reached"));
        assertNull(state.getLastSuccess());
        server.offline = false;
        assertEquals(1, collection.collect(channels()).getProcessed());
    }

    @Test
    public void aLongBreakIsReportedAsPossibleLoss() throws Exception {
        LocalDateTime now = LocalDateTime.of(2026, 12, 23, 10, 0);
        SourceState state = new SourceState("Telegram channels");
        state.checkForLoss(24, now);
        assertTrue("the first run cannot miss anything", state.getNotices().isEmpty());
        state.succeed(now.minusHours(23));
        state.checkForLoss(24, now);
        assertTrue(state.getNotices().isEmpty());
        state.succeed(now.minusDays(3));
        state.checkForLoss(24, now);
        assertTrue(state.getNotices().get(0).contains(
                "posts from 2026-12-20 10:00 to 2026-12-22 10:00 may be missing"));
        state.checkForLoss(0, now);
        assertEquals("other sources keep everything", 1, state.getNotices().size());

        SourceState old = new SourceState("Telegram channels");
        old.succeed(LocalDateTime.now().minusDays(2));
        states.save(old);
        assertTrue(collection.collect(channels()).getNotices().get(0).contains("POSSIBLE LOSS"));
    }

    @Test
    public void strangeMessagesDoNotStopTheOthers() throws Exception {
        server.add("channel_post", "{\"message_id\":1}");
        server.add("channel_post", "7");
        server.add("my_chat_member", "{\"date\":1}");
        server.add("channel_post", post(JOBS, 2, "", ""));
        server.add("channel_post", post(JOBS, 3, job("Bank Intern"), ""));
        SourceState state = collection.collect(channels());
        assertNull(state.getProblem());
        assertEquals(2, state.getUnreadable());
        assertEquals(1, listings());
    }

    @Test
    public void whenNothingCanBeReadNothingIsConfirmed() throws Exception {
        server.add("channel_post", "{\"new_form\":1}");
        server.add("channel_post", "{\"new_form\":2}");
        SourceState state = collection.collect(channels());
        assertTrue(state.getProblem().contains("none was confirmed"));
        assertEquals(2, server.updates.size());
        assertNull(state.getBookmark());
    }

    @Test
    public void malformedAnswersAreReported() throws Exception {
        String[] strange = {"<html>", "[]", "{}", "{\"ok\":false}", "{\"ok\":true}", "null",
            "{\"ok\":true,\"result\":[{\"no_number\":1}]}"};
        for (String text : strange) {
            PartnerChannelSource source = new PartnerChannelSource(settings()) {
                @Override
                protected String download(String url) {
                    return text;
                }
            };
            SourceState state = collection.collect(source);
            assertNotNull(text, state.getProblem());
            assertFalse(text, state.getProblem().contains("mistake in this source"));
        }
    }

    // ---------- Secrets ----------

    @Test
    public void errorCodesAreExplainedWithoutTheToken() throws Exception {
        HttpServer local = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int[] code = {401};
        local.createContext("/", exchange -> {
            exchange.sendResponseHeaders(code[0], -1);
            exchange.close();
        });
        local.start();
        PartnerChannelSource source = new PartnerChannelSource(settings()) {
            @Override
            protected String address(String method) {
                return super.address(method).replace("https://api.telegram.org",
                        "http://127.0.0.1:" + local.getAddress().getPort());
            }
        };
        int[] codes = {401, 404, 409, 429, 500};
        String[] parts = {"check the token", "check the token", "only one collection",
            "asked us to wait", "code 500"};
        try {
            for (int i = 0; i < codes.length; i++) {
                code[0] = codes[i];
                String problem = collection.collect(source).getProblem();
                assertTrue(problem, problem.contains(parts[i]));
                assertFalse(problem.contains("SECRET"));
            }
        } finally {
            local.stop(0);
        }
        assertTrue(collection.collect(source).getProblem().contains("could not be reached"));
        assertFalse(Files.readString(folder.resolve("sources.json")).contains("SECRET"));
    }

    @Test
    public void wrongTokensAreExplainedButNeverShown() {
        List<String> none = new ArrayList<>();
        assertNull(settings().getChannelProblem());
        assertNull(settings().getInboxProblem());
        assertNull("spaces and quotation marks are removed", new TelegramSettings(
                " \"" + CHANNEL_TOKEN + "\" ", null, none).getChannelProblem());
        assertTrue(new TelegramSettings(null, "", none).getChannelProblem().contains("missing"));
        String[] wrong = {"SECRET", "123:SECRET", "SECRET with spaces and more letters",
            "123456:SECRET/../../SECRETSECRETSECRET"};
        for (String token : wrong) {
            String problem = new TelegramSettings(token, INBOX_TOKEN, none).getChannelProblem();
            assertTrue(problem.contains("does not look like a bot token"));
            assertFalse(problem.contains("SECRET"));
        }
        TelegramSettings same = new TelegramSettings(INBOX_TOKEN, INBOX_TOKEN, none);
        assertTrue(same.getChannelProblem().contains("its own bot"));
        assertFalse(("" + settings()).contains("SECRET"));
    }

    @Test
    public void theChannelListAcceptsNamesLinksAndNumbers() throws Exception {
        Path file = folder.resolve("channels.txt");
        Files.writeString(file, "\uFEFF# a comment\n\n @First \nhttps://t.me/Second/\r\n-1009\n");
        TelegramSettings read = TelegramSettings.read(file);
        assertEquals(3, read.countApprovedChannels());
        assertTrue(read.isApproved(1, "FIRST"));
        assertTrue(read.isApproved(1, "second"));
        assertTrue(read.isApproved(-1009, null));
        assertFalse(read.isApproved(-1010, null));
        assertFalse(read.isApproved(1, "third"));
        assertEquals(0, TelegramSettings.read(Path.of("nowhere.txt")).countApprovedChannels());
    }

    // ---------- Together with OpenIntern ----------

    @Test
    public void bothRoutesAndOpenInternWorkSideBySide() throws Exception {
        FakeOpenIntern openIntern = new FakeOpenIntern();
        FakeServer channelServer = server;
        channelServer.add("channel_post", post(JOBS, 12, job("Bank Intern"), ""));
        List<OpportunitySource> sources = new ArrayList<>();
        sources.add(openIntern);
        sources.add(channels());
        for (SourceState each : collection.collectAll(sources)) {
            assertNull(each.getProblem());
        }
        server = new FakeServer();                      // the second bot has its own queue
        server.add("message", forwarded(1, fromChannel(JOBS, 12), job("Bank Intern")));
        collection.collect(inbox());

        assertEquals(3, announcements.findAll().size());
        assertEquals("the forwarded post is the same opportunity", 2, listings());
        assertEquals(3, states.findAll().size());
        Opportunity bank = opportunities.findById("Telegram channels#-1001/12-1");
        String names = "";
        for (SourceReference each : bank.getSources()) {
            names += each.getSourceName() + "|";
        }
        assertEquals("Example Jobs (@ExampleJobs), Telegram|"
                + "Forwarded by a student from Example Jobs (@ExampleJobs), Telegram|", names);
        assertEquals("OpenIntern", shownSource("software"));
    }

    @Test
    public void aProblemWithTelegramDoesNotTouchOpenIntern() throws Exception {
        FakeOpenIntern openIntern = new FakeOpenIntern();
        server.offline = true;
        List<OpportunitySource> sources = new ArrayList<>();
        sources.add(channels());
        sources.add(openIntern);
        List<SourceState> reports = collection.collectAll(sources);
        assertNotNull(reports.get(0).getProblem());
        assertNull(reports.get(1).getProblem());
        assertEquals(1, new SearchService(opportunities).search("software").size());

        openIntern.newDay("2026-12-23T19:00:00Z",
                SourceTest.job("id-1", "Software Intern", "Example Robotics"));
        server.offline = false;
        server.add("channel_post", post(JOBS, 1, job("Bank Intern"), ""));
        collection.collectAll(sources);
        assertNull("OpenIntern never closes a Telegram listing",
                opportunities.findById("Telegram channels#-1001/1-1").getClosedOn());
    }

    // ---------- Limits for the inbox (Stage 8) ----------

    @Test
    public void onePersonCanSendTenPostsForEachCollection() throws Exception {
        server.perRequest = 4;   // the limit counts over several batches
        for (int i = 1; i <= 13; i++) {
            server.add("message", forwarded(77, fromChannel(JOBS, i), job("Intern A" + i)));
        }
        server.add("message", forwarded(88, fromChannel(JOBS, 50), job("Intern B")));
        SourceState state = collection.collect(inbox());
        assertNull(state.getProblem());
        assertEquals("ten from one and one from another", 11, announcements.findAll().size());
        String answers = String.join("\n", server.sent);
        assertTrue(answers, answers.contains("chat_id=77&text=Received: 2. "));
        assertTrue(answers, answers.contains("Not accepted: 2, because one person can send 10"));
        assertTrue(answers, answers.contains("chat_id=88&text=Received: 1"));
        assertTrue(state.getNotices().get(0).contains("were not accepted"));
        for (File file : folder.toFile().listFiles()) {
            assertFalse("the number of a person is never stored",
                    Files.readString(file.toPath()).matches("(?s).*\\b(77|88)\\b.*"));
        }

        server.add("message", forwarded(77, fromChannel(JOBS, 60), job("Intern C")));
        collection.collect(inbox());
        assertEquals("the next collection starts again", 12, announcements.findAll().size());
    }

    @Test
    public void postsFromABlockedChannelAreNotTaken() throws Exception {
        server.add("message", forwarded(77, fromChannel(STRANGER, 5), job("Casino Intern")));
        server.add("message", forwarded(77, fromChannel(JOBS, 6), job("IT Intern")));
        SourceState state = collection.collect(inbox("-1003"));
        assertEquals(1, announcements.findAll().size());
        assertEquals(1, state.getReceived());
        assertTrue(server.sent.get(0).contains("Received: 1"));
        assertTrue(server.sent.get(0).contains("we do not take posts from that channel"));
        assertTrue("they are confirmed, so they do not come again", server.updates.isEmpty());
    }

    @Test
    public void anAdministratorCanBlockAndAllowAChannel() throws Exception {
        server.add("message", forwarded(77, fromChannel(STRANGER, 5), job("Casino Intern")));
        server.add("message", forwarded(77, HIDDEN_PERSON, job("Other Intern")));
        collection.collect(inbox());
        AccountService accounts = new AccountService(
                new JsonRepository<>(folder.resolve("students.json"), Student[].class),
                new JsonRepository<>(folder.resolve("admins.json"), Administrator[].class));
        Administrator admin = accounts.registerAdministrator(null, "Abel", "a@example.com",
                "password1");
        ModerationService moderation = new ModerationService(accounts, opportunities,
                announcements, new JsonRepository<>(folder.resolve("moderation.json"),
                ModerationRecord[].class), states, folder.resolve("collecting.lock"));

        String post = StudentInboxSource.NAME + "#-1003/5";
        moderation.blockChannel(admin, post, "Only casino adverts");
        assertEquals("-1003", moderation.findBlocks().get(0).getTargetId());
        assertEquals("the listing itself is another decision", 2, listings());
        for (RawAnnouncement each : announcements.findAll()) {
            try {
                moderation.blockChannel(admin, each.getId(), "again");
                fail("already blocked, or not from a channel");
            } catch (InvalidInputException e) {
                assertTrue(e.getMessage(), e.getMessage().contains("block"));
            }
        }
        moderation.unblockChannel(admin, "-1003", "They stopped");
        assertTrue(moderation.findBlocks().isEmpty());
        moderation.blockChannel(admin, post, "They began again");
        assertEquals(1, moderation.findBlocks().size());
        assertEquals("nothing is lost from the history", 3,
                moderation.findHistory(admin, "-1003").size());
    }
}
