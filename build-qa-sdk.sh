#!/usr/bin/env bash
# Dependency-free SDK path for this platform-only app; local disposable QA signer.
set -euo pipefail
: "${ANDROID_HOME:?Set ANDROID_HOME}" "${JAVA_HOME:?Set JAVA_HOME}"
BT="$ANDROID_HOME/build-tools/35.0.0"
SDK="$ANDROID_HOME/platforms/android-35/android.jar"
export PATH="$JAVA_HOME/bin:$PATH"
P="$PWD/.qa-build"; mkdir -p "$P/classes" "$P/dex" "$P/gen" "$P/private"; chmod 700 "$P/private"
python3 - "$P/manifest.xml" <<'PY'
import sys
from pathlib import Path
src=Path('app/src/main/AndroidManifest.xml').read_text()
src=src.replace('<manifest ','<manifest package="io.github.batlh.gesundheitsbuch.qa" android:versionCode="1" android:versionName="0.1.0-qa" ',1)
src=src.replace('<uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>','<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/><uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>')
# Relative manifest component names resolve against QA appId; use namespace FQCN.
for name in ['MainActivity','ReminderReceiver','RescheduleReceiver']:
 src=src.replace('android:name=".'+name+'"','android:name="io.github.batlh.gesundheitsbuch.'+name+'"')
Path(sys.argv[1]).write_text(src)
PY
"$BT/aapt2" compile --dir app/src/main/res -o "$P/resources.zip"
"$BT/aapt2" link -I "$SDK" --manifest "$P/manifest.xml" --java "$P/gen" -o "$P/base.apk" "$P/resources.zip"
javac --release 17 -cp "$SDK" -d "$P/classes" $(find app/src/main/java -name '*.java' -print)
"$BT/d8" --min-api 26 --lib "$SDK" --output "$P/dex" $(find "$P/classes" -name '*.class' -print)
python3 - "$P/base.apk" "$P/unsigned.apk" "$P/dex" <<'PY'
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
import shutil,sys
shutil.copyfile(sys.argv[1], sys.argv[2])
with ZipFile(sys.argv[2], 'a', ZIP_DEFLATED) as z:
 for p in Path(sys.argv[3]).glob('*.dex'):z.write(p,p.name)
PY
"$BT/zipalign" -f -p 4 "$P/unsigned.apk" "$P/aligned.apk"
if [[ ! -f "$P/private/qa.p12" ]]; then
 umask 077
 python3 -c 'import secrets; print(secrets.token_urlsafe(32))' > "$P/private/pass.txt"
 keytool -genkeypair -keystore "$P/private/qa.p12" -storetype PKCS12 -alias disposable-qa -keyalg RSA -keysize 3072 -validity 365 -dname "CN=Disposable QA only" -storepass:file "$P/private/pass.txt" -keypass:file "$P/private/pass.txt" >/dev/null
fi
"$BT/apksigner" sign --ks "$P/private/qa.p12" --ks-key-alias disposable-qa --ks-pass file:"$P/private/pass.txt" --out "$P/Gesundheitsbuch-R01-QA.apk" "$P/aligned.apk"
"$BT/apksigner" verify --verbose "$P/Gesundheitsbuch-R01-QA.apk"
"$BT/aapt2" dump badging "$P/Gesundheitsbuch-R01-QA.apk" | head -30
sha256sum "$P/Gesundheitsbuch-R01-QA.apk"
