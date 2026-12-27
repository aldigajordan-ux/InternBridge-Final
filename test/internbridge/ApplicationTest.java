package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.exception.InvalidInputException;
import internbridge.model.Application;
import internbridge.model.ApplicationStatus;
import internbridge.model.SavedOpportunity;
import java.time.LocalDate;
import org.junit.Before;
import org.junit.Test;

public class ApplicationTest {
    private static final LocalDate DAY_1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate DAY_2 = LocalDate.of(2026, 12, 10);
    private Application application;

    @Before
    public void setUp() {
        application = new Application("student-1", "listing-1", DAY_1);
    }

    @Test
    public void statusMovesForwardAndTheDateIsUpdated() throws InvalidInputException {
        assertEquals(ApplicationStatus.APPLIED, application.getStatus());
        application.changeStatus(ApplicationStatus.INTERVIEW, DAY_2);
        assertEquals(ApplicationStatus.INTERVIEW, application.getStatus());
        assertEquals(DAY_1, application.getAppliedOn());
        assertEquals(DAY_2, application.getUpdatedOn());
    }

    @Test
    public void aRejectedApplicationCannotReturnToInterview() throws InvalidInputException {
        application.changeStatus(ApplicationStatus.REJECTED, DAY_2);
        try {
            application.changeStatus(ApplicationStatus.INTERVIEW, DAY_2);
            fail("The change should have been refused.");
        } catch (InvalidInputException e) {
            assertEquals(ApplicationStatus.REJECTED, application.getStatus());
        }
    }

    @Test
    public void everyFinalStatusIsReallyFinal() {
        for (ApplicationStatus next : ApplicationStatus.values()) {
            assertFalse(ApplicationStatus.ACCEPTED.canChangeTo(next));
            assertFalse(ApplicationStatus.REJECTED.canChangeTo(next));
            assertFalse(ApplicationStatus.WITHDRAWN.canChangeTo(next));
        }
    }

    @Test
    public void anOpenApplicationCanBeWithdrawn() {
        assertTrue(ApplicationStatus.APPLIED.canChangeTo(ApplicationStatus.WITHDRAWN));
        assertTrue(ApplicationStatus.INTERVIEW.canChangeTo(ApplicationStatus.WITHDRAWN));
    }

    @Test
    public void savingTwiceGivesTheSameId() {
        SavedOpportunity first = new SavedOpportunity("student-1", "listing-1", DAY_1);
        SavedOpportunity second = new SavedOpportunity("student-1", "listing-1", DAY_2);
        assertEquals(first.getId(), second.getId());
    }

    /** The window offers exactly the steps that the rule above allows. */
    @Test
    public void theNextStatusesFollowTheSameRule() {
        for (ApplicationStatus now : ApplicationStatus.values()) {
            for (ApplicationStatus each : ApplicationStatus.values()) {
                assertEquals(now.canChangeTo(each), now.findNext().contains(each));
            }
        }
        assertTrue(ApplicationStatus.WITHDRAWN.findNext().isEmpty());
        assertEquals(5, ApplicationStatus.APPLIED.findNext().size());
    }
}
