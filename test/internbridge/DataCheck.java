package internbridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import internbridge.exception.InvalidInputException;
import internbridge.model.Administrator;
import internbridge.model.Application;
import internbridge.model.ModerationRecord;
import internbridge.model.Notification;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.model.SavedOpportunity;
import internbridge.model.SourceState;
import internbridge.model.Student;
import internbridge.service.AccountService;
import internbridge.service.AdminService;
import internbridge.service.AdminSummary;
import internbridge.service.DashboardService;
import internbridge.service.DashboardSummary;
import internbridge.service.ModerationService;
import internbridge.service.NotificationService;
import internbridge.service.OpportunityExtractor;
import internbridge.service.RegistrationField;
import internbridge.service.RegistrationForm;
import internbridge.service.SearchCriteria;
import internbridge.service.SearchService;
import internbridge.service.StudentActivityService;
import internbridge.service.SuspicionDetector;
import internbridge.storage.BackupService;
import internbridge.storage.DataLock;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Tries the functions of Stages 8 to 10 with your real data, but on a copy. It is not a
 * JUnit test, because everybody has other data. The original folder is only
 * read, and at the end we compare it byte by byte.
 */
public class DataCheck {
    private static int failures = 0;

    public static void main(String[] args) throws Exception {
        Path original = Path.of(args.length > 0 ? args[0] : "data");
        if (!Files.isRegularFile(original.resolve("opportunities.json"))) {
            System.out.println("There is no opportunities.json in " + original.toAbsolutePath());
            System.exit(1);
        }
        Path copy = Files.createTempDirectory("internbridge-check");
        try {
            List<byte[]> before = readAll(original);
            for (File each : filesOf(original)) {
                Files.write(copy.resolve(each.getName()), Files.readAllBytes(each.toPath()));
            }
            checkCopy(copy);
            List<byte[]> after = readAll(original);
            boolean same = before.size() == after.size();
            for (int i = 0; same && i < before.size(); i++) {
                same = Arrays.equals(before.get(i), after.get(i));
            }
            report("Your original folder was not changed", same);
        } finally {
            for (File each : copy.toFile().listFiles()) {
                each.delete();
            }
            copy.toFile().delete();
        }
        System.out.println(failures == 0 ? "\nEVERYTHING PASSED. The copy was deleted."
                : "\n" + failures + " CHECK(S) FAILED. Please send this text.");
        System.exit(failures == 0 ? 0 : 1);
    }

    private static File[] filesOf(Path folder) {
        List<File> found = new ArrayList<>();
        for (File each : folder.toFile().listFiles()) {
            if (each.getName().endsWith(".json")) {
                found.add(each);
            }
        }
        File[] files = found.toArray(new File[0]);
        Arrays.sort(files);
        return files;
    }

    private static List<byte[]> readAll(Path folder) throws Exception {
        List<byte[]> contents = new ArrayList<>();
        for (File each : filesOf(folder)) {
            contents.add(Files.readAllBytes(each.toPath()));
        }
        return contents;
    }

    private static void report(String what, boolean good) {
        System.out.println((good ? "PASS  " : "FAIL  ") + what);
        if (!good) {
            failures++;
        }
    }

    /** No names or emails are printed, so the result can be shared. */
    private static void checkCopy(Path folder) throws Exception {
        Repository<Opportunity> opportunities = new JsonRepository<>(
                folder.resolve("opportunities.json"), Opportunity[].class);
        Repository<RawAnnouncement> announcements = new JsonRepository<>(
                folder.resolve("announcements.json"), RawAnnouncement[].class);
        Repository<Student> students = new JsonRepository<>(
                folder.resolve("students.json"), Student[].class);
        Repository<SavedOpportunity> savedItems = new JsonRepository<>(
                folder.resolve("saved.json"), SavedOpportunity[].class);
        Repository<Application> applications = new JsonRepository<>(
                folder.resolve("applications.json"), Application[].class);
        Repository<SourceState> states = new JsonRepository<>(
                folder.resolve("sources.json"), SourceState[].class);
        AccountService accounts = new AccountService(students, new JsonRepository<>(
                folder.resolve("administrators.json"), Administrator[].class));
        StudentActivityService activity =
                new StudentActivityService(opportunities, savedItems, applications);
        NotificationService notices = new NotificationService(new JsonRepository<>(
                folder.resolve("notifications.json"), Notification[].class), activity, accounts);
        Path lockFile = folder.resolve("collecting.lock");
        ModerationService moderation = new ModerationService(accounts, opportunities,
                announcements, new JsonRepository<>(folder.resolve("moderation.json"),
                ModerationRecord[].class), states, lockFile);
        // Only an object in the memory. No account is created or used.
        Administrator tester = new Administrator("check", "Data check", "check@example.com", "-");

        checkNothingIsChangedByReading(folder, opportunities);
        int all = opportunities.findAll().size();
        System.out.println("Your data: " + all + " listings, " + announcements.findAll().size()
                + " announcements, " + students.findAll().size() + " students, "
                + savedItems.findAll().size() + " saved, " + applications.findAll().size()
                + " applications");
        System.out.println("The review list would have "
                + moderation.findToReview(tester).size() + " announcements.\n");
        report("The sources can be read", moderation.findSources(tester) != null);

        String savedBefore = textOf(folder, "saved.json");
        String appliedBefore = textOf(folder, "applications.json");
        List<Opportunity> two = chooseTwo(opportunities, savedItems);
        if (two.size() == 2) {
            checkDecisions(moderation, tester, activity, opportunities, students, two,
                    folder, lockFile);
        } else {
            System.out.println("SKIP  Hiding and joining need two visible listings");
        }
        report("Saved lists and checklists are the same, sign for sign",
                savedBefore.equals(textOf(folder, "saved.json")));
        report("Applications are the same, sign for sign",
                appliedBefore.equals(textOf(folder, "applications.json")));
        report("No listing was deleted", opportunities.findAll().size() == all);
        checkSummaries(notices, students);
        checkAccounts(folder, accounts, students);
        checkFilters(opportunities);
        checkAdministratorPages(folder, new AdminService(accounts, moderation, opportunities,
                announcements), opportunities, moderation, tester);
        checkBackup(folder, opportunities);
        checkOrder(opportunities);

        showNewReading(announcements, opportunities);
        int demands = 0;
        for (RawAnnouncement each : announcements.findAll()) {
            String demand = new SuspicionDetector().findDemand(each.getText());
            if (demand != null) {
                demands++;
                System.out.println("INFO  '" + each.getFirstLine() + "' (" + each.getId()
                        + ") seems to ask for money: " + demand);
            }
        }
        System.out.println("INFO  " + demands + " stored announcements seem to ask for money. "
                + "Old ones are not hidden automatically.");
    }

    // ---------- GUI stage 1 ----------

    /** A new account from the window must not change the accounts of others. */
    private static void checkAccounts(Path folder, AccountService accounts,
            Repository<Student> students) throws Exception {
        int before = students.findAll().size();
        JsonArray old = (before == 0) ? new JsonArray()
                : JsonParser.parseString(textOf(folder, "students.json")).getAsJsonArray();
        String administrators = textOf(folder, "administrators.json");
        RegistrationForm form = new RegistrationForm();
        form.set(RegistrationField.FULL_NAME, "Data Check");
        form.set(RegistrationField.EMAIL, "data-check-" + System.nanoTime() + "@example.com");
        form.set(RegistrationField.PASSWORD, "only-for-this-check");
        form.set(RegistrationField.REPEATED_PASSWORD, "only-for-this-check");
        Student added = accounts.registerStudent(form);
        report("A new account can log in", added.getId().equals(accounts.login(
                form.get(RegistrationField.EMAIL), "only-for-this-check").getId()));
        JsonArray now = JsonParser.parseString(textOf(folder, "students.json"))
                .getAsJsonArray();
        boolean same = now.size() == old.size() + 1;
        for (int i = 0; same && i < old.size(); i++) {
            same = old.get(i).equals(now.get(i));
        }
        report("All other accounts are the same, also their passwords", same
                && administrators.equals(textOf(folder, "administrators.json")));
        students.delete(added.getId());
    }

    // ---------- GUI stage 2 ----------

    /** With every choice of a filter together, each listing is found once. */
    private static void checkFilters(Repository<Opportunity> opportunities) throws Exception {
        SearchService search = new SearchService(opportunities);
        SearchCriteria criteria = new SearchCriteria();
        criteria.setDatesShown(true, true);
        int all = search.search(criteria).size();
        int countries = 0;
        for (String each : search.findChoices().getCountries()) {
            criteria.setCountry(each);
            countries += search.search(criteria).size();
        }
        criteria.setCountry(null);
        int fields = 0;
        for (String each : search.findChoices().getFields()) {
            criteria.setField(each);
            fields += search.search(criteria).size();
        }
        criteria.setField(null);
        int organizations = 0;
        for (String each : search.findChoices().getOrganizations()) {
            criteria.setOrganization(each);
            organizations += search.search(criteria).size();
        }
        report("The filters for country, field and organization lose no listing",
                countries == all && fields == all && organizations == all);
    }

    // ---------- GUI stage 5 ----------

    /** The administrator pages count every listing once and change nothing. */
    private static void checkAdministratorPages(Path folder, AdminService admin,
            Repository<Opportunity> opportunities, ModerationService moderation,
            Administrator tester) throws Exception {
        List<byte[]> before = readAll(folder);
        AdminSummary now = admin.summarize(tester, LocalDate.now(), 4);
        report("The dashboard counts every listing exactly once", now.getStored()
                == opportunities.findAll().size() && now.getStored() == now.getActive()
                + now.getOld() + now.getOver() + now.getHidden() + now.getHeld()
                + now.getJoined());
        report("The active listings are those that Discover shows", now.getActive()
                == new SearchService(opportunities).search(new SearchCriteria()).size());
        report("The pages show every announcement to review, every hidden listing and every "
                + "decision", admin.findReviewItems(tester).size()
                == moderation.findToReview(tester).size()
                && admin.findNotShown(tester).size() == moderation.findNotShown(tester).size()
                && admin.findHistory(tester).size() == moderation.findHistory(tester).size());
        List<byte[]> after = readAll(folder);
        boolean same = before.size() == after.size();
        for (int i = 0; same && i < before.size(); i++) {
            same = Arrays.equals(before.get(i), after.get(i));
        }
        report("Looking at the administrator pages changes no file", same);
    }

    // ---------- Stage 9 ----------

    /** Reads and writes all listings. Every detail of before must be the same. */
    private static void checkNothingIsChangedByReading(Path folder,
            Repository<Opportunity> opportunities) throws Exception {
        JsonArray before = JsonParser.parseString(textOf(folder, "opportunities.json"))
                .getAsJsonArray();
        opportunities.saveAll(opportunities.findAll());
        JsonArray after = JsonParser.parseString(textOf(folder, "opportunities.json"))
                .getAsJsonArray();
        boolean same = before.size() == after.size();
        for (int i = 0; same && i < before.size(); i++) {
            JsonObject old = before.get(i).getAsJsonObject();
            for (String detail : old.keySet()) {
                same = same && old.get(detail).equals(after.get(i).getAsJsonObject().get(detail));
            }
        }
        report("All details of all listings are kept, also the country", same);
    }

    private static void checkBackup(Path folder, Repository<Opportunity> opportunities)
            throws Exception {
        Path backups = Files.createTempDirectory("internbridge-check-backups");
        try {
            BackupService service = new BackupService(folder, backups);
            List<byte[]> before = readAll(folder);
            String name = service.makeBackup(LocalDateTime.now());
            report("The page Backups finds the new backup valid",
                    service.inspectAll().get(0).isUsable());
            Files.writeString(folder.resolve("opportunities.json"), "{ damaged");
            Files.deleteIfExists(folder.resolve("students.json"));
            service.restore(name, LocalDateTime.now());
            List<byte[]> after = readAll(folder);
            boolean same = before.size() == after.size();
            for (int i = 0; same && i < before.size(); i++) {
                same = Arrays.equals(before.get(i), after.get(i));
            }
            report("A backup of your data brings everything back", same
                    && !opportunities.findAll().isEmpty());
        } finally {
            for (File one : backups.toFile().listFiles()) {
                for (File each : one.listFiles()) {
                    each.delete();
                }
                one.delete();
            }
            backups.toFile().delete();
        }
    }

    private static void checkOrder(Repository<Opportunity> opportunities) throws Exception {
        List<Opportunity> all = new SearchService(opportunities).search(new SearchCriteria());
        int local = 0;
        boolean first = true;
        boolean otherSeen = false;
        for (Opportunity each : all) {
            boolean current = each.isLocal() && !each.isOld();
            local += current ? 1 : 0;
            first = first && !(current && otherSeen);
            otherSeen = otherSeen || !current;
        }
        report("The " + local + " listings for Ethiopia and from Telegram come first", first);
    }

    /** Only information. Stored listings are never changed by the new rules. */
    private static void showNewReading(Repository<RawAnnouncement> announcements,
            Repository<Opportunity> opportunities) throws Exception {
        int different = 0;
        for (RawAnnouncement each : announcements.findAll()) {
            RawAnnouncement again = new RawAnnouncement(each.getSourceName(), "again",
                    each.getText(), each.getCollectedOn());
            again.setPublishedOn(each.getPublishedOn());
            List<Opportunity> now = new OpportunityExtractor().extract(again);
            for (int i = 0; i < now.size() && i < each.getOpportunityIds().size(); i++) {
                Opportunity stored = opportunities.findById(each.getOpportunityIds().get(i));
                if (each.getSourceName().contains("Telegram") && stored != null
                        && stored.getDeadline() == null
                        && now.get(i).getDeadlineAsWritten() != null) {
                    different++;
                    System.out.println("INFO  '" + stored.getTitle() + "' has no deadline, but its "
                            + "announcement says: " + now.get(i).getDeadlineAsWritten());
                }
            }
        }
        System.out.println("INFO  " + different + " stored Telegram listings would show a "
                + "deadline today. They were not changed.");
    }

    /** A saved listing first, because it is the most interesting one. */
    private static List<Opportunity> chooseTwo(Repository<Opportunity> opportunities,
            Repository<SavedOpportunity> savedItems) throws Exception {
        List<Opportunity> chosen = new ArrayList<>();
        List<Opportunity> rest = new ArrayList<>();
        List<String> savedIds = new ArrayList<>();
        for (SavedOpportunity each : savedItems.findAll()) {
            savedIds.add(each.getOpportunityId());
        }
        for (Opportunity each : opportunities.findAll()) {
            if (each.isHidden() || each.isJoined()) {
                continue;
            }
            if (chosen.isEmpty() && savedIds.contains(each.getId())) {
                chosen.add(each);
            } else {
                rest.add(each);
            }
        }
        while (chosen.size() < 2 && !rest.isEmpty()) {
            chosen.add(rest.remove(0));
        }
        return chosen;
    }

    private static void checkDecisions(ModerationService moderation, Administrator tester,
            StudentActivityService activity, Repository<Opportunity> opportunities,
            Repository<Student> students, List<Opportunity> two, Path folder, Path lockFile)
            throws Exception {
        String copyId = two.get(0).getId();
        String mainId = two.get(1).getId();
        int shown = countShown(opportunities);

        moderation.hide(tester, copyId, "Data check");
        report("A hidden listing is not found any more", countShown(opportunities) == shown - 1);
        moderation.restore(tester, copyId, "Data check");
        report("A restored listing is found again", countShown(opportunities) == shown);

        String before = textOf(folder, "opportunities.json");
        moderation.join(tester, copyId, mainId, "Data check");
        report("Two joined listings are shown as one", countShown(opportunities) == shown - 1);
        boolean readable = true;
        for (Student student : students.findAll()) {
            for (SavedOpportunity saved : activity.findSaved(student)) {
                SavedOpportunity found = activity.findSaved(student, saved.getOpportunityId());
                readable = readable && found.getId().equals(saved.getId());
            }
            for (Application each : activity.findApplications(student)) {
                Application found =
                        activity.findApplicationFor(student, each.getOpportunityId());
                readable = readable && found.getId().equals(each.getId());
            }
        }
        report("Every record of every student can still be opened", readable);
        boolean complete = true;
        for (Student student : students.findAll()) {   // the lists of the window
            complete = complete && activity.findSavedRecords(student).size()
                    == activity.findSaved(student).size()
                    && activity.findApplicationRecords(student).size()
                    == activity.findApplications(student).size();
            DashboardSummary summary = new DashboardService(activity,
                    new SearchService(opportunities)).summarize(student, LocalDate.now(), 4);
            complete = complete && summary.getSavedCount()
                    == activity.findSaved(student).size() && summary.getApplicationCount()
                    == activity.findApplications(student).size();
        }
        report("The window shows and counts every saved listing and application", complete);
        moderation.separate(tester, copyId, "Data check");
        report("After separating, all listings are exactly as before",
                before.equals(textOf(folder, "opportunities.json")));
        report("The history has all four decisions",
                moderation.findHistory(tester, copyId).size() == 4);

        boolean refused = false;
        try (DataLock lock = DataLock.tryToGet(lockFile)) {
            moderation.hide(tester, copyId, "Data check");
        } catch (InvalidInputException e) {
            refused = !opportunities.findById(copyId).isHidden();
        }
        report("No decision is possible while a collection is running", refused);
    }

    private static void checkSummaries(NotificationService notices,
            Repository<Student> students) throws Exception {
        boolean once = true;
        int told = 0;
        for (Student student : students.findAll()) {
            notices.checkNewListings(student);
            int first = notices.findNotices(student).size();
            notices.checkNewListings(student);
            notices.checkNewListings(student);
            once = once && notices.findNotices(student).size() == first;
            for (Notification each : notices.findNotices(student)) {
                told += each.getIncludedIds().size();
            }
        }
        report("New listings are announced only once (" + told + " in all)", once);
    }

    private static int countShown(Repository<Opportunity> opportunities) throws Exception {
        SearchCriteria everything = new SearchCriteria();
        everything.setDatesShown(true, true);
        return new SearchService(opportunities).search(everything).size();
    }

    private static String textOf(Path folder, String file) throws Exception {
        Path path = folder.resolve(file);
        return Files.exists(path) ? Files.readString(path) : "";
    }
}
