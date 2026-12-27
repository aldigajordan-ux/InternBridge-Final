package internbridge.app;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.SourceState;
import internbridge.model.User;
import internbridge.service.CollectionService;
import internbridge.source.OpenInternSource;
import internbridge.source.OpportunitySource;
import internbridge.source.PartnerChannelSource;
import internbridge.source.StudentInboxSource;
import internbridge.source.TelegramSettings;
import internbridge.storage.DataLock;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Collecting for the window. CollectionService does the work, as in the
 * console. This class checks the administrator, makes the backup of the day
 * and takes the lock. So two collections can never run at the same time in
 * this folder, wherever they were started.
 */
public class CollectionRunner {
    private static final String SWITCHED_OFF = "Not used. " + TelegramSwitch.REASON
            + " Two folders must not use the same bots.";

    private final AppServices services;
    private final Path channelFile;

    public CollectionRunner(AppServices services, Path channelFile) {
        this.services = services;
        this.channelFile = channelFile;
    }

    // ---------- What the source page shows ----------

    /** The three real sources, and others that were used, such as samples. */
    public List<SourceRecord> findSources(User administrator)
            throws InvalidInputException, DataStorageException {
        List<SourceState> states = services.getModeration().findSources(administrator);
        TelegramSettings settings = readSettings();
        boolean on = isTelegramOn();
        List<SourceRecord> found = new ArrayList<>();
        found.add(new SourceRecord(OpenInternSource.NAME, SourceRecord.Setup.READY,
                "Always on. It reads a public daily file and needs no account.",
                take(states, OpenInternSource.NAME)));
        found.add(new SourceRecord(PartnerChannelSource.NAME,
                setupOf(on, settings.getChannelProblem() == null
                        && settings.countApprovedChannels() > 0),
                on ? describeChannels(settings) : SWITCHED_OFF,
                take(states, PartnerChannelSource.NAME)));
        found.add(new SourceRecord(StudentInboxSource.NAME,
                setupOf(on, settings.getInboxProblem() == null),
                on ? describeInbox(settings) : SWITCHED_OFF,
                take(states, StudentInboxSource.NAME)));
        for (SourceState other : states) {
            found.add(new SourceRecord(other.getId(), SourceRecord.Setup.NOT_SET_UP,
                    "Not a real source. It is not used by \"Collect now\".", other));
        }
        return found;
    }

    private static SourceRecord.Setup setupOf(boolean switchedOn, boolean complete) {
        if (!switchedOn) {
            return SourceRecord.Setup.SWITCHED_OFF;
        }
        return complete ? SourceRecord.Setup.READY : SourceRecord.Setup.NOT_SET_UP;
    }

    private static String describeInbox(TelegramSettings settings) {
        return (settings.getInboxProblem() == null)
                ? "A bot token is set. Only a collection shows if it works."
                : "Not used: " + settings.getInboxProblem();
    }

    private static String describeChannels(TelegramSettings settings) {
        if (settings.getChannelProblem() != null) {
            return "Not used: " + settings.getChannelProblem();
        }
        return (settings.countApprovedChannels() == 0)
                ? "A bot token is set, but no channel is approved, so no post is accepted."
                : "A bot token is set. Only a collection shows if it works.";
    }

    /** Removes the state from the list, so the others are left over. */
    private static SourceState take(List<SourceState> states, String name) {
        for (int i = 0; i < states.size(); i++) {
            if (states.get(i).getId().equals(name)) {
                return states.remove(i);
            }
        }
        return null;
    }

    /** From telegram-channels.txt. These names are not secret. */
    public List<String> findApprovedChannels(User administrator)
            throws InvalidInputException, DataStorageException {
        services.getAccounts().requireAdministrator(administrator);
        return readSettings().getApprovedChannels();
    }

    // ---------- Collecting ----------

    /**
     * Collects from every source that is set up. If one fails, its state says
     * why, and the others still run. What is stored already never gets lost.
     */
    public List<SourceState> collect(User administrator, CollectionProgress progress)
            throws InvalidInputException, DataStorageException {
        services.getAccounts().requireAdministrator(administrator);
        if (services.getBackup().isRestoreUnfinished()) {
            throw new InvalidInputException("A restore is not finished. Please close "
                    + "InternBridge and start it again. Nothing was collected.");
        }
        // The first collection of a day makes the backup of the day first.
        StartCheck start = new StartCheck(services);
        start.protectData(false);
        for (String each : start.getWarnings()) {
            progress.warned(each);
        }
        try (DataLock lock = DataLock.tryToGet(services.getLockFile())) {
            if (lock == null) {
                throw new InvalidInputException("Another collection or an administrator is "
                        + "working. Please try again later.");
            }
            CollectionService collection = new CollectionService(services.getAnnouncements(),
                    services.getOpportunities(), services.getStates());
            List<OpportunitySource> sources = makeSources();
            List<SourceState> results = new ArrayList<>();
            for (OpportunitySource each : sources) {
                progress.sourceStarted(each.getName(), results.size() + 1, sources.size());
                SourceState result = collection.collect(new WatchedSource(each, progress));
                results.add(result);
                progress.sourceFinished(result);
            }
            return results;
        }
    }

    /** The tests override this, so they never need the internet. */
    protected List<OpportunitySource> makeSources() throws DataStorageException {
        return new RealSources(readSettings(), isTelegramOn(), services.getModeration())
                .getSources();
    }

    /** Read again each time, like the list of channels. */
    public boolean isTelegramOn() {
        return TelegramSwitch.isOn(channelFile);
    }

    protected TelegramSettings readSettings() throws DataStorageException {
        try {
            return TelegramSettings.read(channelFile);
        } catch (IOException e) {
            throw new DataStorageException("telegram-channels.txt could not be read.", e);
        }
    }
}
