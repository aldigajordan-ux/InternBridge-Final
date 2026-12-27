package internbridge.app;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Says whether this folder may collect from Telegram. Two folders must never
 * use the same bots, because Telegram gives each post only once. A lock on
 * the disk cannot help here: each folder has its own lock.
 *
 * The answer stands in telegram-collector.txt, next to telegram-channels.txt.
 * Only the word "on" switches it on. Everything else means off, also when the
 * file is missing, damaged or says two things.
 */
public class TelegramSwitch {
    public static final String FILE = "telegram-collector.txt";
    public static final String REASON = "Telegram is switched off in this folder, because "
            + "Stage 9 collects from it.";

    private TelegramSwitch() {
        // Only a static method.
    }

    public static boolean isOn(Path channelFile) {
        String answer = "";
        try {
            for (String line : Files.readAllLines(channelFile.resolveSibling(FILE),
                    StandardCharsets.UTF_8)) {
                String word = line.replace("\uFEFF", "").trim();
                if (!word.startsWith("#")) {
                    answer += word;
                }
            }
        } catch (IOException e) {
            return false;
        }
        return answer.equalsIgnoreCase("on");
    }
}
