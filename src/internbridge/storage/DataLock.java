package internbridge.storage;

import internbridge.exception.DataStorageException;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Makes sure that only one program at a time does something.
 *
 * Why not the Java word "synchronized"? It works only inside one running
 * program. The hourly collection and the window of an administrator are two
 * programs, and each has its own memory. What both can see is the disk. So we
 * ask the operating system to lock a small file there.
 *
 * The lock ends with close(), and also when the program ends or crashes. So
 * a forgotten lock file on the disk does no harm.
 */
public class DataLock implements AutoCloseable {
    private static final int TRIES = 100;
    private static final int PAUSE = 50;   // milliseconds

    private final FileChannel channel;

    private DataLock(FileChannel channel) {
        this.channel = channel;
    }

    /** Returns null when somebody else has the lock. */
    public static DataLock tryToGet(Path file) throws DataStorageException {
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            FileChannel channel = FileChannel.open(file,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            if (isLocked(channel)) {
                return new DataLock(channel);
            }
            channel.close();
            return null;
        } catch (IOException e) {
            throw new DataStorageException("The lock " + file + " could not be used.", e);
        }
    }

    private static boolean isLocked(FileChannel channel) throws IOException {
        try {
            FileLock lock = channel.tryLock();
            return lock != null;            // null: another program has it
        } catch (OverlappingFileLockException e) {
            return false;                   // another part of this program has it
        }
    }

    /** For very short work, such as writing one file: waits up to 5 seconds. */
    public static DataLock waitFor(Path file) throws DataStorageException {
        for (int i = 0; i < TRIES; i++) {
            DataLock lock = tryToGet(file);
            if (lock != null) {
                return lock;
            }
            pause();
        }
        throw new DataStorageException("Another program is writing data for a long time. "
                + "Nothing was changed. Please try again.");
    }

    static void pause() throws DataStorageException {
        try {
            Thread.sleep(PAUSE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DataStorageException("The program was stopped while it was waiting.", e);
        }
    }

    @Override
    public void close() throws DataStorageException {
        try {
            channel.close();   // this also gives back the lock
        } catch (IOException e) {
            throw new DataStorageException("The lock could not be given back.", e);
        }
    }
}
