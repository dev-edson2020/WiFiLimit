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
modes = parser.add_mutually_exclusive_group()
modes.add_argument("--staging", action="store_true")
modes.add_argument("--commercial", action="store_true")
args = parser.parse_args()
expected = "br.com.edson.wifilimit" if args.commercial else ("br.com.edson.wifilimit.staging" if args.staging else "br.com.edson.wifilimit.debug")
remote = args.staging or args.commercial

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
if remote:
    allowed.update({
        "android.permission.INTERNET",
        "android.permission.ACCESS_WIFI_STATE",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.USE_BIOMETRIC",
        "android.permission.USE_FINGERPRINT",  # legacy optional biometric API on Android 9
    })
assert permissions <= allowed, "Unexpected packaged permissions: " + ", ".join(sorted(permissions - allowed))
assert ("android.permission.INTERNET" in permissions) == remote, "Unexpected Internet permission"
assert "android.permission.ACCESS_NETWORK_STATE" in permissions
assert "android.permission.FOREGROUND_SERVICE" in permissions
assert "android.permission.POST_NOTIFICATIONS" in permissions

manifest = aapt("dump", "xmltree", str(args.apk), "AndroidManifest.xml")
if remote:
    assert "StagingActivity" in manifest and "MainActivity" not in manifest, "Staging must have isolated launcher"
    assert re.search(r"android:usesCleartextTraffic[^\n]*=\(type 0x12\)0x0", manifest), "Cleartext defaults to disabled"
    assert "android:networkSecurityConfig" in manifest, "Local router exception missing"
    assert "RouterActivity" in manifest and '":router"' in manifest, "Router must run in an isolated, internal activity"
    router_activities = [m.group(0) for m in re.finditer(r"E: activity[^\n]*\n(?:[ ]+A:[^\n]*\n)*", manifest) if "RouterActivity" in m.group(0)]
    assert len(router_activities) == 1 and re.search(r"android:exported[^\n]*=\(type 0x12\)0x0", router_activities[0]), "Router activity must not be exported"
    cfg = aapt("dump", "xmltree", str(args.apk), "res/xml/router_network_security.xml")
    assert len(re.findall(r"^\s*E: domain(?:\s|\()", cfg, re.MULTILINE)) == 1, "Exactly one cleartext host"
    assert re.search(r'C: "192\.168\.1\.1"', cfg), "Router exception must be the exact private IP"
    assert re.search(r"E: base-config[^\n]*\n\s*A: cleartextTrafficPermitted[^\n]*=\(type 0x12\)0x0", cfg), "Other cleartext traffic must be disabled"
    assert re.search(r"E: domain-config[^\n]*\n\s*A: cleartextTrafficPermitted[^\n]*=\(type 0x12\)0xffffffff", cfg), "Router exception missing"
    assert re.search(r"A: includeSubdomains[^\n]*=\(type 0x12\)0x0", cfg), "Subdomains not allowed"
else:
    assert "StagingActivity" not in manifest and "RouterActivity" not in manifest, "Staging components leaked into local APK"
if args.commercial:
    assert "application-label:'WiFi Limit'" in badging, "Wrong commercial label"
    assert "Laboratório" not in badging and "application-debuggable" not in badging
    assert not re.search(r"android:debuggable[^\n]*=\(type 0x12\)0xffffffff",manifest), "Debuggable candidate"
    assert not re.search(r"android:testOnly[^\n]*=\(type 0x12\)0xffffffff",manifest), "Test-only candidate"
assert "LoopbackProbeActivity" not in manifest, "Test-only probe leaked into release APK"
monitoring_metadata = [
    m.group(0) for m in re.finditer(
        r"^\s*E: meta-data[^\n]*\n(?:[ ]+A:[^\n]*\n?)*", manifest, re.MULTILINE
    ) if re.search(r'android:name[^\n]*="isMonitoringTool"', m.group(0))
]
assert len(monitoring_metadata) == 1 and re.search(
    r'android:value[^\n]*="child_monitoring"', monitoring_metadata[0]
), "Missing or invalid Play child-monitoring disclosure metadata"
assert "android.permission.BIND_VPN_SERVICE" in manifest, "VPN service not protected by system permission"
assert "android.net.VpnService.SUPPORTS_ALWAYS_ON" in manifest, "Explicit always-on opt-out missing"
# AAPT encodes boolean false as the integer 0x0.
assert re.search(r"android:allowBackup[^\n]*=\(type 0x12\)0x0(?:\r?$)", manifest, re.MULTILINE), "Backup must remain disabled"
assert re.search(r"android.net.VpnService.SUPPORTS_ALWAYS_ON[^\n]*\n\s+A: android:value[^\n]*=\(type 0x12\)0x0", manifest), "Always-on VPN must be disabled"
print("Privacy manifest guard passed: local mode permissions, protected VPN service, no backup, no always-on, no test helper.")
