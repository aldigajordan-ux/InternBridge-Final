package internbridge;

import internbridge.model.Opportunity;
import internbridge.storage.DataLock;
import internbridge.storage.JsonRepository;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Not a test, but a second program that LockTest really starts. So the tests
 * show what happens between two programs, not only inside one.
 */
public class OtherProgram {
    public static void main(String[] args) throws Exception {
        Path folder = Path.of(args[1]);
        if (args[0].equals("hold")) {
            // Takes the lock, says so, and keeps it until the file "stop" appears.
            DataLock lock = DataLock.tryToGet(folder.resolve("collecting.lock"));
            Files.writeString(folder.resolve("ready"), "" + (lock != null));
            while (!Files.exists(folder.resolve("stop"))) {
                Thread.sleep(20);
            }
        } else if (args[0].startsWith("stop-")) {
            // Restores a backup, and is really killed at the given place.
            BackupTest.StoppingService service = new BackupTest.StoppingService(
                    folder.resolve("data"), folder.resolve("backups"),
                    Integer.parseInt(args[0].substring(5)), true);
            service.restore(service.findBackups().get(0), java.time.LocalDateTime.now());
        } else {
            // Adds listings one by one, as fast as it can.
            JsonRepository<Opportunity> repository = new JsonRepository<>(
                    folder.resolve("opportunities.json"), Opportunity[].class);
            for (int i = 0; i < 40; i++) {
                repository.save(new Opportunity(args[0] + i, "Listing"));
            }
        }
    }
}
