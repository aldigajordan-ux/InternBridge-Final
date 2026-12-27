package internbridge.service;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.User;
import internbridge.storage.BackupReport;
import internbridge.storage.BackupService;
import internbridge.storage.DataLock;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Backups for the administrator pages of the window. It copies nothing
 * itself: BackupService from stage 9 does all the work. This class adds what
 * every page needs: only an administrator may do it, and never while a
 * collection or another administrator is working.
 *
 * The console program restore-backup.bat asks for no login, because it must
 * also work when the accounts are damaged.
 */
public class AdminBackupService {
    private final AccountService accounts;
    private final BackupService backup;
    private final Path lockFile;

    public AdminBackupService(AccountService accounts, BackupService backup, Path lockFile) {
        this.accounts = accounts;
        this.backup = backup;
        this.lockFile = lockFile;
    }

    /** Every file of every backup is compared again, the newest first. */
    public List<BackupReport> findBackups(User administrator)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        return backup.inspectAll();
    }

    /** What would be replaced by a restore. */
    public BackupReport inspectData(User administrator)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        return backup.inspectData();
    }

    /** Files that the newest backup has, but that are gone from the data. */
    public List<String> findMissingFiles(User administrator)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        return backup.findMissingFiles();
    }

    /** Returns the name of the new backup. */
    public String makeBackup(User administrator, LocalDateTime now)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        try (DataLock lock = getLock()) {
            return backup.makeBackup(now);
        }
    }

    /**
     * Returns the name of the folder with the data from before. After this,
     * the account of the administrator can be different or gone, so the
     * window logs everybody out.
     */
    public String restore(User administrator, String name, LocalDateTime now)
            throws InvalidInputException, DataStorageException {
        accounts.requireAdministrator(administrator);
        try (DataLock lock = getLock()) {
            if (!backup.findBackups().contains(name)) {
                throw new InvalidInputException("This backup is not complete, or it is damaged. "
                        + "Nothing was changed.");
            }
            return backup.restore(name, now);
        }
    }

    /** True after a restore that stopped in the middle. */
    public boolean isRestoreUnfinished() {
        return backup.isRestoreUnfinished();
    }

    private DataLock getLock() throws InvalidInputException, DataStorageException {
        DataLock lock = DataLock.tryToGet(lockFile);
        if (lock == null) {
            throw new InvalidInputException("A collection or another administrator is working. "
                    + "Nothing was changed. Please try again in a minute.");
        }
        return lock;
    }
}
