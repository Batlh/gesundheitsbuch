#!/usr/bin/env python3
"""Check merged built APK manifest, not only the source manifest."""
import subprocess, sys, xml.etree.ElementTree as ET
from pathlib import Path
assert len(sys.argv)==3, "usage: check-qa-manifest.py APK APKA_NALYZER"
apk, apkanalyzer = sys.argv[1:]
xml=subprocess.check_output([apkanalyzer,"manifest","print",apk],text=True)
root=ET.fromstring(xml)
ns="{http://schemas.android.com/apk/res/android}"
expected={"android.permission.POST_NOTIFICATIONS","android.permission.RECEIVE_BOOT_COMPLETED"}
actual={e.attrib[ns+"name"] for e in root.findall("uses-permission")}
assert actual==expected, f"Unexpected permission set: {actual}"
assert root.get("package")=="io.github.batlh.gesundheitsbuch.qa", root.get("package")
app=root.find("application"); assert app is not None
assert app.get(ns+"allowBackup")=="false", "Android backup permitted"
assert app.get(ns+"fullBackupContent")=="false", "Full backup not disabled"
for tag in ("receiver","service","provider"):
    for element in app.findall(tag):
        assert element.get(ns+"exported")=="false", f"Unexpected exported {tag}: {element.attrib}"
acts=app.findall("activity")
assert len(acts)==1, "Unexpected activity surface"
assert acts[0].get(ns+"name").endswith(".MainActivity") and acts[0].get(ns+"exported")=="true"
print("Merged QA APK package, two minimal permissions, private backup and exported component policy PASS")
