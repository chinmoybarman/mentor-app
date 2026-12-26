#!/bin/sh
# Usage: JAVA_HOME=<jdk17> sh test/run.sh
cd "$(dirname "$0")/.." && rm -rf build/test && mkdir -p build/test &&
"$JAVA_HOME/bin/javac" -d build/test src/in/mentor/focus/Sessions.java test/SessionsTest.java &&
"$JAVA_HOME/bin/java" -cp build/test in.mentor.focus.SessionsTest
