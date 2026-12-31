#!/bin/sh
# Compiles the pure classes on a desktop JVM and runs the checks. No device, no Android SDK.
set -e
DIR=$(cd "$(dirname "$0")/.." && pwd)
OUT=${TMPDIR:-/tmp}/abujawad-harness
mkdir -p "$OUT"
javac -encoding UTF-8 -d "$OUT" \
  "$DIR/app/src/main/java/com/abujawad/salon/Cut.java" \
  "$DIR/app/src/main/java/com/abujawad/salon/Profile.java" \
  "$DIR/app/src/main/java/com/abujawad/salon/CutLibrary.java" \
  "$DIR/app/src/main/java/com/abujawad/salon/Recommender.java" \
  "$DIR/harness/Harness.java"
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$OUT" Harness
