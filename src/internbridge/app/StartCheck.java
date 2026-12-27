package internbridge.app;

import internbridge.exception.DataStorageException;
import internbridge.model.Opportunity;
import internbridge.storage.BackupService;
import internbridge.storage.DataLock;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * What must happen before anybody uses the data: finish a restore that was
 * stopped, make the backup of today, and copy the samples on a first start.
 *
 * It prints nothing. It collects messages, because the console prints them
 * and the window shows only the important ones.
 */
public class StartCheck {
    private final AppServices services;
    private final List<String> messages = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();

    public StartCheck(AppServices services) {
        this.services = services;
    }

    /** Everything that happened, in order, as the console prints it. */
    public List<String> getMessages() {
        return new ArrayList<>(messages);
    }

    /** Only what a person should act on. Also in getMessages. */
    public List<String> getWarnings() {
        return new ArrayList<>(warnings);
    }

    /** The warnings, and what happened after a restore that was stopped. */
    public List<String> getNotes() {
        return new ArrayList<>(notes);
    }

    /**
     * A failed backup is reported, but it does not stop the students.
     * Returns false when the data must not be used now. With always, a
     * backup is made even if there is already one from today.
     */
    public boolean protectData(boolean always) throws DataStorageException {
        BackupService backup = services.getBackup();
        try (DataLock lock = DataLock.tryToGet(services.getLockFile())) {
            if (lock == null) {
                if (backup.isRestoreUnfinished() || always) {
                    warn("Another window is working with the data. "
                            + "Please try again in a minute.", "");
                    return false;
                }
                return true;   // a collection is running and has made its backup
            }
            if (backup.isRestoreUnfinished()) {
                backup.finishRestore();
                messages.add("The restore that was stopped is finished now.");
                notes.add("The restore that was stopped is finished now. Every file was "
                        + "checked. The data from before the restore is in the folder "
                        + "backups, in the newest folder before-restore-...");
            }
            List<String> missing = backup.findMissingFiles();
            if (!missing.isEmpty()) {
                warn("WARNING: " + String.join(", ", missing) + " is in your "
                        + "last backup, but not in the data folder.\n>> To bring it back, "
                        + "close InternBridge and start restore-backup.bat.", ">> ");
            }
            makeBackup(always);
            return true;
        }
    }

    private void makeBackup(boolean always) {
        BackupService backup = services.getBackup();
        try {
            String name = always ? backup.makeBackup(LocalDateTime.now())
                    : backup.makeDailyBackup(LocalDateTime.now());
            if (name != null) {
                messages.add("Backup made: backups/" + name);
            }
        } catch (DataStorageException e) {
            warn(e.getMessage(), ">> ");
        }
    }

    private void warn(String text, String consoleSign) {
        messages.add(consoleSign + text);
        warnings.add(text.replace(">> ", ""));
        notes.add(text.replace(">> ", ""));
    }

    /** Copies the sample listings into the data file the first time only. */
    public void loadSamplesOnFirstStart() throws DataStorageException {
        if (services.getBackup().findMissingFiles().contains("opportunities.json")) {
            return;   // not a first start: the file was lost, see the warning
        }
        Repository<Opportunity> opportunities = services.getOpportunities();
        int stored = opportunities.findAll().size();
        if (stored > 0) {
            messages.add("Read " + stored + " listings saved earlier.");
            return;
        }
        Repository<Opportunity> samples =
                new JsonRepository<>(services.getSampleFile(), Opportunity[].class);
        opportunities.saveAll(samples.findAll());
        messages.add("First start: copied " + opportunities.findAll().size()
                + " SAMPLE listings.");
    }
}
