package internbridge.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * One day in the Ethiopian calendar, for example 30 Tahsas 2019.
 *
 * The year has 12 months with 30 days each, and then Pagume with 5 days, or
 * 6 in every fourth year. It begins on 11 September, or on 12 September if the
 * Ethiopian year can be divided by 4. So converting means: count the days
 * since New Year, and add them to that day.
 *
 * Only a date with the NAME of a month is read. "20/04/2019" could belong to
 * either calendar, so this class never touches it.
 */
public class EthiopianDate {
    private static final int FIRST_YEAR = 1900;   // the rule for 11 September
    private static final int LAST_YEAR = 2091;    // is right only in this time

    /** One line for each month, with the usual ways to write it. */
    private static final String[][] MONTHS = {
        {"meskerem", "meskeram", "maskaram", "መስከረም"},
        {"tikimt", "tikemt", "tekemt", "tekimt", "tiqimt", "teqemt", "tikmt", "ጥቅምት"},
        {"hidar", "hedar", "ህዳር", "ኅዳር", "ሕዳር", "ኀዳር"},
        {"tahsas", "tahisas", "tahesas", "tahissas", "tahsass",
            "ታህሳስ", "ታኅሣሥ", "ታኅሳስ", "ታህሣሥ", "ታሕሳስ", "ታሕሣሥ", "ታህሳሥ"},
        {"tir", "ter", "ጥር"},
        {"yekatit", "yakatit", "የካቲት"},
        {"megabit", "magabit", "መጋቢት"},
        {"miyazya", "miyazia", "miazia", "miazya", "miyaziya", "ሚያዝያ", "ሚያዚያ"},
        {"ginbot", "genbot", "ግንቦት"},
        {"sene", "senie", "ሰኔ", "ሠኔ"},
        {"hamle", "hamlie", "ሐምሌ", "ሀምሌ", "ኃምሌ", "ሃምሌ", "ኀምሌ"},
        {"nehase", "nehasse", "nehasie", "nehassie", "nehasa", "nahase",
            "ነሐሴ", "ነሀሴ", "ነኃሴ", "ነሃሴ", "ነሓሴ"},
        {"pagume", "pagumen", "pagumie", "pagumiene", "paguemen", "pagme",
            "ጳጉሜ", "ጳጉሜን", "ጷጉሜ", "ጷጉሜን", "ጳጒሜን"}};

    private final int year;
    private final int month;   // 1 is Meskerem, 13 is Pagume
    private final int day;

    public EthiopianDate(int year, int month, int day) {
        if (!exists(year, month, day)) {
            throw new IllegalArgumentException("There is no such day: " + day + "/" + month
                    + "/" + year + " in the Ethiopian calendar.");
        }
        this.year = year;
        this.month = month;
        this.day = day;
    }

    private static boolean exists(int year, int month, int day) {
        int daysInMonth = 30;
        if (month == 13) {
            daysInMonth = (year % 4 == 3) ? 6 : 5;
        }
        return year >= FIRST_YEAR && year <= LAST_YEAR && month >= 1 && month <= 13
                && day >= 1 && day <= daysInMonth;
    }

    /** The same day in the calendar that Java and most other countries use. */
    public LocalDate toLocalDate() {
        LocalDate newYear = LocalDate.of(year + 7, 9, year % 4 == 0 ? 12 : 11);
        int daysSinceNewYear = (month - 1) * 30 + (day - 1);
        return newYear.plusDays(daysSinceNewYear);
    }

    /**
     * The other direction: the Ethiopian day for a day of our calendar. It
     * is only counting, so nothing is guessed. Null outside the years that
     * this class knows.
     */
    public static EthiopianDate of(LocalDate date) {
        int year = date.getYear() - 7;
        if (year < FIRST_YEAR || year > LAST_YEAR) {
            return null;
        }
        LocalDate newYear = new EthiopianDate(year, 1, 1).toLocalDate();
        if (date.isBefore(newYear)) {
            year--;   // the Ethiopian New Year comes in September
            if (year < FIRST_YEAR) {
                return null;
            }
            newYear = new EthiopianDate(year, 1, 1).toLocalDate();
        }
        int days = (int) ChronoUnit.DAYS.between(newYear, date);
        return new EthiopianDate(year, days / 30 + 1, days % 30 + 1);
    }

    // ---------- Finding dates in a text ----------

    /** "Tahsas 30, 2019", "30 Tahsas 2019" and "ታህሳስ 30 ቀን 2019", each day once. */
    public static List<LocalDate> findIn(String text) {
        String[] words = TextTool.simplify(text).replace(" ቀን ", " ").trim().split(" ");
        List<LocalDate> dates = new ArrayList<>();
        for (int i = 0; i + 2 < words.length; i++) {
            int month = monthByName(words[i]);
            int day = numberIn(words[i + 1]);
            if (month == 0) {
                month = monthByName(words[i + 1]);
                day = numberIn(words[i]);
            }
            int year = numberIn(words[i + 2]);
            if (exists(year, month, day)) {
                LocalDate date = new EthiopianDate(year, month, day).toLocalDate();
                if (!dates.contains(date)) {
                    dates.add(date);
                }
            }
        }
        return dates;
    }

    /** Is there a month name, even if the date is not complete? */
    public static boolean namesMonth(String text) {
        for (String word : TextTool.simplify(text).trim().split(" ")) {
            if (monthByName(word) > 0) {
                return true;
            }
        }
        return false;
    }

    /** 4 for "tahsas" and "ታህሳስ", and 0 for other words. */
    private static int monthByName(String word) {
        for (int i = 0; i < MONTHS.length; i++) {
            for (String name : MONTHS[i]) {
                if (name.equals(word)) {
                    return i + 1;
                }
            }
        }
        return 0;
    }

    /** 30 for "30" and "30th", and 0 for other words. */
    private static int numberIn(String word) {
        if (word.matches("[0-9]{1,4}(st|nd|rd|th)?")) {
            return Integer.parseInt(word.replaceAll("[a-z]", ""));
        }
        return 0;
    }

    @Override
    public String toString() {
        String name = MONTHS[month - 1][0];
        return day + " " + name.substring(0, 1).toUpperCase() + name.substring(1)
                + " " + year + " E.C.";
    }
}
