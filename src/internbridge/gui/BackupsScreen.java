package internbridge.gui;

import internbridge.app.AppServices;
import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.User;
import internbridge.storage.BackupReport;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.time.LocalDateTime;
import java.util.List;
import javax.swing.Box;
import javax.swing.JPanel;

/**
 * The backups of stage 9. This page only shows them and asks. Copying,
 * comparing and restoring are done by BackupService, as in the console.
 */
public class BackupsScreen extends ListScreen<BackupReport> {
    private static final int LIST_WIDTH = 330;
    private static final int WIDTH = 380;
    private static final String WORD = "RESTORE";

    private final StyledButton make =
            new StyledButton("Make a backup now", StyledButton.Style.MAIN);
    private final StyledButton check =
            new StyledButton("Check them again", StyledButton.Style.PLAIN);
    private final JPanel missingArea = Theme.column();
    private final FormField typed = new FormField("Type " + WORD + " to continue", "", false,
            300);
    private List<String> missing;      // files that are gone from the data
    private BackupReport present;      // the data that is in use now
    private BackupReport chosen;
    private String work;               // what is running now, or null
    private StyledButton restore;
    private StyledButton yes;
    private StyledButton cancel;

    public BackupsScreen(AppServices services, Navigator navigator) {
        super(services, navigator, "Backups", "One is made on every day that you use "
                + "InternBridge, before anything is changed. The newest seven complete ones "
                + "are kept.", LIST_WIDTH, 0);
        JPanel line = Theme.column();
        JPanel buttons = new JPanel(new BorderLayout(12, 0));
        buttons.setOpaque(false);
        buttons.setAlignmentX(LEFT_ALIGNMENT);
        buttons.add(make, BorderLayout.WEST);
        JPanel second = new JPanel(new BorderLayout());
        second.setOpaque(false);
        second.add(check, BorderLayout.WEST);
        buttons.add(second, BorderLayout.CENTER);
        line.add(missingArea);
        line.add(buttons);
        line.add(Box.createVerticalStrut(8));
        extra.add(line);
        make.addActionListener(this);
        check.addActionListener(this);
        typed.addEnterListener(this);
    }

    @Override
    protected List<BackupReport> readItems(User person)
            throws InvalidInputException, DataStorageException {
        missing = services.getAdminBackup().findMissingFiles(person);
        present = services.getAdminBackup().inspectData(person);
        return services.getAdminBackup().findBackups(person);
    }

    @Override
    protected String idOf(BackupReport item) {
        return item.getName();
    }

    @Override
    protected String problemStart() {
        return "The backups cannot be shown. ";
    }

    @Override
    protected void forgetTyping() {
        asking = false;
        typed.reset();
    }

    @Override
    public void clear() {
        super.clear();
        chosen = null;
        missing = null;
        present = null;
        missingArea.removeAll();
    }

    @Override
    public String getRunningWork() {
        return work;
    }

    @Override
    public void refresh() {
        super.refresh();
        if (work != null) {
            showWork();
        }
    }

    private void showWork() {
        showMessage("Please wait. " + work, true);
    }

    // ---------- Drawing ----------

    /** "Backup" and the time, or what somebody called the folder. */
    private static String titleOf(BackupReport report) {
        return (report.getMadeOn() == null) ? report.getName()
                : AdminParts.timeOf(report.getMadeOn());
    }

    @Override
    protected void fillList(JPanel list, List<BackupReport> items) {
        missingArea.removeAll();
        if (!missing.isEmpty()) {
            missingArea.add(Theme.banner(String.join(", ", missing) + " is in your last backup, "
                    + "but not in the data folder.", Theme.PALE_RED, Theme.RED, 600));
            missingArea.add(Box.createVerticalStrut(10));
        }
        if (items.isEmpty()) {
            JPanel card = Theme.card("There is no backup yet");
            card.add(Theme.paragraph("Press \"Make a backup now\".", 15, false, Theme.GREY,
                    240));
            list.add(card);
        }
        for (BackupReport each : items) {
            ChoiceCard card = new ChoiceCard(titleOf(each), each.getName(), isChosen(each),
                    this);
            card.addLine(each.isBeforeRestore() ? "Kept before a restore" : "Backup",
                    Theme.GREY);
            card.addSigns(each.isUsable()
                    ? Theme.sign("Complete", Theme.PALE_GREEN, Theme.GREEN_HOVER)
                    : Theme.sign("Cannot be used", Theme.PALE_RED, Theme.RED));
            list.add(card);
            list.add(Box.createVerticalStrut(10));
        }
    }

    @Override
    protected void fillSide(JPanel side, BackupReport report) {
        chosen = report;
        restore = null;
        yes = null;
        cancel = null;
        side.add(Theme.paragraph(titleOf(report), 20, true, Theme.INK, WIDTH + 40));
        side.add(Box.createVerticalStrut(10));
        side.add(checkCard(report));
        side.add(Box.createVerticalStrut(14));
        side.add(asking && report.isUsable() ? questionCard() : restoreCard(report));
    }

    private JPanel checkCard(BackupReport report) {
        JPanel card = Theme.card("Is it valid?");
        card.add(Theme.paragraph(report.isUsable()
                ? "Yes. Every file is there, and none was changed since the backup."
                : report.getFiles().isEmpty()
                ? "No. It stopped in the middle, so it has no list of its files."
                : "No. At least one file is not as it was.", 15, true,
                report.isUsable() ? Theme.GREEN_HOVER : Theme.RED, WIDTH));
        card.add(Box.createVerticalStrut(6));
        for (BackupReport.FileLine each : report.getFiles()) {
            BackupReport.FileLine now = findPresent(each.getName());
            card.add(Theme.fact(each.getName().replace(".json", ""),
                    (each.getProblem() == null ? recordsOf(each) + ", fine"
                            : "PROBLEM: " + each.getProblem()) + ". Now: "
                            + (now == null ? "missing" : recordsOf(now)), WIDTH - 170));
        }
        for (BackupReport.FileLine each : present.getFiles()) {
            if (!report.getFiles().isEmpty() && !isIn(report, each.getName())) {
                card.add(Theme.fact(each.getName().replace(".json", ""),
                        "Not in this backup. Now: " + recordsOf(each), WIDTH - 170));
            }
        }
        card.add(Box.createVerticalStrut(6));
        card.add(Theme.paragraph("Folder: backups/" + report.getName(), 14, false, Theme.GREY,
                WIDTH));
        return card;
    }

    private static String recordsOf(BackupReport.FileLine line) {
        if (line.getRecords() < 0) {
            return "damaged";
        }
        return line.getRecords() + (line.getRecords() == 1 ? " record" : " records");
    }

    private BackupReport.FileLine findPresent(String name) {
        for (BackupReport.FileLine each : present.getFiles()) {
            if (each.getName().equals(name)) {
                return each;
            }
        }
        return null;
    }

    private static boolean isIn(BackupReport report, String name) {
        for (BackupReport.FileLine each : report.getFiles()) {
            if (each.getName().equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** For example "742 listings and 2 students". */
    private static String contentOf(BackupReport report) {
        String text = "";
        for (BackupReport.FileLine each : report.getFiles()) {
            if (each.getName().equals("opportunities.json")) {
                text = each.getRecords() + " listing(s)" + text;
            } else if (each.getName().equals("students.json")) {
                text += ", " + each.getRecords() + " student account(s)";
            }
        }
        return text.replaceFirst("^, ", "");
    }

    private JPanel restoreCard(BackupReport report) {
        JPanel card = Theme.card("Restore it");
        if (!report.isUsable()) {
            card.add(Theme.paragraph("This backup cannot be restored. It stays in its folder.",
                    15, false, Theme.GREY, WIDTH));
            return card;
        }
        addExplanation(card);
        restore = new StyledButton("Restore this backup ...", StyledButton.Style.PLAIN);
        restore.addActionListener(this);
        card.add(restore);
        return card;
    }

    private void addExplanation(JPanel card) {
        card.add(Theme.paragraph("All data goes back to this time, for everybody. What came "
                + "later is then missing: new accounts, passwords, saved listings, applications, "
                + "decisions and collected posts.", 15, false, Theme.INK, WIDTH));
        card.add(Box.createVerticalStrut(8));
        card.add(Theme.paragraph("1. The backup is checked again.\n2. The data of now is copied "
                + "into another folder, so it is not lost.\n3. Only then are the files replaced "
                + "and compared.\n4. Everybody is logged out.", 15, false, Theme.INK, WIDTH));
        card.add(Box.createVerticalStrut(8));
        card.add(Theme.paragraph("Please close all other windows of InternBridge first.", 15,
                true, Theme.INK, WIDTH));
        card.add(Box.createVerticalStrut(12));
    }

    private JPanel questionCard() {
        JPanel card = Theme.card("Restore it");
        addExplanation(card);
        card.add(typed);
        card.add(Box.createVerticalStrut(12));
        yes = new StyledButton(work == null ? "Restore now" : "Please wait",
                StyledButton.Style.MAIN);
        yes.addActionListener(this);
        card.add(yes);
        cancel = new StyledButton("Cancel", StyledButton.Style.LINK);
        cancel.addActionListener(this);
        card.add(cancel);
        return card;
    }

    // ---------- What it does ----------

    @Override
    public void actionPerformed(ActionEvent e) {
        Object pressed = e.getSource();
        if (work != null) {
            return;   // one after the other
        }
        if (pressed == make) {
            work = "A backup is being made.";
            make.setText("Please wait");
            showWork();
            new MakeTask().execute();
        } else if (pressed == check) {
            load("Every file of every backup was compared again.");
        } else if (pressed == restore) {
            asking = true;
            typed.reset();   // the word must be typed for each restore
            focusNext("Type " + WORD + " to continue");
            draw();
            typed.startTyping();   // also after a very fast click
        } else if (pressed == cancel) {
            forgetTyping();
            draw();
        } else {   // "Restore now", or Enter in the box
            startRestore();
        }
    }

    private void startRestore() {
        if (!typed.getText().trim().equals(WORD)) {
            typed.showError("Please type " + WORD + " in capital letters. Nothing was changed.");
            typed.startTyping();
            FocusFinder.show(typed, 0);
            return;
        }
        if (navigator.confirm("Replace all data with the backup from\n" + titleOf(chosen)
                + "?\n\nThe data of now is kept in the folder backups.", "Restore")) {
            work = "A restore is running. If you close the window now, InternBridge must "
                    + "finish it at the next start.";
            yes.setText("Please wait");
            showWork();
            new RestoreTask(chosen).execute();
        }
    }

    private class MakeTask extends BackgroundTask<String> {
        private final User person = navigator.getUser();

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            return services.getAdminBackup().makeBackup(person, LocalDateTime.now());
        }

        @Override
        protected void succeeded(String name) {
            finish();
            if (person == navigator.getUser()) {
                load(name == null ? "There is no data yet, so there is nothing to keep."
                        : "The backup is complete. Every copy was compared.");
            }
        }

        @Override
        protected void failed(String problem) {
            finish();
            if (person == navigator.getUser()) {
                showMessage(problem, false);
            }
        }

        private void finish() {
            work = null;
            make.setText("Make a backup now");
        }
    }

    private class RestoreTask extends BackgroundTask<String> {
        private final User person = navigator.getUser();
        private final BackupReport wanted;

        RestoreTask(BackupReport wanted) {
            this.wanted = wanted;
        }

        @Override
        protected String work() throws InvalidInputException, DataStorageException {
            return services.getAdminBackup().restore(person, wanted.getName(),
                    LocalDateTime.now());
        }

        /** Whoever is logged in now: this account may not exist any more. */
        @Override
        protected void succeeded(String aside) {
            work = null;
            navigator.startAgain("The backup is restored, and every file was checked. It is "
                    + "from " + titleOf(wanted) + ": " + contentOf(wanted) + "."
                    + (aside == null ? "" : " The data from before is in backups/" + aside
                    + ".") + " Please log in again.");
        }

        @Override
        protected void failed(String problem) {
            work = null;
            if (services.getAdminBackup().isRestoreUnfinished()) {
                // The data cannot be used now, so nobody stays logged in.
                navigator.startAgain("The restore stopped in the middle. No backup was "
                        + "changed, and the data from before is in the folder backups. Please "
                        + "close InternBridge and start it again. It finishes the restore "
                        + "first.\n" + problem);
            } else if (person == navigator.getUser()) {
                forgetTyping();
                showMessage(problem, false);
                load(null);   // perhaps this backup is not valid any more
            }
        }
    }
}
