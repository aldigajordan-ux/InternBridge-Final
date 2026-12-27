# InternBridge

InternBridge helps students all over the World especially Ethiopian to find internships and first jobs, and to keep track of their applications. It collects announcements from more than one source, reads the details, joins duplicates and shows where every listing came from.

A university project in **Java 21** with a window (Swing), a console program and JSON files. No database and
no framework.

![The student dashboard](docs/screenshots/05-student-dashboard.png)

## What it can do

| Students | Administrators |
|---|---|
| Search and filter without an account | See counts, problems and the latest decisions |
| Save listings and keep a document checklist | Check uncertain or suspicious announcements |
| Keep a record of their applications | Hide, restore, join and separate listings |
| Get deadline notices and matching listings | Collect new listings and see if each source works |
| Edit their profile and skills | Make, check and restore backups |

Ordinary listings appear by themselves. Nobody has to approve them.

## Install

You need **JDK 21 or newer**. Check with `javac -version`. If it is missing, you can install it, for example from
[Adoptium](https://adoptium.net), and open a new Command Prompt.

    git clone <address of this repository>

Or unzip the project. Nothing else has to be installed: the three libraries are in `lib`.

## Run

| | Windows | Linux or macOS |
|---|---|---|
| **Start the window** | double-click `run-gui.bat` | `sh run-gui.sh` |
| Run the tests | double-click `test.bat` | `sh test.sh` |
| Create the first administrator | double-click `create-admin.bat` | `sh run.sh create-admin` |
| Start the console program | double-click `run.bat` | `sh run.sh` |

The first start copies eight **made-up** listings, so you can try everything without the internet. Their
source is "Sample data". For ten more made-up announcements, start `process-samples.bat`.

### Set up an administrator

1. Start `run-gui.bat` once and close the window.
2. Double-click `create-admin.bat`. Type an email, a name, and a password with at least 8 characters, twice.
   You do not see the password while you type.
3. Start `run-gui.bat` and log in. The side bar now has Review, Hidden and joined, Sources, History and
   Backups.

`create-admin.bat` works only while there is no administrator. After that, an administrator adds others in
the console program. There is no "forgot password".

## Test

`test.bat` ends with **`OK (557 tests)`**. The tests use invented data and never the internet.

## Private data

Accounts, records and backups are only on your computer, in `data` and `backups`. Passwords are stored as
salted hashes (PBKDF2). `.gitignore` keeps these folders out of Git. **Never** add them with `git add -f`.
Bot tokens belong in the environment variables of Windows, never in a file of the project.

## Sources

- **OpenIntern**: "Collect now" on the page Sources reads the public daily file of
  [OpenIntern](https://openintern.dev), with its [data rules](https://github.com/dnexdev/openintern/blob/main/DATA.md).
- **Telegram** is built and tested, but **switched off** here (`telegram-collector.txt`), because another
  folder still collects with the same bots.
- **Sample data** is made up.

InternBridge never sends an application, and it sends no email or SMS. You apply with the organization.

## Known limits

- One computer, JSON files, no server. Two computers do not share their data.
- Nobody has measured yet how well real announcements are read. A missing detail is shown as "Not stated".
- OpenIntern has mostly jobs outside Ethiopia and states no deadlines.
- Nothing runs in the background. Notifications are made when a student logs in.
- Only in the console: listing students, adding administrators, changing an administrator password, and
  sending a notice to everybody.

## Read more

| File | For |
|---|---|
| [docs/BUILD-GUIDE.md](docs/BUILD-GUIDE.md) | How the program is built |
| [docs/PRESENTATION.md](docs/PRESENTATION.md) | Architecture, OOP concepts, a demo in five minutes |
| [docs/DETAILS.md](docs/DETAILS.md) | Every page, console choice, rule and file |
| [docs/TELEGRAM-MIGRATION.md](docs/TELEGRAM-MIGRATION.md) | Moving Telegram to this version later |
| [docs/DEVELOPMENT-LOG.md](docs/DEVELOPMENT-LOG.md) | What was built and checked in each stage |
| [docs/screenshots](docs/screenshots) | Pictures of the main pages, with invented accounts |

Libraries: Gson 2.10 (Apache 2.0); JUnit 4.13.2 (EPL 1.0) and Hamcrest 1.3 (BSD), only for the tests.
