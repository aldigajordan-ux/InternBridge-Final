package internbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Application;
import internbridge.model.ApplicationStatus;
import internbridge.model.Opportunity;
import internbridge.model.SavedOpportunity;
import internbridge.model.Student;
import internbridge.service.ActivityRecord;
import internbridge.service.StudentActivityService;
import internbridge.storage.JsonRepository;
import internbridge.storage.Repository;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class StudentActivityServiceTest {
    private static final LocalDate TODAY = LocalDate.now();
    private Path folder;
    private Repository<Opportunity> opportunities;
    private StudentActivityService activity;
    private Student sara;
    private Student musa;

    @Before
    public void setUp() throws Exception {
        folder = Files.createTempDirectory("internbridge-activity");
        activity = restart();
        sara = new Student("student-1", "Sara", "sara@example.com", "hash");
        musa = new Student("student-2", "Musa", "musa@example.com", "hash");
        opportunities.save(new Opportunity("job1", "IT Intern"));
        opportunities.save(new Opportunity("job2", "Law Intern"));
    }

    @After
    public void deleteFolder() {
        for (File each : folder.toFile().listFiles()) {
            each.delete();
        }
        folder.toFile().delete();
    }

    /** New objects on the same files, as if the program was restarted. */
    private StudentActivityService restart() {
        opportunities = new JsonRepository<>(
                folder.resolve("opportunities.json"), Opportunity[].class);
        return new StudentActivityService(opportunities, new JsonRepository<>(
                folder.resolve("saved.json"), SavedOpportunity[].class),
                new JsonRepository<>(folder.resolve("applications.json"),
                        Application[].class));
    }

    private void write(String file, String text) throws IOException {
        Files.writeString(folder.resolve(file), text);
    }

    // ---------- Saved opportunities ----------

    @Test
    public void aSavedListingSurvivesARestart() throws Exception {
        activity.save(sara, "job1");
        List<SavedOpportunity> saved = restart().findSaved(sara);
        assertEquals(1, saved.size());
        assertEquals("job1", saved.get(0).getOpportunityId());
        assertEquals(TODAY, saved.get(0).getSavedOn());
    }

    @Test
    public void theSameListingCannotBeSavedTwice() throws Exception {
        activity.save(sara, "job1");
        try {
            restart().save(sara, "job1");
            fail("The second save should be refused.");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("already"));
        }
        assertEquals(1, activity.findSaved(sara).size());
    }

    @Test
    public void onlyTheIdIsStoredSoCorrectionsAreSeen() throws Exception {
        activity.save(sara, "job1");
        assertFalse(Files.readString(folder.resolve("saved.json")).contains("IT Intern"));
        opportunities.save(new Opportunity("job1", "Corrected title"));
        List<String> ids = new ArrayList<>();
        ids.add("job1");
        assertEquals("Corrected title", activity.findListings(ids).get(0).getTitle());
    }

    @Test
    public void aSavedListingCanBeRemovedAndSavedAgain() throws Exception {
        activity.save(sara, "job1");
        activity.save(sara, "job2");
        activity.removeSaved(sara, "job1");
        assertNull(activity.findSaved(sara, "job1"));
        assertNotNull(activity.findSaved(sara, "job2"));
        assertNotNull("The listing itself stays", opportunities.findById("job1"));
        try {
            activity.removeSaved(sara, "job1");
            fail("It is not in the list any more.");
        } catch (InvalidInputException e) {
            activity.save(sara, "job1");
        }
        assertEquals(2, activity.findSaved(sara).size());
    }

    @Test
    public void anUnknownListingCannotBeSaved() throws Exception {
        String[] unknown = {"nothing", "", null};
        for (String id : unknown) {
            try {
                activity.save(sara, id);
                fail("There is no such listing.");
            } catch (InvalidInputException e) {
                assertTrue(activity.findSaved(sara).isEmpty());
            }
        }
    }

    @Test
    public void savedRecordsStillWorkWhenTheListingHasDisappeared() throws Exception {
        activity.save(sara, "job1");
        activity.save(sara, "job2");
        opportunities.delete("job1");
        List<String> ids = new ArrayList<>();
        for (SavedOpportunity each : activity.findSaved(sara)) {
            ids.add(each.getOpportunityId());
        }
        List<Opportunity> listings = activity.findListings(ids);
        assertEquals(2, listings.size());
        assertNull(listings.get(0));
        assertEquals("Law Intern", listings.get(1).getTitle());
        activity.removeSaved(sara, "job1");
        assertEquals(1, activity.findSaved(sara).size());
    }

    @Test
    public void eachStudentSeesOnlyTheirOwnSavedList() throws Exception {
        activity.save(sara, "job1");
        activity.save(musa, "job1");
        activity.save(musa, "job2");
        assertEquals(1, activity.findSaved(sara).size());
        assertNull(activity.findSaved(sara, "job2"));
        try {
            activity.removeSaved(sara, "job2");
            fail("Sara must not remove what Musa saved.");
        } catch (InvalidInputException e) {
            assertEquals(2, activity.findSaved(musa).size());
        }
        activity.removeSaved(sara, "job1");
        assertEquals("Musa's list did not change", 2, activity.findSaved(musa).size());
    }

    @Test
    public void aGuestCannotSave() throws Exception {
        try {
            activity.save(null, "job1");
            fail("A guest has no list.");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("log in"));
        }
        assertFalse(Files.exists(folder.resolve("saved.json")));
    }

    // ---------- Documents to prepare ----------

    @Test
    public void aDocumentChecklistSurvivesARestart() throws Exception {
        activity.save(sara, "job1");
        activity.addDocuments(sara, "job1", " CV, Transcript ,cv, ,Letter");
        activity.switchDocument(sara, "job1", "transcript");
        activity.removeDocument(sara, "job1", "Letter");
        SavedOpportunity loaded = restart().findSaved(sara, "job1");
        assertEquals(2, loaded.getDocuments().size());
        assertEquals("CV", loaded.getDocuments().get(0).getName());
        assertFalse(loaded.getDocuments().get(0).isReady());
        assertTrue(loaded.getDocuments().get(1).isReady());
        activity.switchDocument(sara, "job1", "Transcript");
        assertFalse(activity.findSaved(sara, "job1").getDocuments().get(1).isReady());
    }

    @Test
    public void theChecklistBelongsToASavedListingOfThisStudent() throws Exception {
        activity.save(sara, "job1");
        activity.addDocuments(sara, "job1", "CV");
        Student[] notAllowed = {musa, null};
        for (Student other : notAllowed) {
            try {
                activity.switchDocument(other, "job1", "CV");
                fail("Only Sara has this checklist.");
            } catch (InvalidInputException e) {
                assertFalse(activity.findSaved(sara, "job1").getDocuments().get(0).isReady());
            }
        }
        activity.save(musa, "job1");
        assertTrue(activity.findSaved(musa, "job1").getDocuments().isEmpty());
    }

    @Test
    public void wrongDocumentInputChangesNothing() throws Exception {
        activity.save(sara, "job1");
        activity.addDocuments(sara, "job1", "CV");
        String[] wrong = {null, " ", "x".repeat(61),
            "a,b,c,d,e,f,g,h,i,j,k,l,m,n,o,p,q,r,s,t"};     // CV makes it 21
        for (String text : wrong) {
            try {
                activity.addDocuments(sara, "job1", text);
                fail("This should be refused: " + text);
            } catch (InvalidInputException e) {
                assertEquals(1, activity.findSaved(sara, "job1").getDocuments().size());
            }
        }
        try {
            activity.removeDocument(sara, "job1", "Passport");
            fail("It is not in the list.");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("not in the checklist"));
        }
    }

    // ---------- Applications ----------

    private String recordForSara() throws Exception {
        return activity.recordApplication(sara, "job1", TODAY.minusDays(9), " my notes ")
                .getId();
    }

    @Test
    public void anApplicationSurvivesARestart() throws Exception {
        String id = recordForSara();
        Application loaded = restart().findApplications(sara).get(0);
        assertEquals(id, loaded.getId());
        assertEquals("student-1", loaded.getStudentId());
        assertEquals("job1", loaded.getOpportunityId());
        assertEquals(TODAY.minusDays(9), loaded.getAppliedOn());
        assertEquals(ApplicationStatus.APPLIED, loaded.getStatus());
        assertEquals("my notes", loaded.getNotes());
    }

    @Test
    public void aSecondRecordIsRefusedAndTheFirstKeepsEverything() throws Exception {
        String id = recordForSara();
        activity.changeStatus(sara, id, ApplicationStatus.INTERVIEW);
        try {
            activity.recordApplication(sara, "job1", TODAY, "other notes");
            fail("The second record should be refused.");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("My applications"));
        }
        assertEquals(1, activity.findApplications(sara).size());
        Application first = activity.findApplicationFor(sara, "job1");
        assertEquals(ApplicationStatus.INTERVIEW, first.getStatus());
        assertEquals("my notes", first.getNotes());
        assertEquals(TODAY.minusDays(9), first.getAppliedOn());
    }

    @Test
    public void theDateMayBeTodayOrEarlierButNotLater() throws Exception {
        activity.recordApplication(sara, "job1", TODAY, null);
        LocalDate[] wrong = {TODAY.plusDays(1), null};
        for (LocalDate day : wrong) {
            try {
                activity.recordApplication(sara, "job2", day, "");
                fail("This date should be refused.");
            } catch (InvalidInputException e) {
                assertNull(activity.findApplicationFor(sara, "job2"));
            }
        }
    }

    @Test
    public void aFinalStatusCanBeCorrectedAndNothingElseChanges() throws Exception {
        String id = recordForSara();
        activity.changeStatus(sara, id, ApplicationStatus.REJECTED);
        try {
            activity.changeStatus(sara, id, ApplicationStatus.INTERVIEW);
            fail("A step back is not a normal change.");
        } catch (InvalidInputException e) {
            assertTrue(e.getMessage().contains("Rejected"));
        }
        activity.correctStatus(sara, id, ApplicationStatus.INTERVIEW);

        Application loaded = restart().findApplications(sara).get(0);
        assertEquals(ApplicationStatus.INTERVIEW, loaded.getStatus());
        assertEquals(TODAY, loaded.getUpdatedOn());
        assertEquals(id, loaded.getId());
        assertEquals("my notes", loaded.getNotes());
        assertEquals(TODAY.minusDays(9), loaded.getAppliedOn());
        activity.changeStatus(sara, id, ApplicationStatus.ACCEPTED);   // goes on normally
    }

    @Test
    public void aCorrectionNeedsADifferentStatus() throws Exception {
        String id = recordForSara();
        ApplicationStatus[] wrong = {ApplicationStatus.APPLIED, null};
        for (ApplicationStatus status : wrong) {
            try {
                activity.correctStatus(sara, id, status);
                fail("This is not a correction.");
            } catch (InvalidInputException e) {
                assertEquals(ApplicationStatus.APPLIED,
                        activity.findApplicationFor(sara, "job1").getStatus());
            }
        }
    }

    @Test
    public void notesCanBeEditedAndCleared() throws Exception {
        String id = recordForSara();
        activity.editNotes(sara, id, "ቃለ መጠይቅ on Monday");
        assertEquals("ቃለ መጠይቅ on Monday",
                restart().findApplications(sara).get(0).getNotes());
        try {
            activity.editNotes(sara, id, "x".repeat(1001));
            fail("These notes are too long.");
        } catch (InvalidInputException e) {
            assertEquals("ቃለ መጠይቅ on Monday",
                    activity.findApplicationFor(sara, "job1").getNotes());
        }
        activity.editNotes(sara, id, null);
        assertEquals("", activity.findApplicationFor(sara, "job1").getNotes());
    }

    @Test
    public void savingAndApplyingAreIndependent() throws Exception {
        activity.save(sara, "job1");
        String id = recordForSara();
        activity.removeSaved(sara, "job1");
        assertEquals(1, activity.findApplications(sara).size());
        activity.save(sara, "job1");
        activity.removeApplication(sara, id);
        assertEquals(1, activity.findSaved(sara).size());
        assertTrue(activity.findApplications(sara).isEmpty());
    }

    @Test
    public void anotherStudentsApplicationCannotBeSeenOrChanged() throws Exception {
        String id = recordForSara();
        assertTrue(activity.findApplications(musa).isEmpty());
        assertNull(activity.findApplicationFor(musa, "job1"));
        Student[] notAllowed = {musa, null};
        for (Student other : notAllowed) {
            for (int action = 1; action <= 4; action++) {
                try {
                    if (action == 1) {
                        activity.changeStatus(other, id, ApplicationStatus.ACCEPTED);
                    } else if (action == 2) {
                        activity.correctStatus(other, id, ApplicationStatus.ACCEPTED);
                    } else if (action == 3) {
                        activity.editNotes(other, id, "changed");
                    } else {
                        activity.removeApplication(other, id);
                    }
                    fail("Action " + action + " should be refused.");
                } catch (InvalidInputException e) {
                    assertFalse(e.getMessage().contains("Sara"));
                }
            }
        }
        Application untouched = activity.findApplicationFor(sara, "job1");
        assertEquals(ApplicationStatus.APPLIED, untouched.getStatus());
        assertEquals("my notes", untouched.getNotes());
        activity.recordApplication(musa, "job1", TODAY, "");   // his own is fine
    }

    @Test
    public void anApplicationSurvivesTheLossOfItsListing() throws Exception {
        String id = recordForSara();
        opportunities.delete("job1");
        activity.changeStatus(sara, id, ApplicationStatus.INTERVIEW);
        assertEquals("job1", activity.findApplications(sara).get(0).getOpportunityId());
    }

    // ---------- Files ----------

    @Test
    public void aMissingFileMeansNothingWasSavedYet() throws Exception {
        assertTrue(activity.findSaved(sara).isEmpty());
    }

    @Test
    public void aDamagedFileIsReportedAndNeverOverwritten() throws Exception {
        write("saved.json", "[{ broken");
        try {
            activity.save(sara, "job1");
            fail("The damaged file should be reported.");
        } catch (DataStorageException e) {
            assertEquals("[{ broken", Files.readString(folder.resolve("saved.json")));
        }
    }

    @Test
    public void damagedApplicationsAreReportedAndNeverOverwritten() throws Exception {
        String start = "{\"id\":\"x\",\"studentId\":\"student-1\",\"opportunityId\":\"job1\"";
        String[] damaged = {"", "[{ broken",
            "[" + start + ",\"status\":\"APPLIED\"}]",                     // no date
            "[" + start + ",\"status\":\"MAYBE\",\"appliedOn\":\"2026-12-01\","
                + "\"updatedOn\":\"2026-12-01\"}]"};                       // no such status
        for (String text : damaged) {
            write("applications.json", text);
            try {
                activity.recordApplication(sara, "job2", TODAY, "");
                fail("This file should be reported: " + text);
            } catch (DataStorageException e) {
                assertEquals(text, Files.readString(folder.resolve("applications.json")));
            }
        }
        activity.save(sara, "job1");   // the saved list is another file
    }

    @Test
    public void oneDamagedRecordDoesNotAffectOtherStudents() throws Exception {
        write("saved.json", "[{\"id\":\"x\",\"studentId\":\"student-1\","
                + "\"opportunityId\":\"job1\",\"savedOn\":\"yesterday\"}]");
        activity.save(musa, "job1");
        assertEquals(1, activity.findSaved(musa).size());
        try {
            activity.findSaved(sara);
            fail("The damaged record should be reported.");
        } catch (DataStorageException e) {
            assertTrue(e.getMessage().contains("damaged"));
        }
    }

    // ---------- Records together with their listings (GUI stage 3) ----------

    private void deadline(String id, LocalDate day) throws Exception {
        Opportunity listing = opportunities.findById(id);
        if (listing == null) {
            listing = new Opportunity(id, id);
        }
        listing.setDeadline(day);
        opportunities.save(listing);
    }

    private static String ids(List<ActivityRecord> records) {
        List<String> ids = new ArrayList<>();
        for (ActivityRecord each : records) {
            ids.add(each.getOpportunityId());
        }
        return String.join(" ", ids);
    }

    @Test
    public void savedRecordsStartWithTheNearestOpenDeadline() throws Exception {
        deadline("job1", TODAY.plusDays(9));
        deadline("job2", TODAY.plusDays(2));
        deadline("over", TODAY.minusDays(1));
        deadline("unknown", null);
        deadline("hidden", TODAY.plusDays(1));
        deadline("gone", TODAY.plusDays(1));
        String[] order = {"over", "gone", "hidden", "unknown", "job1", "job2"};
        for (String each : order) {
            activity.save(sara, each);
        }
        Opportunity hidden = opportunities.findById("hidden");
        hidden.hide("False offer", TODAY.atStartOfDay());
        opportunities.save(hidden);
        opportunities.delete("gone");
        List<ActivityRecord> records = activity.findSavedRecords(sara);
        assertTrue(ids(records), ids(records).startsWith("job2 job1 unknown "));
        assertEquals("Nothing may be missing", 6, records.size());
        for (ActivityRecord each : records) {
            assertEquals(each.getOpportunityId().equals("gone"), each.getListing() == null);
            assertNotNull(each.getSaved());
        }
        assertTrue(activity.findSavedRecords(musa).isEmpty());
    }

    @Test
    public void applicationRecordsStartWithTheNewest() throws Exception {
        opportunities.save(new Opportunity("job3", "Bank Intern"));
        activity.recordApplication(sara, "job1", TODAY.minusDays(3), "");
        activity.recordApplication(sara, "job2", TODAY, "");
        activity.recordApplication(sara, "job3", TODAY.minusDays(9), "");
        opportunities.delete("job3");
        activity.save(sara, "job1");
        activity.addDocuments(sara, "job1", "CV");
        List<ActivityRecord> records = activity.findApplicationRecords(sara);
        assertEquals("job2 job1 job3", ids(records));
        assertNull(records.get(2).getListing());
        activity.addChecklists(sara, records);
        assertNull(records.get(0).getSaved());
        assertEquals(1, records.get(1).getSaved().getDocuments().size());
        assertTrue(activity.findApplicationRecords(musa).isEmpty());
    }

    @Test
    public void aDocumentGetsAnotherNameAndKeepsItsMarkAndPlace() throws Exception {
        activity.save(sara, "job1");
        activity.addDocuments(sara, "job1", "CV, Transcript, Letter");
        activity.switchDocument(sara, "job1", "CV");
        activity.renameDocument(sara, "job1", "CV", " Curriculum vitae ");
        SavedOpportunity saved = restart().findSaved(sara, "job1");
        assertEquals("Curriculum vitae", saved.getDocuments().get(0).getName());
        assertTrue(saved.getDocuments().get(0).isReady());
        assertEquals(1, saved.countReady());
        activity.renameDocument(sara, "job1", "Letter", "letter");   // only a small letter
        assertEquals("letter", restart().findSaved(sara, "job1").getDocuments().get(2)
                .getName());
    }

    @Test
    public void aWrongNewNameChangesNothing() throws Exception {
        activity.save(sara, "job1");
        activity.addDocuments(sara, "job1", "CV, Transcript");
        String before = Files.readString(folder.resolve("saved.json"));
        String[][] wrong = {{"CV", ""}, {"CV", "  "}, {"CV", null}, {"CV", "transcript"},
            {"Passport", "ID"}, {"CV", "x".repeat(500)}};
        for (String[] each : wrong) {
            try {
                activity.renameDocument(sara, "job1", each[0], each[1]);
                fail("Refuse " + each[0] + " to " + each[1]);
            } catch (InvalidInputException e) {
                assertEquals(before, Files.readString(folder.resolve("saved.json")));
            }
        }
        try {
            activity.renameDocument(musa, "job1", "CV", "Mine");
            fail("It is the checklist of Sara.");
        } catch (InvalidInputException e) {
            assertEquals(before, Files.readString(folder.resolve("saved.json")));
        }
    }

    /** Removing and ticking need only the exact record, not the listings. */
    @Test
    public void damagedListingsDoNotBlockTheOwnRecords() throws Exception {
        activity.save(sara, "job1");
        activity.addDocuments(sara, "job1", "CV");
        write("opportunities.json", "{ damaged");
        StudentActivityService again = restart();
        again.switchDocument(sara, "job1", "CV");
        again.removeSaved(sara, "job1");
        assertEquals("{ damaged", Files.readString(folder.resolve("opportunities.json")));
        assertFalse(Files.readString(folder.resolve("saved.json")).contains("job1"));
    }
}
