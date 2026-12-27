package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import internbridge.gui.Place;
import internbridge.model.Application;
import internbridge.model.ApplicationStatus;
import internbridge.model.Opportunity;
import internbridge.model.SourceReference;
import internbridge.model.Student;
import internbridge.service.StudentActivityService;
import java.awt.Component;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import org.junit.Before;
import org.junit.Test;

/**
 * GUI stage 3: saved opportunities, applications and the checklist. The
 * tests press the real buttons and then look at the screen and the files.
 */
public class RecordsTest extends ScreenTester {
    private static final LocalDate TODAY = LocalDate.now();

    private StudentActivityService activity;
    private Student sara;
    private Student musa;

    @Before
    public void prepare() throws Exception {
        openProgram();
        activity = services.getActivity();
        sara = services.getAccounts().registerStudent("Sara Bekele", "sara@example.com",
                PASSWORD);
        musa = services.getAccounts().registerStudent("Musa Ali", "musa@example.com",
                PASSWORD);
        Opportunity power = make("power", "Electrical Intern");
        power.setOrganization("Example Power");
        power.setDeadline(TODAY.plusDays(5));
        power.setApplicationLink("https://example.com/apply");
        services.getOpportunities().save(power);
        make("berlin", "Software Intern");
        go(Place.WELCOME);
    }

    private Opportunity make(String id, String title) throws Exception {
        Opportunity listing = new Opportunity(id, title);
        listing.addSource(new SourceReference("Demo Jobs, Telegram",
                "https://example.com/post/" + id, TODAY));
        services.getOpportunities().save(listing);
        return listing;
    }

    private void enter(Place place, String result) throws Exception {
        if (panel.getUser() == null) {
            logIn("sara@example.com");
            waitFor("Welcome, Sara Bekele");
        }
        go(place);
        waitFor(result);
    }

    private boolean hasButton(String name) {
        for (Component each : visible()) {
            if (each instanceof AbstractButton
                    && name.equals(((AbstractButton) each).getText())) {
                return true;
            }
        }
        return false;
    }

    private Application application(String id) throws Exception {
        return activity.findApplicationFor(sara, id);
    }

    // ---------- Who may go in ----------

    @Test
    public void aGuestMustLogInAndThenThePageOpens() throws Exception {
        press("Explore without an account");
        waitFor("2 listings");
        assertFalse(hasButton("Saved opportunities"));
        assertFalse(hasButton("My applications"));
        Place[] own = {Place.SAVED, Place.APPLICATIONS};
        for (Place each : own) {
            go(each);
            assertEquals(Place.WELCOME, panel.getCurrent());
            see("This page needs a student account.");
        }
        logIn("sara@example.com");
        waitFor("No applications yet");
        assertEquals(Place.APPLICATIONS, panel.getCurrent());
    }

    /** The guest did something else first, so the old wish is forgotten. */
    @Test
    public void anOldWishDoesNotSurprise() throws Exception {
        go(Place.SAVED);
        press("Explore without an account");
        waitFor("2 listings");
        go(Place.WELCOME);
        doNotSee("This page needs a student account.");
        logIn("sara@example.com");
        waitFor("Welcome, Sara Bekele");
    }

    @Test
    public void anAdministratorHasNoStudentPages() throws Exception {
        services.getAccounts().registerAdministrator(null, "Hana", "hana@example.com", PASSWORD);
        go(Place.SAVED);
        logIn("hana@example.com");
        waitFor("Welcome, Hana");
        assertEquals(Place.HOME, panel.getCurrent());
        go(Place.APPLICATIONS);
        assertEquals(Place.HOME, panel.getCurrent());
        assertFalse(hasButton("Saved opportunities"));
        assertFalse(hasButton("Open my applications"));
    }

    @Test
    public void afterTheLogoutNothingIsLeftForTheNextPerson() throws Exception {
        activity.save(sara, "power");
        activity.recordApplication(sara, "power", TODAY, "Secret note");
        enter(Place.SAVED, "Electrical Intern");
        go(Place.APPLICATIONS);
        waitFor("Secret note");
        write("Notes", "Half typed");
        press("Log out");
        logIn("musa@example.com");
        waitFor("Saved opportunities: 0. Applications: 0.");
        go(Place.SAVED);
        doNotSee("Electrical Intern");
        waitFor("You have not saved anything yet");
        go(Place.APPLICATIONS);
        doNotSee("Electrical Intern");
        waitFor("No applications yet");
        doNotSee("Secret note");
        doNotSee("Half typed");
        assertEquals("Secret note", application("power").getNotes());
    }

    /** Before the file is read, the page must not hold an older list. */
    @Test
    public void theNextPersonNeverSeesTheOldListForAMoment() throws Exception {
        activity.recordApplication(sara, "power", TODAY, "");
        enter(Place.APPLICATIONS, "Electrical Intern");
        press("Log out");
        logIn("musa@example.com");
        waitFor("Welcome, Musa Ali");
        final boolean[] loading = new boolean[1];
        new Step() {
            void act() {   // one step, so no background answer comes between
                panel.open(Place.APPLICATIONS);
                for (Component each : visible()) {
                    loading[0] = loading[0] || (each instanceof JLabel
                            && ((JLabel) each).getText().equals("Loading ..."));
                }
            }
        }.now();
        assertTrue(loading[0]);
        waitFor("No applications yet");
    }

    /** The change is stored, but its answer comes after the logout. */
    @Test
    public void aLateAnswerDoesNotFillTheEmptyScreen() throws Exception {
        activity.recordApplication(sara, "power", TODAY, "");
        enter(Place.APPLICATIONS, "Electrical Intern");
        write("Notes", "Last note");
        new Step() {
            void act() {
                button("Save the notes").doClick(0);
                panel.logOut();
            }
        }.now();
        for (int i = 0; i < 400 && !application("power").getNotes().equals("Last note"); i++) {
            Thread.sleep(25);
        }
        assertEquals("Last note", application("power").getNotes());
        Thread.sleep(400);   // time enough for a wrong answer to arrive
        String behind = readBehind(Place.APPLICATIONS);
        assertFalse(behind, behind.contains("Your notes are saved"));
        assertFalse(behind, behind.contains("cannot be shown"));
        assertFalse(behind, behind.contains("Electrical Intern"));
    }

    // ---------- Moving between the screens ----------

    private void openLineIs(String name) {
        assertEquals("This page is open",
                button(name).getAccessibleContext().getAccessibleDescription());
    }

    @Test
    public void theYellowLineShowsWhereThePersonIs() throws Exception {
        activity.save(sara, "power");
        enter(Place.SAVED, "Electrical Intern");
        openLineIs("Saved opportunities");
        press("Listing details");
        waitFor("Prepare documents");
        openLineIs("Saved opportunities");   // details opened from there
        go(Place.DISCOVER);
        waitFor("Electrical Intern");
        press("Electrical Intern");
        waitFor("Prepare documents");
        openLineIs("Discover");
        go(Place.HOME);
        openLineIs("Dashboard");
    }

    @Test
    public void theSideBarOpensEveryStudentPage() throws Exception {
        enter(Place.HOME, "Saved opportunities: 0. Applications: 0.");
        press("Saved opportunities");
        waitFor("You have not saved anything yet");
        press("Find opportunities");
        assertEquals(Place.DISCOVER, panel.getCurrent());
        press("My applications");
        waitFor("No applications yet");
        press("Find opportunities");
        assertEquals(Place.DISCOVER, panel.getCurrent());
        press("Dashboard");
        assertEquals(Place.HOME, panel.getCurrent());
        press("Open saved opportunities");
        assertEquals(Place.SAVED, panel.getCurrent());
        press("Dashboard");
        press("Open my applications");
        assertEquals(Place.APPLICATIONS, panel.getCurrent());
    }

    @Test
    public void detailsLeadBackToTheSameSavedListing() throws Exception {
        activity.save(sara, "power");
        activity.save(sara, "berlin");
        enter(Place.SAVED, "Software Intern");
        press("Software Intern");
        press("Listing details");
        waitFor("Prepare documents");
        assertEquals(Place.DETAILS, panel.getCurrent());
        press("Back");
        assertEquals(Place.SAVED, panel.getCurrent());
        waitFor("Deadline: Not stated");
        press("Listing details");
        waitFor("Prepare documents");
        press("Prepare documents");
        assertEquals(Place.SAVED, panel.getCurrent());
        waitFor("Deadline: Not stated");
    }

    @Test
    public void theDetailsPageOpensTheRightApplication() throws Exception {
        activity.recordApplication(sara, "power", TODAY, "About power");
        activity.recordApplication(sara, "berlin", TODAY, "About berlin");
        enter(Place.APPLICATIONS, "2 applications: 2 Applied");
        choose("Show", "Interview");
        waitFor("No application has this status.");
        String[] titles = {"Electrical Intern", "Software Intern"};
        String[] notes = {"About power", "About berlin"};
        for (int i = 0; i < titles.length; i++) {
            go(Place.DISCOVER);
            waitFor(titles[i]);
            press(titles[i]);
            waitFor("Open in My applications");
            press("Open in My applications");
            waitFor(notes[i]);
            assertNull("The record must be visible", filter("Show").getChoice());
        }
    }

    // ---------- Saved opportunities ----------

    @Test
    public void aListingIsSavedInDetailsAndRemovedInTheList() throws Exception {
        enter(Place.DISCOVER, "Electrical Intern");
        press("Electrical Intern");
        waitFor("Save this opportunity");
        press("Save this opportunity");
        waitFor("Prepare documents");
        press("Prepare documents");
        waitFor("Electrical Intern");
        see("5 days left");
        see("Example Power");
        assertNotNull(activity.findSaved(sara, "power"));
        press("Remove from saved");   // no checklist, so there is no question
        waitFor("Removed from your saved list.");
        see("You have not saved anything yet");
        assertNull(activity.findSaved(sara, "power"));
        assertNotNull(services.getOpportunities().findById("power"));
        press("Dashboard");
        waitFor("Saved opportunities: 0.");
    }

    @Test
    public void aChecklistIsNotRemovedWithoutAQuestion() throws Exception {
        activity.save(sara, "power");
        activity.addDocuments(sara, "power", "CV");
        enter(Place.SAVED, "0 of 1 ready");
        press("Remove from saved");
        see("Your document checklist will be removed too.");
        assertNotNull(activity.findSaved(sara, "power"));
        press("Keep it saved");
        doNotSee("Your document checklist will be removed too.");
        press("Remove from saved");
        press("Remove both");
        waitFor("Removed from your saved list.");
        assertNull(activity.findSaved(sara, "power"));
    }

    /** The question belonged to one listing. It must not wait for another. */
    @Test
    public void theQuestionDisappearsWithAnotherChoice() throws Exception {
        activity.save(sara, "power");
        activity.save(sara, "berlin");
        activity.addDocuments(sara, "power", "CV");
        activity.addDocuments(sara, "berlin", "Letter");
        enter(Place.SAVED, "0 of 1 ready");
        press("Remove from saved");
        clickCard("Software Intern");
        assertFalse(hasButton("Remove both"));
        see("Letter");
        press("Remove from saved");
        go(Place.HOME);
        go(Place.SAVED);
        assertFalse(hasButton("Remove both"));
    }

    @Test
    public void everyKindOfListingHasAClearSign() throws Exception {
        Opportunity over = make("over", "Old Intern");
        over.setDeadline(TODAY.minusDays(2));
        services.getOpportunities().save(over);
        Opportunity closed = make("closed", "Closed Intern");
        closed.setClosedOn(TODAY);
        services.getOpportunities().save(closed);
        make("hidden", "False Intern");
        make("gone", "Gone Intern");
        String[] all = {"over", "closed", "hidden", "gone", "power"};
        for (String each : all) {
            activity.save(sara, each);
        }
        Opportunity hidden = services.getOpportunities().findById("hidden");
        hidden.hide("It asks for money", LocalDateTime.now());
        hidden.setApplicationLink("https://example.com/false");
        services.getOpportunities().save(hidden);
        services.getOpportunities().delete("gone");

        enter(Place.SAVED, "Old Intern");
        String[] signs = {"Active", "Expired", "Closed", "Hidden", "Not available"};
        for (String each : signs) {
            see("\n" + each + "\n");
        }
        assertTrue(hasButton("Open the application page"));   // of the open one
        press("False Intern");
        see("It asks for money");
        assertFalse(hasButton("Open the application page"));
        assertFalse(hasButton("Original announcement"));
        press("This listing is no longer available");
        see("The listing is no longer in InternBridge.");
        assertFalse(hasButton("Listing details"));
        press("Remove from saved");
        waitFor("Removed from your saved list.");
        assertNull(activity.findSaved(sara, "gone"));
    }

    @Test
    public void namesFromTheInternetAreNeverHtml() throws Exception {
        make("html", "<html><b>Intern</b>");
        activity.save(sara, "html");
        activity.recordApplication(sara, "html", TODAY, "<html>note");
        enter(Place.SAVED, "<html><b>Intern</b>");
        assertEquals(true, button("<html><b>Intern</b>").getClientProperty("html.disable"));
        go(Place.APPLICATIONS);
        waitFor("<html>note");
        assertEquals(true, button("<html><b>Intern</b>").getClientProperty("html.disable"));
    }

    // ---------- The checklist ----------

    @Test
    public void theChecklistIsWrittenAndSurvivesARestart() throws Exception {
        activity.save(sara, "power");
        enter(Place.SAVED, "Documents to prepare");
        see("InternBridge stores only the names, never the documents.");
        type("Add documents", "CV, Transcript");
        press("Add");
        waitFor("0 of 2 ready");
        see("The checklist is updated.");
        assertEquals("", box("Add documents").getText());
        pressSpoken("CV is ready");
        waitFor("'CV' is ready.");
        see("1 of 2 ready");
        assertTrue(isTicked("CV is ready"));
        assertFalse(isTicked("Transcript is ready"));

        openProgram();   // new objects, like after closing the window
        logIn("sara@example.com");
        waitFor("Saved opportunities: 1. Applications: 0.");
        go(Place.SAVED);
        waitFor("1 of 2 ready");
        assertTrue(isTicked("CV is ready"));
        pressSpoken("CV is ready");
        waitFor("'CV' is not ready yet.");
        see("0 of 2 ready");
    }

    @Test
    public void aDocumentIsRenamedOrRemoved() throws Exception {
        activity.save(sara, "power");
        activity.addDocuments(sara, "power", "CV, Transcript");
        activity.switchDocument(sara, "power", "CV");
        enter(Place.SAVED, "1 of 2 ready");
        pressSpoken("Edit CV");
        assertEquals("CV", box("New name").getText());
        press("Cancel");
        assertFalse(hasButton("Save the name"));
        pressSpoken("Edit CV");
        type("New name", "transcript");
        press("Save the name");
        waitFor("another one has this name already");
        assertEquals("transcript", box("New name").getText());   // typing is not lost
        type("New name", "Curriculum vitae");
        press("Save the name");
        waitFor("The name is changed.");
        assertTrue(isTicked("Curriculum vitae is ready"));
        pressSpoken("Edit Transcript");
        press("Remove from the checklist");
        waitFor("'Transcript' is removed from the checklist.");
        see("1 of 1 ready");
        assertEquals(1, activity.findSaved(sara, "power").getDocuments().size());
    }

    @Test
    public void wrongDocumentNamesAreExplained() throws Exception {
        activity.save(sara, "power");
        enter(Place.SAVED, "Documents to prepare");
        press("Add");
        waitFor("Please type");
        type("Add documents", "CV");
        press("Add");
        waitFor("0 of 1 ready");
        doNotSee("Please type");
        assertEquals(1, activity.findSaved(sara, "power").getDocuments().size());
    }

    /** A name for one listing must not be added to another. */
    @Test
    public void aHalfTypedDocumentDoesNotMoveToAnotherListing() throws Exception {
        activity.save(sara, "power");
        activity.save(sara, "berlin");
        enter(Place.SAVED, "Software Intern");
        type("Add documents", "CV");
        go(Place.DISCOVER);
        go(Place.SAVED);
        waitFor("Software Intern");
        assertEquals("CV", box("Add documents").getText());
        press("Software Intern");
        assertEquals("", box("Add documents").getText());
    }

    // ---------- Applications ----------

    @Test
    public void theApplicationShowsAllItsFacts() throws Exception {
        activity.recordApplication(sara, "power", LocalDate.of(2026, 12, 3), "Sent by email");
        enter(Place.APPLICATIONS, "1 application: 1 Applied");
        see("Electrical Intern");
        see("Example Power");
        see("Applied on 3 December 2026");
        see("(5 days left)");
        see("Application: Applied");
        see("Status: Applied, since ");
        see("Sent by email");
        assertTrue(hasButton("Open the application page"));
        assertTrue(hasButton("Original announcement"));
        assertTrue(hasButton("Listing details"));
    }

    @Test
    public void theStatusMovesOnlyForward() throws Exception {
        activity.recordApplication(sara, "power", TODAY, "");
        enter(Place.APPLICATIONS, "1 application: 1 Applied");
        press("Change the status");
        see("Please choose a status first. Nothing was changed.");
        assertEquals(ApplicationStatus.APPLIED, application("power").getStatus());
        choose("New status", "Interview");
        press("Change the status");
        waitFor("Saved. The status is now Interview.");
        see("1 application: 1 Interview");
        assertEquals(ApplicationStatus.INTERVIEW, application("power").getStatus());
        choose("New status", "Under review");   // a step back is not in the list
        assertNull(filter("New status").getChoice());
        choose("New status", "Accepted");
        press("Change the status");
        waitFor("Saved. The status is now Accepted.");
        see("This is a final status, so there is no next step.");
        assertFalse(hasButton("Change the status"));

        openProgram();
        logIn("sara@example.com");
        waitFor("Applications: 1.");
        go(Place.APPLICATIONS);
        waitFor("Application: Accepted");
    }

    @Test
    public void aWrongStatusCanBeCorrected() throws Exception {
        activity.recordApplication(sara, "power", TODAY, "");
        activity.changeStatus(sara, application("power").getId(), ApplicationStatus.REJECTED);
        enter(Place.APPLICATIONS, "Application: Rejected");
        press("Correct a wrong status");
        see("Use this only for a mistake.");
        press("Cancel");
        doNotSee("Use this only for a mistake.");
        press("Correct a wrong status");
        choose("Right status", "Under review");
        press("Correct the status");
        waitFor("Saved. The status is now Under review.");
        doNotSee("Use this only for a mistake.");
        assertEquals(ApplicationStatus.UNDER_REVIEW, application("power").getStatus());
    }

    @Test
    public void theFilterShowsOneStatus() throws Exception {
        activity.recordApplication(sara, "power", TODAY, "");
        activity.recordApplication(sara, "berlin", TODAY, "");
        activity.changeStatus(sara, application("berlin").getId(), ApplicationStatus.INTERVIEW);
        enter(Place.APPLICATIONS, "2 applications: 1 Applied, 1 Interview");
        choose("Show", "Interview");
        assertTrue(hasButton("Software Intern"));
        assertFalse(hasButton("Electrical Intern"));
        choose("Show", "Accepted");
        see("No application has this status.");
        choose("Show", null);
        assertTrue(hasButton("Electrical Intern"));
    }

    @Test
    public void notesAreSavedAndNeverLostByAClick() throws Exception {
        activity.recordApplication(sara, "power", TODAY, "Old note");
        activity.recordApplication(sara, "berlin", TODAY.minusDays(1), "Other note");
        enter(Place.APPLICATIONS, "Old note");
        write("Notes", "They called today");
        clickCard("Software Intern");
        see("Your notes for this application are not saved yet.");
        assertEquals("They called today", written("Notes"));
        choose("New status", "Interview");   // another change keeps the typing too
        press("Change the status");
        waitFor("Saved. The status is now Interview.");
        assertEquals("They called today", written("Notes"));
        assertEquals("Old note", application("power").getNotes());
        press("Save the notes");
        waitFor("Your notes are saved.");
        assertEquals("They called today", application("power").getNotes());
        press("Software Intern");
        assertEquals("Other note", written("Notes"));
        write("Notes", "Wrong");
        press("Undo my typing");
        assertEquals("Other note", written("Notes"));
        press("Electrical Intern");
        assertEquals("They called today", written("Notes"));
    }

    /** "Open in My applications" must not throw away typed notes either. */
    @Test
    public void typedNotesStopAnotherScreenToo() throws Exception {
        activity.recordApplication(sara, "power", TODAY, "Old note");
        activity.recordApplication(sara, "berlin", TODAY.minusDays(1), "Other note");
        enter(Place.APPLICATIONS, "Old note");
        write("Notes", "They called today");
        go(Place.DISCOVER);
        waitFor("Software Intern");
        press("Software Intern");
        waitFor("Open in My applications");
        press("Open in My applications");
        see("Your notes for this application are not saved yet.");
        assertEquals("They called today", written("Notes"));
    }

    @Test
    public void anApplicationIsRemovedOnlyAfterAQuestion() throws Exception {
        activity.recordApplication(sara, "power", TODAY, "");
        activity.save(sara, "power");
        enter(Place.APPLICATIONS, "Electrical Intern");
        press("Remove this application");
        see("The organization is not told.");
        press("Keep it");
        assertNotNull(application("power"));
        press("Remove this application");
        press("Remove the record");
        waitFor("The record was removed.");
        see("No applications yet");
        assertNull(application("power"));
        assertNotNull("Saving is something else", activity.findSaved(sara, "power"));
    }

    @Test
    public void aChecklistCanBeStartedFromTheApplication() throws Exception {
        activity.recordApplication(sara, "power", TODAY, "");
        enter(Place.APPLICATIONS, "This one is not saved.");
        press("Save it and start a checklist");
        waitFor("Saved. Now you can write down your documents.");
        type("Add documents", "CV");
        press("Add");
        waitFor("0 of 1 ready");
        assertEquals(1, activity.findSaved(sara, "power").getDocuments().size());
        go(Place.SAVED);   // the same checklist
        waitFor("0 of 1 ready");
    }

    // ---------- Problems ----------

    @Test
    public void aDamagedFileIsExplainedAndNotOverwritten() throws Exception {
        activity.save(sara, "power");
        activity.recordApplication(sara, "power", TODAY, "Old note");
        enter(Place.SAVED, "Electrical Intern");
        String good = file("saved.json");
        Files.writeString(data("saved.json"), "{ damaged");
        press("Remove from saved");
        waitFor("Your records cannot be shown.");
        assertEquals("{ damaged", file("saved.json"));
        go(Place.APPLICATIONS);   // this file is still good
        waitFor("Old note");
        see("The checklist cannot be shown.");
        go(Place.HOME);
        waitFor("cannot be");
        Files.writeString(data("saved.json"), good);
        go(Place.SAVED);
        waitFor("Electrical Intern");
        assertTrue(hasButton("Remove from saved"));
    }

    /** The console program or a second window changed the same record. */
    @Test
    public void aRecordRemovedElsewhereIsExplained() throws Exception {
        activity.save(sara, "power");
        activity.save(sara, "berlin");
        enter(Place.SAVED, "Electrical Intern");
        activity.removeSaved(sara, "power");
        type("Add documents", "CV");
        press("Add");
        waitFor("not in your saved list");
        waitUntilGone("Electrical Intern");
        see("not in your saved list");
        assertEquals("The name was for the other one", "", box("Add documents").getText());
        assertTrue(activity.findSaved(sara, "berlin").getDocuments().isEmpty());
    }

    /** What the window writes is what the console program reads, and back. */
    @Test
    public void theFilesHaveTheSameFieldsAsBefore() throws Exception {
        activity.save(sara, "power");
        activity.recordApplication(sara, "power", TODAY, "Note");
        String saved = file("saved.json");
        String applications = file("applications.json");
        enter(Place.SAVED, "Documents to prepare");
        type("Add documents", "CV");
        press("Add");
        waitFor("0 of 1 ready");
        pressSpoken("Edit CV");
        type("New name", "Resume");
        press("Save the name");
        waitFor("The name is changed.");
        pressSpoken("Edit Resume");
        press("Remove from the checklist");
        waitFor("is removed from the checklist.");
        assertEquals(saved, file("saved.json"));
        go(Place.APPLICATIONS);
        waitFor("Status: Applied");
        press("Save the notes");
        waitFor("Your notes are saved.");
        assertEquals(applications, file("applications.json"));
    }
}
