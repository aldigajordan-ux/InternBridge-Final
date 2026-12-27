package internbridge.storage;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import internbridge.exception.DataStorageException;
import java.io.File;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;

/**
 * Copies the data files to a safe place, and brings them back.
 *
 * Three rules protect the data:
 * 1. A backup counts only when it has the list "complete.txt". This list is
 *    written last. So a backup that stopped in the middle has no list.
 * 2. Before a restore changes anything, the present data is copied too.
 * 3. While a restore is running, the sign "restoring.txt" lies in the data
 *    folder. JsonRepository refuses to work as long as it is there. So
 *    nobody can use a folder that is half old and half new.
 *
 * The caller must hold the lock "collecting.lock", so that no collection and
 * no administrator is working at the same time.
 */
public class BackupService {
    private static final String LIST = "complete.txt";
    private static final String BACKUP = "backup-";
    private static final String SET_ASIDE = "before-restore-";
    private static final int KEPT = 7;
    static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss");

    private final Path data;
    private final Path backups;

    public BackupService(Path data, Path backups) {
        this.data = data;
        this.backups = backups;
    }

    // ---------- Making a backup ----------

    /** Returns the name of the new backup, or null if there is one from today. */
    public String makeDailyBackup(LocalDateTime now) throws DataStorageException {
        for (String name : findBackups()) {
            if (name.startsWith(BACKUP + now.toLocalDate())) {
                return null;
            }
        }
        return makeBackup(now);
    }

    /** Refuses when a data file is damaged. Then the older backups stay. */
    public String makeBackup(LocalDateTime now) throws DataStorageException {
        if (isRestoreUnfinished()) {
            throw new DataStorageException("A restore is not finished, so no backup was made.");
        }
        try (DataLock lock = DataLock.waitFor(data.resolve("writing.lock"))) {
            List<Path> files = filesIn(data);
            if (files.isEmpty()) {
                return null;   // the very first start: there is nothing to keep
            }
            for (Path file : files) {
                if (countRecords(file) == -1) {
                    throw new DataStorageException("No backup was made, because " + file
                            + " is damaged. The older backups were kept.");
                }
            }
            String name = findFreeName(BACKUP, now);
            copyAll(files, backups.resolve(name));
            tidyUp(name);
            return name;
        } catch (IOException e) {
            throw new DataStorageException("The backup could not be written. The data and "
                    + "the older backups were not changed.", e);
        }
    }

    private void tidyUp(String newest) {
        try {
            removeOldBackups(newest);
        } catch (IOException e) {
            // The new backup is good. An old one too many does no harm, and
            // the next time we try again.
            return;
        }
    }

    /** Two backups in the same second must not get into one folder. */
    private String findFreeName(String start, LocalDateTime now) {
        String name = start + now.format(NAME);
        String free = name;
        for (int i = 2; Files.exists(backups.resolve(free)); i++) {
            free = name + "-" + i;
        }
        return free;
    }

    /** Copies the files, compares every copy, and writes the list last. */
    private void copyAll(List<Path> files, Path folder)
            throws IOException, DataStorageException {
        Files.createDirectories(folder);
        String list = "";
        for (Path file : files) {
            Path copy = folder.resolve(file.getFileName());
            copy(file, copy);
            String mark = fingerprint(file);
            if (!mark.equals(fingerprint(copy))) {
                throw new IOException("The copy of " + file + " is not the same.");
            }
            list += file.getFileName() + " " + countRecords(file) + " " + mark + "\n";
        }
        write(folder.resolve(LIST), list);
    }

    /**
     * Keeps the newest seven complete ones. An older one is removed only if
     * the new one is complete and has not lost many records. Otherwise, some
     * days with nearly empty data would push out the last good backup. A
     * backup that was changed later is never removed: a person must look.
     */
    private void removeOldBackups(String newest) throws IOException {
        if (!isComplete(newest)) {
            return;
        }
        int kept = 0;
        for (String name : findAll(BACKUP)) {
            boolean stoppedInTheMiddle = !Files.exists(backups.resolve(name).resolve(LIST));
            boolean complete = isComplete(name);
            if (kept >= KEPT && (complete || stoppedInTheMiddle)
                    && holdsEnough(backups.resolve(newest), backups.resolve(name))) {
                deleteFolder(backups.resolve(name));
            } else if (complete) {
                kept++;
            }
        }
    }

    /** At least half of the records of every file in the older folder? */
    private boolean holdsEnough(Path newest, Path older) throws IOException {
        for (Path file : filesIn(older)) {
            Path same = newest.resolve(file.getFileName());
            int now = Files.exists(same) ? countRecords(same) : 0;
            if (now * 2 < countRecords(file)) {
                return false;
            }
        }
        return true;
    }

    /** Files that the newest backup has, but that are gone from the data. */
    public List<String> findMissingFiles() throws DataStorageException {
        List<String> missing = new ArrayList<>();
        List<String> usable = findBackups();
        if (!usable.isEmpty()) {
            for (Path file : filesIn(backups.resolve(usable.get(0)))) {
                if (!Files.exists(data.resolve(file.getFileName()))) {
                    missing.add(file.getFileName().toString());
                }
            }
        }
        return missing;
    }

    // ---------- Looking at the backups ----------

    /** Everything that can be restored, newest first. */
    public List<String> findBackups() throws DataStorageException {
        List<String> usable = new ArrayList<>();
        try {
            for (String start : new String[] {BACKUP, SET_ASIDE}) {
                for (String name : findAll(start)) {
                    if (isUsable(name)) {
                        usable.add(name);
                    }
                }
            }
        } catch (IOException e) {
            throw new DataStorageException("The folder " + backups + " cannot be read.", e);
        }
        return usable;
    }

    /** Folders that are there but cannot be restored, for a message. */
    public List<String> findUnusable() throws DataStorageException {
        List<String> found = new ArrayList<>();
        List<String> usable = findBackups();
        for (String start : new String[] {BACKUP, SET_ASIDE}) {
            for (String name : findAll(start)) {
                if (!usable.contains(name)) {
                    found.add(name);
                }
            }
        }
        return found;
    }

    /** For example "opportunities 742, students 2". */
    public String describe(String name) throws DataStorageException {
        String text = "";
        try {
            for (String line : linesOf(name)) {
                String[] parts = line.split(" ");
                text += (text.isEmpty() ? "" : ", ") + parts[0].replace(".json", "")
                        + " " + parts[1];
            }
        } catch (IOException e) {
            throw new DataStorageException("The backup " + name + " cannot be read.", e);
        }
        return text;
    }

    /** Every folder, also those that cannot be restored, the newest first. */
    public List<BackupReport> inspectAll() throws DataStorageException {
        List<BackupReport> reports = new ArrayList<>();
        for (String start : new String[] {BACKUP, SET_ASIDE}) {
            for (String name : findAll(start)) {
                BackupReport report = inspect(name);
                int place = 0;
                while (place < reports.size() && !isNewer(report, reports.get(place))) {
                    place++;
                }
                reports.add(place, report);
            }
        }
        return reports;
    }

    private static boolean isNewer(BackupReport first, BackupReport second) {
        return first.getMadeOn() != null && (second.getMadeOn() == null
                || first.getMadeOn().isAfter(second.getMadeOn()));
    }

    /**
     * The files that are in use now, in the same form as a backup. So a page
     * can show both next to each other before somebody restores.
     */
    public BackupReport inspectData() throws DataStorageException {
        BackupReport now = new BackupReport("data", false, !isRestoreUnfinished());
        try {
            for (Path file : filesIn(data)) {
                int records = countRecords(file);
                now.add(new BackupReport.FileLine(file.getFileName().toString(), records,
                        records == -1 ? "damaged" : null));
            }
        } catch (IOException e) {
            throw new DataStorageException("The data folder cannot be read.", e);
        }
        return now;
    }

    /**
     * Compares every file with its fingerprint in the list. It only reads.
     * The answer "usable" is the same that restore() asks for.
     */
    public BackupReport inspect(String name) throws DataStorageException {
        try {
            BackupReport report = new BackupReport(name, name.startsWith(SET_ASIDE),
                    isUsable(name));
            if (Files.exists(backups.resolve(name).resolve(LIST))) {
                for (String line : linesOf(name)) {
                    report.add(inspectFile(backups.resolve(name), line.split(" ")));
                }
            }
            return report;
        } catch (IOException e) {
            throw new DataStorageException("The backup " + name + " cannot be read.", e);
        }
    }

    private BackupReport.FileLine inspectFile(Path folder, String[] parts) throws IOException {
        if (parts.length != 3 || !parts[1].matches("-?[0-9]{1,9}")) {
            return new BackupReport.FileLine(parts[0], -1, "the list of files is damaged");
        }
        int records = Integer.parseInt(parts[1]);
        String problem = null;
        if (!Files.exists(folder.resolve(parts[0]))) {
            problem = "missing";
        } else if (!parts[2].equals(fingerprint(folder.resolve(parts[0])))) {
            problem = "changed after the backup";
        } else if (records == -1) {
            problem = "it was damaged already when it was copied";
        }
        return new BackupReport.FileLine(parts[0], records, problem);
    }

    /** The folder names with this start, newest first. */
    private List<String> findAll(String start) {
        List<String> names = new ArrayList<>();
        File[] folders = backups.toFile().listFiles();
        if (folders != null) {
            for (File each : folders) {
                if (each.isDirectory() && each.getName().startsWith(start)) {
                    names.add(each.getName());
                }
            }
        }
        Collections.sort(names);
        Collections.reverse(names);
        return names;
    }

    /** All files are there, and none was changed since the backup. */
    private boolean isComplete(String name) throws IOException {
        Path folder = backups.resolve(name);
        if (!Files.exists(folder.resolve(LIST))) {
            return false;
        }
        List<String> lines = linesOf(name);
        for (String line : lines) {
            String[] parts = line.split(" ");
            Path file = folder.resolve(parts[0]);
            if (parts.length != 3 || !Files.exists(file)
                    || !parts[2].equals(fingerprint(file))) {
                return false;
            }
        }
        return !lines.isEmpty();
    }

    /** Data that was damaged before a restore is kept, but not offered. */
    private boolean isUsable(String name) throws IOException {
        if (!isComplete(name)) {
            return false;
        }
        for (String line : linesOf(name)) {
            if (line.split(" ")[1].equals("-1")) {
                return false;
            }
        }
        return true;
    }

    private List<String> linesOf(String name) throws IOException {
        return Files.readAllLines(backups.resolve(name).resolve(LIST), StandardCharsets.UTF_8);
    }

    // ---------- Restoring ----------

    /**
     * Returns the name of the folder with the data from before. The order is
     * important. Whatever step the computer stops at, either all old files
     * are still in use, or the sign says that the restore must be finished.
     */
    public String restore(String name, LocalDateTime now) throws DataStorageException {
        try {
            if (!isUsable(name)) {
                throw new DataStorageException("The backup " + name
                        + " is not complete. Nothing was changed.");
            }
            Files.createDirectories(data);
            try (DataLock lock = DataLock.waitFor(data.resolve("writing.lock"))) {
                String aside = null;
                if (!isRestoreUnfinished() && !filesIn(data).isEmpty()) {
                    aside = findFreeName(SET_ASIDE, now);
                    copyAll(filesIn(data), backups.resolve(aside));
                }
                write(sign(), name);          // from here on, nobody can use the data
                replaceData(name);
                Files.delete(sign());         // everything was checked
                return aside;
            }
        } catch (IOException e) {
            throw new DataStorageException("The restore could not be finished. No backup was "
                    + "changed. Start InternBridge again to finish it.", e);
        }
    }

    public boolean isRestoreUnfinished() {
        return Files.exists(sign());
    }

    /**
     * After a stop in the middle. Copying the same files again does no harm,
     * so we simply do that part again.
     */
    public void finishRestore() throws DataStorageException {
        try {
            restore(Files.readString(sign(), StandardCharsets.UTF_8).trim(), LocalDateTime.now());
        } catch (IOException e) {
            throw new DataStorageException("The restore could not be finished.", e);
        }
    }

    private Path sign() {
        return data.resolve(JsonRepository.RESTORE_SIGN);
    }

    private void replaceData(String name) throws IOException, DataStorageException {
        Path folder = backups.resolve(name);
        List<String> wanted = new ArrayList<>();
        for (String line : linesOf(name)) {
            String file = line.split(" ")[0];
            wanted.add(file);
            copy(folder.resolve(file), data.resolve(file));
        }
        for (Path file : filesIn(data)) {
            // A newer file does not belong to the older ones. It was set aside.
            if (!wanted.contains(file.getFileName().toString())) {
                Files.delete(file);
            }
        }
        for (String line : linesOf(name)) {
            String[] parts = line.split(" ");
            if (!parts[2].equals(fingerprint(data.resolve(parts[0])))) {
                throw new IOException("The restored " + parts[0] + " is not the same.");
            }
        }
    }

    // ---------- Files ----------

    /** Under another name first, so a file is always complete or not there. */
    protected void copy(Path from, Path to) throws IOException, DataStorageException {
        Path temporary = to.resolveSibling(to.getFileName() + ".tmp");
        Files.copy(from, temporary, StandardCopyOption.REPLACE_EXISTING);
        JsonRepository.replace(temporary, to);
    }

    protected void write(Path file, String text) throws IOException, DataStorageException {
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, text, StandardCharsets.UTF_8);
        JsonRepository.replace(temporary, file);
    }

    private List<Path> filesIn(Path folder) {
        List<Path> files = new ArrayList<>();
        File[] all = folder.toFile().listFiles();
        if (all != null) {
            Arrays.sort(all);
            for (File each : all) {
                if (each.isFile() && each.getName().endsWith(".json")) {
                    files.add(each.toPath());
                }
            }
        }
        return files;
    }

    private void deleteFolder(Path folder) throws IOException {
        // The list first: a half-deleted backup must not look complete.
        Files.deleteIfExists(folder.resolve(LIST));
        for (File each : folder.toFile().listFiles()) {
            Files.delete(each.toPath());
        }
        Files.delete(folder);
    }

    /** The number of records, or -1 when the file is damaged. */
    private int countRecords(Path file) throws IOException {
        try {
            JsonArray records = JsonParser.parseString(
                    Files.readString(file, StandardCharsets.UTF_8)).getAsJsonArray();
            for (JsonElement each : records) {
                each.getAsJsonObject();
            }
            return records.size();
        } catch (JsonParseException | IllegalStateException
                | CharacterCodingException e) {
            return -1;
        }
    }

    /**
     * A short number that belongs to the content (SHA-256). If only one
     * letter of the file changes, the fingerprint is completely different.
     */
    private String fingerprint(Path file) throws IOException {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file));
            return HexFormat.of().formatHex(hash);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Every Java has SHA-256.", e);
        }
    }
}
