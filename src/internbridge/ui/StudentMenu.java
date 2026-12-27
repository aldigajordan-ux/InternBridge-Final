package internbridge.ui;

import internbridge.exception.DataStorageException;
import internbridge.exception.InvalidInputException;
import internbridge.model.Application;
import internbridge.model.Notification;
import internbridge.model.Opportunity;
import internbridge.model.SavedOpportunity;
import internbridge.model.Student;
import internbridge.service.AccountService;
import internbridge.service.NotificationService;
import internbridge.service.StudentActivityService;
import internbridge.storage.Repository;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

/**
 * What a logged-in student can do. This class only shows lists and asks
 * questions. The rules are in AccountService and StudentActivityService.
 */
public class StudentMenu extends Menu {
    private final AccountService accounts;
    private final StudentActivityService activity;
    private final NotificationService notices;
    private final Student student;
    private int unread = 0;

    public StudentMenu(Scanner input, Repository<Opportunity> opportunities,
                       AccountService accounts, StudentActivityService activity,
                       NotificationService notices, Student student) {
        super(input, opportunities);
        this.accounts = accounts;
        this.activity = activity;
        this.notices = notices;
        this.student = student;
    }

    /** Checks for notices once after login, then shows the menu as usual. */
    @Override
    public void show() {
        checkNotices();
        if (unread > 0) {
            System.out.println("You have " + unread + " unread "
                    + (unread == 1 ? "notice" : "notices") + ". Choose 9 to read.");
        }
        super.show();
    }

    /**
     * The exceptions are caught here on purpose. A damaged notices file must
     * not stop a student from logging in or using the other choices.
     */
    private void checkNotices() {
        try {
            notices.checkDeadlines(student);
            notices.checkHiddenListings(student);
            notices.checkNewListings(student);
        } catch (InvalidInputException | DataStorageException e) {
            System.out.println("\n>> New notices could not be checked: " + e.getMessage());
        }
        try {
            unread = notices.countUnread(student);
        } catch (InvalidInputException | DataStorageException e) {
            unread = 0;   // the reason is shown when the notices are opened
        }
    }

    @Override
    protected void printChoices() {
        System.out.println("\n=== STUDENT: " + student.getFullName() + " ===");
        System.out.println("1  Browse and search opportunities");
        System.out.println("2  View my profile");
        System.out.println("3  Edit my profile");
        System.out.println("4  Add skills");
        System.out.println("5  Remove a skill");
        System.out.println("6  Change password");
        System.out.println("7  My saved opportunities");
        System.out.println("8  My applications");
        System.out.println("9  Notices" + (unread == 0 ? "" : " (" + unread + " unread)"));
        System.out.println("L  Log out");
    }

    @Override
    protected boolean handle(String choice)
            throws InvalidInputException, DataStorageException {
        switch (choice) {
            case "1":
                browse();
                return true;
            case "2":
                showProfile();
                return true;
            case "3":
                editProfile();
                return true;
            case "4":
                accounts.addSkills(student, ask("Skills, separated by commas"));
                showProfile();
                return true;
            case "5":
                accounts.removeSkill(student, ask("Skill to remove"));
                showProfile();
                return true;
            case "6":
                String current = askPassword("Current password");
                accounts.changePassword(student, current, askNewPassword());
                System.out.println("\nYour password was changed.");
                return true;
            case "7":
                showSaved();
                return true;
            case "8":
                showApplications();
                return true;
            case "9":
                showNotices();
                return true;
            case "L":
                System.out.println("You are logged out.");
                return false;
            default:
                throw new InvalidInputException("Please choose 1 to 9, or L.");
        }
    }

    /** The same screen as for a guest, but listings can also be saved. */
    @Override
    protected void browse() throws InvalidInputException, DataStorageException {
        new SearchMenu(input, opportunities, activity, student).show();
    }

    // ---------- Saved opportunities ----------

    private void showSaved() throws InvalidInputException, DataStorageException {
        List<SavedOpportunity> saved = activity.findSaved(student);
        System.out.println("\nMY SAVED OPPORTUNITIES");
        if (saved.isEmpty()) {
            System.out.println("Nothing yet. Open a listing and type S to save it.");
            return;
        }
        List<String> ids = new ArrayList<>();
        for (SavedOpportunity each : saved) {
            ids.add(each.getOpportunityId());
        }
        List<Opportunity> listings = activity.findListings(ids);   // same order
        for (int i = 0; i < saved.size(); i++) {
            System.out.println("\n" + (i + 1) + ". " + titleOf(listings.get(i)));
            if (listings.get(i) != null) {
                System.out.println("   Deadline: " + deadlineOf(listings.get(i)));
            }
            System.out.println("   Saved on: " + saved.get(i).getSavedOn()
                    + " | Documents: " + documentsOf(saved.get(i)));
        }
        int number = askListNumber("open", saved.size());
        if (number == 0) {
            return;
        }
        openSaved(saved.get(number - 1), listings.get(number - 1));
    }

    private void openSaved(SavedOpportunity saved, Opportunity listing)
            throws InvalidInputException, DataStorageException {
        if (listing != null) {
            new OpportunityMenu(input, opportunities, listing, saved.getOpportunityId(),
                    activity, student).show();
            return;
        }
        System.out.println("\nThis listing is no longer in InternBridge.");
        if (confirm("Remove it from your saved list?")) {
            activity.removeSaved(student, saved.getOpportunityId());
            System.out.println("Removed.");
        }
    }

    // ---------- Applications ----------

    private void showApplications() throws InvalidInputException, DataStorageException {
        List<Application> applications = activity.findApplications(student);
        System.out.println("\nMY APPLICATIONS");
        if (applications.isEmpty()) {
            System.out.println("Nothing yet. After you apply somewhere, open the listing "
                    + "and type A.");
            return;
        }
        List<String> ids = new ArrayList<>();
        for (Application each : applications) {
            ids.add(each.getOpportunityId());
        }
        List<Opportunity> listings = activity.findListings(ids);   // same order
        for (int i = 0; i < applications.size(); i++) {
            System.out.println("\n" + (i + 1) + ". " + titleOf(listings.get(i)));
            System.out.println("   Status: " + applications.get(i).getStatus().getLabel()
                    + " | Applied on: " + applications.get(i).getAppliedOn());
        }
        int number = askListNumber("open", applications.size());
        if (number > 0) {
            new ApplicationMenu(input, opportunities, activity, student,
                    applications.get(number - 1), listings.get(number - 1)).show();
        }
    }

    // ---------- Notices ----------

    /** Showing them counts as reading them. */
    private void showNotices() throws InvalidInputException, DataStorageException {
        checkNotices();
        List<Notification> all = notices.findNotices(student);
        System.out.println("\nNOTICES");
        if (all.isEmpty()) {
            System.out.println("Nothing yet. You get a notice when a saved listing closes "
                    + "within 7 days,\nand when new listings match your field or skills.");
            return;
        }
        for (Notification each : all) {
            System.out.println("- " + (each.isRead() ? "" : "[NEW] ") + each.getCreatedOn()
                    + " | " + each.getType().getLabel() + " | " + each.getText());
        }
        notices.markAllAsRead(student);
        unread = 0;
    }

    /** The record still works when its listing has disappeared. */
    private String titleOf(Opportunity listing) {
        if (listing == null) {
            return "[NO LONGER AVAILABLE] The listing was removed.";
        }
        return markOf(listing) + listing;
    }

    // ---------- Profile ----------

    private void showProfile() {
        String year = (student.getYearOfStudy() == 0)
                ? "Not stated" : String.valueOf(student.getYearOfStudy());
        String skills = student.getSkills().isEmpty()
                ? "Not stated" : String.join(", ", student.getSkills());
        System.out.println("\nMY PROFILE");
        System.out.println("Name:           " + student.getFullName());
        System.out.println("Email:          " + student.getEmail());
        System.out.println("University:     " + orNotStated(student.getUniversity()));
        System.out.println("Field of study: " + orNotStated(student.getFieldOfStudy()));
        System.out.println("Year of study:  " + year);
        System.out.println("Graduated:      " + (student.isGraduate() ? "Yes" : "No"));
        System.out.println("Skills:         " + skills);
    }

    private void editProfile() throws InvalidInputException, DataStorageException {
        System.out.println("\nPress Enter to keep a value, or type - to clear it.");
        String university = keepOrChange("University", student.getUniversity());
        String field = keepOrChange("Field of study", student.getFieldOfStudy());

        String yearText = ask("Year of study, 0 if not stated ["
                + student.getYearOfStudy() + "]");
        int year = yearText.isEmpty() ? student.getYearOfStudy() : toNumber(yearText);

        String answer = ask("Have you graduated? Y or N ["
                + (student.isGraduate() ? "Y" : "N") + "]").toUpperCase();
        boolean graduate;
        if (answer.isEmpty()) {
            graduate = student.isGraduate();
        } else if (answer.equals("Y") || answer.equals("N")) {
            graduate = answer.equals("Y");
        } else {
            throw new InvalidInputException("Please answer Y or N. Nothing was changed.");
        }

        accounts.updateProfile(student, university, field, year, graduate);
        System.out.println("\nYour profile was saved.");
        showProfile();
    }

    private String keepOrChange(String label, String current) {
        String answer = ask(label + " [" + orNotStated(current) + "]");
        if (answer.isEmpty()) {
            return current;
        }
        return answer.equals("-") ? null : answer;
    }
}
