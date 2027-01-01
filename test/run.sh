#!/bin/sh
# Usage: JAVA_HOME=<jdk17> sh test/run.sh
cd "$(dirname "$0")/.." && rm -rf build/test && mkdir -p build/test &&
"$JAVA_HOME/bin/javac" -d build/test src/in/mentor/focus/Sessions.java src/in/mentor/focus/StudyTitle.java src/in/mentor/focus/DayChange.java src/in/mentor/focus/LockRule.java src/in/mentor/focus/Deck.java src/in/mentor/focus/Vibe.java src/in/mentor/focus/LimitRule.java test/*.java &&
"$JAVA_HOME/bin/java" -cp build/test in.mentor.focus.SessionsTest &&
"$JAVA_HOME/bin/java" -cp build/test in.mentor.focus.StudyTitleTest &&
"$JAVA_HOME/bin/java" -cp build/test in.mentor.focus.DayChangeTest &&
"$JAVA_HOME/bin/java" -cp build/test in.mentor.focus.LockRuleTest &&
"$JAVA_HOME/bin/java" -cp build/test in.mentor.focus.LimitRuleTest &&
"$JAVA_HOME/bin/java" -cp build/test in.mentor.focus.DeckTest
