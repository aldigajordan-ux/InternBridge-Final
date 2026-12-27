package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import internbridge.service.SuspicionDetector;
import org.junit.Test;

/** Real demands for money, and sentences that only look like one. */
public class SuspicionTest {
    private static final String[] DEMANDS = {
        "Pay a registration fee of 500 birr by Telebirr",
        "Registration fee: 300 ETB",
        "Registration fee:\n500 birr only",
        "Registration fee 500",
        "Applicants must pay 1,500 birr before the interview.",
        "Please send 200 birr to account number 1000123 to register.",
        "Earn 9,000 birr per month, just pay 200 birr to register",
        "There is no registration fee, but you must pay 700 birr for training.",
        "We never ask for bribes, but a processing fee of 250 birr applies.",
        "A refundable deposit of $20 is required.",
        "You will pay 100 birr for the form",
        "Pay 500 birr then send the receipt to @x",
        "You must pay the registration fee before the exam.",
        "Pay through telebirr to complete your application",
        "የምዝገባ ክፍያ 300 ብር",
        "300 ብር በመክፈል ይመዝገቡ",
        "Transfer 1000 ETB to our account",
        "Security deposit is 2000 Birr",
        "Application fee: USD 50",
        "Send money to this account number: 10001",
        "No experience required, registration fee 500 birr",
        "To get the job, transfer 350 birr via CBE to 1000456789 before Friday",
        "Kindly make a payment of 1000 birr to our account to reserve your place",
        "Selected candidates are required to pay ETB 2,500 for training materials.",
        "🔥 Registration fee ➡️ 150 ብር (Telebirr 0911000000)",
        "Fee: 200 birr for registration",
        "Interested? Send 100 ETB on Telebirr 0911 and get the form",
        "The registration is 300 birr only",
        "You need to pay a small processing fee",
        "Training costs 3000 birr, payable in advance",
        "ለመመዝገብ 200 ብር ይክፈሉ",
        "Pay just 99 birr & start earning today!",
        "Processing fee: 25$ (refundable)",
        "Deposit 400 birr to our bank account and keep the slip",
        "You have to pay 50 USD for processing your visa",
        "First pay ETB 1000, then we call you",
        "Interview fee 150 birr must be paid at the office",
        "Application processing fee of Br. 100 is non refundable",
        "በቴሌብር 500 ብር ይላኩ"};

    /** None of these may ever hide a listing. */
    private static final String[] HARMLESS = {
        "There is no registration fee.",
        "No registration fee. No application fees!",
        "No fee is required to apply",
        "Registration is free of charge",
        "Registration fee: None",
        "Application fee is waived for Ethiopians",
        "Application fee: free",
        "Salary: 9000 birr per month",
        "Pay: 9,000 Birr",
        "We pay 5000 birr per month, to apply send your CV",
        "We pay interns 3000 birr",
        "Never pay money to get a job.",
        "Please do not pay any registration fee of 500 birr to anyone",
        "InternBridge does not charge a registration fee",
        "The scholarship covers the application fee and visa fee",
        "The program covers tuition fees of 5000 USD",
        "Tuition fee: 3000 USD per year",
        "Pay attention to the deadline",
        "Stipend 2,000 ETB, transport allowance paid",
        "Applicants are not required to pay a registration fee",
        "Monthly payment of 4000 birr by bank account",
        "Salary will be paid through your bank account",
        "Send your CV to hr@x.com before 30 December 2026",
        "Competitive pay and benefits",
        "Interns work with Telebirr payment APIs",
        "Experience in payment systems such as Telebirr and CBE Birr",
        "Develop a mobile payment app (Telebirr)",
        "Paid internship, 6000 birr",
        "Budget: 50,000 USD project for training",
        "The candidate will transfer data and deposit samples",
        "Without any registration or service fee",
        "Grant of 5000 USD to support your research",
        "Deposit slips and account number records are filed by the intern",
        "Salary negotiable. Registration in person at our office, no payment needed",
        "We offer 7,000 birr net per month and transport",
        "Payment: 12,000 ETB monthly",
        "Free training, certificate and pocket money of 1500 birr",
        "Winners receive 50,000 birr",
        "Prize: 1000 USD for the best project",
        "Interns are paid 2500 birr",
        "Full scholarship: flight, visa fee and health insurance are included",
        "Applicants do not need to pay any application fee",
        "Beware of people who ask for a registration fee of 500 birr in our name",
        "Manage accounts payable and customer deposit records",
        "Minimum deposit products of 500 birr are explained to customers by the intern",
        "The company will not request any payment during recruitment",
        "Hourly pay 20 USD",
        "Pay rate 25 USD",
        "Pay range $20 to $30",
        "Annual turnover of 5 million birr",
        "Application Fee: N/A",
        "Application fee: 0 birr",
        "No registration, application or processing fees whatsoever",
        "We are looking for an intern who can process fees and payments of customers",
        "The selected student will receive 300 USD for travel",
        "Company capital: 10,000,000 birr",
        "Funding of up to 5,000 EUR for registration of your startup is available",
        "You do not need to pay to register",
        "Cost: free",
        "Apply before 30 December. First 20 applicants are invited",
        "Assist the finance team to pay suppliers through bank account transfers"};

    /** Not clear. The listing is shown with a note. */
    private static final String[] UNCLEAR = {
        "Registration fee applies",
        "Application fees may apply for some universities"};

    private final SuspicionDetector detector = new SuspicionDetector();

    @Test
    public void demandsForMoneyAreFound() {
        for (String text : DEMANDS) {
            assertNotNull(text, detector.findDemand(text));
        }
    }

    @Test
    public void harmlessSentencesAreLeftAlone() {
        for (String text : HARMLESS) {
            assertNull(text, detector.findDemand(text));
            assertNull(text, detector.findMention(text));
        }
    }

    @Test
    public void anUnclearFeeIsOnlyMentioned() {
        for (String text : UNCLEAR) {
            assertNull(text, detector.findDemand(text));
            assertNotNull(text, detector.findMention(text));
        }
    }

    /** One bad sentence between good ones is found, and only it is quoted. */
    @Test
    public void theQuoteIsTheSentenceItself() {
        assertEquals("Pay 300 birr to register", detector.findDemand(
                "Position: IT Intern\nThere is no application fee. Pay 300 birr to register! "
                + "Salary: 5000 birr per month"));
        assertNull(detector.findDemand(null));
        assertNull(detector.findDemand(""));
        String quote = detector.findDemand("Pay 300 birr to register" + " and wait".repeat(50));
        assertEquals(153, quote.length());
    }

    /**
     * Known limits, written down honestly. A person can still hide the
     * first one, and can restore the second one.
     */
    @Test
    public void someSentencesAreJudgedWrongly() {
        assertNull(detector.findDemand("Admission: 500 birr, non-refundable"));
        assertNotNull(detector.findDemand("The bank intern helps clients transfer 1000 birr "
                + "or more to another account number"));
    }
}
