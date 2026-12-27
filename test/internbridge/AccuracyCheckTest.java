package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;

/** Does the tool count honestly? It is tested only with invented posts. */
public class AccuracyCheckTest {

    /** In the example file, two answers of the "person" are wrong on purpose. */
    @Test
    public void theToolFindsTheDifferences() throws Exception {
        String report = new AccuracyCheck().check(Path.of("accuracy", "invented-examples.txt"));
        assertTrue(report, report.startsWith("INVENTED EXAMPLES. This says nothing about real"));
        assertTrue(report, report.contains("3 posts. The number of jobs was right in 3."));
        assertTrue(report, report.matches("(?s).*Title +3 +0 +0 +0\\s.*"));
        assertTrue(report, report.matches("(?s).*Location +2 +0 +1 +0\\s.*"));
        assertTrue(report, report.matches("(?s).*Deadline +2 +0 +0 +1\\s.*"));
        assertTrue(report, report.contains(
                "Post 2, job 2, Deadline: right is '2027-01-06', we read '2027-01-05'"));
    }

    @Test
    public void withoutRealPostsThereIsNoResult() throws Exception {
        assertEquals("There are no posts in this file yet, so there is no result.",
                checkText("KIND: REAL\n# === POST\n# an example in a comment\n"));
    }

    private String checkText(String text) throws Exception {
        Path file = Files.createTempFile("internbridge-accuracy", ".txt");
        try {
            Files.writeString(file, text);
            return new AccuracyCheck().check(file);
        } finally {
            Files.delete(file);
        }
    }

    @Test
    public void anIncompleteFileIsRefused() throws Exception {
        String post = "=== POST\nDATE: 2026-12-20\n--- TEXT\nPosition: Intern\n";
        String[] wrong = {post + "--- NOTHING", "KIND: REAL\n" + post,
            "KIND: REAL\n" + post + "--- ANSWER\nTitle: Intern",
            "KIND: REAL\n" + post.replace("DATE: 2026-12-20\n", "") + "--- NOTHING"};
        for (String text : wrong) {
            try {
                checkText(text);
                fail(text);
            } catch (IllegalArgumentException e) {
                assertTrue(e.getMessage().contains("KIND") || e.getMessage().contains("Post 1"));
            }
        }
    }

    @Test
    public void eachKindOfMistakeIsCountedApart() throws Exception {
        String report = checkText("KIND: REAL\n=== POST\nDATE: 2026-12-20\n--- TEXT\n"
                + "Position: Intern\nCompany: Example\nDeadline: next Friday\n"
                + "Call 0911 22 33 44\n--- ANSWER\nTitle: Intern\nOrganization: Not stated\n"
                + "Location: Adama\nDeadline: 2026-12-25\nLink: Not stated\n");
        assertTrue(report, report.startsWith("1 posts."));
        assertTrue("invented by the program", report.matches("(?s).*Organization +0 +0 +0 +1\\s.*"));
        assertTrue(report, report.matches("(?s).*Location +0 +0 +1 +0\\s.*"));
        assertTrue("the student is warned", report.matches("(?s).*Deadline +0 +1 +0 +0\\s.*"));
        assertTrue(report.contains("still holds a phone number"));
    }
}
