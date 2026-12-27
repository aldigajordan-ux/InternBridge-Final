package internbridge.gui;

import internbridge.model.Student;

/**
 * One change of a student's records, for example "remove" or "ready".
 *
 * A subclass writes only work(): it calls the service and returns the
 * message for the student. What happens afterwards is the same for all.
 */
abstract class ChangeTask extends BackgroundTask<String> {
    protected final Student student;
    private final RecordsScreen screen;

    protected ChangeTask(RecordsScreen screen) {
        this.screen = screen;
        this.student = screen.student();
    }

    @Override
    protected void succeeded(String message) {
        screen.changeIsOver(student, message, true);
    }

    @Override
    protected void failed(String problem) {
        screen.changeIsOver(student, problem, false);
    }
}
