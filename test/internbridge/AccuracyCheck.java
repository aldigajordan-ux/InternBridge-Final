package internbridge;

import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.service.OpportunityProcessor;
import internbridge.service.TextTool;
import internbridge.storage.JsonRepository;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Compares what InternBridge reads with the answers of a person. It is not a
 * JUnit test, because a wrong answer is a result here and not a mistake in
 * the program.
 *
 * A wrong detail is worse than a missing one, so they are counted apart.
 */
public class AccuracyCheck {
    private static final String[] FIELDS =
            {"Title", "Organization", "Location", "Deadline", "Link"};
    private static final int CORRECT = 0;
    private static final int WARNED = 1;    // missing, but the student is told
    private static final int MISSING = 2;
    private static final int WRONG = 3;

    /** One post and the answers of a person, one array for each job. */
    private static class Post {
        private LocalDate date;
        private String text = "";
        private final List<String[]> answers = new ArrayList<>();
        private boolean nothing = false;
    }

    private final int[][] counts = new int[FIELDS.length][4];
    private final List<String> details = new ArrayList<>();
    private int posts = 0;
    private int rightNumberOfJobs = 0;
    private String kind = "";

    public static void main(String[] args) throws Exception {
        Path file = Path.of(args.length > 0 ? args[0] : "accuracy/real-posts.txt");
        System.out.println(new AccuracyCheck().check(file));
    }

    /** Returns the whole report. */
    public String check(Path file) throws Exception {
        List<Post> all = read(Files.readAllLines(file, StandardCharsets.UTF_8));
        if (!kind.equals("REAL") && !kind.equals("INVENTED")) {
            throw new IllegalArgumentException("The file must begin with KIND: REAL or "
                    + "KIND: INVENTED.");
        }
        for (Post post : all) {
            posts++;
            compare(post);
        }
        return makeReport();
    }

    // ---------- Reading the file ----------

    private List<Post> read(List<String> lines) {
        List<Post> all = new ArrayList<>();
        Post post = null;
        String part = "";
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).replace("\uFEFF", "");
            if (line.startsWith("KIND:")) {
                kind = line.substring(5).trim();
            } else if (line.startsWith("=== POST")) {
                post = new Post();
                all.add(post);
                part = "";
            } else if (post != null && line.startsWith("--- ")) {
                part = line.substring(4).trim();
                if (part.equals("ANSWER")) {
                    post.answers.add(new String[FIELDS.length]);
                } else if (part.equals("NOTHING")) {
                    post.nothing = true;
                }
            } else if (post != null && part.equals("TEXT")) {
                post.text += line + "\n";
            } else if (post != null && line.startsWith("DATE:")) {
                post.date = LocalDate.parse(line.substring(5).trim());
            } else if (post != null && part.equals("ANSWER")) {
                readAnswer(line, post.answers.get(post.answers.size() - 1));
            }
        }
        for (int i = 0; i < all.size(); i++) {
            checkComplete(all.get(i), i + 1);
        }
        return all;
    }

    private void readAnswer(String line, String[] answer) {
        for (int i = 0; i < FIELDS.length; i++) {
            if (line.startsWith(FIELDS[i] + ":")) {
                answer[i] = line.substring(FIELDS[i].length() + 1).trim();
            }
        }
    }

    /** A forgotten answer must not be counted as if the program was wrong. */
    private void checkComplete(Post post, int number) {
        if (post.date == null || post.text.isBlank()
                || post.nothing != post.answers.isEmpty()) {
            throw new IllegalArgumentException("Post " + number + " needs a DATE, a TEXT, and "
                    + "either ANSWER or NOTHING.");
        }
        for (String[] answer : post.answers) {
            for (int i = 0; i < FIELDS.length; i++) {
                if (answer[i] == null || answer[i].isEmpty()) {
                    throw new IllegalArgumentException("Post " + number + " has no answer for "
                            + FIELDS[i] + ". Write Not stated if the post does not say it.");
                }
            }
        }
        if (post.text.replaceAll("[ -]", "").matches("(?s).*(\\+251|0)[79][0-9]{8}.*")) {
            details.add("WARNING: post " + number + " still holds a phone number.");
        }
    }

    // ---------- Comparing ----------

    /** The post goes through all the normal steps, in a temporary folder. */
    private List<Opportunity> process(Post post) throws Exception {
        Path folder = Files.createTempDirectory("internbridge-accuracy");
        try {
            JsonRepository<Opportunity> listings = new JsonRepository<>(
                    folder.resolve("opportunities.json"), Opportunity[].class);
            JsonRepository<RawAnnouncement> announcements = new JsonRepository<>(
                    folder.resolve("announcements.json"), RawAnnouncement[].class);
            OpportunityProcessor processor = new OpportunityProcessor(announcements, listings);
            List<RawAnnouncement> one = new ArrayList<>();
            one.add(new RawAnnouncement("Check", "1", post.text, post.date));
            processor.receive(one);
            processor.processWaiting();
            return listings.findAll();
        } finally {
            for (File each : folder.toFile().listFiles()) {
                each.delete();
            }
            folder.toFile().delete();
        }
    }

    private void compare(Post post) throws Exception {
        List<Opportunity> found = process(post);
        if (found.size() == post.answers.size()) {
            rightNumberOfJobs++;
        } else {
            details.add("Post " + posts + ": " + post.answers.size() + " job(s) expected, "
                    + found.size() + " found");
        }
        for (int job = 0; job < post.answers.size(); job++) {
            Opportunity listing = (job < found.size()) ? found.get(job) : null;
            for (int i = 0; i < FIELDS.length; i++) {
                String right = post.answers.get(job)[i];
                String read = (listing == null) ? null : valueOf(listing, i);
                boolean warned = i == 3 && listing != null
                        && listing.getDeadlineAsWritten() != null;
                int result = judge(right, read, warned);
                counts[i][result]++;
                if (result != CORRECT) {
                    details.add("Post " + posts + ", job " + (job + 1) + ", " + FIELDS[i]
                            + ": right is '" + right + "', we read "
                            + (read == null ? "nothing" : "'" + read + "'")
                            + (result == WARNED ? " (but the student is warned)" : ""));
                }
            }
        }
    }

    private int judge(String right, String read, boolean warned) {
        if (right.equalsIgnoreCase("Unclear")) {
            return (read != null) ? WRONG : (warned ? CORRECT : MISSING);
        }
        if (right.equalsIgnoreCase("Not stated")) {
            return (read == null) ? CORRECT : WRONG;   // we said something that is not there
        }
        if (read == null) {
            return warned ? WARNED : MISSING;
        }
        return TextTool.simplify(right).equals(TextTool.simplify(read)) ? CORRECT : WRONG;
    }

    private String valueOf(Opportunity listing, int field) {
        switch (field) {
            case 0:
                return listing.getTitle();
            case 1:
                return listing.getOrganization();
            case 2:
                if (listing.getCity() == null || listing.getCountry() == null) {
                    return listing.getCity() == null ? listing.getCountry() : listing.getCity();
                }
                return listing.getCity() + ", " + listing.getCountry();
            case 3:
                return listing.getDeadline() == null ? null : listing.getDeadline().toString();
            default:
                return listing.getApplicationLink();
        }
    }

    // ---------- The report ----------

    private String makeReport() {
        if (posts == 0) {
            return "There are no posts in this file yet, so there is no result.";
        }
        String text = kind.equals("INVENTED")
                ? "INVENTED EXAMPLES. This says nothing about real announcements.\n\n" : "";
        text += posts + " posts. The number of jobs was right in " + rightNumberOfJobs + ".\n\n";
        text += String.format("%-14s%8s%18s%9s%7s%n", "", "correct", "missing, warned",
                "missing", "wrong");
        for (int i = 0; i < FIELDS.length; i++) {
            text += String.format("%-14s%8d%18d%9d%7d%n", FIELDS[i], counts[i][CORRECT],
                    counts[i][WARNED], counts[i][MISSING], counts[i][WRONG]);
        }
        text += "\nEverything that was not correct:\n";
        for (String each : details) {
            text += "- " + each + "\n";
        }
        return details.isEmpty() ? text + "- nothing\n" : text;
    }
}
