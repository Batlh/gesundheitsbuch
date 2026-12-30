#!/usr/bin/env bash
set -euo pipefail
: "${ANDROID_HOME:?Set ANDROID_HOME}" "${JAVA_HOME:?Set JAVA_HOME}" "${JSON_JAR:?Set path to org.json test dependency}"
export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p .qa-build/host-tests
javac -cp "$JSON_JAR:$ANDROID_HOME/platforms/android-35/android.jar" -d .qa-build/host-tests app/src/main/java/io/github/batlh/gesundheitsbuch/*.java tests/{CoreTest,ValidationTest,CsvTest,BackupBoundaryTest}.java
java -cp .qa-build/host-tests CoreTest
java -cp ".qa-build/host-tests:$JSON_JAR:$ANDROID_HOME/platforms/android-35/android.jar" io.github.batlh.gesundheitsbuch.ValidationTest
java -cp ".qa-build/host-tests:$JSON_JAR:$ANDROID_HOME/platforms/android-35/android.jar" io.github.batlh.gesundheitsbuch.CsvTest
java -Xmx768m -cp ".qa-build/host-tests:$JSON_JAR:$ANDROID_HOME/platforms/android-35/android.jar" io.github.batlh.gesundheitsbuch.BackupBoundaryTest
