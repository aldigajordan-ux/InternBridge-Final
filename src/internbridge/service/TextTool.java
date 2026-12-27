package internbridge.service;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Small helpers for text: comparing words, and finding links and dates.
 * Searching, extracting, classifying and finding duplicates need them, so
 * they are written once.
 *
 * All methods are static, because there is nothing to remember between calls.
 */
public class TextTool {
    private static final String[] SOCIAL_SITES = {"t.me/", "telegram.me/", "facebook.com/",
        "instagram.com/", "youtube.com/", "tiktok.com/", "twitter.com/", "x.com/",
        "linkedin.com/company/"};
    private static final String[] MONTHS = {"january", "february", "march", "april", "may",
        "june", "july", "august", "september", "october", "november", "december"};

    private TextTool() {
        // nobody needs an object of this class
    }

    /**
     * Prepares text for comparing: small letters, and one space instead of
     * punctuation. "On-site (Addis)" becomes " on site addis ". Missing text
     * becomes one space, so the other methods never meet null.
     * + and # are kept because of C++ and C#.
     */
    public static String simplify(String text) {
        if (text == null) {
            return " ";
        }
        String small = text.toLowerCase(Locale.ROOT);
        return " " + small.replaceAll("[^\\p{L}\\p{M}\\p{N}+#]+", " ").trim() + " ";
    }

    /** Does the simplified text hold at least one of these whole words? */
    public static boolean containsAny(String simplified, String[] words) {
        for (String word : words) {
            if (simplified.contains(" " + word + " ")) {
                return true;
            }
        }
        return false;
    }

    // ---------- Links and email addresses ----------

    /** All different web links, except channels and social media pages. */
    public static List<String> linksIn(String text) {
        List<String> links = new ArrayList<>();
        if (text == null) {
            return links;
        }
        for (String word : text.split("[\\s;<>]+")) {
            int start = word.toLowerCase(Locale.ROOT).indexOf("http");
            if (start == -1 || !word.contains("://")) {
                continue;
            }
            String link = withoutEndSigns(word.substring(start));
            if (!isSocial(link) && !links.contains(link)) {
                links.add(link);
            }
        }
        return links;
    }

    private static boolean isSocial(String link) {
        String rest = link.toLowerCase(Locale.ROOT);
        rest = rest.substring(rest.indexOf("://") + 3);
        if (rest.startsWith("www.")) {
            rest = rest.substring(4);
        }
        for (String site : SOCIAL_SITES) {
            if (rest.startsWith(site)) {
                return true;
            }
        }
        return false;
    }

    public static String emailIn(String text) {
        if (text == null) {
            return null;
        }
        for (String word : text.split("[\\s,;:<>()]+")) {
            int at = word.indexOf('@');
            if (at > 0 && word.indexOf('.', at) > at + 1) {
                return withoutEndSigns(word);
            }
        }
        return null;
    }

    private static String withoutEndSigns(String word) {
        int end = word.length();
        while (end > 0 && ".,)!?\"'*".indexOf(word.charAt(end - 1)) != -1) {
            end--;
        }
        return word.substring(0, end);
    }

    // ---------- Dates ----------

    /** Looks at every three words in a row and asks: is this a date? */
    public static List<LocalDate> datesIn(String text) {
        for (String link : linksIn(text)) {
            text = text.replace(link, " ");   // links may hold numbers too
        }
        String[] words = simplify(text).trim().split(" ");
        List<LocalDate> dates = new ArrayList<>();
        for (int i = 0; i + 2 < words.length; i++) {
            LocalDate date = toDate(words[i], words[i + 1], words[i + 2]);
            if (date != null && !dates.contains(date)) {
                dates.add(date);
            }
        }
        return dates;
    }

    /** Understands 2026-12-28, December 28 2026, 28 Dec 2026, 28/12/2026. */
    private static LocalDate toDate(String first, String second, String third) {
        if (isYear(first)) {
            return makeDate(first, monthNumber(second), dayNumber(third));
        }
        if (!isYear(third)) {
            return null;
        }
        if (monthByName(first) > 0) {
            return makeDate(third, monthByName(first), dayNumber(second));
        }
        if (monthByName(second) > 0) {
            return makeDate(third, monthByName(second), dayNumber(first));
        }
        int one = dayNumber(first);
        int two = dayNumber(second);
        if (one > 12) {
            return makeDate(third, two, one);
        }
        if (two > 12) {
            return makeDate(third, one, two);
        }
        // 05/06/2027 is 5 June for some people and 6 May for others.
        return (one == two) ? makeDate(third, one, two) : null;
    }

    private static LocalDate makeDate(String year, int month, int day) {
        try {
            return LocalDate.of(Integer.parseInt(year), month, day);
        } catch (DateTimeException e) {
            return null;   // for example 30 February
        }
    }

    private static boolean isYear(String word) {
        return word.matches("[12][0-9]{3}");
    }

    private static int monthNumber(String word) {
        return (monthByName(word) > 0) ? monthByName(word) : dayNumber(word);
    }

    /** 12 for "dec" and "december", and 0 for other words. */
    private static int monthByName(String word) {
        for (int i = 0; i < MONTHS.length; i++) {
            if (word.length() >= 3 && MONTHS[i].startsWith(word)) {
                return i + 1;
            }
        }
        return 0;
    }

    /** 31 for "31" and "31st", and 0 for other words. */
    private static int dayNumber(String word) {
        if (word.matches("[0-9]{1,2}(st|nd|rd|th)?")) {
            return Integer.parseInt(word.replaceAll("[a-z]", ""));
        }
        return 0;
    }
}
