package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Administrator;
import internbridge.model.Application;
import internbridge.model.Notification;
import internbridge.model.NotificationType;
import internbridge.model.Opportunity;
import internbridge.model.SavedOpportunity;
import internbridge.model.Student;
import internbridge.model.User;
import internbridge.service.AccountService;
import internbridge.service.NotificationService;
import internbridge.service.SearchService;
import internbridge.service.StudentActivityService;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class NotificationServiceTest {
    private static final LocalDate TODAY = LocalDate.now();
    private Path folder;
    private Repository<Opportunity> opportunities;
    private Repository<Student> students;
    private StudentActivityService activity;
    private NotificationService notices;
    private Student sara;
    private Student musa;
    private User admin;

    @Before
    public void setUp() throws Exception {
        folder = Files.createTempDirectory("internbridge-notices");
        restart();
        sara = new Student("student-1", "Sara", "sara@example.com", "hash");
        musa = new Student("student-2", "Musa", "musa@example.com", "hash");
        admin = new Administrator("admin-1", "Abel", "abel@example.com", "hash");
        students.save(sara);
        students.save(musa);
    }

    @After
    public void deleteFolder() {
        for (File each : folder.toFile().listFiles()) {
            each.delete();
        }
        folder.toFile().delete();
    }

    private void restart() {
        opportunities = new JsonRepository<>(
                folder.resolve("opportunities.json"), Opportunity[].class);
        students = new JsonRepository<>(folder.resolve("students.json"), Student[].class);
        activity = new StudentActivityService(opportunities,
                new JsonRepository<>(folder.resolve("saved.json"), SavedOpportunity[].class),
                new JsonRepository<>(folder.resolve("applications.json"), Application[].class));
        AccountService accounts = new AccountService(students, new JsonRepository<>(
                folder.resolve("administrators.json"), Administrator[].class));
        notices = new NotificationService(new JsonRepository<>(
                folder.resolve("notifications.json"), Notification[].class),
                activity, accounts);
    }

    /** A null number means that the announcement states no deadline. */
    private void listing(String id, Integer daysFromToday) throws Exception {
        Opportunity listing = new Opportunity(id, "Title " + id);
        if (daysFromToday != null) {
            listing.setDeadline(TODAY.plusDays(daysFromToday));
        }
        opportunities.save(listing);
    }

    private int countAfterCheck(LocalDate day) throws Exception {
        notices.checkDeadlines(sara, day);
        return notices.findNotices(sara).size();
    }

    // ---------- Which notices are created ----------

    @Test
    public void aNoticeStartsExactlySevenDaysBeforeTheDeadline() throws Exception {
        listing("a", 8);
        activity.save(sara, "a");
        assertEquals(0, countAfterCheck(TODAY));
        assertEquals(1, countAfterCheck(TODAY.plusDays(1)));
        Notification notice = notices.findNotices(sara).get(0);
        assertEquals(NotificationType.DEADLINE_SOON, notice.getType());
        assertEquals("a", notice.getOpportunityId());
        assertTrue(notice.getText().contains("Title a"));
        assertTrue(notice.getText().contains(TODAY.plusDays(8).toString()));
    }

    @Test
    public void theDeadlineDayItselfIsStillSoonAndTheNextDayIsExpired() throws Exception {
        listing("a", 0);
        activity.save(sara, "a");
        notices.checkDeadlines(sara, TODAY);
        assertEquals(NotificationType.DEADLINE_SOON, notices.findNotices(sara).get(0).getType());
        notices.checkDeadlines(sara, TODAY.plusDays(1));
        assertEquals(2, notices.findNotices(sara).size());
        assertEquals("newest first", NotificationType.EXPIRED,
                notices.findNotices(sara).get(0).getType());
    }

    @Test
    public void onlySavedListingsWithADeadlineGiveNotices() throws Exception {
        listing("notSaved", 2);
        listing("noDeadline", null);
        listing("far", 60);
        activity.save(sara, "noDeadline");
        activity.save(sara, "far");
        assertEquals(0, countAfterCheck(TODAY));
    }

    @Test
    public void noNoticeWhenTheStudentHasApplied() throws Exception {
        listing("a", 3);
        activity.save(sara, "a");
        activity.recordApplication(sara, "a", TODAY, "");
        assertEquals(0, countAfterCheck(TODAY));
        assertEquals("not when it expires either", 0, countAfterCheck(TODAY.plusDays(9)));
    }

    @Test
    public void aListingThatWasAlreadyExpiredWhenSavedGivesNoNotice() throws Exception {
        listing("old", -1);
        activity.save(sara, "old");
        assertEquals(0, countAfterCheck(TODAY));
    }

    @Test
    public void aListingThatDisappearedIsSkipped() throws Exception {
        listing("gone", 3);
        listing("a", 3);
        activity.save(sara, "gone");
        activity.save(sara, "a");
        opportunities.delete("gone");
        assertEquals(1, countAfterCheck(TODAY));
    }

    // ---------- No repeats ----------

    @Test
    public void checkingAgainAndRestartingNeverRepeatsANotice() throws Exception {
        listing("a", 5);
        activity.save(sara, "a");
        assertEquals(1, countAfterCheck(TODAY));
        notices.markAllAsRead(sara);
        for (int day = 0; day <= 5; day++) {
            restart();
            assertEquals(1, countAfterCheck(TODAY.plusDays(day)));
            assertEquals("It must stay read", 0, notices.countUnread(sara));
        }
    }

    @Test
    public void removingAndSavingAgainDoesNotRepeatANotice() throws Exception {
        listing("a", 5);
        activity.save(sara, "a");
        assertEquals(1, countAfterCheck(TODAY));
        activity.removeSaved(sara, "a");
        assertEquals("Old notices stay readable", 1, countAfterCheck(TODAY));
        activity.save(sara, "a");
        assertEquals(1, countAfterCheck(TODAY));
    }

    @Test
    public void aChangedDeadlineIsNews() throws Exception {
        listing("a", 3);
        activity.save(sara, "a");
        assertEquals(1, countAfterCheck(TODAY));
        listing("a", 6);
        assertEquals(2, countAfterCheck(TODAY));
    }

    // ---------- System notices and privacy ----------

    @Test
    public void everyCurrentStudentGetsTheirOwnSystemNotice() throws Exception {
        assertEquals(2, notices.sendToAllStudents(admin, "  Closed on Friday "));
        restart();
        assertEquals("Closed on Friday", notices.findNotices(sara).get(0).getText());
        assertNull(notices.findNotices(sara).get(0).getOpportunityId());
        notices.markAllAsRead(sara);
        assertEquals(0, notices.countUnread(sara));
        assertEquals("Musa has not read it", 1, notices.countUnread(musa));
    }

    @Test
    public void onlyAnAdministratorMaySendANotice() throws Exception {
        User[] notAllowed = {sara, null};
        for (User each : notAllowed) {
            try {
                notices.sendToAllStudents(each, "Hello");
                fail("This should be refused.");
            } catch (InvalidInputException e) {
                assertTrue(notices.findNotices(musa).isEmpty());
            }
        }
    }

    @Test
    public void emptyAndVeryLongSystemNoticesAreRefused() throws Exception {
        String[] wrong = {null, "", "   ", "x".repeat(301)};
        for (String text : wrong) {
            try {
                notices.sendToAllStudents(admin, text);
                fail("This text should be refused.");
            } catch (InvalidInputException e) {
                assertTrue(notices.findNotices(sara).isEmpty());
            }
        }
    }

    @Test
    public void noticesArePrivate() throws Exception {
        listing("a", 3);
        activity.save(sara, "a");
        assertEquals(1, countAfterCheck(TODAY));
        assertTrue(notices.findNotices(musa).isEmpty());
        try {
            notices.findNotices(null);
            fail("A guest has no notices.");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("log in"));
        }
    }

    // ---------- Files ----------

    @Test
    public void damagedNoticesAreReportedAndNeverOverwritten() throws Exception {
        listing("a", 3);
        activity.save(sara, "a");
        String[] damaged = {"", "[{ broken",
            "[{\"id\":\"x\",\"studentId\":\"student-1\",\"type\":\"SYSTEM\",\"text\":\"Hi\"}]",
            "[{\"id\":\"x\",\"studentId\":\"student-1\",\"type\":\"PARTY\",\"text\":\"Hi\","
                + "\"createdOn\":\"2026-12-01\"}]"};
        for (String text : damaged) {
            Files.writeString(folder.resolve("notifications.json"), text);
            try {
                notices.checkDeadlines(sara, TODAY);
                fail("This file should be reported: " + text);
            } catch (DataStorageException e) {
                assertEquals(text,
                        Files.readString(folder.resolve("notifications.json")));
            }
        }
        List<SavedOpportunity> saved = activity.findSaved(sara);
        assertFalse("Other files still work", saved.isEmpty());
    }

    // ---------- New listings for the profile (Stage 8) ----------

    private Opportunity job(String id, String title) throws Exception {
        Opportunity listing = new Opportunity(id, title);
        opportunities.save(listing);
        return listing;
    }

    private List<Notification> summaries() throws Exception {
        notices.checkNewListings(sara);
        List<Notification> found = new ArrayList<>();
        for (Notification each : notices.findNotices(sara)) {
            if (each.getType() == NotificationType.NEW_LISTINGS) {
                found.add(each);
            }
        }
        return found;
    }

    @Test
    public void eachNewListingIsAnnouncedToAStudentOnlyOnce() throws Exception {
        sara.addSkill("Java");
        assertEquals("nothing is stored yet", 0, summaries().size());
        for (int i = 1; i <= 8; i++) {
            job("j" + i, "Java Intern " + i);
        }
        assertEquals("one summary, not eight notices", 1, summaries().size());
        Notification first = summaries().get(0);
        assertEquals(8, first.getIncludedIds().size());
        assertTrue(first.getText(), first.getText().startsWith("8 listings match"));
        assertTrue(first.getText().contains("Java Intern 5"));
        assertFalse("not a wall of text", first.getText().contains("Java Intern 6"));
        assertTrue(first.getText().contains("and 3 more"));

        notices.markAllAsRead(sara);
        for (int login = 1; login <= 5; login++) {
            restart();   // the record is in the file, not in the memory
            assertEquals(1, summaries().size());
        }
        assertEquals(0, notices.countUnread(sara));

        job("j9", "Java Trainee");
        assertEquals(2, summaries().size());
        Notification second = summaries().get(0);
        assertEquals(List.of("j9"), second.getIncludedIds());
        assertTrue(second.getText().startsWith("1 listing matches your profile: Java Trainee"));
        assertEquals("another student has their own record", 0,
                notices.findNotices(musa).size());
    }

    @Test
    public void onlyListingsThatFitAndAreUsefulAreAnnounced() throws Exception {
        sara.addSkill("Java");
        sara.setFieldOfStudy("Electrical Engineering");
        job("script", "JavaScript Intern");
        job("civil", "Civil Engineering Intern");
        job("cook", "Cook");
        Opportunity hidden = job("hidden", "Java Intern");
        hidden.hide("False", LocalDateTime.now());
        opportunities.save(hidden);
        Opportunity old = job("old", "Java Intern");
        old.setDeadline(TODAY.minusDays(1));
        opportunities.save(old);
        job("saved", "Java Intern");
        activity.save(sara, "saved");
        job("applied", "Java Intern");
        activity.recordApplication(sara, "applied", TODAY, "");
        assertEquals(0, summaries().size());

        job("power", "Electrical Intern");
        Opportunity skill = job("skill", "Office Intern");
        skill.addRequiredSkill("java");
        opportunities.save(skill);
        Opportunity conditions = job("conditions", "Trainee");
        conditions.setEligibility("Students of electrical or computer engineering");
        opportunities.save(conditions);
        List<String> ids = summaries().get(0).getIncludedIds();
        assertEquals(3, ids.size());
        assertTrue(ids.contains("power") && ids.contains("skill")
                && ids.contains("conditions"));
        assertEquals("an empty profile gets no summary", 0,
                new SearchService(opportunities).findMatching(musa).size());
        musa.setFieldOfStudy("Engineering");
        assertEquals("then the general word is all we have", 2,
                new SearchService(opportunities).findMatching(musa).size());
    }

    @Test
    public void joiningOrRestoringDoesNotAnnounceTheSameAgain() throws Exception {
        sara.addSkill("Java");
        Opportunity one = job("one", "Java Intern");
        job("later", "Cook");
        assertEquals(1, summaries().size());
        Opportunity main = new Opportunity("main", "Java Trainee");
        one.joinTo("main");
        opportunities.saveAll(List.of(one, main));
        assertEquals("the student knows its copy already", 1, summaries().size());
        one.separate();
        one.hide("False", LocalDateTime.now());
        opportunities.save(one);
        opportunities.delete("main");
        assertEquals(1, summaries().size());
        one.restore(LocalDateTime.now());
        opportunities.save(one);
        assertEquals("a restored listing is not new", 1, summaries().size());
    }

    /** Notices that Stage 7 has stored have no list of included listings. */
    @Test
    public void olderNoticesCanStillBeRead() throws Exception {
        sara.addSkill("Java");
        Files.writeString(folder.resolve("notifications.json"), "[{\"id\":\"n1\","
                + "\"studentId\":\"student-1\",\"type\":\"SYSTEM\",\"text\":\"Hello\","
                + "\"createdOn\":\"2026-12-20\",\"read\":true}]");
        job("one", "Java Intern");
        assertEquals(1, summaries().size());
        assertEquals("Hello", notices.findNotices(sara).get(1).getText());
    }
}
