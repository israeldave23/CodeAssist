# Pocket IDE Alpha 09

Android 8.0+ · 2.0.0-alpha09 (161) · `com.dga.pocketide.alpha09`

Open a text file on your phone and choose **More → Code tools**. Filter the outline,
enter a line such as `12:3` or choose **Recent** to return to a previous location.
Put the cursor on a Kotlin or Java local variable and choose **Usages** to review a
rename. The preview groups replacements by line. Applying changes the current editor
buffer in one undo step. See the [walkthrough](docs/pocket-v2.md#navigate-and-rename-code).

**Keep Alpha 08 installed.** Alpha 09 has a separate package, storage and test key.
Export and import a project copy, open the files and check the build before using
the new copy. Recreate provider settings separately. Private history stays in Alpha 08.

## Build and verification

GitHub Actions passed **98 tests** on 31 December 2026 (Manila) with no failures or skips.
The profile APK used JDK 25, Android Build Tools 36.0.0 and R8 disabled. Only the docs
and the default verifier certificate changed after this build.

- [Tested source](https://github.com/israeldave23/CodeAssist/commit/011bedbf735fcc7cdac66a54e7809e2078537cfd) on `dga/pocket-v2`
- [Verification run](https://github.com/israeldave23/CodeAssist/actions/runs/52884588863) and [APK artifact](https://github.com/israeldave23/CodeAssist/actions/runs/52884588863/artifacts/18297442994) · 275,725,965 bytes after extraction
- [Test reports and 23 UI previews](https://github.com/israeldave23/CodeAssist/actions/runs/52884588863/artifacts/18297616367) and [Android 11 emulator report](https://github.com/israeldave23/CodeAssist/actions/runs/52884588863/artifacts/18297937566) · GitHub retains the reports for seven days

| Area | Passed | What was checked |
| --- | ---: | --- |
| Core and language services | 60 | Kotlin and Java local resolution, live outlines, Run, provider simulation, handoffs, group edits and restore |
| Compiler | 5 | Kotlin compilation and Android packaging |
| Compose and editor | 29 | 10 Code tools checks, 5 workspace checks, 7 panel checks, 4 comparisons and 3 history checks |
| Android 11 emulator | 4 | Code tools, Recent and Back, workspace touch targets, offline picker, Java sample build, installation and debug bundle |

The downloaded archives matched the checksums from GitHub. Both the runner and the
local verifier checked APK signing, alignment, archive integrity, application identity,
advertising markers, 20 DEX files, IDE classes and the Android resource compiler on
four native architectures.

**APK SHA-256** `f4a625ffeee7b7cfb1c4c16fa489adbdf826ba47b9694212eb1c37e2a253ef79`

**Certificate SHA-256** `ad578e97107d03b75d12b07257f6a81b800bbaaeee435f25a8cfdcdb65179446`

Each run creates a new test key. Use the exact APK above. Its certificate is the
default in `tools/verify_pocket.py`.

## Additional checks

These local checks use an isolated Compose setup with substitute application services
and themes. They are separate from the GitHub test count.

- Ten checks covered position validation, outline filtering, history, rename restrictions,
  cancellation, editor changes and phone controls. The UI checks included taps on the
  Usages tab, a line result, Preview rename and Apply rename. Six previews covered
  the panel in light and dark modes and a review with double text size.
- A seeded run checked 97,619 positions in 1,500 documents containing tabs, mixed
  line endings, non-Latin text and emoji. It rejected positions inside surrogate pairs.
- A second check verified 8,199 target occurrences in 500 rename previews, including
  one with 500 occurrences. The expected output preserved the comments and the
  preview refused a different document revision.

## Limits and next phase

The reviewed rename accepts resolved local variables in editable `.kt` and `.java`
files. The IDE still needs a successful build and behavior checks after a refactor.
The Android test opens Code tools and returns from Recent. It does not type or apply
a rename with a phone keyboard. Physical devices, TalkBack, an in-place upgrade, live
9Router and the generated Java app's first frame remain untested. Provider integration
uses a loopback server. See [known issues](KNOWN_ISSUES.md) and [testing](TESTING.md).

[Alpha 10](ROADMAP.md) focuses on Git and GitHub workflows.
[Alpha 08 verification](https://github.com/israeldave23/CodeAssist/blob/256a6fbf35309a39e2db3452c36ea95079aed8fe/PROJECT_STATUS.md)
remains with the previous build.
