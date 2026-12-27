package internbridge.source;

import internbridge.exception.SourceUnavailableException;
import internbridge.model.RawAnnouncement;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * Everything that all internet sources have in common: downloading, waiting
 * not too long, and turning every kind of failure into one exception.
 *
 * fetch() is written once. A subclass only says which address to open
 * (buildUrl) and what the answer means (parse).
 */
public abstract class HttpSource implements OpportunitySource {
    private static final Duration CONNECT_TIME = Duration.ofSeconds(15);
    private static final Duration ANSWER_TIME = Duration.ofSeconds(60);
    private static final String WHO_WE_ARE = "InternBridge/1.0 (student project)";

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIME)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** The first address to open, for example with the bookmark in it. */
    protected abstract String buildUrl(String bookmark);

    /** Turns the answer into announcements. */
    protected abstract FetchResult parse(String answer, String bookmark)
            throws SourceUnavailableException;

    @Override
    public FetchResult fetch(String bookmark) throws SourceUnavailableException {
        String answer = download(buildUrl(bookmark));
        try {
            return parse(answer, bookmark);
        } catch (RuntimeException e) {
            // For example a page of text where JSON was expected.
            throw new SourceUnavailableException(getName()
                    + " sent an answer that we do not understand.", e);
        }
    }

    /** Most sources do not need to be told that we stored something. */
    @Override
    public void onSaved(List<RawAnnouncement> saved) throws SourceUnavailableException {
    }

    /** What an answer code means. A subclass can explain its own codes. */
    protected String explain(int code) {
        return "answered with the code " + code + ".";
    }

    /**
     * Opens one address and returns its text. Tests replace this method.
     *
     * An address can hold a password, such as the token of a bot. So neither
     * the address nor the original exception, whose text may repeat the
     * address, is passed on. Our own message says what happened.
     */
    protected String download(String url) throws SourceUnavailableException {
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(ANSWER_TIME)
                    .header("User-Agent", WHO_WE_ARE)
                    .GET()
                    .build();
        } catch (IllegalArgumentException e) {
            throw new SourceUnavailableException(getName()
                    + " has a web address that is not written correctly.");
        }
        try {
            HttpResponse<String> response = client.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new SourceUnavailableException(getName() + " "
                        + explain(response.statusCode()));
            }
            if (response.body().isBlank()) {
                throw new SourceUnavailableException(getName() + " sent an empty answer.");
            }
            return response.body();
        } catch (IOException e) {
            throw new SourceUnavailableException(getName() + " could not be reached. "
                    + "Is there an internet connection?");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();   // somebody is closing the program
            throw new SourceUnavailableException("The download was stopped.");
        }
    }
}
