package internbridge.gui;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;

/**
 * Slow work that must not freeze the window.
 *
 * Swing has one worker, called the event thread. It draws the window and
 * answers every click. If it also had to check a password, which takes a
 * moment, the window would stand still. SwingWorker lends us a second
 * worker: work() runs there, and afterwards the event thread continues with
 * succeeded() or failed().
 *
 * The rule: work() never touches the window. succeeded() and failed() may.
 * T is the kind of result, for example a User.
 */
public abstract class BackgroundTask<T> extends SwingWorker<T, Void> {

    /** The slow part. It may throw the same exceptions as our services. */
    protected abstract T work() throws InvalidInputException, DataStorageException;

    protected abstract void succeeded(T result);

    protected abstract void failed(String message);

    /** Called by SwingWorker, in the second worker. */
    @Override
    protected final T doInBackground() throws Exception {
        return work();
    }

    /** Called by SwingWorker when work() is over, in the event thread. */
    @Override
    protected final void done() {
        T result;
        try {
            result = get();
        } catch (ExecutionException e) {
            failed(explain(e.getCause()));   // the cause is what work() threw
            return;
        } catch (InterruptedException e) {
            failed("The work was stopped. Please try again.");
            return;
        }
        succeeded(result);
    }

    private static String explain(Throwable problem) {
        if (problem instanceof InvalidInputException) {
            return problem.getMessage();
        }
        if (problem instanceof DataStorageException) {
            return "Storage problem: " + problem.getMessage();
        }
        problem.printStackTrace();   // a mistake in our program, for us to read
        return "Something unexpected happened, and nothing more was done. "
                + "The black window shows the details.";
    }
}
