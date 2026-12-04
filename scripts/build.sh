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
# With play-service-account.json the AAB is uploaded to Google Play (see the end):
# prod to the closed test (track "alpha"), beta to Internal testing; TNA_TRACK
# overrides the track. Without the key nothing is uploaded. The script builds,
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

# With a Play service account key (play-service-account.json next to the project,
# git-ignored, or $PLAY_KEY_PATH) a store bundle goes straight to Google Play, so
# testers get it as an ordinary update, like a TestFlight build. prod lands on the
# closed test (track "alpha" - the one that counts toward the 12 testers / 14 days
# rule), beta on Internal testing. TNA_TRACK overrides the track (internal, alpha,
# beta, production), TNA_NOTES sets the "what's new" text, TNA_NO_UPLOAD=1 builds
# without uploading. Setup of the key: ДИСТРИБУЦИЯ.md, section 8.
if [ "${OUT##*.}" = aab ] && [ -z "${TNA_NO_UPLOAD:-}" ] && { [ -n "${PLAY_KEY_PATH:-}" ] || [ -f play-service-account.json ]; }; then
  PKG="com.travelneveralone.android"
  [ "$ENV" = beta ] && PKG="$PKG.beta"
  TRACK="${TNA_TRACK:-alpha}"
  [ "$ENV" = beta ] && TRACK="${TNA_TRACK:-internal}"
  PLAY_KEY_PATH="${PLAY_KEY_PATH:-$ROOT/play-service-account.json}" \
    node --input-type=module - --package "$PKG" --aab "$OUT" --track "$TRACK" \
    --name "$TNA_BUILD" --notes "${TNA_NOTES:-Сборка $TNA_BUILD}" <<'PLAY_UPLOAD'
// Google Play Developer API upload: edit -> bundle -> track release -> commit.
// Auth is a service account invited in Play Console with "Release to testing tracks".
import { createSign } from "node:crypto";
import { readFileSync, existsSync } from "node:fs";

const API = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications";
const UPLOAD = "https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications";
// Play caps release notes at 500 characters per language.
const NOTES_LIMIT = 500;

function args() {
  const out = { track: "internal" };
  const argv = process.argv.slice(2).filter((x) => x !== "-");
  for (let i = 0; i < argv.length; i += 2) {
    const key = argv[i].replace(/^--/, "");
    out[key] = argv[i + 1];
  }
  for (const required of ["package", "aab"]) {
    if (!out[required]) throw new Error(`--${required} is required`);
  }
  return out;
}

function b64url(data) {
  return Buffer.from(data).toString("base64").replace(/=+$/, "").replace(/\+/g, "-").replace(/\//g, "_");
}

async function accessToken(keyPath) {
  const key = JSON.parse(readFileSync(keyPath, "utf8"));
  const now = Math.floor(Date.now() / 1000);
  const header = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = b64url(JSON.stringify({
    iss: key.client_email,
    scope: "https://www.googleapis.com/auth/androidpublisher",
    aud: key.token_uri,
    iat: now,
    exp: now + 3600,
  }));
  const signer = createSign("RSA-SHA256");
  signer.update(`${header}.${claims}`);
  const jwt = `${header}.${claims}.${b64url(signer.sign(key.private_key))}`;
  const res = await fetch(key.token_uri, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: jwt }),
  });
  const body = await res.json();
  if (!res.ok) throw new Error(`token: ${res.status} ${JSON.stringify(body)}`);
  return body.access_token;
}

async function call(token, method, url, { json, data } = {}) {
  const headers = { Authorization: `Bearer ${token}` };
  let body;
  if (json) { headers["Content-Type"] = "application/json"; body = JSON.stringify(json); }
  if (data) { headers["Content-Type"] = "application/octet-stream"; body = data; }
  const res = await fetch(url, { method, headers, body });
  const text = await res.text();
  const parsed = text ? JSON.parse(text) : {};
  if (!res.ok) {
    const err = new Error(`${method} ${url.split("?")[0]}: ${res.status} ${parsed.error?.message || text}`);
    err.apiMessage = parsed.error?.message || "";
    throw err;
  }
  return parsed;
}

async function main() {
  const a = args();
  const keyPath = process.env.PLAY_KEY_PATH;
  if (!existsSync(keyPath)) throw new Error(`no service account key at ${keyPath}`);
  const aab = readFileSync(a.aab);
  const token = await accessToken(keyPath);
  const app = `${API}/${a.package}`;

  const edit = await call(token, "POST", `${app}/edits`, { json: {} });
  console.log(`uploading ${a.aab} (${(aab.length / 1048576).toFixed(1)} MB) to ${a.package}…`);
  const bundle = await call(token, "POST", `${UPLOAD}/${a.package}/edits/${edit.id}/bundles?uploadType=media`, { data: aab });

  const release = {
    name: a.name || String(bundle.versionCode),
    versionCodes: [String(bundle.versionCode)],
    status: "completed",
  };
  if (a.notes) release.releaseNotes = [{ language: "ru-RU", text: a.notes.slice(0, NOTES_LIMIT) }];

  let status = "completed";
  try {
    await call(token, "PUT", `${app}/edits/${edit.id}/tracks/${a.track}`, { json: { track: a.track, releases: [release] } });
  } catch (err) {
    // An app that was never published is a "draft app": Play only accepts draft
    // releases there, which still need "Start rollout" pressed in the console.
    if (!/draft app/i.test(err.apiMessage)) throw err;
    status = "draft";
    release.status = "draft";
    await call(token, "PUT", `${app}/edits/${edit.id}/tracks/${a.track}`, { json: { track: a.track, releases: [release] } });
  }
  try {
    await call(token, "POST", `${app}/edits/${edit.id}:commit`);
  } catch (err) {
    // Play refuses to auto-submit when the edit carries changes that need a
    // manual "Send for review" (e.g. a pending declaration); commit anyway and
    // leave the submit to the console.
    if (!/changesNotSentForReview/i.test(err.apiMessage)) throw err;
    await call(token, "POST", `${app}/edits/${edit.id}:commit?changesNotSentForReview=true`);
    status = "not-sent";
  }

  console.log(`versionCode ${bundle.versionCode} is on the ${a.track} track of ${a.package}`);
  if (status === "draft") {
    console.log(`Play saved it as a draft (the app is not published yet): Play Console → Testing → ${a.track} → Edit release → Start rollout.`);
  }
  if (status === "not-sent") {
    console.log("Uploaded, but Play wants a manual submit: Play Console → Publishing overview → Send changes for review.");
  }
}

main().catch((err) => { console.error(err.message); process.exit(1); });
PLAY_UPLOAD
  NOTE="uploaded to Play Console → $PKG → track $TRACK; after Google's review testers get it as an update from Google Play"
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
