# Pocket IDE Alpha 07

Android 8.0+ · 2.0.0-alpha07 (159) · `com.dga.pocketide.alpha07`

Open **AI → More → Multi-file edit** inside a project. Preview the files going to your
selected provider and approve each proposed change. The IDE can run one build after
saving. **Build → Fix history** restores the approved files together.

**Keep Alpha 06 installed** until you have exported and checked copies of your projects.
The new package uses separate storage and a new test signing key. Provider settings
and private history stay with the original installation.

## Build and tests

On 30 December 2026, GitHub Actions built the APK and passed all 74 selected tests
with no failures or skips. Only documentation and the verifier’s default signing
fingerprint changed after the build.

- [Source](https://github.com/israeldave23/CodeAssist/commit/112cffd26e8c7af405a4c02ea5208c5b263503f1) on `dga/pocket-v2`
- [Android verification](https://github.com/israeldave23/CodeAssist/actions/runs/52782160588)
- Profile build without R8 using JDK 25 and Android Build Tools 36.0.0
- [APK artifact](https://github.com/israeldave23/CodeAssist/actions/runs/52782160588/artifacts/18254539182) · 275,561,065 bytes after extraction
- [Test reports and UI previews](https://github.com/israeldave23/CodeAssist/actions/runs/52782160588/artifacts/18255216867) · GitHub retains the reports for seven days
- [Android 11 emulator report](https://github.com/israeldave23/CodeAssist/actions/runs/52782160588/artifacts/18254429337)

The local checks reuse test cases and are excluded from the workflow count.

| Check | Result |
| --- | --- |
| Pocket run, history, multi-file edits, provider integration and handoff | 58 passed |
| Android Kotlin and Java compilation and packaging | 5 passed |
| Compose panels and history UI | 9 passed. Reviewed 10 UI previews. |
| Android 11 emulator | 2 passed. Created a Java project, built and installed its debug APK and built a debug bundle. Opened the offline Multi-file edit picker in a Kotlin project. |
| APK inspection | Passed on the runner and after download. Signature, alignment, archive integrity, advertising markers, 20 DEX files, IDE components and four native architectures checked. |
| Local edit and history checks | 19 repository tests and two additional local tests passed in isolation. Included 128 mixed-text apply and restore cases and interruption at each of four restore writes. |

**APK SHA-256** `c3dfdd2b4859a528836dbda17f020a865dfdc7746d126ca6075ec2e7415076a0`

**Certificate SHA-256** `9025242a99477d11709358f96498459312f96107bba1cfb35e26ab5aaffa3904`

The download matched the artifact digest supplied by GitHub. The default certificate in
`tools/verify_pocket.py` matches this APK. A new workflow run generates a different key.
Use the specific APK above to reproduce the installation.

## Limits

The provider test uses a local simulation. Live 9Router authentication and model responses
were not tested. Physical devices, low-memory behavior and in-place upgrades need separate
checks. The Java install test does not assert the contents of the launched app’s first frame.

See the [walkthrough](docs/pocket-v2.md#review-a-multi-file-edit), [test plan](TESTING.md)
and [known issues](KNOWN_ISSUES.md). Alpha 08 focuses on mobile navigation and layout.

## Earlier verification

[Alpha 06 status and troubleshooting](https://github.com/israeldave23/CodeAssist/blob/1dfeb63b46038343d3c2b85d027aaf158df749cc/PROJECT_STATUS.md)
covers the installer changes and the Android 11 Java build, install and bundle test.
