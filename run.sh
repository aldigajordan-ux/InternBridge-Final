#!/bin/sh
cd "$(dirname "$0")" || exit 1
javac -encoding UTF-8 -d out -cp "lib/*" -sourcepath src src/internbridge/Main.java || exit 1
java -Dstdout.encoding=UTF-8 -Djdk.console=java.base -cp "out:lib/*" internbridge.Main "$@"
