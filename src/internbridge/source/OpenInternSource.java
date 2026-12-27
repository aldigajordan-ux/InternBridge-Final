package internbridge.source;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import internbridge.exception.SourceUnavailableException;
import internbridge.model.RawAnnouncement;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the public daily file of OpenIntern (openintern.dev).
 *
 * We do not call its API, because its robots.txt asks programs not to. The
 * daily file is offered for exactly this use. Its rules are in DATA.md:
 * - Titles, companies, places, dates and links may be used.
 * - Excerpts belong to the employers, so we never store them.
 * - Refresh at least weekly, and drop the IDs in denylist.json.
 */
public class OpenInternSource extends HttpSource {
    public static final String NAME = "OpenIntern";
    private static final String FOLDER =
            "https://github.com/dnexdev/openintern/releases/download/dump-latest/";

    @Override
    public String getName() {
        return NAME;
    }

    /** A small file first. It says when the big file was made. */
    @Override
    protected String buildUrl(String bookmark) {
        return FOLDER + "MANIFEST.json";
    }

    /** The bookmark is the time at which the last file we read was made. */
    @Override
    protected FetchResult parse(String answer, String bookmark)
            throws SourceUnavailableException {
        String madeAt = JsonParser.parseString(answer).getAsJsonObject()
                .get("generatedAt").getAsString();
        if (madeAt.equals(bookmark)) {
            return new FetchResult(new ArrayList<>(), bookmark);   // nothing new
        }
        JsonObject denied = readFile("denylist.json", madeAt);
        JsonObject file = readFile("jobs.json", madeAt);
        JsonArray jobs = file.getAsJsonArray("jobs");
        if (jobs.isEmpty() || jobs.size() != file.get("count").getAsInt()) {
            throw new SourceUnavailableException("The OpenIntern file is not complete.");
        }

        List<RawAnnouncement> announcements = new ArrayList<>();
        int unreadable = 0;
        for (JsonElement job : jobs) {
            try {
                announcements.add(toAnnouncement(job.getAsJsonObject()));
            } catch (RuntimeException e) {
                unreadable++;   // one bad entry must not spoil the others
            }
        }
        if (announcements.isEmpty()) {
            throw new SourceUnavailableException("The OpenIntern file has a new form "
                    + "that we do not understand.");
        }
        FetchResult result = new FetchResult(announcements, madeAt);
        result.setUnreadable(unreadable);
        // With unreadable entries we do not know everything that is offered.
        result.setCompleteList(unreadable == 0);
        for (JsonElement entry : denied.getAsJsonArray("jobs")) {
            result.addWithdrawnId(RawAnnouncement.makeId(NAME,
                    entry.getAsJsonObject().get("id").getAsString()));
        }
        return result;
    }

    /**
     * The files are replaced one after another. If they do not have the same
     * time, we came in the middle of that and try again another time.
     */
    private JsonObject readFile(String name, String madeAt)
            throws SourceUnavailableException {
        JsonObject file = JsonParser.parseString(download(FOLDER + name)).getAsJsonObject();
        if (!madeAt.equals(file.get("generatedAt").getAsString())) {
            throw new SourceUnavailableException(
                    "OpenIntern is just updating its files. Please try again later.");
        }
        return file;
    }

    /**
     * Writes the facts as labelled lines. So the normal extractor can read
     * them, and no part of the processing needs to know about OpenIntern.
     */
    private RawAnnouncement toAnnouncement(JsonObject job) {
        String title = oneLine(job.get("title").getAsString());
        String company = oneLine(job.getAsJsonObject("company").get("name").getAsString());
        String link = job.get("apply_url").getAsString().trim();
        if (title.isEmpty() || link.isEmpty()) {
            throw new IllegalArgumentException("A title and a link are needed.");
        }
        String text = "Title: " + title + "\nCompany: " + company;
        String places = join(job.getAsJsonArray("locations"), "; ");
        if (!places.isEmpty()) {
            text += "\nLocation: " + places;
        }
        if (job.get("is_remote").getAsBoolean()) {
            text += "\nWork mode: Remote";
        }
        text += "\nType: Internship";   // OpenIntern lists only internships
        String months = join(job.getAsJsonArray("duration_months"), ", ");
        if (!months.isEmpty()) {
            text += "\nDuration: " + months + (months.equals("1") ? " month" : " months");
        }
        text += "\nApply: " + link;

        RawAnnouncement announcement = new RawAnnouncement(NAME,
                job.get("id").getAsString(), text, LocalDate.now());
        announcement.setLink(link);
        announcement.setPublishedOn(dayOf(job.get("posted_at")));
        return announcement;
    }

    private String oneLine(String text) {
        return text.replaceAll("\\s+", " ").trim();
    }

    private String join(JsonArray values, String separator) {
        String text = "";
        for (JsonElement value : values) {
            text += (text.isEmpty() ? "" : separator) + oneLine(value.getAsString());
        }
        return text;
    }

    /** "2026-12-20T08:15:00Z" gives 20 December. Null when it is not stated. */
    private LocalDate dayOf(JsonElement time) {
        if (time == null || time.isJsonNull() || time.getAsString().length() < 10) {
            return null;
        }
        try {
            return LocalDate.parse(time.getAsString().substring(0, 10));
        } catch (DateTimeException e) {
            return null;
        }
    }
}
