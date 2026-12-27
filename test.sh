#!/bin/sh
cd "$(dirname "$0")" || exit 1
javac -encoding UTF-8 -d out-test -cp "lib/*" -sourcepath "src:test" test/internbridge/AllTests.java || exit 1
java -Dstdout.encoding=UTF-8 -Djdk.console=java.base -cp "out-test:lib/*" org.junit.runner.JUnitCore internbridge.AllTests || exit 1
echo "The same tests again, with the line ends of Windows:"
WINDOWS=$(printf '\r\n.')
java "-Dline.separator=${WINDOWS%.}" -Dstdout.encoding=UTF-8 -Djdk.console=java.base -cp "out-test:lib/*" org.junit.runner.JUnitCore internbridge.AllTests
