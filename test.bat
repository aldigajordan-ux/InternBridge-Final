@echo off
chcp 65001 >nul
cd /d "%~dp0"
javac -encoding UTF-8 -d out-test -cp "lib/*" -sourcepath "src;test" test/internbridge/AllTests.java
if errorlevel 1 goto end
java -Dstdout.encoding=UTF-8 -Djdk.console=java.base -cp "out-test;lib/*" org.junit.runner.JUnitCore internbridge.AllTests
:end
pause
