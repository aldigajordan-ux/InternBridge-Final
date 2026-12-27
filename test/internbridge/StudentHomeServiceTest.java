package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.app.AppServices;
import internbridge.app.DisplayText;
import internbridge.exception.InvalidInputException;
import internbridge.model.ApplicationStatus;
import internbridge.model.Notification;
import internbridge.model.NotificationType;
import internbridge.model.Opportunity;
import internbridge.model.SourceReference;
import internbridge.model.Student;
import internbridge.service.AccountService;
import internbridge.service.ActivityRecord;
import internbridge.service.DashboardSummary;
import internbridge.service.NoticeFilter;
import internbridge.service.NoticeRecord;
import internbridge.service.NotificationService;
import internbridge.service.RegistrationField;
import internbridge.service.RegistrationForm;
import internbridge.service.StudentActivityService;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** GUI stage 4: the numbers, notices and profile rules, without any window. */
public class StudentHomeServiceTest {
    private static final LocalDate TODAY = LocalDate.now();
    private static final String PASSWORD = "password1";

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private AppServices services;
    private StudentActivityService activity;
    private NotificationService notices;
    private AccountService accounts;
    private Student sara;
    private Student musa;

    @Before
    public void prepare() throws Exception {
        restart();
        sara = accounts.registerStudent("Sara", "sara@example.com", PASSWORD);
        musa = accounts.registerStudent("Musa", "musa@example.com", PASSWORD);
    }

    private void restart() {
        services = new AppServices(folder.getRoot().toPath());
        activity = services.getActivity();
        notices = services.getNotices();
        accounts = services.getAccounts();
    }

    private Opportunity listing(String id, Integer daysFromToday) throws Exception {
        Opportunity listing = new Opportunity(id, "Title " + id);
        listing.addSource(new SourceReference("Demo", "https://example.com/" + id, TODAY));
        if (daysFromToday != null) {
            listing.setDeadline(TODAY.plusDays(daysFromToday));
        }
        services.getOpportunities().save(listing);
        return listing;
    }

    private void save(String... ids) throws Exception {
        for (String each : ids) {
            activity.save(sara, each);
        }
    }

    private DashboardSummary summary() throws Exception {
        return services.getDashboard().summarize(sara, TODAY, 3);
    }

    private static String ids(List<ActivityRecord> records) {
        String all = "";
        for (ActivityRecord each : records) {
            all += each.getOpportunityId() + " ";
        }
        return all.trim();
    }

    // ---------- Numbers of the dashboard ----------

    @Test
    public void anEmptyDashboardCountsNothing() throws Exception {
        DashboardSummary now = summary();
        assertEquals(0, now.getSavedCount());
        assertEquals(0, now.getApplicationCount());
        assertEquals(0, now.getClosingSoon());
        assertEquals(0, now.countWaiting());
        assertEquals(0, now.getDocumentsNotReady());
        assertEquals(0, now.getWithoutDeadline());
        assertTrue(now.getUpcoming().isEmpty());
        assertTrue(now.getRecentlySaved().isEmpty());
        assertNull(now.getLatestChange());
        assertTrue(services.getDashboard().findNewest(4).isEmpty());
    }

    @Test
    public void onlyWhatIsStillToDoIsUpcoming() throws Exception {
        listing("in9", 9);
        listing("in7", 7);
        listing("today", 0);
        listing("unknown", null);
        listing("over", 3);
        listing("applied", 2);
        listing("hidden", 1);
        listing("gone", 1);
        save("in9", "in7", "today", "unknown", "over", "applied", "hidden", "gone");
        activity.recordApplication(sara, "applied", TODAY, "");
        listing("over", -1);   // its deadline has passed since then
        Opportunity hidden = services.getOpportunities().findById("hidden");
        hidden.hide("False offer", LocalDateTime.now());
        services.getOpportunities().save(hidden);
        services.getOpportunities().delete("gone");

        DashboardSummary now = summary();
        assertEquals("today in7 in9", ids(now.getUpcoming()));
        assertEquals(2, now.getClosingSoon());
        assertEquals(1, now.getWithoutDeadline());
        assertEquals(8, now.getSavedCount());   // saved is saved
    }

    @Test
    public void aShortListDoesNotChangeTheNumbers() throws Exception {
        for (int i = 1; i <= 5; i++) {
            listing("job" + i, i);
            save("job" + i);
        }
        DashboardSummary now = summary();
        assertEquals("job1 job2 job3", ids(now.getUpcoming()));
        assertEquals(5, now.getClosingSoon());
        assertEquals(3, now.getRecentlySaved().size());
    }

    @Test
    public void documentsCountOnlyForListingsThatAreStillToDo() throws Exception {
        listing("open", 5);
        listing("applied", 5);
        save("open", "applied");
        activity.addDocuments(sara, "open", "CV, Transcript, Letter");
        activity.switchDocument(sara, "open", "CV");
        activity.addDocuments(sara, "applied", "Photo");
        assertEquals(3, summary().getDocumentsNotReady());
        activity.recordApplication(sara, "applied", TODAY, "");
        assertEquals(2, summary().getDocumentsNotReady());
    }

    @Test
    public void applicationsAreCountedByTheirStatus() throws Exception {
        ApplicationStatus[] all = {ApplicationStatus.APPLIED, ApplicationStatus.INTERVIEW,
            ApplicationStatus.INTERVIEW, ApplicationStatus.REJECTED};
        for (int i = 0; i < all.length; i++) {
            listing("job" + i, null);
            String id = activity.recordApplication(sara, "job" + i, TODAY.minusDays(9 - i), "")
                    .getId();
            if (all[i] == ApplicationStatus.REJECTED) {
                activity.changeStatus(sara, id, all[i]);   // today, so it is the last change
            } else if (all[i] != ApplicationStatus.APPLIED) {
                activity.changeStatus(sara, id, all[i]);
            }
        }
        listing("other", null);
        activity.recordApplication(musa, "other", TODAY, "");   // must not count
        DashboardSummary now = summary();
        assertEquals(4, now.getApplicationCount());
        assertEquals(1, now.count(ApplicationStatus.APPLIED));
        assertEquals(2, now.count(ApplicationStatus.INTERVIEW));
        assertEquals(1, now.count(ApplicationStatus.REJECTED));
        assertEquals(0, now.count(ApplicationStatus.ACCEPTED));
        assertEquals("Without the rejected one", 3, now.countWaiting());
        assertEquals("job3", now.getLatestChange().getOpportunityId());
    }

    @Test
    public void theNewestListingsComeFirst() throws Exception {
        Integer[] daysAgo = {5, 1, 3, 2};
        for (Integer each : daysAgo) {
            Opportunity one = listing("ago" + each, null);
            one.setDatePublished(TODAY.minusDays(each));
            services.getOpportunities().save(one);
        }
        Opportunity over = listing("over", -1);
        over.setDatePublished(TODAY);
        services.getOpportunities().save(over);
        Opportunity hidden = listing("hidden", null);
        hidden.setDatePublished(TODAY);
        hidden.hide("False offer", LocalDateTime.now());
        services.getOpportunities().save(hidden);
        List<Opportunity> newest = services.getDashboard().findNewest(3);
        assertEquals(3, newest.size());
        assertEquals("ago1", newest.get(0).getId());
        assertEquals("ago2", newest.get(1).getId());
        assertEquals("ago3", newest.get(2).getId());
        assertEquals("1 day ago", DisplayText.shortAnnouncedOn(newest.get(0)));
    }

    @Test
    public void aDayThatNobodyStatedIsCalledFound() throws Exception {
        Opportunity one = listing("one", null);
        one.setDateCollected(TODAY);
        services.getOpportunities().save(one);
        assertEquals("Found today",
                DisplayText.shortAnnouncedOn(services.getDashboard().findNewest(1).get(0)));
    }

    /** Looking at the dashboard changes no file. */
    @Test
    public void theDashboardOnlyReads() throws Exception {
        listing("job", 3);
        save("job");
        String[] names = {"saved.json", "opportunities.json", "students.json"};
        String before = "";
        String after = "";
        for (String each : names) {
            before += Files.readString(folder.getRoot().toPath().resolve("data/" + each));
        }
        summary();
        services.getDashboard().findNewest(4);
        for (String each : names) {
            after += Files.readString(folder.getRoot().toPath().resolve("data/" + each));
        }
        assertEquals(before, after);
        assertFalse(folder.getRoot().toPath().resolve("data/notifications.json").toFile()
                .exists());
    }

    // ---------- Notifications ----------

    private NoticeRecord only(NotificationType type) throws Exception {
        List<NoticeRecord> records = notices.findRecords(sara);
        notices.connect(sara, records);
        NoticeRecord found = null;
        for (NoticeRecord each : records) {
            if (each.getNotice().getType() == type) {
                assertNull("Two of this kind", found);
                found = each;
            }
        }
        assertNotNull("None of this kind", found);
        return found;
    }

    @Test
    public void allChecksGiveTheSameNoticesOnlyOnce() throws Exception {
        accounts.addSkills(sara, "java");
        listing("soon", 3);
        save("soon");
        Opportunity match = listing("match", null);
        match.setTitle("Java Intern");
        services.getOpportunities().save(match);
        notices.checkAll(sara);
        notices.checkAll(sara);
        assertEquals(2, notices.findNotices(sara).size());
        assertEquals("soon", only(NotificationType.DEADLINE_SOON).getSavedId());
        NoticeRecord summary = only(NotificationType.NEW_LISTINGS);
        assertEquals(1, summary.getListings().size());
        assertEquals("match", summary.getListings().get(0).getId());
        assertNull(summary.getSavedId());
        assertTrue(notices.findNotices(musa).isEmpty());
    }

    /** The window can start two checks at the same moment. */
    @Test
    public void twoChecksAtOnceAnnounceNothingTwice() throws Exception {
        accounts.addSkills(sara, "java");
        for (int i = 0; i < 30; i++) {
            listing("job" + i, null).setTitle("x");
            Opportunity one = services.getOpportunities().findById("job" + i);
            one.setTitle("Java Intern " + i);
            services.getOpportunities().save(one);
        }
        Thread[] workers = new Thread[4];
        for (int i = 0; i < workers.length; i++) {
            workers[i] = new Thread() {
                @Override
                public void run() {
                    try {
                        notices.checkAll(sara);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }
            };
        }
        for (Thread each : workers) {
            each.start();
        }
        for (Thread each : workers) {
            each.join();
        }
        assertEquals(1, notices.findNotices(sara).size());
    }

    @Test
    public void theHintForTheConsoleIsNotShownInTheWindow() throws Exception {
        accounts.addSkills(sara, "java");
        Opportunity match = listing("match", null);
        match.setTitle("Java Intern");
        services.getOpportunities().save(match);
        notices.checkAll(sara);
        Notification notice = notices.findNotices(sara).get(0);
        assertTrue(notice.getText().endsWith("To see all that match, choose 1 and then M."));
        String shown = DisplayText.noticeOf(notice);
        assertTrue(shown, shown.startsWith("1 listing matches your profile: Java Intern"));
        assertTrue(shown, shown.endsWith("."));
        assertFalse(shown, shown.contains("choose"));
    }

    @Test
    public void oneNoticeIsMarkedAsRead() throws Exception {
        listing("a", 1);
        listing("b", 2);
        save("a", "b");
        notices.checkAll(sara);
        String id = notices.findNotices(sara).get(0).getId();
        notices.markAsRead(sara, id);
        notices.markAsRead(sara, id);   // again is not a problem
        restart();
        assertEquals(1, notices.countUnread(sara));
        assertTrue(notices.findNotices(sara).get(0).isRead());
        assertFalse(notices.findNotices(sara).get(1).isRead());
        try {
            notices.markAsRead(musa, notices.findNotices(sara).get(1).getId());
            fail("It belongs to Sara.");
        } catch (InvalidInputException e) {
            assertEquals(1, notices.countUnread(sara));
        }
    }

    @Test
    public void aNoticeKnowsItsRecordsAndItsFilter() throws Exception {
        listing("job", null);
        save("job");
        activity.recordApplication(sara, "job", TODAY, "");
        Opportunity hidden = services.getOpportunities().findById("job");
        hidden.hide("It asks for money", LocalDateTime.now());
        services.getOpportunities().save(hidden);
        notices.checkAll(sara);
        NoticeRecord warning = only(NotificationType.HIDDEN);
        assertEquals("job", warning.getSavedId());
        assertEquals("job", warning.getApplicationId());
        NoticeFilter[] right = {NoticeFilter.UNREAD, NoticeFilter.APPLICATIONS,
            NoticeFilter.WARNINGS};
        List<NoticeFilter> expected = Arrays.asList(right);
        for (NoticeFilter each : NoticeFilter.values()) {
            assertEquals(each.getLabel(), expected.contains(each), each.fits(warning));
        }
        activity.removeApplication(sara, activity.findApplicationFor(sara, "job").getId());
        assertFalse(NoticeFilter.APPLICATIONS.fits(only(NotificationType.HIDDEN)));
        services.getOpportunities().delete("job");
        warning = only(NotificationType.HIDDEN);
        assertNull(warning.getApplicationId());
        assertEquals("The saved record still exists", "job", warning.getSavedId());
        assertTrue(warning.getListings().isEmpty());
    }

    /** The record keeps the ID of the copy, but the notice names the main one. */
    @Test
    public void aRecordOfAJoinedCopyIsFound() throws Exception {
        listing("copy", 3);
        listing("main", 3);
        save("copy");
        services.getModeration().join(
                accounts.registerAdministrator(null, "Abel", "abel@example.com", PASSWORD),
                "copy", "main", "The same offer");
        notices.checkAll(sara);
        NoticeRecord soon = only(NotificationType.DEADLINE_SOON);
        assertEquals("main", soon.getNotice().getOpportunityId());
        assertEquals("copy", soon.getSavedId());
        assertEquals(1, summary().getClosingSoon());
    }

    /** Two listings were announced. Later they turned out to be the same. */
    @Test
    public void aSummaryNamesAJoinedListingOnce() throws Exception {
        accounts.addSkills(sara, "java");
        listing("Java copy", null);
        listing("Java main", null);
        notices.checkAll(sara);
        assertEquals(2, only(NotificationType.NEW_LISTINGS).getListings().size());
        services.getModeration().join(
                accounts.registerAdministrator(null, "Abel", "abel@example.com", PASSWORD),
                "Java copy", "Java main", "The same offer");
        NoticeRecord summary = only(NotificationType.NEW_LISTINGS);
        assertEquals(1, summary.getListings().size());
        assertEquals("Java main", summary.getListings().get(0).getId());
    }

    // ---------- Profile ----------

    private static RegistrationForm form(String name, String university, String field,
            String year) {
        RegistrationForm form = new RegistrationForm();
        form.set(RegistrationField.FULL_NAME, name);
        form.set(RegistrationField.UNIVERSITY, university);
        form.set(RegistrationField.FIELD_OF_STUDY, field);
        form.set(RegistrationField.YEAR_OF_STUDY, year);
        return form;
    }

    private Student stored(String email, String password) throws Exception {
        restart();
        return (Student) accounts.login(email, password);
    }

    @Test
    public void theProfileIsStoredAndNothingElseChanges() throws Exception {
        accounts.addSkills(sara, "Java");
        RegistrationForm form = form(" Sara Bekele ", "SIT", "Electrical Engineering", "3");
        form.setGraduate(true);
        accounts.updateProfile(sara, form);
        Student now = stored("sara@example.com", PASSWORD);
        assertEquals("Sara Bekele", now.getFullName());
        assertEquals("SIT", now.getUniversity());
        assertEquals("Electrical Engineering", now.getFieldOfStudy());
        assertEquals(3, now.getYearOfStudy());
        assertTrue(now.isGraduate());
        assertTrue(now.hasSkill("java"));
        assertEquals(sara.getId(), now.getId());
        accounts.updateProfile(sara, form("Sara Bekele", "", " ", ""));
        now = stored("sara@example.com", PASSWORD);
        assertNull(now.getUniversity());
        assertNull(now.getFieldOfStudy());
        assertEquals(0, now.getYearOfStudy());
        assertFalse(now.isGraduate());
    }

    @Test
    public void aWrongFormStoresNothing() throws Exception {
        String before = Files.readString(
                folder.getRoot().toPath().resolve("data/students.json"));
        String[] problems = accounts.findProfileProblems(form(" ", "x".repeat(101), "", "9"));
        assertTrue(problems[0], problems[0].contains("needed"));
        assertTrue(problems[1], problems[1].contains("too long"));
        assertNull(problems[2]);
        assertTrue(problems[3], problems[3].contains("0 to 8"));
        try {
            accounts.updateProfile(sara, form("Sara", "SIT", "", "third"));
            fail("The year is wrong.");
        } catch (InvalidInputException e) {
            assertNull(sara.getUniversity());
            assertEquals(before, Files.readString(
                    folder.getRoot().toPath().resolve("data/students.json")));
        }
    }

    /** The window is open, and the console changes the same account. */
    @Test
    public void aChangeInAnotherWindowIsNotUndone() throws Exception {
        Student other = (Student) accounts.login("sara@example.com", PASSWORD);
        accounts.changePassword(other, PASSWORD, "a-new-password");
        accounts.addSkills(other, "sql");
        accounts.addSkills(sara, "java");   // sara is the older object
        accounts.updateProfile(sara, "SIT", null, 2, false);
        accounts.updateProfile(sara, form("Sara B", "SIT", "", "2"));
        accounts.removeSkill(sara, "java");
        Student now = stored("sara@example.com", "a-new-password");
        assertTrue(now.hasSkill("sql"));
        assertFalse(now.hasSkill("java"));
        assertEquals("Sara B", now.getFullName());
        accounts.changePassword(other, "a-new-password", "third-password");
        accounts.addSkills(other, "excel");
        accounts.changePassword(sara, "third-password", "fourth-password");
        assertTrue(stored("sara@example.com", "fourth-password").hasSkill("excel"));
    }

    @Test
    public void aNewPasswordIsCheckedInAllBoxes() throws Exception {
        String[] all = accounts.findPasswordProblems(sara, "wrong", "short", "other");
        assertEquals("The current password is not correct.", all[0]);
        assertTrue(all[1], all[1].contains("at least 8"));
        assertEquals("The two passwords are different.", all[2]);
        all = accounts.findPasswordProblems(sara, PASSWORD, "new-password", "new-password");
        for (String each : all) {
            assertNull(each);
        }
        assertNotNull("Checking changes nothing", stored("sara@example.com", PASSWORD));
    }

    /** The page reads the profile while the student presses "Save". */
    @Test
    public void readingAgainNeverDisturbsSaving() throws Exception {
        final boolean[] stop = new boolean[1];
        Thread reader = new Thread() {
            @Override
            public void run() {
                try {
                    while (!stop[0]) {
                        accounts.refresh(sara);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        };
        reader.start();
        try {
            for (int i = 0; i < 150; i++) {
                accounts.updateProfile(sara, form("Sara " + i, "School " + i, "", "2"));
                assertEquals("Sara " + i, sara.getFullName());
                assertEquals("School " + i, sara.getUniversity());
            }
        } finally {
            stop[0] = true;
            reader.join();
        }
        assertEquals("School 149", stored("sara@example.com", PASSWORD).getUniversity());
    }
}
