package internbridge.app;

import internbridge.model.SourceState;
import java.time.LocalDateTime;

/** One source for the administrator: can it be used here, and did it work? */
public class SourceRecord {
    /** Can "Collect now" use it in this folder? */
    public enum Setup { READY, NOT_SET_UP, SWITCHED_OFF }

    private final String name;
    private final Setup kind;
    private final String setup;
    private final SourceState state;   // null when it was never tried

    SourceRecord(String name, Setup kind, String setup, SourceState state) {
        this.name = name;
        this.kind = kind;
        this.setup = setup;
        this.state = state;
    }

    public String getName() {
        return name;
    }

    /** The settings are there. That does not mean that the source answers. */
    public boolean isReady() {
        return kind == Setup.READY;
    }

    public boolean isSwitchedOff() {
        return kind == Setup.SWITCHED_OFF;
    }

    public String getSetup() {
        return setup;
    }

    public SourceState getState() {
        return state;
    }

    /** Only a real collection can say OK. See SourceState. */
    public String getCondition(LocalDateTime now) {
        return (state == null) ? "NEVER COLLECTED" : state.describeCondition(now);
    }

    /** The first word is enough for a sign: OK, LATE, PROBLEM ... */
    public String getShortCondition(LocalDateTime now) {
        String condition = getCondition(now);
        int colon = condition.indexOf(':');
        return (colon == -1) ? condition : condition.substring(0, colon);
    }
}
