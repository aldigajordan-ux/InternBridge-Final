package internbridge.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Looks for announcements that ask a student to pay.
 *
 * An honest employer normally does not ask for money. But "there is no
 * registration fee" is good news and "the salary is 9000 birr" is normal. So
 * one word is never enough: we look at one sentence at a time, take the
 * harmless parts out, and need a fee or paying AND something certain, such
 * as an amount. The program only asks a person to look. It never decides
 * that somebody is dishonest.
 *
 * In all patterns, the text is simplified first: small letters, one space
 * between words, and one space at both ends. See TextTool.simplify.
 */
public class SuspicionDetector {
    private static final int LONGEST_QUOTE = 150;

    private static final String KIND = "(any|a|hidden|upfront|extra|additional|registration|"
            + "application|processing|training|service|agency|recruitment|exam|interview|or|and)";
    /** "no registration fee", "without any payment", "free of charge" ... */
    private static final String[] HARMLESS = {
        " (no|without|zero) (" + KIND + " ){0,4}(fees?|payments?|charges?|deposit|cost)(?= )",
        " (fees?|payments?|charges?|deposit) (is |are )?(none|free|nil|0|n a|waived|not) ",
        " free of charge ", " free registration ", " tuition fees? ", " pay attention "};

    /** The whole sentence is a warning, or somebody else pays. */
    private static final String[] WARNINGS = {"never", "do not pay", "don t pay", "do not send",
        "don t send", "not charge", "not ask", "not request", "not require", "not required to pay",
        "not need to pay", "beware", "nobody should pay"};
    private static final String[] PAID_BY_OTHERS = {"covers", "covered", "cover", "waived",
        "reimbursed", "reimburse", "included"};
    private static final String[] MONEY_FOR_YOU = {"salary", "stipend", "allowance", "wage",
        "month", "monthly", "hour", "hourly", "day", "daily", "week", "weekly", "year", "annual",
        "we pay", "we will pay", "will pay", "pays", "be paid", "you will receive", "you get",
        "earn", "gross", "net", "pay rate", "pay range", "ደመወዝ"};

    private static final String[] FEES = {"registration fee", "registration fees",
        "application fee", "application fees", "processing fee", "training fee", "service fee",
        "exam fee", "interview fee", "membership fee", "agency fee", "visa fee",
        "administration fee", "registration payment", "registration cost",
        "training cost", "training costs", "security deposit", "refundable deposit",
        "refundable fee", "የምዝገባ ክፍያ", "የመመዝገቢያ ክፍያ", "የአገልግሎት ክፍያ"};
    private static final String[] MUST_PAY = {"must pay", "have to pay", "has to pay",
        "required to pay", "need to pay", "needs to pay", "should pay", "please pay", "you pay",
        "fee is required", "fee required", "by paying", "after paying", "ይክፈሉ", "በመክፈል",
        "መክፈል"};
    private static final String[] SEND = {"send", "transfer", "deposit", "pay",
        "payment", "fee", "cost", "ይላኩ"};
    private static final String[] SEND_MONEY = {"send money", "send the money",
        "transfer the money", "transfer money"};
    private static final String[] PAY_CHANNELS = {"telebirr", "tele birr", "cbe", "cbe birr",
        "mpesa", "m pesa", "bank account", "account number", "our account", "ቴሌብር", "በቴሌብር"};
    private static final String[] PURPOSES = {"to apply", "to register", "for registration",
        "to secure", "to reserve", "to confirm", "before the interview", "before interview",
        "in advance", "for processing", "for the form"};

    private static final String MONEY = "(birr|br|etb|usd|dollars?|eur|euros?|ብር)";
    private static final String AMOUNT =
            ".* ([0-9]+ ?" + MONEY + "|" + MONEY + " ?[0-9]+) .*";
    private static final String FEE_WITH_NUMBER =
            ".* (fees?|deposit|payment|cost|ክፍያ) (of |is |only |= )?[0-9]{2,} .*";
    private static final String REGISTRATION_PRICE =
            ".* registration (is |costs |price )?[0-9]+ ?" + MONEY + " .*";
    private static final String PAY_AT_START =
            " ((please|kindly|just|only|first|then|simply|also|and|now) )*pay .*";

    /** The first sentence that really asks for money, or null. */
    public String findDemand(String text) {
        for (String sentence : sentencesOf(text)) {
            if (isDemand(sentence)) {
                return quote(sentence);
            }
        }
        return null;
    }

    /** A sentence that names a fee without asking for it clearly, or null. */
    public String findMention(String text) {
        for (String sentence : sentencesOf(text)) {
            String words = withoutHarmlessParts(sentence);
            if (TextTool.containsAny(words, FEES) && !isWarningOrPaid(words)
                    && !isDemand(sentence)) {
                return quote(sentence);
            }
        }
        return null;
    }

    private boolean isDemand(String sentence) {
        String words = withoutHarmlessParts(sentence);
        if (isWarningOrPaid(words)) {
            return false;
        }
        if (TextTool.containsAny(words, FEES) && (hasAmount(words)
                || words.matches(FEE_WITH_NUMBER) || TextTool.containsAny(words, MUST_PAY))) {
            return true;
        }
        // "Earn 9000 birr per month, just pay 200 birr to register" has two
        // amounts with a different meaning. So each part is checked alone.
        for (String part : sentence.split(",\\s")) {
            if (isPaymentRequest(withoutHarmlessParts(part))) {
                return true;
            }
        }
        return false;
    }

    private boolean isPaymentRequest(String words) {
        if (TextTool.containsAny(words, MONEY_FOR_YOU)) {
            return false;
        }
        boolean hasChannel = TextTool.containsAny(words, PAY_CHANNELS);
        if (hasAmount(words)) {
            return TextTool.containsAny(words, MUST_PAY) || words.matches(PAY_AT_START)
                    || words.matches(REGISTRATION_PRICE)
                    || (TextTool.containsAny(words, SEND)
                    && (hasChannel || TextTool.containsAny(words, PURPOSES)));
        }
        return hasChannel && (TextTool.containsAny(words, SEND_MONEY)
                || TextTool.containsAny(words, MUST_PAY) || words.matches(PAY_AT_START));
    }

    private boolean isWarningOrPaid(String words) {
        if (TextTool.containsAny(words, WARNINGS)) {
            return true;
        }
        return TextTool.containsAny(words, PAID_BY_OTHERS)
                && !TextTool.containsAny(words, MUST_PAY);
    }

    private boolean hasAmount(String words) {
        return words.matches(AMOUNT);
    }

    // ---------- Preparing the text ----------

    /** Also splits at "but": "We never ask for money, but pay 500 birr." */
    private List<String> sentencesOf(String text) {
        String prepared = (text == null) ? "" : text.replaceAll(":\\s*\\n+", ": ")
                .replaceAll("(?i)\\bbr\\. ?", "br ");   // "Br. 100" is one part
        List<String> sentences = new ArrayList<>();
        for (String each : prepared.split("\\n|[.!?;።](\\s|$)|(?i)\\s(but|however|except)\\s")) {
            if (!each.isBlank()) {
                sentences.add(each.trim());
            }
        }
        return sentences;
    }

    private String withoutHarmlessParts(String sentence) {
        String small = sentence.toLowerCase(Locale.ROOT)
                .replaceAll("([0-9]),([0-9]{3})", "$1$2")           // 1,500 is one number
                .replaceAll("\\$ ?([0-9]+)", "$1 usd ")             // $20
                .replaceAll("\\bpay ?[:\\-\\u2013]", "salary ")     // "Pay: 9000 birr"
                .replace("you will pay", "you must pay");
        String words = TextTool.simplify(small);
        for (String pattern : HARMLESS) {
            words = words.replaceAll(pattern, " ");
        }
        return TextTool.simplify(words);
    }

    private String quote(String sentence) {
        return (sentence.length() <= LONGEST_QUOTE)
                ? sentence : sentence.substring(0, LONGEST_QUOTE) + "...";
    }
}
