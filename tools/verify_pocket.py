"""Validate an official Pocket IDE testing build. Optionally install and launch on one device."""
from argparse import ArgumentParser
from pathlib import Path
import hashlib
import re
import subprocess
import time
import zipfile

from verify_ad_free import verify

PACKAGE = "com.dga.pocketide.alpha10"
CERTIFICATE = "3cf7f217414ee09d8f11172277c903adda8349eb95f2d511f4259300afce7a4c"


def run(*args, timeout=180):
    return subprocess.check_output(args, text=True, timeout=timeout, stderr=subprocess.STDOUT)


def metadata(apk, certificate):
    root = Path(__file__).resolve().parents[1]
    config = (root / "app/ide-android/build.gradle.kts").read_text(encoding="utf8")
    code = re.search(r"^\s*versionCode = (\d+)", config, re.M)[1]
    name = re.search(r'^\s*versionName = "([^"]+)"', config, re.M)[1]
    actual = run("aapt", "dump", "badging", str(apk))
    expected = f"package: name='{PACKAGE}' versionCode='{code}' versionName='{name}'"
    if actual.splitlines()[0] != expected and not actual.startswith(expected + " "):
        raise ValueError("Unexpected application ID or version")
    sig = run("apksigner", "verify", "--print-certs", str(apk))
    certs = re.findall(r"Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)", sig)
    if [c.lower() for c in certs] != [certificate.replace(":", "").lower()]:
        raise ValueError("Unexpected signer. Check the signing key before sharing this build.")
    with zipfile.ZipFile(apk) as archive:
        for abi in ("arm64-v8a", "armeabi-v7a", "x86", "x86_64"):
            entry = archive.getinfo(f"lib/{abi}/libaapt2.so")
            with archive.open(entry) as binary:
                if entry.file_size < 100_000 or binary.read(4) != b"\x7fELF":
                    raise ValueError(f"Invalid Android resource compiler for {abi}")
        classes = {f"Ldev/ide/{cls};".encode() for cls in (
            "android/MainActivity", "agent/ui/PocketPanelsKt", "core/agent/PocketActions",
            "core/agent/RouterVault", "core/agent/RouterToolCheck", "core/agent/FixHistory",
            "ui/backend/MemoryHandoffKt", "core/agent/ReviewedEdits", "agent/ui/MultiFilePanelKt",
            "ui/components/PocketComparisonKt", "ui/screens/EditorBottomNavKt",
            "ui/screens/PocketCodeSheetKt", "ui/screens/PocketCodeToolsKt", "ui/screens/LocalRename",
            "ui/backend/PocketGit", "vcs/ui/PocketGitReviewKt", "vcs/impl/GitRepository",
        )}
        for filename in archive.namelist():
            if re.fullmatch(r"classes[0-9]*\.dex", filename):
                data = archive.read(filename)
                classes = {c for c in classes if c not in data}
        if classes:
            raise ValueError(f"Expected class descriptors missing: {classes}")
    print(f"Verified {PACKAGE} {name} ({code}), signing certificate, IDE components and four ABIs.")


def launch(apk, device):
    def adb(*args, timeout=180):
        return run("adb", "-s", device, *args, timeout=timeout)
    if adb("shell", "getprop", "sys.boot_completed").strip() != "1":
        raise RuntimeError("Wait for Android to finish starting.")
    # Reinstall only. A mismatched signing key must leave existing projects untouched.
    # A cold software emulator may need over 15 minutes to transfer and optimize the bundled compilers.
    result = adb("install", "-r", str(apk), timeout=1800)
    if "Success" not in result:
        raise RuntimeError(result)
    adb("shell", "am", "force-stop", PACKAGE)
    start = adb("shell", "am", "start", "-W", "-n", PACKAGE + "/dev.ide.android.MainActivity")
    if "Status: ok" not in start:
        raise RuntimeError("Android did not confirm a timely first frame. Check the device and logcat.\n" + start)
    pid = adb("shell", "pidof", PACKAGE).strip()
    time.sleep(15)
    if not pid or pid != adb("shell", "pidof", PACKAGE).strip():
        raise RuntimeError("Process exited or restarted after launch")
    activity = adb("shell", "dumpsys", "activity", "activities")
    if not any(PACKAGE in line and "ResumedActivity" in line for line in activity.splitlines()):
        raise RuntimeError("IDE is not the foreground activity")
    print("Installed and launched. Foreground activity and process survived the startup check.")


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("--device", help="ADB serial for an optional install and cold launch")
    parser.add_argument("--certificate", default=CERTIFICATE, help="Override only for your own signing key")
    args = parser.parse_args()
    verify(args.apk)
    metadata(args.apk, args.certificate)
    with args.apk.open("rb") as stream:
        digest = hashlib.sha256()
        for part in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(part)
    print("SHA-256", digest.hexdigest())
    if args.device:
        launch(args.apk, args.device)
