package internbridge.source;

import internbridge.exception.DataStorageException;
import internbridge.exception.SourceUnavailableException;
import internbridge.model.RawAnnouncement;
import internbridge.storage.JsonRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads announcements from a file on this computer. It needs no internet,
 * so it is useful for tests and for a demonstration without a connection.
 *
 * It keeps the promise of OpportunitySource but has nothing to download, so
 * it does not extend HttpSource.
 */
public class SavedPostSource implements OpportunitySource {
    private final String name;
    private final Path file;

    public SavedPostSource(String name, Path file) {
        this.name = name;
        this.file = file;
    }

    @Override
    public String getName() {
        return name;
    }

    /** The bookmark is the time at which the file was last changed. */
    @Override
    public FetchResult fetch(String bookmark) throws SourceUnavailableException {
        try {
            String changedAt = Files.getLastModifiedTime(file).toString();
            if (changedAt.equals(bookmark)) {
                return new FetchResult(new ArrayList<>(), bookmark);
            }
            return new FetchResult(
                    new JsonRepository<>(file, RawAnnouncement[].class).findAll(), changedAt);
        } catch (IOException e) {
            throw new SourceUnavailableException("The file " + file + " was not found.", e);
        } catch (DataStorageException e) {
            throw new SourceUnavailableException(e.getMessage(), e);
        }
    }

    @Override
    public void onSaved(List<RawAnnouncement> saved) {
    }
}
