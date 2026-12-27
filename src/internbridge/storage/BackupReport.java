package internbridge.storage;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * What a look into one backup folder gave. BackupService.inspect makes it.
 * It is only for reading and is never stored.
 */
public class BackupReport {

    /** One file of the backup. records is -1 when that is not known. */
    public static class FileLine {
        private final String name;
        private final int records;
        private final String problem;   // null when the file is good

        FileLine(String name, int records, String problem) {
            this.name = name;
            this.records = records;
            this.problem = problem;
        }

        public String getName() {
            return name;
        }

        public int getRecords() {
            return records;
        }

        public String getProblem() {
            return problem;
        }
    }

    private final String name;
    private final boolean beforeRestore;
    private final boolean usable;
    private final List<FileLine> files = new ArrayList<>();

    BackupReport(String name, boolean beforeRestore, boolean usable) {
        this.name = name;
        this.beforeRestore = beforeRestore;
        this.usable = usable;
    }

    void add(FileLine line) {
        files.add(line);
    }

    public String getName() {
        return name;
    }

    /** True for data that was set aside by a restore. */
    public boolean isBeforeRestore() {
        return beforeRestore;
    }

    /** Only these can be restored. */
    public boolean isUsable() {
        return usable;
    }

    public List<FileLine> getFiles() {
        return new ArrayList<>(files);
    }

    /** From the name of the folder, or null if somebody renamed it. */
    public LocalDateTime getMadeOn() {
        try {
            return LocalDateTime.parse(name.replaceFirst("^(backup|before-restore)-", "")
                    .substring(0, 17), BackupService.NAME);
        } catch (DateTimeException | IndexOutOfBoundsException e) {
            return null;
        }
    }
}
