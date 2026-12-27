package internbridge.app;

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
import internbridge.service.AdminBackupService;
import internbridge.service.AdminService;
import internbridge.service.DashboardService;
import internbridge.service.ModerationService;
import internbridge.service.NotificationService;
import internbridge.service.SearchService;
import internbridge.service.StudentActivityService;
import internbridge.storage.BackupService;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import java.nio.file.Path;

/**
 * Creates and connects the repositories and services needed by the program.
 *
 * Both the console version and the graphical version use this class
 * to access the same data and follow the same rules.
 * This class also handles how data is stored in JSON files.
 */
public class AppServices {
    private final Path lockFile;
    private final Path sampleFile;
    private final Repository<Opportunity> opportunities;
    private final Repository<RawAnnouncement> announcements;
    private final Repository<SourceState> states;
    private final AccountService accounts;
    private final StudentActivityService activity;
    private final NotificationService notices;
    private final ModerationService moderation;
    private final SearchService search;
    private final BackupService backup;
    private final DashboardService dashboard;
    private final AdminService admin;
    private final AdminBackupService adminBackup;
    private final CollectionRunner collector;

    /** The folder holds data, backups and sample. The tests use their own. */
    public AppServices(Path folder) {
        Path data = folder.resolve("data");
        lockFile = data.resolve("collecting.lock");
        sampleFile = folder.resolve("sample").resolve("sample-opportunities.json");

        opportunities = new JsonRepository<>(
                data.resolve("opportunities.json"), Opportunity[].class);
        Repository<Student> students = new JsonRepository<>(
                data.resolve("students.json"), Student[].class);
        Repository<Administrator> administrators = new JsonRepository<>(
                data.resolve("administrators.json"), Administrator[].class);
        Repository<SavedOpportunity> savedItems = new JsonRepository<>(
                data.resolve("saved.json"), SavedOpportunity[].class);
        Repository<Application> applications = new JsonRepository<>(
                data.resolve("applications.json"), Application[].class);
        Repository<Notification> notifications = new JsonRepository<>(
                data.resolve("notifications.json"), Notification[].class);
        announcements = new JsonRepository<>(
                data.resolve("announcements.json"), RawAnnouncement[].class);
        states = new JsonRepository<>(
                data.resolve("sources.json"), SourceState[].class);
        Repository<ModerationRecord> history = new JsonRepository<>(
                data.resolve("moderation.json"), ModerationRecord[].class);

        accounts = new AccountService(students, administrators);
        activity = new StudentActivityService(opportunities, savedItems, applications);
        notices = new NotificationService(notifications, activity, accounts);
        moderation = new ModerationService(accounts, opportunities,
                announcements, history, states, lockFile);
        search = new SearchService(opportunities);
        dashboard = new DashboardService(activity, search);
        backup = new BackupService(data, folder.resolve("backups"));   // not inside data
        admin = new AdminService(accounts, moderation, opportunities, announcements);
        adminBackup = new AdminBackupService(accounts, backup, lockFile);
        collector = new CollectionRunner(this, folder.resolve("telegram-channels.txt"));
    }

    public Path getLockFile() {
        return lockFile;
    }

    public Path getSampleFile() {
        return sampleFile;
    }

    public Repository<Opportunity> getOpportunities() {
        return opportunities;
    }

    public Repository<RawAnnouncement> getAnnouncements() {
        return announcements;
    }

    public Repository<SourceState> getStates() {
        return states;
    }

    public AccountService getAccounts() {
        return accounts;
    }

    public StudentActivityService getActivity() {
        return activity;
    }

    public NotificationService getNotices() {
        return notices;
    }

    public ModerationService getModeration() {
        return moderation;
    }

    public SearchService getSearch() {
        return search;
    }

    public DashboardService getDashboard() {
        return dashboard;
    }

    /** Reading for the administrator pages. The decisions are in ModerationService. */
    public AdminService getAdmin() {
        return admin;
    }

    public AdminBackupService getAdminBackup() {
        return adminBackup;
    }

    public CollectionRunner getCollector() {
        return collector;
    }

    public BackupService getBackup() {
        return backup;
    }
}
