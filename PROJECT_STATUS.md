# Pocket IDE Alpha 06

Version 2.0.0-alpha06, code 158, Android 8.0+, package `com.dga.pocketide.testing`.
The profile APK was built without R8 from commit `3604af3d11e91ef64276a646666a4adbaad6d7b7`.
[Verification run](https://github.com/israeldave23/CodeAssist/actions/runs/52762975829)
and [APK artifact](https://github.com/israeldave23/CodeAssist/actions/runs/52762975829/artifacts/18248165130).

| Check | Evidence |
| --- | --- |
| Transfer, cancellation, session and dependency diagnostics | 13 local JVM tests passed |
| Profile assembly | GitHub Actions passed |
| Core, Pocket agent, UI and Android compiler regression tasks | GitHub Actions passed |
| APK inspection | Passed on runner and after download. Signature, alignment, archive integrity, advertising checks, 20 DEX files and four ABIs verified. |
| Android 11 install and startup | Verified the downloaded APK on a clean emulator. The launcher resumed and the Projects screen appeared. |
| Live 9Router | No authorized live test endpoint supplied. Loopback coverage only. |

The first CI verification rejected the signing identity. The second run created an explicit
test key and checked its certificate before upload. The local Gradle build encountered
connection resets fetching IntelliJ artifacts. Use the linked CI build for this phase.

- APK SHA-256 `7fa4d3cbffcf1d289fffa0c40c32bb70e754358ac885fcd12bb15ce628f38992`
- Certificate SHA-256 `a1ef6c9a5752c954764ec83f50d11aed2f57ee39d1de9c29a9c3a63237f8692f`

See [known issues](KNOWN_ISSUES.md) before installing and [test plan](TESTING.md) for device checks.

## Android test history

The first Java test tried to prepopulate preferences before project creation. A diagnostic
run confirmed that Android 11 denied the test shell access to the external app folder even
after the IDE reached Projects. The revised AndroidBuildTest uses the welcome screen
and UI controls without reading or writing the IDE preference file.
[Android 11 device run](https://github.com/israeldave23/CodeAssist/actions/runs/52769387286)
uses the exact uploaded APK, checked against its SHA-256 before installation.

**Passed** on Android 11. The UI test created a Java app, ran the debug build,
verified package installation, returned to the project and built its debug AAB.
It did not assert the content of the first rendered frame. Only test and documentation
files changed after the APK was built.
