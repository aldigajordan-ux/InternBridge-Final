#!/bin/sh
cd "$(dirname "$0")" || exit 1
javac -encoding UTF-8 -d out -cp "lib/*" -sourcepath src src/internbridge/gui/GuiMain.java || exit 1
java -Dstdout.encoding=UTF-8 -cp "out:lib/*" internbridge.gui.GuiMain
