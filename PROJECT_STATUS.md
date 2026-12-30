# Pocket IDE Alpha 08

Android 8.0+ · 2.0.0-alpha08 (160) · `com.dga.pocketide.alpha08`

On a phone, open a project and use **Files** or **Build** in the bottom bar. The
**More** sheet can find files and switch between open tabs. The AI review now shows
individual proposals, highlights the changed range and lists the files selected for
saving. See the [mobile guide](docs/pocket-v2.md#navigate-the-mobile-workspace).

**Keep Alpha 07 installed.** This test build has a new package and a separate signing
key. Export and import a copy of each project and verify it before relying on the new
installation. Recreate provider settings separately. Private history stays in Alpha 07.

## Build and verification

GitHub Actions passed **85 tests** on 31 December 2026 (Manila). None failed or
were skipped. The profile APK was built with JDK 25, Android Build Tools 36.0.0 and
R8 disabled. The only changes after this build were the documentation and the
verifier’s default certificate fingerprint.

- [Tested source](https://github.com/israeldave23/CodeAssist/commit/1d6d339f0ee9d197b3a50857333ec29e2ae00532) on `dga/pocket-v2`
- [Android verification](https://github.com/israeldave23/CodeAssist/actions/runs/52834466081) and [APK artifact](https://github.com/israeldave23/CodeAssist/actions/runs/52834466081/artifacts/18275752660) · 275,623,041 bytes after extraction
- [Test reports and 17 UI previews](https://github.com/israeldave23/CodeAssist/actions/runs/52834466081/artifacts/18275033588) and [Android 11 emulator report](https://github.com/israeldave23/CodeAssist/actions/runs/52834466081/artifacts/18275349534) · GitHub retains these reports for seven days

| Area | Passed | Coverage |
| --- | ---: | --- |
| Core | 58 | Run, tools, handoff, provider simulation, edits and recovery |
| Android compiler | 5 | Kotlin compilation and Android packaging |
| Compose | 19 | 7 provider and review panels, 4 comparisons, 3 history checks and 5 workspace checks |
| Android 11 emulator | 3 | Opened Files, Build and More, checked touch targets and Back, opened the offline file picker, built and installed a Java sample and built its debug bundle |

The downloaded artifacts matched GitHub’s SHA-256 digests. The runner and local
verifier checked APK signing, ZIP alignment and integrity, application identity,
advertising markers, 20 DEX files, key IDE classes and the resource compiler for
four native architectures.

**APK SHA-256** `16c9f2c4d1aeff8d8da1735d0017849909fa65d8fca40f5a6a470f95c9f6df2e`

**Certificate SHA-256** `3d6d5f40aeb524fece4a55e691d0b97745dbdfb03d4816047c971da3c8c02f70`

Use the APK from this run. Each workflow creates a different test key. The
fingerprint in `tools/verify_pocket.py` identifies the signer of this APK.

## Additional checks

These local checks are separate from the workflow count. They include repeated cases
and use an isolated Compose harness with substitute services and themes.

- The first 12 navigation, comparison, history and approval checks passed. Reviewing
  the [first build](https://github.com/israeldave23/CodeAssist/actions/runs/52830766402) at 200% text size exposed an overlap
  between the unread count and More. The badge now has its own space. Five navigation
  tests passed after the fix, including a new case for `9+`.
- All 120 simulated taps across 24 navigation layouts reached their expected actions.
  These combined 100%, 140% and 200% text, both reading directions and each combination
  of the Source and AI buttons. A separate 240 × 240 dp view scrolled from Files to More.
- Three checks used a simulated editor to exercise Go to file, Zen mode and two
  identically named files in different folders. The switch returned to the same tab
  object with its unsaved text.
- For 10,000 seeded pairs of sample snippets, replacing the indicated span reconstructed
  the proposed text and left Unicode surrogate pairs intact.
- A source check compared 10 foreground and background pairs across six built-in
  palettes in light and dark mode. The lowest computed contrast was 4.52:1 for
  primary text on the Aurora light surface container. This check covers the sampled
  UI colors only. It excludes wallpaper, custom themes and disabled controls.

## Limits and next phase

The provider integration test uses a loopback server. Live 9Router, physical devices,
TalkBack, keyboard behavior on specific phones and an in-place upgrade were not tested.
The Java test checks installation and bundling. It does not verify the generated app’s
first frame. See [known issues](KNOWN_ISSUES.md) and the [test plan](TESTING.md).

[Alpha 09](ROADMAP.md) focuses on editor navigation and refactoring.
[Alpha 07 verification](https://github.com/israeldave23/CodeAssist/blob/95dd6069d6b25de93eff95077c25ba57abc060ba/PROJECT_STATUS.md)
is preserved with the previous code and certificate.
