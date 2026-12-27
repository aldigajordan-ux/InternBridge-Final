@echo off
rem  collect.bat         collects now and shows the result
rem  collect.bat quiet   for the task scheduler: no window waits for a key,
rem                      and the result goes to collection-log.txt
chcp 65001 >nul
cd /d "%~dp0"
javac -encoding UTF-8 -d out -cp "lib/*" -sourcepath src src/internbridge/Main.java
if errorlevel 1 goto end
if "%1"=="quiet" goto quiet
java -Dstdout.encoding=UTF-8 -Djdk.console=java.base -cp "out;lib/*" internbridge.Main collect
goto end
:quiet
echo %date% %time% >> collection-log.txt
java -Dstdout.encoding=UTF-8 -cp "out;lib/*" internbridge.Main collect >> collection-log.txt 2>&1
exit /b
:end
if "%1"=="quiet" exit /b 1
pause
