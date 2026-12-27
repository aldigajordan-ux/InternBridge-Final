# Build guide, short version

147 classes in 8 packages, about 22,600 lines, and 557 tests.

## The packages

| Package | Its job | Look at these first |
|---|---|---|
| `model` | What the program knows: users, listings, applications | `User`, `Student`, `Opportunity` |
| `storage` | JSON files, backups, locks | `Repository`, `JsonRepository`, `BackupService` |
| `service` | The rules of the program | `SearchService`, `AccountService`, `OpportunityProcessor`, `ModerationService` |
| `source` | Where announcements come from | `OpportunitySource`, `HttpSource`, `OpenInternSource` |
| `app` | Start-up, shared by both programs | `AppServices`, `CollectionRunner` |
| `gui` | The window | `GuiMain`, `MainPanel`, `Screen`, `ListScreen` |
| `ui` | The console menus | `Menu`, `StudentMenu`, `AdminMenu` |
| `exception` | Problems that the program expects | `InvalidInputException` |

    window (gui)  --+
                    +-->  service  -->  storage  -->  JSON files
    console (ui)  --+        |
                             +-->  source  -->  OpenIntern, Telegram

The window and the console call the same services. So a rule is written once and is the same in both.

## The way of an announcement

1. A source gives a `RawAnnouncement`. `CollectionService` stores the original text first.
2. `OpportunityExtractor` reads the details. What it does not find stays "Not stated".
3. `OpportunityClassifier` chooses type, field and audience. `OpportunityValidator` checks the values.
4. `DuplicateDetector` looks for the same opportunity from another source.
5. `SuspicionDetector` looks for requests for money. Only those wait for an administrator.
6. The `Opportunity` is saved, and students can find it.

## A click in the window

1. The screen reads the boxes and starts a `BackgroundTask` (a `SwingWorker`).
2. `work()` calls a service in the background, so the window does not freeze.
3. `succeeded()` or `failed()` runs in the event thread and changes the screen.

## Safety

- Passwords: a salted PBKDF2 hash, 600,000 rounds. Never the password itself.
- Permissions are checked in the services, not only by hiding buttons.
- Files: write a temporary file first, then replace the old one in one step.
- Damaged files are reported and never overwritten.
- Backups have a fingerprint (SHA-256) for each file. A restore copies the present data aside first.
- Only one program collects, decides or restores at a time (`DataLock`).

## The files in `data`

| File | Contents |
|---|---|
| `students.json`, `administrators.json` | accounts |
| `opportunities.json` | listings |
| `announcements.json` | the original texts |
| `saved.json`, `applications.json`, `notifications.json` | the records of students |
| `moderation.json` | every decision of an administrator |
| `sources.json` | the last collection of each source |

## Tests

JUnit 4. Each test has its own temporary folder. The screen tests press the real buttons without showing a
window. Sources, tokens and posts are invented, so no test needs the internet.
