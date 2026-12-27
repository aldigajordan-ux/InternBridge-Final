@echo off
rem  InternBridge with a window. The console program is run.bat.
chcp 65001 >nul
cd /d "%~dp0"
javac -encoding UTF-8 -d out -cp "lib/*" -sourcepath src src/internbridge/gui/GuiMain.java
if errorlevel 1 goto problem
echo InternBridge opens in its own window. This black window shows technical
echo messages. It closes when you close InternBridge.
java -Dstdout.encoding=UTF-8 -cp "out;lib/*" internbridge.gui.GuiMain
if errorlevel 1 goto problem
exit /b
:problem
pause
