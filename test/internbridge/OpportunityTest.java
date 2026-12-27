package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import internbridge.model.Audience;
import internbridge.model.Opportunity;
import internbridge.model.OpportunityType;
import internbridge.model.SourceReference;
import internbridge.model.WorkArrangement;
import java.time.LocalDate;
import org.junit.Before;
import org.junit.Test;

public class OpportunityTest {
    private static final LocalDate DEADLINE = LocalDate.of(2026, 12, 28);
    private Opportunity listing;

    @Before
    public void setUp() {
        listing = new Opportunity("t1", "IT Intern");
    }

    @Test
    public void missingInformationIsNotInvented() {
        assertNull(listing.getOrganization());
        assertNull(listing.getDeadline());
        assertEquals(OpportunityType.OTHER, listing.getType());
        assertEquals(WorkArrangement.NOT_STATED, listing.getArrangement());
        assertEquals(Audience.NOT_STATED, listing.getAudience());
    }

    @Test
    public void blankTextMeansNotStated() {
        listing.setCity("   ");
        assertNull(listing.getCity());
    }

    @Test
    public void isOpenOnTheDeadlineDayAndExpiredTheDayAfter() {
        listing.setDeadline(DEADLINE);
        assertFalse(listing.isExpired(DEADLINE.minusDays(1)));
        assertFalse(listing.isExpired(DEADLINE));
        assertTrue(listing.isExpired(DEADLINE.plusDays(1)));
    }

    @Test
    public void withoutADeadlineItNeverExpires() {
        assertFalse(listing.isExpired(LocalDate.of(2099, 1, 1)));
    }

    @Test
    public void theSameSourceIsAddedOnlyOnce() {
        LocalDate day = LocalDate.of(2026, 12, 22);
        listing.addSource(new SourceReference("Channel A", "https://example.com/1", day));
        listing.addSource(new SourceReference("channel a", "https://example.com/1", day));
        listing.addSource(new SourceReference("Channel B", "https://example.com/2", day));
        assertEquals(2, listing.getSources().size());
    }

    @Test
    public void changingTheReturnedListDoesNotChangeTheOpportunity() {
        listing.addRequiredSkill("Java");
        listing.getRequiredSkills().clear();
        assertEquals(1, listing.getRequiredSkills().size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void aTitleIsRequired() {
        new Opportunity("t2", " ");
    }
}
