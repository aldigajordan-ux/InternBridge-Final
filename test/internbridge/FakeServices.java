package internbridge;

import internbridge.app.AppServices;
import internbridge.app.CollectionProgress;
import internbridge.app.CollectionRunner;
import internbridge.exception.DataStorageException;
import internbridge.exception.SourceUnavailableException;
import internbridge.model.Administrator;
import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.service.CollectionService;
import internbridge.source.FetchResult;
import internbridge.source.OpportunitySource;
import internbridge.source.PartnerChannelSource;
import internbridge.source.StudentInboxSource;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The real services of the program in a test folder. Only the internet is
 * not real: the sources give invented posts.
 */
class FakeServices extends AppServices {
    static final String PASSWORD = "password1";

    final List<OpportunitySource> sources = new ArrayList<>();
    private final CollectionRunner runner;

    FakeServices(Path folder) {
        super(folder);
        runner = new CollectionRunner(this, folder.resolve("telegram-channels.txt")) {
            @Override
            protected List<OpportunitySource> makeSources() {
                return sources;
            }
        };
    }

    @Override
    public CollectionRunner getCollector() {
        return runner;
    }

    /** Remembers what the window would show. */
    static class Listener implements CollectionProgress {
        final List<String> started = new ArrayList<>();
        final List<String> warnings = new ArrayList<>();

        @Override
        public void sourceStarted(String name, int number, int all) {
            started.add(name + " " + number + "/" + all);
        }

        @Override
        public void warned(String warning) {
            warnings.add(warning);
        }
    }

    static class FakeSource implements OpportunitySource {
        private final String name;
        final List<RawAnnouncement> posts = new ArrayList<>();
        boolean offline = false;
        Runnable meanwhile;   // happens while this source is being read

        FakeSource(String name) {
            this.name = name;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public FetchResult fetch(String bookmark) throws SourceUnavailableException {
            if (meanwhile != null) {
                meanwhile.run();
            }
            if (offline) {
                throw new SourceUnavailableException("The test source is offline.");
            }
            return new FetchResult(posts, "read");
        }

        @Override
        public void onSaved(List<RawAnnouncement> saved) {
            // nobody waits for an answer
        }
    }

    // ---------- Invented posts ----------

    static final String GOOD = "Position: Java Intern\nCompany: Hibret Tech\nLocation: Hawassa"
            + "\nDeadline: " + LocalDate.now().plusDays(60)
            + "\nApply: https://hibret.example/jobs/1";
    static final String FEE = "Position: Data Clerk\nCompany: Fast Money\nLocation: Adama\n"
            + "Pay a registration fee of 500 birr by Telebirr\nApply: https://fast.example/1";
    static final String UNCERTAIN = "Position: Laboratory Intern\nLocation: Jimma";

    /**
     * Collects one ordinary, one paid and one uncertain post, as the console
     * does. The paid one was forwarded by a student from the channel -1001.
     */
    void collectExamples() throws Exception {
        FakeSource channels = new FakeSource(PartnerChannelSource.NAME);
        channels.posts.add(new RawAnnouncement(channels.getName(), "hibret/1", GOOD,
                LocalDate.now()));
        channels.posts.add(new RawAnnouncement(channels.getName(), "hibret/2", UNCERTAIN,
                LocalDate.now()));
        FakeSource inbox = new FakeSource(StudentInboxSource.NAME);
        inbox.posts.add(new RawAnnouncement(inbox.getName(), "-1001/7", FEE,
                LocalDate.now()));
        for (FakeSource each : Arrays.asList(channels, inbox)) {
            new CollectionService(getAnnouncements(), getOpportunities(), getStates())
                    .collect(each);
        }
    }

    Administrator addAdministrator() throws Exception {
        return getAccounts().registerAdministrator(null, "Alem Admin", "alem@example.com",
                PASSWORD);
    }

    Opportunity find(String title) throws DataStorageException {
        for (Opportunity each : getOpportunities().findAll()) {
            if (each.getTitle().equals(title)) {
                return each;
            }
        }
        throw new AssertionError("There is no listing " + title);
    }
}
