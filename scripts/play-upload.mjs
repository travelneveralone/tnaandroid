#!/usr/bin/env node
// Uploads an App Bundle to a Google Play testing track, the Android twin of
// TNAiOS/Scripts/upload.sh. No dependencies: Node 18+ fetch and crypto only.
//
//   node scripts/play-upload.mjs --package com.travelneveralone.android.beta \
//     --aab app/build/outputs/bundle/betaRelease/app-beta-release.aab \
//     [--track internal] [--name 261128.1224] [--notes "text"]
//
// Auth is a Google Cloud service account invited in Play Console with
// "Release to testing tracks". Its JSON key lives next to the project as
// play-service-account.json (git-ignored) or at $PLAY_KEY_PATH.
import { createSign } from "node:crypto";
import { readFileSync, existsSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = join(dirname(fileURLToPath(import.meta.url)), "..");
const API = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications";
const UPLOAD = "https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications";
// Play caps release notes at 500 characters per language.
const NOTES_LIMIT = 500;

function args() {
  const out = { track: "internal" };
  const argv = process.argv.slice(2);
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
  const keyPath = process.env.PLAY_KEY_PATH || join(ROOT, "play-service-account.json");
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
  await call(token, "POST", `${app}/edits/${edit.id}:commit`);

  console.log(`versionCode ${bundle.versionCode} is on the ${a.track} track of ${a.package}`);
  if (status === "draft") {
    console.log("Play saved it as a draft (the app is not published yet): Play Console → Testing → Internal testing → Edit release → Start rollout.");
  }
}

main().catch((err) => { console.error(err.message); process.exit(1); });
