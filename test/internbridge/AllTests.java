package internbridge;

import org.junit.runner.RunWith;
import org.junit.runners.Suite;

/** Runs every test class. New test classes are added to this list. */
@RunWith(Suite.class)
@Suite.SuiteClasses({
    OpportunityTest.class,
    UserTest.class,
    ApplicationTest.class,
    JsonRepositoryTest.class,
    AccountServiceTest.class,
    MenuTest.class,
    SearchServiceTest.class,
    StudentActivityServiceTest.class,
    NotificationServiceTest.class,
    ExtractionTest.class,
    ProcessingTest.class,
    SourceTest.class,
    CollectionTest.class,
    TelegramTest.class,
    LockTest.class,
    ModerationTest.class,
    SuspicionTest.class,
    BackupTest.class,
    EthiopianDateTest.class,
    AccuracyCheckTest.class,
    RegistrationTest.class,
    StartCheckTest.class,
    GuiTest.class,
    FilterTest.class,
    DiscoverTest.class,
    RecordsTest.class,
    StudentHomeServiceTest.class,
    StudentHomeTest.class,
    AdminServiceTest.class,
    AdminScreensTest.class,
    CollectionBackupTest.class
})
public class AllTests {
}
