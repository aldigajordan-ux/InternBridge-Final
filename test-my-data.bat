@echo off
rem  Tries this version with a COPY of your data. Your folder is only read.
rem  test-my-data.bat "C:\path\to\your\old folder\data"
rem  Without a path it uses the data folder next to this file.
chcp 65001 >nul
cd /d "%~dp0"
javac -encoding UTF-8 -d out-test -cp "lib/*" -sourcepath "src;test" test/internbridge/DataCheck.java
if errorlevel 1 goto end
set "FOLDER=%~1"
if "%FOLDER%"=="" set "FOLDER=data"
java -Dstdout.encoding=UTF-8 -cp "out-test;lib/*" internbridge.DataCheck "%FOLDER%"
:end
pause
