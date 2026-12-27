@echo off
rem  Compares what InternBridge reads with your own answers.
rem  Without a name it uses accuracy\real-posts.txt
chcp 65001 >nul
cd /d "%~dp0"
javac -encoding UTF-8 -d out-test -cp "lib/*" -sourcepath "src;test" test/internbridge/AccuracyCheck.java
if errorlevel 1 goto end
set "FILE=%~1"
if "%FILE%"=="" set "FILE=accuracy/real-posts.txt"
java -Dstdout.encoding=UTF-8 -cp "out-test;lib/*" internbridge.AccuracyCheck "%FILE%"
:end
pause
