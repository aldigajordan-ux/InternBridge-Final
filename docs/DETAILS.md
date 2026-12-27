# InternBridge in detail

The short version is the `README.md` one folder higher. This file describes every page, console choice, rule
and data file. All commands and files are in the main folder of the project.

**Telegram is switched off in this folder.** The Stage 9 folder collects from Telegram, and two folders
must not use the same bots. See "Telegram is switched off here".

Every listing shows its source. Listings from "Sample data" are made up.

## Run it

You need JDK 21 or newer (`javac -version` shows yours). Only collecting needs the internet.

To start with real listings only, run `collect` in a fresh folder **before** the first start of
the program. Otherwise the program first copies eight made-up samples (source: "Sample data").

| | Windows | Linux or macOS |
|---|---|---|
| Start the window | double-click `run-gui.bat` | `sh run-gui.sh` |
| Start the console program | double-click `run.bat` | `sh run.sh` |
| Run the tests | double-click `test.bat` | `sh test.sh` |
| Create the first administrator | double-click `create-admin.bat` | `sh run.sh create-admin` |
| Collect real listings (needs internet) | double-click `collect.bat` | `sh run.sh collect` |
| Try this version with a copy of your data | drag your `data` folder onto `test-my-data.bat` | see below |
| Make a backup now | double-click `backup.bat` | `sh run.sh backup` |
| Bring back a backup | double-click `restore-backup.bat` | `sh run.sh restore` |
| Compare with your own answers | double-click `check-accuracy.bat` | see below |
| Process the sample announcements | double-click `process-samples.bat` | `sh run.sh process-samples` |

The tests should end with `OK (557 tests)`: the 331 from Stage 9, unchanged, 37 from GUI stage 1,
44 from GUI stage 2, 36 from GUI stage 3, 46 from GUI stage 4, 38 from GUI stage 5
and 25 from GUI stage 6.
On Linux, `test.sh` runs them twice: the second time with the line ends of Windows.
The tests never use the internet.
If Amharic appears as squares on Windows, use Windows Terminal. The stored data is still correct.
Some older Windows consoles also cannot read typed Amharic. If that happens, type names in Latin letters.

## The window

| Screen | What you can do |
|---|---|
| Welcome | See up to three listings from Ethiopia or Telegram, log in, go to the registration |
| Create account | Fill in the form. Every mistake stands under its box. Nothing is stored until all is right |
| Discover | Search and filter all listings. No account is needed |
| Details | Everything that is stated about one listing, its links, and your own records |
| Dashboard | Your numbers, deadlines, newest records, newest listings and notifications |
| Saved opportunities | Your saved listings, their deadlines and status, and the document checklist |
| My applications | Your application records: status, notes, checklist, links |
| Notifications | Read them, mark them as read, open the listing or your record |
| My profile | Change your name, studies, skills and password |

The last four and the student dashboard need a student account. A guest who opens one goes to the login
first, and then the page opens. "Log out" is at the bottom left.

- An account works in both programs, and also in the Stage 9 console.
- `Tab` goes to the next box, `Enter` sends the form. "Show" makes a password readable.
- Logging out empties all boxes, because several people may use one computer.
- The black window behind it shows technical messages. It closes together with InternBridge.
- There is nothing to install: Swing is part of the JDK.

Administrators have the pages Dashboard, Discover, Review, Hidden and joined, Sources, History and
Backups. They are explained in "The administrator pages".

**Discover**

- All filters must fit together. `Alt+O` switches "Only Ethiopia and Telegram" on and off.
- "Town in Ethiopia" finds Amharic and Latin names. A listing whose country is not stated stays in the
  results, and its country stays "Not stated". A town with another stated country is left out.
- "Telegram (all)" means every channel and every forwarded post.
- Signs: Active, Old (a Telegram post without a deadline, older than 45 days), Expired, Closed (the
  source does not offer it any more), and "Please check" for uncertain details.
- "Back" keeps the words, the filters and the page.

**Details**

- "Not stated" means that the listing in InternBridge does not have this detail. OpenIntern gives very few.
- "Documents" always points to the original announcement, because InternBridge does not collect them.
- The Ethiopian date with "(calculated)" is counted from the other one. The words of the announcement
  are shown separately.
- Only web pages and email addresses can be opened, never files or programs.
- Saving and "I have applied" need a student account. After the login you come back to the listing.

**Dashboard**

- Every number is counted in your files each time the page opens. Nothing is estimated.
- "Upcoming deadlines", "Closing within 7 days" and "Documents not ready" are about saved listings that
  are still open and that you have not recorded an application for.
- "Waiting for a result" means Applied, Under review or Interview.
- "Recently published" shows the newest active listings, not recommendations. "Found 2 days ago" means
  that the source states no publication date, so this is the day on which InternBridge found it.

**Notifications**

- They are made when you log in and when you open the page, with the same rules as in the console.
  **InternBridge sends no email, SMS or phone messages**, and nothing runs in the background.
- Kinds: deadline soon, expired, warning (hidden), visible again, new for you, system notice.
- They stay unread until you press "Mark as read" or open what they are about. In the console, opening
  the list marks all of them.
- There is no notification for a change of an application, because only you change its status.

**My profile**

- The console also has `M` on its search screen, which lists everything that matches the profile. The
  window shows these listings only in the notification "New for you".
- The email cannot be changed yet, and there is no "forgot password".
- A click on a skill removes it.
- Before typed text is lost by logging out or closing the window, InternBridge asks.

**Saved opportunities**

- What is still open comes first, with the nearest deadline at the top. Expired, closed and hidden
  listings, and those that no longer exist, come last. Your record of them stays until you remove it.
- Click a card to see it on the right. "Listing details" and then "Back" bring you to the same card.
- "Remove from saved" asks first if a checklist would be lost.

**Documents to prepare**

- **It is only a checklist. InternBridge stores the names, never a CV, a transcript or another file.**
- Tick a document when it is ready. "Edit" changes its name or removes it.
- A checklist belongs to a saved listing. The same one is shown in "My applications".

**My applications**

- InternBridge never sends an application and never hears from an organization. You keep the record.
- "New status" offers only the steps that are allowed, for example not from Interview back to Applied.
  Accepted, Rejected and Withdrawn are final. "Correct a wrong status" is for mistakes.
- Only the present status and its date are stored, so there is no list of earlier statuses.
- While notes are not saved, no other record opens.

## The administrator pages

Log in with an administrator account. Create the first one with `create-admin.bat`. Guests and students
cannot open these pages, and the services behind them check the account again.

| Page | What it is for |
|---|---|
| Dashboard | Counts of all listings, what to look at first, the state of the sources, the latest decisions |
| Review | Only uncertain announcements: why they are here, what was read, the original text, your decision |
| Hidden and joined | Everything that students do not see, and the button that brings it back |
| Sources | OpenIntern and the two Telegram routes: last success, last run, problems. "Collect now" |
| History | Every decision: what, about which listing, why, when and by whom |
| Backups | All backups, checked file by file. Make one, or restore one |
| Manage this listing | From the details of a listing: hide, restore, join to another one, separate |

- **Ordinary listings appear by themselves.** Nobody has to approve them.
- Every decision needs a reason. Hiding, joining and blocking also ask in a small window. Every one can
  be undone, and nothing is deleted.
- "Ready" means that this folder may use the source. "Worked last time" is shown only after a collection
  that really worked.
- **Restoring** takes everybody back to that time. You type RESTORE and confirm. The backup is checked,
  the present data is copied to `backups/before-restore-...`, and only then the files are replaced. After
  that everybody is logged out. Close other windows of InternBridge before.

**Collecting in the window** (page Sources, "Collect now")

- It uses OpenIntern: the public daily file, with the same rules as `collect.bat`.
- The page shows the step, the time and then the result: Received, Skipped (we had them already),
  Processed (students can find them), Flagged (uncertain, on the page Review) and Failed.
- You can use the other pages meanwhile. A second collection, decisions and backups wait. There is no stop
  button. If you close the window, the program asks first, and nothing that is stored gets lost.
- If a source fails, the page says why. Everything from before stays, and you can try again.

**Backups in the window**

- Every backup is compared file by file. "Now" shows how many records the present data has, so you see
  what would change.
- A backup that is not complete, or that was changed, cannot be restored. It is checked again right before
  the restore.
- If a restore stops in the middle, for example because the power fails, the data is not used. The next
  start finishes the restore first and tells you.

Only in the console program: the list of students, adding an administrator, changing the password of an
administrator, and sending a notice to all students. Only as separate files: `create-admin.bat`,
`check-accuracy.bat`, `process-samples.bat`, and `restore-backup.bat`, which also works when the accounts
are damaged and nobody can log in.

## Coming from Stage 9 or 8

This is a separate folder without any data. Your old folders are not changed and still work.
The check was made with data of the Stage 9 program, but not with your real data.

1. Unzip it next to the old folder, for example as `C:\InternBridge`.
2. **Copy** (do not move) the folder `data` of Stage 9 into the new folder. Do it when no collection is
   running, for example not at the full hour. If the new folder has a `data` already, rename that first.
3. Double-click `test-my-data.bat`. It makes one more temporary copy, prints PASS or FAIL, and deletes it.
   If it does not say `EVERYTHING PASSED`, delete the copied `data`. The one of Stage 9 was only read.
4. Keep `collect.bat` and the hourly task in your Stage 9 folder. Telegram stays switched off here.

The JSON files keep their form. You can try the window without your data too: a first start in
an empty folder copies eight made-up samples.

## Backups

- Every day, the first start or collection copies all data files into the folder `backups`, next to
  `data`. The newest seven are kept. Damaged data is never copied.
- An older backup is removed only if the newest one is complete and still has most of the records.
- **To bring one back:** use the page Backups, or close all windows and start `restore-backup.bat`. The present
  data is first copied to a folder `before-restore-...`, which is never removed by the program.
- If a restore is interrupted, the program refuses to use the data and finishes the restore at the
  next start.
- What was added after the backup is not in it, also new Telegram posts. You find it in the
  `before-restore-...` folder.
- Backups hold names, emails and password hashes. **Do not share them or upload them to GitHub.** They
  are on the same disk as the data, so copy one to a USB stick from time to time.

## Accounts

- Guests can browse. Registering creates a **student** account.
- The first **administrator** is created with the command above. It works only once.
  After that, an administrator adds others from the administrator menu.
- Passwords are typed hidden in a terminal. In an IDE they are visible, and the program says so.
- Only a salted PBKDF2 hash of each password is saved, never the password.
- There is no "forgot password" yet.
- `data` holds names, emails and hashes. Do not hand it in or upload it to GitHub.

## Open it in an IDE

1. Open the `InternBridge` folder as a Java project.
2. Mark `src` as the source folder and `test` as the test folder.
3. Add the three files in `lib` to the build path.
4. Set the working directory to the `InternBridge` folder, then run
   `internbridge.gui.GuiMain` (window) or `internbridge.Main` (console).

## Folders

| Folder | Contents |
|---|---|
| `src` | The program |
| `test` | JUnit 4 tests |
| `lib` | Gson 2.10 (JSON), JUnit 4.13.2 and Hamcrest 1.3 (tests only) |
| `sample` | Made-up listings copied on the first start |
| `data` | Created by the program |
| `backups` | Copies of `data`, made by the program |
| `telegram-collector.txt` | May this folder collect from Telegram? Now: off |
| `accuracy` | Your real posts with the right answers, and three invented examples |

## Search and filter

Choose 1 on any menu. No account is needed.

| Type | To |
|---|---|
| `S` | search words in the title, organization, description, place, field, skills and type |
| `T` `L` `W` `A` | filter by type, location, work arrangement or audience |
| `E` | choose active, expired or both (at first only active ones are shown) |
| `C` | clear everything |
| a number | open that listing |
| `B` | go back |

- Filters add up: a listing must pass all of them. Enter or 0 switches one filter off.
- Capital letters do not matter. Every word must be found, in any order.
- Words of up to three letters must match a whole word, so `IT` does not find "with".
- **Order:** 1. listings that state Ethiopia or came through Telegram, 2. all others, 3. `[OLD]` Telegram
  posts, 4. expired ones. In each group the nearest deadline comes first, then the newest.
- Coming through Telegram changes only the order. The country stays "Not stated" unless the post states it.
- `O` shows only Ethiopia and Telegram. Typing it again shows everything.
- `[OLD]`: a Telegram post without a deadline, announced more than 45 days ago. It may be over.
- "Addis Ababa" also finds "አዲስ አበባ". The same works for some other towns.
- Location, type and work filters show only listings that state a match. The audience filter
  also keeps listings that do not say who they are for.

## Saved listings, applications and notices

These need a student account. Open a listing from the search screen, then type:

| Type | To |
|---|---|
| `S` | save the listing, or remove it from your saved list |
| `D` | keep a checklist of documents to prepare (names only, no files; save the listing first) |
| `A` | record an application you have already sent, or open its record |

- **InternBridge never sends an application.** You apply with the organization, then keep a record here.
- One listing has one application record. Recording it again is refused, so nothing is overwritten.
- A wrong status can be corrected. The program asks first; the notes and application date stay.
- Notices appear when a saved listing closes within 7 days, unless you recorded an application.
  They are checked when you log in and when you open Notices. Nothing runs in the background.
- An administrator can send one notice to every current student (choice 5).
- **New for you:** when new listings match your field of study or skills, you get one summary at
  login. Each listing is announced to you only once. `M` on the search screen shows all that match.
- If a listing that you saved or applied for is hidden, you get one warning with the reason. Your
  own records stay.

| File in `data` | Contents |
|---|---|
| `saved.json` | who saved what, with the document checklist |
| `applications.json` | application records |
| `notifications.json` | notices, read and unread, and which listings each student was told about |
| `moderation.json` | every decision of an administrator |

A damaged file is reported and left unchanged. Put back a copy, or move the file away to start it again.

## For administrators (console)

Normal listings need **no approval**. An administrator looks only at the few that are uncertain.

| Choice | What it does |
|---|---|
| 1, then open a listing | `H` hide, `R` restore, `J` join a copy to another listing, `T` separate, `Y` its history |
| 6 | uncertain announcements: the reason, the original text and what was made from it |
| 7 | everything that is hidden or joined, to undo it |
| 8 | the history: who, what, when and why |
| 9 | channels from which no student may forward posts |
| 10 | does each source work? OK, LATE, PROBLEM or POSSIBLE LOSS, with the latest events |

- **Every decision needs a reason** and can be undone. Undoing adds a line to the history. Nothing is deleted.
- **Joining** only hides the copy behind the main listing. Saved lists, checklists and applications
  are not changed, and separating brings back exactly what was there.
- **Posts that ask for money** are the only listings that wait. "Pay a registration fee of 500 birr" is
  hidden until somebody looks. "No registration fee" and "salary 9000 birr" are fine. The program can be
  wrong in both directions, so a person decides. Listings from before Stage 8 are not checked again;
  `test-my-data.bat` names those that seem to ask for money.
- **While a collection is running**, no decision is possible, and the other way round. Both are separate
  programs, so they use a lock of the operating system (`data/collecting.lock`).
- **The student inbox** takes 10 posts from one person in each collection. The person is told, and
  nothing about them is stored.

## Collecting from OpenIntern

`collect` downloads the public daily file of [OpenIntern](https://openintern.dev), stores the
announcements, processes them, and prints how many were received, skipped, processed, flagged and
failed. Anyone can run it. No administrator is needed, and nothing waits for approval.

- **Again on the same day:** only a small file is read, because nothing has changed.
- **No internet:** the program says so. All listings stay, and students can go on working.
- **A job that is gone from the list** is marked `[CLOSED]`. Saved lists keep it.
- **A job that OpenIntern withdraws** is deleted, because its rules require that.
- **Progress** is kept in `data/sources.json`. If that file is damaged, collecting stops with a
  message and the rest works. Move the file away to start again; no listing is doubled.

**Rules we follow** ([DATA.md](https://github.com/dnexdev/openintern/blob/main/DATA.md)): we do not
call the API, because robots.txt asks programs not to. We store titles, companies, places, dates
and links, but never the excerpts. We must refresh at least once a week.

**Good to know:** OpenIntern lists mostly jobs in the United States and other countries. It states
no deadlines and does not say whether students from Ethiopia may apply. Check the original page.

## Telegram

### Telegram is switched off here

The file `telegram-collector.txt` says `off`. As long as it does, neither the window nor `collect.bat` of
this folder contacts Telegram, **also when your bot tokens are set in Windows**. If the file is missing or
unclear, that also means off. **Please do not change it now.** Telegram gives each post only once, so two
folders would take posts away from each other. Only later, when Stage 9 has stopped for good (also its
hourly task), "on" is written there: see `TELEGRAM-MIGRATION.md`. The rest of this chapter describes the routes for that time.

There are two routes with two different bots. Without them, everything else still works.

| Route | Bot | What it reads |
|---|---|---|
| Telegram channels | first bot | new and edited posts of channels in `telegram-channels.txt` |
| Telegram inbox | second bot | posts that students forward to it in a private chat |

### Set it up once (Windows)

1. In Telegram, open **@BotFather**, send `/newbot` and follow the questions. Do it twice, for
   example "InternBridge Channels" and "InternBridge Inbox". You get one token for each bot.
2. Press the Windows key, type **environment variables** and open
   **Edit environment variables for your account**.
3. Under "User variables", choose **New** twice:

   | Variable name | Variable value |
   |---|---|
   | `INTERNBRIDGE_CHANNEL_BOT_TOKEN` | the token of the first bot |
   | `INTERNBRIDGE_INBOX_BOT_TOKEN` | the token of the second bot |

4. Choose OK, and close all open Command Prompt windows.
5. Make a channel of your own. In its settings, add the **first** bot as an administrator.
6. Copy `telegram-channels.example.txt`, name the copy `telegram-channels.txt`, and write the name of your channel on a new line, like
   `@my_test_channel`.

To check without showing a token, open a **new** Command Prompt and run:

    if defined INTERNBRIDGE_CHANNEL_BOT_TOKEN (echo set) else (echo missing)

When you unzip a newer version, copy your `data` folder and your `telegram-channels.txt` into it.

**A token is a password.** Never send it to anyone, and never write it in a file of the project, a
chat or a screenshot. If somebody saw it, send `/revoke` to @BotFather and use the new one.

### Good to know

- Telegram keeps waiting posts for only **24 hours**. Collect every hour. After a longer break,
  `collect` prints POSSIBLE LOSS with the time that may be missing.
- A bot cannot read posts from before it joined, or channels it has not joined.
- Forwarded posts show facts and the original link, not the whole text. Nothing about the student
  is stored. Listings say "Forwarded by a student".
- Text inside a picture cannot be read. Telegram does not tell bots when a post is deleted.
- Never run one bot in two programs, or on two computers, at the same time.

## Every hour without you (Windows)

This belongs to the Stage 9 folder. Do not make a second task for this one.
Open a Command Prompt and run this once, with your own folder. `/F` replaces an older schedule:

    schtasks /Create /F /TN InternBridge /SC HOURLY /TR "\"C:\InternBridge-Stage9\collect.bat\" quiet"

The computer must be on and you must be signed in. The result is written to `collection-log.txt`.
If the log says that a token is missing, sign out of Windows and in again.
To stop it: `schtasks /Delete /TN InternBridge`.

## From announcement to listing

`process-samples` sends ten made-up announcements through the same steps that real ones will use:

1. **Store** the original in `data/announcements.json`.
2. **Extract** the details by looking for labels such as `Deadline:`. One post can hold several jobs.
3. **Classify** the type, field and audience from words in the text.
4. **Validate**: a value that cannot be right is taken out and becomes "Not stated".
5. **Compare** with the listings we have. The same opportunity gets one more source, not a second listing.
6. **Save** the listing. Students can find it at once; no administrator is needed.

- Uncertain listings are shown with the note "nobody has checked these details yet".
- A post without a recognizable opportunity makes no listing, but stays stored for review.
- A failed announcement stays stored and is tried up to three times.
- Running it again changes nothing. To see everything again, delete the `data` folder
  (this also deletes accounts and saved lists).

You can try your own text: change a `text` in `sample/sample-announcements.json` and run it again.
Then run the tests on a fresh copy, because one test checks the original samples.

## Ethiopian dates

- "Tahsas 30, 2019 E.C." and "ታህሳስ 30/2019" become 2027-01-08. Students see both dates.
- A date is converted only when the name of the Ethiopian month is written, with a day and a year.
- "20/04/2019 E.C.", a missing year, or two dates that disagree are not converted. The student sees
  "Not clear" and the words of the announcement.

## Accuracy on real announcements

Nobody has measured this yet. To do it, fill in `accuracy/real-posts.txt` (the rules are in the file),
then start `check-accuracy.bat`. The file `invented-examples.txt` only shows how the tool works.

## Try this to see that it works

1. Choose 2 and register. Fill in your profile and add skills such as `Java, SQL`.
2. Log out, quit, start the program again and log in. Your profile is still there.
3. Open `data/students.json`. You will find a long hash, but not your password.
4. Try to register the same email again in CAPITALS. It is refused.
5. Create the administrator, log in with it and compare the two menus.
6. As a guest, choose 1, then `S` and `java`. Then `C`, `T`, `1`, `L` and `addis` to combine filters.
7. Choose `E`, then 2. The laboratory internship appears last, marked `[EXPIRED]`.
8. Log in as a student, open a listing, and use `S`, `D` and `A`. Then look at choices 7 and 8.
9. To see a deadline notice now, save the Remote Research Assistant and quit. In
   `data/opportunities.json`, change its deadline to a date in the next 7 days. Log in again.
10. Run `process-samples`, then start the program and search for `mobile`, `packaging` and `accountant`.
11. As an administrator, hide a listing that a student has saved. Log in as the student and read the
    notice. Restore the listing and log in as the student again.
