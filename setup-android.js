// Wird vom GitHub-Workflow nach "npx cap add android" ausgefuehrt.
// Kopiert die Java-Dateien ins Android-Projekt, traegt Berechtigungen ein,
// setzt Signierschluessel, Version, Emulator und Fuchs-Icon.
const fs = require('fs');
const path = require('path');

function findFile(dir, name) {
  if (!fs.existsSync(dir)) return null;
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, e.name);
    if (e.isDirectory()) { const r = findFile(p, name); if (r) return r; }
    else if (e.name === name) return p;
  }
  return null;
}
function fail(m) { console.error('FEHLER: ' + m); process.exit(1); }

const javaRoot = path.join('android', 'app', 'src', 'main', 'java');
const generated = findFile(javaRoot, 'MainActivity.java');
if (!generated) fail('MainActivity.java im Android-Projekt nicht gefunden');
const dir = path.dirname(generated);
const pkg = (fs.readFileSync(generated, 'utf8').match(/^\s*package\s+([\w.]+)\s*;/m) || [])[1];
if (!pkg) fail('Paketname nicht lesbar');
console.log('Android-Paket: ' + pkg);

for (const f of ['MainActivity.java', 'GameActivity.java', 'PadView.java', 'GamesPlugin.java', 'Importer.java', 'Store.java', 'Emu.kt', 'UpdatePlugin.java']) {
  const src = fs.readFileSync(f, 'utf8').replace(/^\s*package\s+[\w.]+[ \t]*;?/m, 'package ' + pkg + (f.endsWith('.kt') ? '' : ';'));
  fs.writeFileSync(path.join(dir, f), src);
  console.log('kopiert: ' + f);
}

// ---- Manifest ----
const manifest = path.join('android', 'app', 'src', 'main', 'AndroidManifest.xml');
let xml = fs.readFileSync(manifest, 'utf8');
const perms = [
  '<uses-permission android:name="android.permission.INTERNET" />',
  '<uses-permission android:name="android.permission.VIBRATE" />',
  '<uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />'
];
const missing = perms.filter(p => !xml.includes(p.match(/android:name="([^"]+)"/)[1]));
if (missing.length) xml = xml.replace('</manifest>', missing.map(p => '    ' + p + '\n').join('') + '</manifest>');
xml = xml.replace(/(<activity[^>]*?android:name="\.MainActivity"[^>]*?)android:launchMode="[^"]*"/, '$1android:launchMode="singleTask"');
if (!/android:launchMode="singleTask"/.test(xml)) xml = xml.replace(/(<activity[^>]*?android:name="\.MainActivity")/, '$1\n            android:launchMode="singleTask"');
if (!xml.includes('GameActivity')) {
  xml = xml.replace('</application>',
    '    <activity android:name=".GameActivity" android:exported="false" android:process=":spiel" android:theme="@android:style/Theme.Black.NoTitleBar.Fullscreen"\n' +
    '            android:launchMode="singleTask" android:taskAffinity="" android:excludeFromRecents="true"\n' +
    '            android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboard|keyboardHidden|navigation|uiMode|density" />\n    </application>');
  console.log('Spiel-Bildschirm eingetragen');
}
if (!xml.includes('foxupdate')) {
  xml = xml.replace('</application>',
    '    <provider android:name="androidx.core.content.FileProvider" android:authorities="${applicationId}.foxupdate" android:exported="false" android:grantUriPermissions="true">\n' +
    '        <meta-data android:name="android.support.FILE_PROVIDER_PATHS" android:resource="@xml/fox_paths" />\n' +
    '    </provider>\n    </application>');
  console.log('Dateifreigabe eingetragen');
}
xml = xml.replace(/android:allowBackup="true"/, 'android:allowBackup="false"');
fs.writeFileSync(manifest, xml);

const res = path.join('android', 'app', 'src', 'main', 'res');
fs.mkdirSync(path.join(res, 'xml'), { recursive: true });
fs.writeFileSync(path.join(res, 'xml', 'fox_paths.xml'),
  '<?xml version="1.0" encoding="utf-8"?>\n<paths>\n    <cache-path name="update" path="." />\n    <external-path name="ext" path="." />\n</paths>\n');

// ---- Fester Signierschluessel (sonst lehnt Android jedes Update ab) ----
const gradle = path.join('android', 'app', 'build.gradle');
let g = fs.readFileSync(gradle, 'utf8');
fs.writeFileSync(path.join('android', 'app', 'fox-debug.keystore'),
  Buffer.from(fs.readFileSync('fox-debug.keystore.b64', 'utf8').replace(/\s+/g, ''), 'base64'));
if (!g.includes('fox-debug.keystore')) {
  const block =
    'android {\n' +
    '    signingConfigs {\n' +
    '        debug {\n' +
    "            storeFile file('fox-debug.keystore')\n" +
    "            storePassword 'android'\n" +
    "            keyAlias 'androiddebugkey'\n" +
    "            keyPassword 'android'\n" +
    '        }\n' +
    '    }\n';
  const g2 = g.replace(/^android\s*\{\s*\n/m, block);
  if (g2 === g) fail('android { } in build.gradle nicht gefunden');
  g = g2;
  console.log('Signierschluessel fest eingetragen');
}
const bn = process.env.BUILD_NUMBER;
if (bn) {
  const g2 = g.replace(/versionCode\s+\d+/, 'versionCode ' + bn).replace(/versionName\s+"[^"]*"/, 'versionName "1.' + bn + '"');
  if (g2 === g) fail('versionCode in build.gradle nicht gefunden');
  g = g2;
  console.log('Version: ' + bn);
}
// ---- Emulator: Kotlin, Bibliothek und Kern ----
g = g.replace("apply plugin: 'com.android.application'", "apply plugin: 'com.android.application'\napply plugin: 'kotlin-android'");
g = g.replace(/^android\s*\{\s*\n/m, 'android {\n' +
  '    compileOptions { sourceCompatibility JavaVersion.VERSION_17; targetCompatibility JavaVersion.VERSION_17 }\n' +
  '    kotlinOptions { jvmTarget = "17" }\n' +
  '    packagingOptions { jniLibs { useLegacyPackaging = true } }\n');
g = g.replace(/^dependencies\s*\{\s*\n/m, 'dependencies {\n' +
  "    implementation project(':libretrodroid')\n" +
  "    implementation 'org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1'\n");
if (!g.includes(':libretrodroid') || !g.includes('kotlin-android') || !g.includes('jvmTarget')) fail('build.gradle liess sich nicht anpassen');
fs.writeFileSync(gradle, g);

// ---- Projektweite Einstellungen ----
{
  const rg = path.join('android', 'build.gradle');
  let r = fs.readFileSync(rg, 'utf8');
  r = r.replace(/buildscript\s*\{/, "buildscript {\n    ext.kotlin_version = '2.2.20'")
       .replace(/classpath 'com\.android\.tools\.build:gradle:[^']+'/, "classpath 'com.android.tools.build:gradle:8.6.1'\n        classpath \"org.jetbrains.kotlin:kotlin-gradle-plugin:$kotlin_version\"");
  if (!r.includes('kotlin-gradle-plugin')) fail('android/build.gradle liess sich nicht anpassen');
  fs.writeFileSync(rg, r);
  const vf = path.join('android', 'variables.gradle');
  let v = fs.readFileSync(vf, 'utf8').replace(/minSdkVersion = \d+/, 'minSdkVersion = 24').replace(/compileSdkVersion = \d+/, 'compileSdkVersion = 35');
  fs.writeFileSync(vf, v);
  const wf = path.join('android', 'gradle', 'wrapper', 'gradle-wrapper.properties');
  fs.writeFileSync(wf, fs.readFileSync(wf, 'utf8').replace(/gradle-[\d.]+-(all|bin)\.zip/, 'gradle-8.10.2-bin.zip'));
  const sf = path.join('android', 'settings.gradle');
  let st = fs.readFileSync(sf, 'utf8');
  if (!st.includes(':libretrodroid')) fs.writeFileSync(sf, st + "\ninclude ':libretrodroid'\nproject(':libretrodroid').projectDir = new File('../native/LibretroDroid/libretrodroid')\n");
  const kern = path.join('native', 'pcsx_rearmed', 'libs');
  if (!fs.existsSync(kern)) fail('Emulator-Kern fehlt (native/pcsx_rearmed/libs)');
  for (const abi of fs.readdirSync(kern)) {
    const to = path.join('android', 'app', 'src', 'main', 'jniLibs', abi);
    fs.mkdirSync(to, { recursive: true });
    fs.copyFileSync(path.join(kern, abi, 'libretro.so'), path.join(to, 'libpcsx_rearmed.so'));
    console.log('Kern: ' + abi);
  }
}

// ---- Fuchs-Icon ----
if (!fs.existsSync('icons')) fail('Ordner "icons" fehlt (make-icons.py)');
for (const d of fs.readdirSync('icons', { withFileTypes: true })) {
  if (!d.isDirectory()) continue;
  const to = path.join(res, d.name);
  fs.mkdirSync(to, { recursive: true });
  for (const f of fs.readdirSync(path.join('icons', d.name))) fs.copyFileSync(path.join('icons', d.name, f), path.join(to, f));
}
fs.mkdirSync(path.join(res, 'values'), { recursive: true });
fs.writeFileSync(path.join(res, 'values', 'fox_colors.xml'),
  '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="fox_icon_bg">#111114</color>\n</resources>\n');
const adaptive =
  '<?xml version="1.0" encoding="utf-8"?>\n' +
  '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n' +
  '    <background android:drawable="@color/fox_icon_bg"/>\n' +
  '    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>\n' +
  '</adaptive-icon>\n';
fs.mkdirSync(path.join(res, 'mipmap-anydpi-v26'), { recursive: true });
fs.writeFileSync(path.join(res, 'mipmap-anydpi-v26', 'ic_launcher.xml'), adaptive);
fs.writeFileSync(path.join(res, 'mipmap-anydpi-v26', 'ic_launcher_round.xml'), adaptive);
console.log('OK: Fox PS1 eingerichtet');
