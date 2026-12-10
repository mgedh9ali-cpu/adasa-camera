#!/usr/bin/env python3
"""Offline source guards; not a full runtime or supply-chain audit."""
from pathlib import Path
import xml.etree.ElementTree as ET
import subprocess

root = Path(__file__).resolve().parents[1]
a = "{http://schemas.android.com/apk/res/android}"
manifest = ET.parse(root / "app/src/main/AndroidManifest.xml").getroot()
perms = {p.attrib[a + "name"] for p in manifest.findall("uses-permission")}
assert perms == {"android.permission.CAMERA", "android.permission.RECORD_AUDIO"}, perms
app = manifest.find("application")
assert app.attrib.get(a + "allowBackup") == "false"
assert app.attrib.get(a + "usesCleartextTraffic") == "false"
assert app.attrib.get(a + "dataExtractionRules") == "@xml/data_extraction_rules"
rules = ET.parse(root / "app/src/main/res/xml/data_extraction_rules.xml").getroot()
for section in ("cloud-backup", "device-transfer"):
    assert {"root", "file", "database", "sharedpref", "external"} <= {e.attrib["domain"] for e in rules.findall(section + "/exclude") if e.attrib["path"] == "."}
for component in app:
    if component.tag not in {"activity", "activity-alias", "service", "receiver", "provider"}:
        continue
    is_launcher = any(cat.attrib.get(a + "name") == "android.intent.category.LAUNCHER" for cat in component.findall("intent-filter/category"))
    assert component.attrib.get(a + "exported") == ("true" if is_launcher else "false"), component.tag
files = subprocess.check_output(["git", "ls-files"], cwd=root, text=True).splitlines()
for name in files:
    assert not name.lower().endswith((".jks", ".keystore", ".p12", ".pem", ".key")), name
print("PASS manifest least privilege, explicit exports, backups/cleartext disabled, no tracked signing-key filenames")
