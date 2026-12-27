package internbridge.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import internbridge.exception.DataStorageException;
import internbridge.model.Identifiable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Stores all objects of one type in one JSON file.
 *
 * Every change follows the same steps: read the file, change the list in
 * memory, write the whole list back. Nothing is remembered between calls,
 * so what you read is always what is on the disk.
 *
 * Several windows of the program can be open at the same time. While one of
 * them reads, changes and writes a file, the others wait for a moment. So
 * no change of another window gets lost in between.
 *
 * Every change begins with reading, so the check for a running restore in
 * readFile protects reading and writing.
 */
public class JsonRepository<T extends Identifiable> implements Repository<T> {
    /** While this file lies in the folder, a restore is not finished. */
    static final String RESTORE_SIGN = "restoring.txt";
    private static final int MOVE_TRIES = 20;

    private final Path file;
    private final Class<T[]> arrayType;
    private final Gson gson;

    /**
     * @param file      for example data/opportunities.json
     * @param arrayType for example Opportunity[].class. Java forgets what T
     *                  is when the program runs, so we must tell Gson which
     *                  type of object to create.
     */
    public JsonRepository(Path file, Class<T[]> arrayType) {
        this.file = file;
        this.arrayType = arrayType;
        this.gson = new GsonBuilder()
                .setPrettyPrinting()      // one field per line
                .disableHtmlEscaping()    // keep & and = readable in links
                .create();
    }

    @Override
    public void save(T item) throws DataStorageException {
        List<T> one = new ArrayList<>();
        one.add(item);
        saveAll(one);
    }

    @Override
    public void saveAll(List<T> items) throws DataStorageException {
        try (DataLock lock = DataLock.waitFor(lockFile())) {
            List<T> stored = readFile();
            for (T item : items) {
                int position = positionOf(item.getId(), stored);
                if (position == -1) {
                    stored.add(item);
                } else {
                    stored.set(position, item);
                }
            }
            writeFile(stored);
        }
    }

    /** One lock for all files of the folder. */
    private Path lockFile() {
        return file.resolveSibling("writing.lock");
    }

    @Override
    public T findById(String id) throws DataStorageException {
        List<T> stored = readFile();
        int position = positionOf(id, stored);
        return (position == -1) ? null : stored.get(position);
    }

    @Override
    public List<T> findAll() throws DataStorageException {
        return readFile();
    }

    @Override
    public boolean delete(String id) throws DataStorageException {
        try (DataLock lock = DataLock.waitFor(lockFile())) {
            List<T> stored = readFile();
            int position = positionOf(id, stored);
            if (position == -1) {
                return false;
            }
            stored.remove(position);
            writeFile(stored);
            return true;
        }
    }

    /** Sequential search. Returns -1 when the ID is not in the list. */
    private int positionOf(String id, List<T> items) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).getId().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private List<T> readFile() throws DataStorageException {
        List<T> items = new ArrayList<>();
        if (Files.exists(file.resolveSibling(RESTORE_SIGN))) {
            // The folder may be half old and half new. Better no data than that.
            throw new DataStorageException("The data is being restored. "
                    + "Please close all windows of InternBridge and start it again.");
        }
        if (!Files.exists(file)) {
            return items;   // first start: nothing has been stored yet
        }
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            T[] stored = gson.fromJson(text, arrayType);
            if (stored == null) {
                throw new DataStorageException("The file " + file + " is empty.");
            }
            for (T item : stored) {
                if (item == null || item.getId() == null) {
                    throw new DataStorageException(
                            "The file " + file + " holds a record without an ID.");
                }
                items.add(item);
            }
            return items;
        } catch (IOException e) {
            throw new DataStorageException("Could not read " + file + ".", e);
        } catch (JsonParseException e) {
            throw new DataStorageException("The file " + file
                    + " is damaged and was left unchanged.", e);
        }
    }

    /**
     * Writes to a temporary file first, then gives it the real name. If the
     * power fails while writing, the old file is still complete.
     */
    private void writeFile(List<T> items) throws DataStorageException {
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            // getBytes writes a ? for a broken character, such as half an emoji.
            // writeString would refuse, and then nothing could be saved.
            Files.write(temporary, gson.toJson(items).getBytes(StandardCharsets.UTF_8));
            replace(temporary, file);
        } catch (IOException e) {
            throw new DataStorageException("Could not write " + file + ".", e);
        }
    }

    /**
     * Gives the new file the real name. Windows may refuse this for a moment
     * while another window reads the old file, so we try a few times.
     */
    static void replace(Path temporary, Path file) throws IOException, DataStorageException {
        for (int i = 1; true; i++) {
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (AtomicMoveNotSupportedException e) {
                // Some disks cannot do it in one step, so use a normal move.
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (AccessDeniedException e) {
                if (i == MOVE_TRIES) {
                    throw e;
                }
                DataLock.pause();
            }
        }
    }
}
