@echo off
chcp 65001 >nul
cd /d "%~dp0"
javac -encoding UTF-8 -d out -cp "lib/*" -sourcepath src src/internbridge/Main.java
if errorlevel 1 goto end
java -Dstdout.encoding=UTF-8 -Djdk.console=java.base -cp "out;lib/*" internbridge.Main %*
:end
pause
