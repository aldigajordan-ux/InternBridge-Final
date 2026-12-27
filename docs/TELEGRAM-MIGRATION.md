# Moving Telegram from Stage 9 to this version

**After the submission, not before.** Until then, Stage 9 is the only Telegram collector.

Plan about 30 minutes, and do all steps on one day: Telegram keeps waiting posts for only 24 hours.

1. **Stop Stage 9.** In a Command Prompt: `schtasks /Change /TN InternBridge /DISABLE`. Wait until no
   collection is running. Do not start `collect.bat` in the Stage 9 folder any more.
2. **Back up Stage 9** with its `backup.bat`.
3. **Copy its data.** Close InternBridge. In this folder, rename `data` to `data-old`, if there is one. Copy
   the folder `data` of Stage 9 here. Accounts that exist only in `data-old` are then not in use.
4. **Check it.** Double-click `test-my-data.bat`. Go on only if it says `EVERYTHING PASSED`.
5. **Copy `telegram-channels.txt`** from Stage 9 into this folder. The bot tokens stay in the environment
   variables of Windows. Do not write them anywhere else.
6. **Switch it on.** In `telegram-collector.txt`, change the last line from `off` to `on`.
7. **Try it once.** Double-click `collect.bat`. Both Telegram sources should work.
8. **New hourly task**, with your own path:
   `schtasks /Create /F /TN InternBridge /SC HOURLY /TR "\"C:\InternBridge\collect.bat\" quiet"`
9. **Keep the Stage 9 folder** as a copy for some weeks.

**Going back:** write `off` again, and enable the old task with
`schtasks /Change /TN InternBridge /ENABLE`. Posts that came in the meantime are only in this folder.

One test checks that the project is delivered with Telegram off. After step 6 it fails on your computer. That
is expected. Do not commit the changed file.
