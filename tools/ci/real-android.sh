#!/usr/bin/env bash
# Everything the emulator job does, in one file.
#
# The emulator action runs the lines of its `script:` one shell at a time, so a loop or an if
# written inline falls apart ("Syntax error: end of file unexpected"). Keeping the logic here
# means it runs as one bash program.
#
# Order matters: the previous version has to create and seed its database before this build is
# installed over it, and the migration test has to run before any test that empties the app.
set -u

PKG=com.aistudio.jystory.mkrvxn
OLD_REF=${OLD_REF:-f2004c8}     # the commit that shipped as 1.7 (versionCode 9)
OLD_DIR=/tmp/old-qraa

log() { echo "== $*"; }

log "logcat cleared"
adb logcat -c

# ---- 1. the previous version, and data worth losing ----
log "building the previous version from $OLD_REF"
git worktree add "$OLD_DIR" "$OLD_REF"
cp debug.keystore "$OLD_DIR/debug.keystore"
( cd "$OLD_DIR" && ./gradlew :app:assembleDebug --no-daemon --no-configuration-cache )
OLD_APK="$OLD_DIR/app/build/outputs/apk/debug/app-debug.apk"
test -f "$OLD_APK" || { log "the previous APK was not built"; exit 1; }

log "installing the previous version"
adb install -r "$OLD_APK"

# The activity lives in com.example even though the application id is his package.
log "launching it so it creates its database"
adb shell am start -W -n "$PKG/com.example.MainActivity"

captured=0
for attempt in 1 2 3 4 5 6; do
  sleep 6
  adb exec-out run-as "$PKG" cat databases/jy_story.db > /tmp/v2.db 2>/dev/null || true
  if head -c 15 /tmp/v2.db | grep -q "SQLite format"; then
    log "old database captured on attempt $attempt"
    captured=1
    break
  fi
  log "attempt $attempt: no usable database yet"
  adb shell run-as "$PKG" ls -l databases/ || true
done

if [ "$captured" != "1" ]; then
  log "the old app never produced a database; first bytes follow"
  head -c 200 /tmp/v2.db | od -c | head -5
  adb shell run-as "$PKG" ls -l databases/ || true
  adb logcat -d > logcat-old-app.txt || true
  exit 1
fi

adb shell am force-stop "$PKG"
adb exec-out run-as "$PKG" cat databases/jy_story.db-wal > /tmp/v2.db-wal || true
adb exec-out run-as "$PKG" cat databases/jy_story.db-shm > /tmp/v2.db-shm || true

log "seeding the old database"
python3 tools/seed_v2_for_migration.py /tmp/v2.db
SEED_EXIT=$?
if [ "$SEED_EXIT" != "0" ]; then
  adb logcat -d > logcat-old-app.txt || true
  exit "$SEED_EXIT"
fi

adb push /tmp/v2.db /data/local/tmp/seed.db
adb shell run-as "$PKG" cp /data/local/tmp/seed.db databases/jy_story.db
adb shell run-as "$PKG" rm -f databases/jy_story.db-wal databases/jy_story.db-shm

# ---- 2. the build under test, installed over it ----
log "installing this build over the old one"
adb install -r app/build/outputs/apk/debug/app-debug.apk

log "running the migration tests"
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.example.MigratedDataTest \
  --no-daemon --no-configuration-cache
MIGRATION_EXIT=$?
adb logcat -d > logcat-migration.txt || true

log "running the rest of the tests"
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.notClass=com.example.MigratedDataTest \
  --no-daemon --no-configuration-cache
TEST_EXIT=$?

# ---- 3. the screenshots, out of the device ----
# A connected test run uninstalls the app when it ends, and the screenshots live in the app's own
# internal storage, so they would go with it. They are taken here instead, by am instrument, on an
# app that stays installed until this script pulls them.
log "taking the screenshots of the running app"
TEST_APK=$(ls app/build/outputs/apk/androidTest/debug/*.apk 2>/dev/null | head -1)
adb install -r app/build/outputs/apk/debug/app-debug.apk || true
if [ -n "$TEST_APK" ]; then adb install -r "$TEST_APK" || true; fi
# The whole class, not one test: every screen worth showing is captured somewhere in it, and the
# verdict on whether they pass has already come from the two gradle runs above.
adb shell am instrument -w \
  -e class "com.example.RealAndroidTest" \
  "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > instrument-screens.txt 2>&1 || true
tail -5 instrument-screens.txt || true

mkdir -p screenshots
adb shell run-as "$PKG" ls -l files/screens || true
for name in $(adb shell run-as "$PKG" ls files/screens 2>/dev/null | tr -d '\r'); do
  adb exec-out run-as "$PKG" cat "files/screens/$name" > "screenshots/$name" || true
done
ls -l screenshots || true
adb logcat -d > logcat.txt || true

log "seed exit $SEED_EXIT, migration tests $MIGRATION_EXIT, rest $TEST_EXIT"
if [ "$MIGRATION_EXIT" != "0" ]; then exit "$MIGRATION_EXIT"; fi
exit "$TEST_EXIT"
