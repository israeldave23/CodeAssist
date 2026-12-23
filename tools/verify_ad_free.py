"""Check the installable Android build. Put the Android SDK build-tools on PATH first."""

import argparse
from pathlib import Path
import re
import subprocess
from zipfile import ZipFile


# These prefixes identify the advertising SDKs and their consent and mediation adapters.
# Keep normal Play services, Firebase Messaging and user-project dependencies separate.
AD_PACKAGES = (
    "com.google.android.gms.ads",
    "com.google.android.gms.internal.ads",
    "com.google.ads.mediation",
    "com.google.android.ump",
    "com.google.android.gms.internal.consent_sdk",
    "com.google.android.libraries.ads",
    "com.facebook.ads",
    "com.bytedance.sdk.openadsdk",
    "com.pangle",
    "com.mbridge.msdk",
    "com.unity3d.ads",
    "com.unity3d.services.ads",
    "com.applovin",
    "com.iab.omid",
)
DEX_MARKERS = [
    b"L" + prefix.replace(".", "/").encode() + b"/" for prefix in AD_PACKAGES
] + [
    b"Ldev/ide/android/AndroidAdHost",
    b"Ldev/ide/android/AdConsentManager",
    b"Ldev/ide/android/FullScreenAdGate",
    b"ca-app-pub-",
]


def verify(apk: Path) -> None:
    subprocess.run(["apksigner", "verify", str(apk)], check=True)
    subprocess.run(["zipalign", "-c", "-P", "16", "4", str(apk)], check=True)
    manifest = subprocess.check_output(
        ["aapt", "dump", "xmltree", str(apk), "AndroidManifest.xml"], text=True
    )
    for marker in (*AD_PACKAGES, "com.google.android.gms.permission.AD_ID",
                   "android.permission.ACCESS_ADSERVICES_", "ca-app-pub-"):
        if marker in manifest:
            raise SystemExit(f"Unexpected advertising entry in the manifest: {marker}")
    with ZipFile(apk) as z:
        corrupt = z.testzip()
        if corrupt:
            raise SystemExit(f"Corrupt APK member: {corrupt}")
        dex = [n for n in z.namelist() if re.fullmatch(r"classes[0-9]*[.]dex", n)]
        if "classes.dex" not in dex:
            raise SystemExit("APK has no classes.dex")
        for name in dex:
            data = z.read(name)
            for marker in DEX_MARKERS:
                if marker in data:
                    raise SystemExit(f"Unexpected advertising reference in {name}: {marker.decode()}")
    print(f"Verified signing, alignment, archive CRCs, manifest and {len(dex)} DEX files.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    verify(parser.parse_args().apk)
