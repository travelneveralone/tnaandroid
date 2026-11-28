#!/usr/bin/env bash
# Builds the Android app for one environment. Usually called as `tna android beta|prod`.
#
#   build.sh beta   "TNA β" (com.travelneveralone.android.beta), beta backend - for us, not clients.
#                   With keystore.properties: signed AAB for the Play app "TNA β", Internal
#                   testing only; without it: debug APK to send directly
#   build.sh prod   with keystore.properties: signed AAB for Google Play;
#                   without it: APK "TNA" (com.travelneveralone.android), prod backend,
#                   the file you send to people directly (see ДИСТРИБУЦИЯ.md)
#
# With play-service-account.json the bundle is uploaded to Internal testing,
# otherwise nothing is uploaded. The script builds,
# copies the result to TNA-<env>-<build>.<apk|aab> next to Gradle's output,
# prints where that file is and opens it in Finder.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
ENV="${1:-}"
case "$ENV" in beta|prod) ;; *) echo "usage: $0 beta|prod" >&2; exit 64 ;; esac

# Same defaults as ДИСТРИБУЦИЯ.md; an already exported value wins.
if [ -z "${JAVA_HOME:-}" ]; then
  JDK="$(ls -d /opt/homebrew/Cellar/openjdk@21/*/libexec/openjdk.jdk/Contents/Home 2>/dev/null | sort | tail -1 || true)"
  [ -n "$JDK" ] && export JAVA_HOME="$JDK"
fi
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
[ -n "${JAVA_HOME:-}" ] || { echo "JAVA_HOME is not set and openjdk@21 is not in Homebrew" >&2; exit 69; }

# Build number shown in Profile, same shape as iOS (YYMMDD.N there, YYMMDD.HHMM
# here); versionCode must only grow, so it counts minutes since 2024-01-01.
TNA_BUILD="${TNA_BUILD:-$(date +%y%m%d.%H%M)}"
TNA_CODE="${TNA_CODE:-$(( ($(date +%s) - 1704067200) / 60 ))}"
GRADLE_BUILD_ARGS=(-PtnaBuild="$TNA_BUILD" -PtnaCode="$TNA_CODE")

if [ "$ENV" = prod ] && [ -f keystore.properties ]; then
  ./gradlew "${GRADLE_BUILD_ARGS[@]}" :app:bundleProdRelease
  OUT="app/build/outputs/bundle/prodRelease/app-prod-release.aab"
  NOTE="upload it in Play Console → TNA → Testing/Production → Create release"
elif [ "$ENV" = prod ]; then
  ./gradlew "${GRADLE_BUILD_ARGS[@]}" :app:assembleProdDebug
  OUT="app/build/outputs/apk/prod/debug/app-prod-debug.apk"
  NOTE="no keystore.properties, so this is the direct-install APK, not a Play build"
elif [ -f keystore.properties ]; then
  # Beta is its own Play app (com.travelneveralone.android.beta), shipped only on
  # the Internal testing track - the Android twin of the iOS "TNA Beta" TestFlight app.
  ./gradlew "${GRADLE_BUILD_ARGS[@]}" :app:bundleBetaRelease
  OUT="app/build/outputs/bundle/betaRelease/app-beta-release.aab"
  NOTE="upload it in Play Console → TNA β → Internal testing → Create release (never Production)"
else
  ./gradlew "${GRADLE_BUILD_ARGS[@]}" :app:assembleBetaDebug
  OUT="app/build/outputs/apk/beta/debug/app-beta-debug.apk"
  NOTE="beta base - for us, not for clients"
fi

[ -f "$OUT" ] || { echo "build finished but $OUT is missing" >&2; exit 1; }

# With a Play service account key, a store bundle goes straight to Internal testing
# (scripts/play-upload.mjs). TNA_NO_UPLOAD=1 builds without uploading.
if [ "${OUT##*.}" = aab ] && [ -z "${TNA_NO_UPLOAD:-}" ] && { [ -n "${PLAY_KEY_PATH:-}" ] || [ -f play-service-account.json ]; }; then
  PKG="com.travelneveralone.android"
  [ "$ENV" = beta ] && PKG="$PKG.beta"
  node scripts/play-upload.mjs --package "$PKG" --aab "$OUT" --track internal \
    --name "$TNA_BUILD" --notes "${TNA_NOTES:-Сборка $TNA_BUILD}"
  NOTE="uploaded to Play Console → $PKG → Internal testing; testers get it from Google Play"
fi

# The file people get carries its build number, so a tester can see which one
# is installed before opening the app: TNA-beta-261123.2334.apk. Copied, not
# moved: Gradle owns its own output name.
EXT="${OUT##*.}"
NAMED="$(dirname "$OUT")/TNA-$ENV-$TNA_BUILD.$EXT"
cp "$OUT" "$NAMED"
OUT="$NAMED"
printf '\n\033[32mandroid %s, build %s:\033[0m %s\n%s\n' "$ENV" "$TNA_BUILD" "$ROOT/$OUT" "$NOTE"
command -v open >/dev/null && open -R "$OUT" || true
