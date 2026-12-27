package internbridge;

import internbridge.app.AppServices;
import internbridge.app.RealSources;
import internbridge.app.StartCheck;
import internbridge.app.TelegramSwitch;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.model.SourceState;
import internbridge.service.CollectionService;
import internbridge.service.ModerationService;
import internbridge.service.OpportunityValidator;
import internbridge.source.OpportunitySource;
import internbridge.source.SavedPostSource;
import internbridge.source.TelegramSettings;
import internbridge.storage.BackupService;
import internbridge.storage.DataLock;
import internbridge.storage.Repository;
import internbridge.ui.GuestMenu;
import internbridge.ui.Menu;
import internbridge.ui.RestoreMenu;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

/**
 * Starts the console program. AppServices creates the objects, StartCheck
 * protects the data, and this class opens the first menu.
 *
 * Started with the word create-admin, it creates the first administrator.
 * Started with collect, it collects from the real sources and stops. A task
 * scheduler can do that every day without anybody at the computer.
 * Started with process-samples, it does the same with made-up announcements.
 * Started with backup or restore, it copies the data or brings a copy back.
 */
public class Main {
    private static final Path CHANNEL_FILE = Path.of("telegram-channels.txt");
    private static final Path SAMPLE_ANNOUNCEMENTS =
            Path.of("sample", "sample-announcements.json");

    public static void main(String[] args) {
        AppServices services = new AppServices(Path.of(""));
        Repository<Opportunity> opportunities = services.getOpportunities();
        Repository<RawAnnouncement> announcements = services.getAnnouncements();
        Repository<SourceState> states = services.getStates();
        ModerationService moderation = services.getModeration();
        BackupService backup = services.getBackup();
        StartCheck start = new StartCheck(services);

        Scanner input = new Scanner(System.in);
        Menu.hidePasswordsWith(System.console());
        GuestMenu firstMenu = new GuestMenu(input, opportunities, services.getAccounts(),
                services.getActivity(), services.getNotices(), moderation);
        try {
            if (args.length > 0 && args[0].equals("restore")) {
                new RestoreMenu(input, opportunities, backup, services.getLockFile()).show();
                return;
            }
            boolean onlyBackup = args.length > 0 && args[0].equals("backup");
            if (!protectData(start, onlyBackup)) {
                System.exit(1);
            }
            if (onlyBackup) {
                return;
            }
            if (args.length > 0 && args[0].equals("create-admin")) {
                firstMenu.createFirstAdministrator();
            } else if (args.length > 0 && args[0].equals("collect")) {
                if (!collectAlone(services.getLockFile(), moderation, announcements,
                        opportunities, states)) {
                    System.exit(1);
                }
            } else if (args.length > 0 && args[0].equals("process-samples")) {
                loadSamplesOnFirstStart(start);
                List<OpportunitySource> sources = new ArrayList<>();
                sources.add(new SavedPostSource("Sample announcements", SAMPLE_ANNOUNCEMENTS));
                try (DataLock lock = DataLock.waitFor(services.getLockFile())) {
                    collect(sources, announcements, opportunities, states);
                }
                printDetails(announcements, opportunities);
            } else {
                loadSamplesOnFirstStart(start);
                printCollectionsAtStart(announcements, opportunities, states);
                firstMenu.show();
            }
        } catch (InvalidInputException e) {
            System.out.println("\n>> " + e.getMessage());
        } catch (DataStorageException e) {
            System.out.println("InternBridge had to stop: " + e.getMessage());
            System.out.println("Your backups are in the folder 'backups'. To use one, start "
                    + "restore-backup.bat.");
            System.exit(1);   // so that a task scheduler notices it
        }
    }

    // ---------- Before the first menu ----------

    /** Prints what StartCheck did, even when it had to stop in the middle. */
    private static boolean protectData(StartCheck start, boolean always)
            throws DataStorageException {
        try {
            return start.protectData(always);
        } finally {
            printLines(start.getMessages());
        }
    }

    private static void loadSamplesOnFirstStart(StartCheck start) throws DataStorageException {
        int printed = start.getMessages().size();
        start.loadSamplesOnFirstStart();
        List<String> all = start.getMessages();
        printLines(all.subList(printed, all.size()));
    }

    private static void printLines(List<String> lines) {
        for (String line : lines) {
            System.out.println(line);
        }
    }

    // ---------- Collecting ----------

    /** RealSources decides which ones can be used. Here we only print it. */
    private static List<OpportunitySource> findRealSources(ModerationService moderation)
            throws IOException {
        RealSources found = new RealSources(TelegramSettings.read(CHANNEL_FILE),
                TelegramSwitch.isOn(CHANNEL_FILE), moderation);
        printLines(found.getMessages());
        return found.getSources();
    }

    /**
     * Two collections at the same time would overwrite each other's results.
     * An administrator uses the same lock, so a collection can also not undo
     * a decision by writing an older copy of a listing.
     */
    private static boolean collectAlone(Path lockFile, ModerationService moderation,
            Repository<RawAnnouncement> announcements,
            Repository<Opportunity> opportunities, Repository<SourceState> states)
            throws DataStorageException {
        try (DataLock lock = DataLock.tryToGet(lockFile)) {
            if (lock == null) {
                System.out.println("Another collection or an administrator is working. "
                        + "Please try again later.");
                return false;
            }
            return collect(findRealSources(moderation), announcements, opportunities, states);
        } catch (IOException e) {
            throw new DataStorageException("telegram-channels.txt could not be read.", e);
        }
    }

    /** Returns false when a source had a problem, for the task scheduler. */
    private static boolean collect(List<OpportunitySource> sources,
            Repository<RawAnnouncement> announcements,
            Repository<Opportunity> opportunities, Repository<SourceState> states)
            throws DataStorageException {
        CollectionService collection =
                new CollectionService(announcements, opportunities, states);
        printLastCollections(collection);
        boolean good = true;
        for (OpportunitySource source : sources) {
            int before = opportunities.findAll().size();
            System.out.println("\nCollecting from " + source.getName() + " ...");
            SourceState state = collection.collect(source);
            if (state.getReceived() == 0 && state.getProblem() == null) {
                System.out.println("  There is nothing new since the last collection.");
            }
            System.out.println("  Received:   " + state.getReceived());
            System.out.println("  Skipped:    " + state.getSkipped() + " (we had them already)");
            System.out.println("  Processed:  " + state.getProcessed());
            System.out.println("  Flagged:    " + state.getFlagged()
                    + " (uncertain, an administrator can check them)");
            System.out.println("  Failed:     " + state.getFailed());
            System.out.println("  Unreadable: " + state.getUnreadable());
            System.out.println("  Closed:     " + state.getClosed()
                    + " (the source does not offer them any more)");
            System.out.println("  Deleted:    " + state.getWithdrawn()
                    + " (the source asked for it)");
            System.out.println("  Listings before: " + before + ", now: "
                    + opportunities.findAll().size());
            for (String notice : state.getNotices()) {
                System.out.println("  NOTE: " + notice);
            }
            if (state.getProblem() != null) {
                System.out.println("  PROBLEM: " + state.getProblem());
                good = false;
            }
        }
        return good;
    }

    /** At the start of the program and before collecting. */
    private static void printLastCollections(CollectionService collection)
            throws DataStorageException {
        for (SourceState state : collection.findStates()) {
            LocalDateTime last = state.getLastSuccess();
            System.out.println(state.getId() + ": last collected "
                    + (last == null ? "never" : last.toString().replace('T', ' ')) + ".");
            if (last != null && last.isBefore(LocalDateTime.now().minusDays(7))) {
                System.out.println("  This is more than a week ago. Please run collect.");
            }
        }
    }

    /** Students can work even when this information is damaged. */
    private static void printCollectionsAtStart(Repository<RawAnnouncement> announcements,
            Repository<Opportunity> opportunities, Repository<SourceState> states) {
        try {
            printLastCollections(
                    new CollectionService(announcements, opportunities, states));
        } catch (DataStorageException e) {
            System.out.println(">> Collecting needs attention: " + e.getMessage());
        }
    }

    /** The details of the sample announcements, to show what the steps do. */
    private static void printDetails(Repository<RawAnnouncement> announcements,
            Repository<Opportunity> opportunities) throws DataStorageException {
        OpportunityValidator validator = new OpportunityValidator();
        for (RawAnnouncement each : announcements.findAll()) {
            if (!each.getSourceName().startsWith("Sample")) {
                continue;
            }
            System.out.println("\n" + each.getId() + ": " + each.getStatus().getLabel());
            for (String id : each.getOpportunityIds()) {
                Opportunity listing = opportunities.findById(id);
                System.out.println("  Listing: " + listing + " ["
                        + listing.getType().getLabel() + "], announced in "
                        + listing.getSources().size() + " place(s)");
                System.out.println("    Not stated: "
                        + String.join(", ", validator.findMissing(listing)));
            }
            for (String problem : each.getProblems()) {
                System.out.println("  Check: " + problem);
            }
        }
    }
}
