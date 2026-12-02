#!/bin/bash
# Runs the pure-logic unit tests on a plain JVM, without Gradle or the Android
# SDK (for agents and CI boxes that have only java). Gradle stays the real
# runner: `./gradlew testDebugUnitTest` runs everything.
#
# What it does: downloads kotlinc once (GitHub release) into ~/.cache, compiles
# the files that need no android/okhttp/serialization (PURE below) together
# with tiny stubs (scripts/jvm-harness/*.kt), compiles the tests in TESTS
# against them with a minimal org.junit shim, and runs them.
#
# A new pure file or a new test that compiles against PURE: add it to the list.
set -euo pipefail
cd "$(dirname "$0")/.."
KOTLIN=2.1.0
CACHE="${HOME}/.cache/tna-kotlinc-${KOTLIN}"
if [ ! -x "$CACHE/kotlinc/bin/kotlinc" ]; then
  mkdir -p "$CACHE"
  curl -fsSL -o "$CACHE/kc.zip" "https://github.com/JetBrains/kotlin/releases/download/v${KOTLIN}/kotlin-compiler-${KOTLIN}.zip"
  (cd "$CACHE" && unzip -qo kc.zip)
fi
KC="$CACHE/kotlinc/bin/kotlinc"
SRC=app/src/main/java/com/travelneveralone/tna
TST=app/src/test/java/com/travelneveralone/tna
PURE="ChatListFormat CodeCooldown CountryContinents CountryFlags CountryNamesRU LoginCode Models ModelsExtra MockData PhoneCountryData PhoneInput ImageFocus WorldMap TripChecklist CatalogLogic"
TESTS="BonusWishTest GeoAndListsTest ChatBlockingTest ChatListFormatTest ChatLocationTest ChatModerationTest ChatRulesTest CompassSeasonTest FeaturedDateTest ModelRulesTest PhoneInputTest"
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
src=(); for f in $PURE; do src+=("$SRC/$f.kt"); done
tst=(); cls=(); for t in $TESTS; do tst+=("$TST/$t.kt"); cls+=("com.travelneveralone.tna.$t"); done
"$KC" -nowarn scripts/jvm-harness/junit/*.kt -d "$OUT/junit.jar"
"$KC" -nowarn -module-name app scripts/jvm-harness/*.kt "${src[@]}" -d "$OUT/pure.jar"
"$KC" -nowarn -module-name app -Xfriend-paths="$OUT/pure.jar" -cp "$OUT/pure.jar:$OUT/junit.jar" "${tst[@]}" -d "$OUT/tests"
java -cp "$OUT/tests:$OUT/pure.jar:$OUT/junit.jar:$CACHE/kotlinc/lib/kotlin-stdlib.jar" RunnerKt "${cls[@]}"
