# Notes for the presentation

## In three sentences

Internship announcements for students in Ethiopia are spread over many channels, often without a clear
deadline. InternBridge collects them from different sources, reads the details, joins duplicates and shows the
source of each one. Students save listings and track applications, and administrators check only what is
uncertain.

## The architecture

Four layers: **window or console → services → storage → JSON files**. Sources are plugged in on the side.
The window came last. It uses the services of the console program, so no rule had to be written twice.

## OOP concepts, with examples from the code

| Concept | Where | Why |
|---|---|---|
| **Encapsulation** | `User`: private fields, `setFullName` refuses an empty name | an object can never have wrong data |
| **Inheritance** | `Student` and `Administrator` extend `User` | name, email and password are written once |
| **Abstract class** | `User` has the abstract method `canAdminister()` | nobody is "just a user" |
| **Polymorphism** | `CollectionService` calls `fetch()` and does not know which source it has | a new source needs no change there |
| **Interface** | `OpportunitySource`, `Repository`, `Navigator` | a promise that different classes can keep |
| **Generics** | `Repository<T extends Identifiable>`, `JsonRepository<T>` | one class stores students, listings and applications |
| **Composition** | `MainPanel` has screens, `WatchedSource` has a source | build from parts instead of inheriting everything |
| **Exceptions** | `InvalidInputException`, `DataStorageException`, `SourceUnavailableException` | each kind of problem has its own message |
| **Enum** | `ApplicationStatus` | only real values, and only allowed steps |
| **Collections** | `ArrayList` for lists of results, `HashSet` for "seen already" | the right one for each question |

**One example to explain in detail:** `OpportunitySource` is an interface. `HttpSource` is an abstract class
that implements it and does the download. `OpenInternSource` extends `HttpSource` and only says which address to
open and how to read the answer.

## Demo in five minutes

Prepare: start the program once, run `create-admin.bat`, and register one student. Keep the internet off
unless you want to show collecting.

1. **Guest (1 min):** "Explore without an account". Search `intern`, choose a filter, open a listing. Show
   the source, "Not stated" and the Ethiopian date.
2. **Student (1.5 min):** log in, save the listing, add `CV, Transcript` to the checklist, record an
   application. Show the dashboard.
3. **Administrator (1.5 min):** open Review and explain why an announcement is there. Hide the saved
   listing with a reason. Show History.
4. **Student again (30 s):** the warning is in Notifications, and the own record is still there.
5. **Backups (30 s):** make a backup and show how each file is checked.

For step 3, run `process-samples.bat` before, so that Review is not empty.

## Questions that may come

- **Why JSON and not a database?** One computer and a few thousand records. The files can be read by a
  person, and the interface `Repository` allows a database later.
- **Why Swing?** It is part of the JDK, so nothing has to be installed.
- **Does it apply for the student?** No. It keeps a record. The student applies with the organization.
- **What if the program reads something wrong?** The original text and link are always kept. Unclear
  values are shown as "Not stated" or "Please check". The accuracy on real posts is not measured yet.
- **Why is Telegram off?** Another folder still collects with the same bots, and Telegram gives each post
  only once. Both routes are built and tested.
- **How do you know that it works?** 557 automatic tests, and a complete round by hand in the window.
