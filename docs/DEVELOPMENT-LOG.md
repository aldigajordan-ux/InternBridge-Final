# Development log

## GUI stage 7 (26 December 2026): final integration

**No program code changed.** The folders `src`, `test`, `lib` and `sample` are the same as in GUI stage 6,
which passed all 557 tests and the manual checks on Windows. No integration mistake was found.

**Added:** a short `README.md`, `docs` (build guide, presentation, details, Telegram plan, screenshots),
`.gitignore` and `.gitattributes`. `telegram-channels.txt` is now private, so the project has
`telegram-channels.example.txt` instead.

**Checked on Linux**
- One round through the whole window, on data that the real Stage 9 program had made: log in with the old
  password, saved listings, checklist, application, notifications, profile, registration, search, details,
  saving, review, hiding, the warning for the student, history, a real OpenIntern collection (808 received,
  0 failed), backup and restore.
- `test-my-data` on the same Stage 9 data: all 25 checks. The data was not changed.
- A fresh Git clone: compiled, tested and started. The tests also pass with the date set to April 2027.

**Not checked:** the real Stage 9 data, live Telegram, and this exact ZIP on Windows.

## GUI stage 6 (26 December 2026): collecting and backups

**Found first.** Collecting, backups and restoring worked already in stage 5, with the services of stages 6
to 9. They were not written again. But nothing stopped this folder from using the Telegram bots: with the
tokens set in Windows, "Collect now" and `collect.bat` would have taken posts away from Stage 9.

**New**

| Class | Its job |
|---|---|
| `TelegramSwitch` | Reads `telegram-collector.txt`. Only "on" switches Telegram on. Delivered with "off" |
| `WatchedSource` | A source around the real source. It tells the window each step and changes nothing |
| `CollectionPanel` | The step, the time and the result on the page Sources |

**Changed**

| Class | What is new |
|---|---|
| `RealSources`, `Main` | No Telegram source is created while the switch is off, in the window and in the console |
| `CollectionRunner`, `CollectionProgress`, `SourceRecord` | Steps, a result after each source, "switched off", refuses after a restore that is not finished |
| `BackupService`, `AdminBackupService` | `inspectData`: what is in use now, in the form of a backup. It only reads |
| `StartCheck`, `GuiMain` | The window also tells when a stopped restore was finished |
| `SourcesScreen`, `BackupsScreen`, `AdminDashboard` | The new texts, the comparison with the present data, clearer results |

`CollectionService`, all sources, `ModerationService`, the JSON files and the form of the backups did not
change.

**Checked**
- 557 tests, twice. None of the 532 older tests was changed.
- With two invented tokens and the switch off, only OpenIntern is created and used, also in the console.
- The window answered within 2 seconds during a long collection, backup and restore (test limit).
- Failed sources, a damaged file in the middle of a collection, a stopped backup and a stopped restore.
- Consoles of Stage 9 and this version: the same output and files in 18 situations. The only difference is
  the new sentence when tokens are set and the switch is off.
- 30 planted mistakes: 28 were noticed at once. Tests were added for the other two.
- Five test data folders: `test-my-data` passed all 25 checks, and the folders did not change.
- The real window with mouse and keyboard, with one real OpenIntern collection in a copy of test data.

**Known limits**
- Not tested on Windows yet, and not with the real data (postponed until all stages are finished).
- Telegram was not used at all in this stage.
- OpenIntern comes in one file, so there is no exact percentage while it is read, only steps.
- A collection cannot be stopped with a button.

## GUI stage 5 (26 December 2026): the administrator pages

**Added behind the window** (the output of the console and the JSON files do not change)

| Class | New |
|---|---|
| `AdminService`, `AdminSummary` | New: read and count for the pages. Every method checks the account. It never writes |
| `ReviewItem`, `ReviewFilter`, `ListingRecord`, `HistoryItem` | New: an announcement, a listing or a decision with everything that belongs to it |
| `AdminBackupService` | New: only administrators, and never during a collection. `BackupService` does the work |
| `BackupService`, `BackupReport` | `inspectAll`: checks every file of every backup without changing anything |
| `CollectionRunner`, `CollectionProgress`, `SourceRecord` | New: collecting from the window, with the same lock and daily backup |
| `RealSources` | New: the choice of the sources, moved out of `Main` so that both programs share it |
| `TelegramSettings`, `AppServices` | `getApprovedChannels`; the new services |

`ModerationService` did not change. The window calls the same methods as the console.

**New in `gui`:** `AdminDashboard`, `ReviewScreen`, `NotShownScreen`, `ManageScreen`, `SourcesScreen`,
`HistoryScreen`, `BackupsScreen`, `Decision`, `DecisionPanel`, `AdminParts`, `ListScreen`, `ChoiceCard`,
`ManageOpener`, `PlaceOpener`.

**Changed in `gui`:** `RecordsScreen` and `RecordCard` now share their list with the new pages (`ListScreen`,
`ChoiceCard`). `MainPanel`, `Navigator`, `Place`, `Screen`, `SideBar`, `HomeScreen`, `DetailsScreen`, `Questioner`,
`DialogQuestioner`, `FocusFinder`, `LineIcon`.

**Checked**
- 532 tests, twice. None of the 494 older tests was changed.
- Guests and students are refused by all 16 methods that were tried directly, without the window.
- A restore was stopped at every single step: afterwards the data was always complete, old or new.
- Consoles of Stage 9 and this version: the same output and files in 18 situations.
- Five test data folders: `test-my-data` passed all 25 checks, and the folders did not change.
- 36 planted mistakes: 29 were noticed at once. Checks were added for six. One changes nothing.
- The real window was used with mouse and keyboard in two sizes. One collection from the real OpenIntern
  file worked from the window (756 received, 33 processed, 0 failed) in a copy of test data.
- Mistakes found and corrected: the word RESTORE stayed in the box for the next time; after a fast click
  the keyboard stayed on "Make a backup now"; the dashboard did not name a source problem.

**Known limits**
- This stage was not yet tested on Windows, not with the real data, and not with live Telegram bots.
- The pages for students, new administrators, administrator passwords and notices to all are only in the
  console.
- The approved Telegram channels and tokens cannot be changed in the window.
- The review list shows 40 at a time. The others move up.
- A collection cannot be stopped with a button. Closing the window stops it; nothing stored gets lost.

## GUI stage 4 (25 December 2026): dashboard, notifications and profile

**Added to the services** (the output of the console and the JSON files do not change)

| Class | New |
|---|---|
| `DashboardService`, `DashboardSummary` | New: count and sort the records of one student. Only reading |
| `NoticeRecord`, `NoticeFilter` | New: a notice with its listings and records; the choices above the list |
| `NotificationService` | `checkAll`, `markAsRead` for one notice, `findRecords`, `connect` |
| `AccountService` | `refresh`, `findProfileProblems`, `updateProfile` with a form, `findPasswordProblems` |
| `Student` | `copyFrom`. A changed skill list is a new set |
| `DisplayText` | Notices without the console hint; "2 days ago" |

**Protection of accounts.** A change stores the whole student. Before, a window that was open for a long
time could bring old values back, for example an old password after a change in the console. Now every
change reads the stored student first, and only one change runs at a time.

**New in `gui`:** `Dashboard`, `EntryRow`, `RecordOpener`, `NoticesScreen`, `NoticeCard`, `ProfileScreen`,
`ProfileCard`, `AboutCard`, `SkillsCard`, `PasswordCard`, `Questioner`, `DialogQuestioner`, `FocusFinder`.

**Changed in `gui`:** `MainPanel`, `Navigator`, `Place`, `Screen`, `SideBar`, `HomeScreen`, `GuiMain`, `StyledButton`,
`LineIcon`, `Theme`, `ListingOpener`, `RecordsScreen`, `ApplicationsScreen`, `DetailsScreen`, `RegisterScreen`.

**Different from the picture:** no "Matching your profile" card. The same listings are in the notification
"New for you", where they can be opened.

**Checked**
- 494 tests, twice. None of the 448 older tests was changed.
- Consoles of Stage 9 and this version: the same output and files in 18 situations.
- Five test data folders: the numbers of the dashboard are the numbers of the records.
- 39 planted mistakes: 29 were noticed at once. Tests were added for nine. One changes nothing.
- The real window was used with mouse and keyboard in two sizes. Mistakes found and corrected: after
  "Save changes" the keyboard jumped to a skill, and Enter removed it; the same listing opened again lost
  a half written application; reading and saving the profile at the same moment could mix old and new.

**Known limits**
- This stage was not yet tested on Windows, and not with the real data of the user.
- `M` of the console search (everything that matches the profile) has no page in the window.
- The email cannot be changed, and an account cannot be deleted.
- There is no notification about an application itself, because only the student changes it.
- The administrator still has only a simple first page. That is GUI stage 5.

## GUI stage 3 (25 December 2026): saved listings, applications and the checklist

**Added to the services** (the console and the JSON files do not change)

| Class | New |
|---|---|
| `ActivityRecord` | New: a saved item or an application together with its listing. Only for reading, never stored |
| `StudentActivityService` | `findSavedRecords`, `findApplicationRecords`, `addChecklists`, `renameDocument` |
| `ApplicationStatus` | `findNext()`: the allowed next statuses, from the old rule `canChangeTo` |
| `SavedOpportunity`, `RequiredDocument` | Another name for a document; `countReady()` |
| `DisplayText` | Words for a listing that is hidden or no longer exists |

**New in `gui`:** `RecordsScreen` (what both pages share), `SavedScreen`, `ApplicationsScreen`, `RecordCard`,
`ChecklistPanel`, `NotesBox`, `ProgressLine`, `ChangeTask`.

**Changed in `gui`:** `MainPanel` checks the login in one place. `Navigator`, `Place`, `SideBar`, `HomeScreen`,
`DetailsScreen`, `ListingCard`, `LinkOpener`, `LineIcon`, `StyledButton`, `ChoiceBox`, `Theme`.

**Different from the picture:** there is no "What happened so far". The files hold only the present status
and its date, and the JSON form should not change.

**Checked**
- 448 tests, twice. None of the 412 older tests was changed.
- Consoles of Stage 9 and this version: the same output and files in 18 situations.
- Five test data folders: the window shows every saved listing and every application.
- 37 planted mistakes: 33 were noticed at once. Tests were added for three. The last one is a
  protection for a moment too short to test: a count that arrives after the logout.
- The real window was used with mouse and keyboard in two sizes. This showed four mistakes that the
  tests could not see, all corrected: pages opened scrolled down, the keyboard jumped to the side bar
  after a change, a question was below the visible part, and signs were cut in a small window.

**Known limits**
- This stage was not yet tested on Windows, and not with the real data of the user.
- Opening the browser could not be tested here.
- Notes that are not saved are lost by logging out or closing the window.
- Notices, the dashboard with deadlines and the profile come with GUI stage 4.

## GUI stage 2 (24 December 2026): discovering opportunities and details

**Added to the services** (the console does not change)

| Class | New |
|---|---|
| `SearchCriteria` | Country, town, field, organization, deadline and source |
| `SearchService` | These filters, `findTowns()`, `findChoices()`. `groupOf` is public for the headings |
| `DeadlineFilter`, `FilterChoices` | New: the deadline choices, and what the lists offer |
| `StudentActivityService` | `recordApplication` also takes the day as text, with the same rules |
| `EthiopianDate` | `of(date)`: the Ethiopian day for one of our days |
| `DisplayText` | Status, warnings and dates in words |

**New in `gui`:** `DiscoverScreen`, `DetailsScreen`, `ListingCard`, `ListingOpener`, `ChoiceBox`, `LinkOpener`.

**Different from the picture:** the filters stand on the left side, as asked for, and not above the results.

**Checked**
- 412 tests, twice. None of the 368 older tests was changed.
- Consoles of Stage 9 and this version: the same output and files in 18 situations.
- Four test data folders (740 to 742 listings): the filters lose no listing.
- Both calendar directions agree for every day from 1960 to 2059.
- 31 planted mistakes: 27 were noticed at once. Tests were added for the other four.
- The tests found one real mistake: an old hint stayed on the login page. It is corrected.

**Known limits**
- Not yet tested on Windows, and not with the real data of the user.
- Opening the browser could not be tested here. If it fails, the address is shown.
- Listings have no place for required documents, so the details say "Not collected".
- The saved list, the document checklist and status changes come with GUI stage 3.

## GUI stage 1 (24 December 2026): window, login, registration

**Moved, without changing what it does**

| From | To | Why |
|---|---|---|
| `Main`: creating repositories and services | `app/AppServices` | The window needs the same objects |
| `Main`: daily backup, unfinished restore, samples | `app/StartCheck` | It must also happen before the window opens |
| `Menu` and `SearchMenu`: "Not stated", "5 days left", sources | `app/DisplayText` | One rule for both programs |

**Added to `AccountService`:** `findProblems(form)`, which checks a whole form at once, and
`registerStudent(form)`, which writes the account and the profile in one step.

**New:** the package `gui`. No file of the console or of the services uses it, and a test checks that.

**Not changed:** JSON files, all 331 tests of Stage 9, collecting, searching, moderation, all `.bat` files
of Stage 9.

**Checked**
- 368 tests, twice (line ends of Linux and Windows).
- The consoles of Stage 9 and of this version got the same input in 18 situations. Output and files
  were the same.
- An account made in the window worked in both consoles. Only `students.json` had changed.
- 25 planted mistakes: two were not noticed at first. One was a missing test, which was added. The
  other was a planted mistake that did not compile, and it was noticed after its correction.

**Known limits**
- Not yet tested on Windows. The letters look a little different there (Segoe UI).
- Not yet tested with the real data of the user.
- "Explore without an account" comes with GUI stage 2, because there is no search screen yet.
- `CollectionRunner` from the plan comes with GUI stage 6, when a screen needs it.
