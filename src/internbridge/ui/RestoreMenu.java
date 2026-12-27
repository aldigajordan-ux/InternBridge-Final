package internbridge.ui;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Opportunity;
import internbridge.storage.BackupService;
import internbridge.storage.DataLock;
import internbridge.storage.Repository;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Scanner;

/**
 * Brings back a backup. This screen is not in the normal menus. It has its
 * own start file, because it must also work when the data is damaged.
 */
public class RestoreMenu extends Menu {
    private final BackupService backup;
    private final Path lockFile;

    public RestoreMenu(Scanner input, Repository<Opportunity> opportunities,
            BackupService backup, Path lockFile) {
        super(input, opportunities);
        this.backup = backup;
        this.lockFile = lockFile;
    }

    @Override
    protected void printChoices() {
        System.out.println("\n=== RESTORE A BACKUP ===");
        try {
            List<String> names = backup.findBackups();
            for (int i = 0; i < names.size(); i++) {
                System.out.println((i + 1) + "  " + names.get(i) + "\n     "
                        + backup.describe(names.get(i)));
            }
            if (names.isEmpty()) {
                System.out.println("There is no complete backup.");
            }
            for (String each : backup.findUnusable()) {
                System.out.println("-  " + each + " (not complete or damaged, cannot be used)");
            }
        } catch (DataStorageException e) {
            System.out.println(">> " + e.getMessage());
        }
        System.out.println("Number of the backup, or Q to leave everything as it is");
    }

    @Override
    protected boolean handle(String choice)
            throws InvalidInputException, DataStorageException {
        if (choice.isEmpty() || choice.equals("Q")) {
            System.out.println("Nothing was changed.");
            return false;
        }
        List<String> names = backup.findBackups();
        int number = toNumber(choice);
        if (number < 1 || number > names.size()) {
            throw new InvalidInputException("There is no backup with that number.");
        }
        String name = names.get(number - 1);
        System.out.println("\nAll data goes back to " + name + ". What was changed after it, "
                + "also new\nTelegram posts, is then missing. It is kept in another folder first."
                + "\nPlease close all other windows of InternBridge.");
        if (!confirm("Restore it?")) {
            System.out.println("Nothing was changed.");
            return true;
        }
        try (DataLock lock = DataLock.tryToGet(lockFile)) {
            if (lock == null) {
                throw new InvalidInputException("A collection or an administrator is working. "
                        + "Nothing was changed. Please try again in a minute.");
            }
            String aside = backup.restore(name, LocalDateTime.now());
            System.out.println("\nDone. Every file was checked."
                    + (aside == null ? "" : " The data from before is in backups/" + aside));
        }
        return false;
    }
}
