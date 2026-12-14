// Writes desktop/.env.production for the GitHub build. The Firebase web settings come from the
// same Firebase project as the Android app: either the FIREBASE_WEB_CONFIG variable (the web app
// config JSON from Firebase console > Project settings > Your apps > Web app), or, when that isn't
// set, they are worked out from the Android app's google-services.json (GOOGLE_SERVICES_JSON secret).
const fs = require("fs");
const path = require("path");

function fromGoogleServices(raw) {
  const g = JSON.parse(raw);
  const info = g.project_info || {};
  const client = (g.client || [])[0] || {};
  const key = ((client.api_key || [])[0] || {}).current_key;
  const appId = (client.client_info || {}).mobilesdk_app_id;
  if (!info.project_id || !key) throw new Error("google-services.json has no project_id or api key");
  return {
    apiKey: key,
    authDomain: `${info.project_id}.firebaseapp.com`,
    projectId: info.project_id,
    storageBucket: info.storage_bucket || `${info.project_id}.appspot.com`,
    messagingSenderId: info.project_number,
    appId,
  };
}

let config = null;
const web = (process.env.FIREBASE_WEB_CONFIG || "").trim();
if (web) {
  // Accept plain JSON, or the "const firebaseConfig = { ... };" snippet the console shows.
  const body = web.slice(web.indexOf("{"), web.lastIndexOf("}") + 1);
  try { config = JSON.parse(body); } catch { config = Function(`"use strict"; return (${body});`)(); }
  console.log("Using the FIREBASE_WEB_CONFIG settings");
} else if (process.env.GOOGLE_SERVICES_JSON) {
  config = fromGoogleServices(process.env.GOOGLE_SERVICES_JSON);
  console.log("Using settings from the Android app's google-services.json");
} else {
  console.error("::error::Neither FIREBASE_WEB_CONFIG nor GOOGLE_SERVICES_JSON is set, so the app can't connect.");
  process.exit(1);
}

// Vite reads VITE_* settings straight from the environment, so hand the JSON to the next build
// step through GITHUB_ENV (or a local .env.production when run by hand).
const json = JSON.stringify(config);
if (process.env.GITHUB_ENV) {
  const mark = `CFG_${Date.now()}`;
  fs.appendFileSync(process.env.GITHUB_ENV, `VITE_FIREBASE_CONFIG<<${mark}\n${json}\n${mark}\n`);
} else {
  fs.writeFileSync(path.join(__dirname, "..", ".env.production"), `VITE_FIREBASE_CONFIG='${json}'\n`);
}
console.log(`Firebase project: ${config.projectId}`);
