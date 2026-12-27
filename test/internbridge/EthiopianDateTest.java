package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.model.Opportunity;
import internbridge.model.RawAnnouncement;
import internbridge.service.EthiopianDate;
import internbridge.service.OpportunityExtractor;
import internbridge.service.OpportunityValidator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.Test;

/** The Ethiopian calendar, compared with days that others have calculated. */
public class EthiopianDateTest {
    private static final LocalDate JANUARY_8 = LocalDate.of(2027, 1, 8);
    private RawAnnouncement raw;

    private LocalDate convert(int year, int month, int day) {
        return new EthiopianDate(year, month, day).toLocalDate();
    }

    private Opportunity read(String deadline) {
        raw = new RawAnnouncement("Test", "1", "Position: Intern\nDeadline: " + deadline,
                LocalDate.of(2026, 12, 20));
        return new OpportunityExtractor().extract(raw).get(0);
    }

    // ---------- The calendar ----------

    @Test
    public void knownDaysAreRight() {
        assertEquals("the Ethiopian year 2000", LocalDate.of(2007, 9, 12), convert(2000, 1, 1));
        assertEquals(LocalDate.of(2026, 9, 11), convert(2019, 1, 1));
        assertEquals("Genna", LocalDate.of(2027, 1, 7), convert(2019, 4, 29));
        assertEquals("Timket", LocalDate.of(2027, 1, 19), convert(2019, 5, 11));
        assertEquals("Adwa", LocalDate.of(2027, 3, 2), convert(2019, 6, 23));
    }

    /** 21 years from another program. See the first lines of the file. */
    @Test
    public void itAgreesWithAnIndependentCalendar() throws Exception {
        int days = 0;
        for (String line : Files.readAllLines(Path.of("test", "ethiopian-days.txt"))) {
            if (!line.startsWith("#")) {
                String[] parts = line.split(" ");
                assertEquals(line, LocalDate.parse(parts[3]), convert(Integer.parseInt(parts[0]),
                        Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
                days++;
            }
        }
        assertEquals(315, days);
    }

    @Test
    public void eachDayIsFollowedByTheNextOne() {
        LocalDate expected = convert(2015, 1, 1);
        for (int year = 2015; year <= 2024; year++) {
            for (int month = 1; month <= 13; month++) {
                int days = (month < 13) ? 30 : (year % 4 == 3 ? 6 : 5);
                for (int day = 1; day <= days; day++) {
                    assertEquals(expected, convert(year, month, day));
                    expected = expected.plusDays(1);
                }
            }
        }
    }

    @Test
    public void daysThatDoNotExistAreRefused() {
        int[][] wrong = {{2019, 4, 31}, {2019, 4, 0}, {2019, 13, 7}, {2018, 13, 6},
            {2019, 14, 1}, {2019, 0, 1}, {1800, 1, 1}, {2100, 1, 1}};
        for (int[] each : wrong) {
            try {
                convert(each[0], each[1], each[2]);
                fail(each[0] + " " + each[1] + " " + each[2]);
            } catch (IllegalArgumentException e) {
                assertTrue(e.getMessage().contains("no such day"));
            }
        }
        assertEquals("30 Tahsas 2019 E.C.", new EthiopianDate(2019, 4, 30).toString());
    }

    // ---------- Reading a text ----------

    @Test
    public void allMonthsAreKnownInBothScripts() {
        String[][] names = {{"Meskerem", "Maskaram", "መስከረም"}, {"Tikimt", "Tekemt", "ጥቅምት"},
            {"Hidar", "Hedar", "ህዳር", "ኅዳር"}, {"Tahsas", "Tahisas", "ታህሳስ", "ታኅሣሥ"},
            {"Tir", "Ter", "ጥር"}, {"Yekatit", "Yakatit", "የካቲት"},
            {"Megabit", "Magabit", "መጋቢት"}, {"Miyazya", "Miazia", "ሚያዝያ", "ሚያዚያ"},
            {"Ginbot", "Genbot", "ግንቦት"}, {"Sene", "ሰኔ"}, {"Hamle", "ሐምሌ", "ሀምሌ"},
            {"Nehase", "Nehasse", "ነሐሴ", "ነሀሴ"}, {"Pagume", "Pagumen", "ጳጉሜ", "ጳጉሜን"}};
        assertEquals(13, names.length);
        for (int i = 0; i < names.length; i++) {
            for (String name : names[i]) {
                List<LocalDate> expected = List.of(convert(2019, i + 1, 5));
                assertEquals(name, expected, EthiopianDate.findIn(name + " 5, 2019"));
                assertEquals(name, expected, EthiopianDate.findIn("5 " + name + " 2019 E.C."));
                assertEquals(name, expected, EthiopianDate.findIn("እስከ " + name + " 5 ቀን 2019 ዓ.ም"));
                assertTrue(EthiopianDate.namesMonth("in " + name));
            }
        }
        assertFalse(EthiopianDate.namesMonth("December or Tuesday"));
    }

    @Test
    public void clearDatesAreConvertedAndBothAreKept() {
        String[] clear = {"Tahsas 30, 2019 E.C", "30 Tahsas 2019", "Tahsas 30/2019",
            "ታህሳስ 30/2019", "ታኅሣሥ 30 ቀን 2019 ዓ.ም.", "Tahsas 30, 2019 E.C. (January 8, 2027)",
            "January 8, 2027 G.C. / Tahsas 30, 2019 E.C.", "Friday, Tahsas 30th 2019 at 5:00 PM"};
        for (String text : clear) {
            Opportunity o = read(text);
            assertEquals(text, JANUARY_8, o.getDeadline());
            assertEquals("the original words stay", text, o.getDeadlineAsWritten());
            assertFalse(text, o.isNeedsReview());
        }
    }

    @Test
    public void ambiguousDatesAreNotConverted() {
        String[] unclear = {
            "20/04/2019 E.C.",                          // only numbers
            "ታህሳስ 30", "Tahsas 2019",                   // something is missing
            "December 30, 2019 E.C.",                   // a month of the other calendar
            "Tahsas 31, 2019", "Pagume 7, 2019",        // no such day
            "Tahsas 30, 2019 E.C. (January 9, 2027)",   // the two disagree
            "Tahsas 20, 2019 or Tahsas 30, 2019",       // two days
            "Tahsas 30, 2019 G.C.",                     // the wrong calendar is named
            "Tahsas 30, 19"};
        for (String text : unclear) {
            Opportunity o = read(text);
            assertNull(text, o.getDeadline());
            assertTrue(text, o.isNeedsReview());
            assertEquals("but the student can read it", text, o.getDeadlineAsWritten());
            assertTrue(raw.getProblems().get(0).contains(text));
        }
    }

    /**
     * "Tahsas 30, 2026" would be the year 2034, and "30/04/2019" would be
     * long ago. The validator removes both, and the student sees the words.
     */
    @Test
    public void aYearOfTheOtherCalendarIsFoundByTheValidator() {
        String[][] mixed = {{"Tahsas 30, 2026", "too far away"},
            {"30/04/2019", "before the announcement"}};
        for (String[] each : mixed) {
            Opportunity o = read(each[0]);
            List<String> problems =
                    new OpportunityValidator().check(o, LocalDate.of(2026, 12, 20));
            assertNull(o.getDeadline());
            assertTrue(problems.toString(), problems.toString().contains(each[1]));
            assertEquals(each[0], o.getDeadlineAsWritten());
        }
    }

    @Test
    public void otherDatesWorkAsBefore() {
        Opportunity o = read("January 8, 2027");
        assertEquals(JANUARY_8, o.getDeadline());
        assertNull("nothing to explain", o.getDeadlineAsWritten());
        assertNull(read("Open until filled").getDeadlineAsWritten());
    }
}
