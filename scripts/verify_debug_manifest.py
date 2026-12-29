"""Guard current local-mode privacy promises against dependency/manifest drift.

This checks the merged, packaged APK, not merely the source manifest.
Future authenticated remote mode must deliberately update this policy and
review the new INTERNET permission with the user before enabling it.
"""
from __future__ import annotations

import argparse
import re
import subprocess
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("--apk", type=Path, required=True)
parser.add_argument("--aapt", type=Path, required=True)
parser.add_argument("--staging", action="store_true")
args = parser.parse_args()
expected = "br.com.edson.wifilimit.staging" if args.staging else "br.com.edson.wifilimit.debug"

def aapt(*command: str) -> str:
    return subprocess.check_output([str(args.aapt), *command], text=True)

badging = aapt("dump", "badging", str(args.apk))
package = re.search(r"^package: name='([^']+)'", badging, re.MULTILINE)
assert package and package.group(1) == expected, "Unexpected application ID"
permissions = set(re.findall(r"^uses-permission(?:-sdk-23)?: name='([^']+)'", badging, re.MULTILINE))
allowed = {
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
    "android.permission.POST_NOTIFICATIONS",
    expected + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
}
if args.staging:
    allowed.add("android.permission.INTERNET")
assert permissions <= allowed, "Unexpected packaged permissions: " + ", ".join(sorted(permissions - allowed))
assert ("android.permission.INTERNET" in permissions) == args.staging, "Unexpected Internet permission"
assert "android.permission.ACCESS_NETWORK_STATE" in permissions
assert "android.permission.FOREGROUND_SERVICE" in permissions
assert "android.permission.POST_NOTIFICATIONS" in permissions

manifest = aapt("dump", "xmltree", str(args.apk), "AndroidManifest.xml")
if args.staging:
    assert "StagingActivity" in manifest and "MainActivity" not in manifest, "Staging must have isolated launcher"
    assert re.search(r"android:usesCleartextTraffic[^\n]*=\(type 0x12\)0x0", manifest), "Cleartext must be disabled"
else:
    assert "StagingActivity" not in manifest, "Staging launcher leaked into local APK"
assert "LoopbackProbeActivity" not in manifest, "Test-only probe leaked into release APK"
assert "android.permission.BIND_VPN_SERVICE" in manifest, "VPN service not protected by system permission"
assert "android.net.VpnService.SUPPORTS_ALWAYS_ON" in manifest, "Explicit always-on opt-out missing"
# AAPT encodes boolean false as the integer 0x0.
assert re.search(r"android:allowBackup[^\n]*=\(type 0x12\)0x0(?:\r?$)", manifest, re.MULTILINE), "Backup must remain disabled"
assert re.search(r"android.net.VpnService.SUPPORTS_ALWAYS_ON[^\n]*\n\s+A: android:value[^\n]*=\(type 0x12\)0x0", manifest), "Always-on VPN must be disabled"
print("Privacy manifest guard passed: local mode permissions, protected VPN service, no backup, no always-on, no test helper.")
