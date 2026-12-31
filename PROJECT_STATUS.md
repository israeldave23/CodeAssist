# Pocket IDE Alpha 10

Android 8.0+ · 2.0.0-alpha10 (162) · `com.dga.pocketide.alpha10`

Save your edits and open **Source**. Select files to stage, then tap **Review commit**.
Check the branch, expand the staged changes and enter a message. **Commit locally**
saves the result on the device. **Push** and **Pull** have separate confirmations.
See the [Git walkthrough](docs/pocket-v2.md#review-and-sync-git-changes) for setup,
message suggestions, syncing and conflicts.

**Keep Alpha 09 installed.** Alpha 10 has separate storage and a new test key.
Export and import a copy, check the files and build it before relying on the new
copy. For a hosted Git project, check for unpushed work before cloning. Recreate
provider settings separately. Private history stays in the previous installation.

## Build and verification

GitHub Actions passed **182 tests** on 31 December 2026 (Manila) with no failures or skips.
The profile APK used JDK 25, Android Build Tools 36.0.0 and R8 disabled. The only
post-build changes are documentation and the verifier's default certificate.

- [Tested source](https://github.com/israeldave23/CodeAssist/commit/3b0fdc8c3a463053f9893e04fa7f1e8dddaac7a9) on `dga/pocket-v2`
- [Verification run](https://github.com/israeldave23/CodeAssist/actions/runs/52909803341) and [APK artifact](https://github.com/israeldave23/CodeAssist/actions/runs/52909803341/artifacts/18308266905) · 275,828,165 bytes after extraction
- [Test reports and 28 UI previews](https://github.com/israeldave23/CodeAssist/actions/runs/52909803341/artifacts/18307387701) and [Android 11 emulator report](https://github.com/israeldave23/CodeAssist/actions/runs/52909803341/artifacts/18307113907) · GitHub retains these reports for seven days

| Area | Passed | What was checked |
| --- | ---: | --- |
| Git engine and clients | 67 | Working copies, conflicts, clone, push, fetch, pull, rejection, GitHub client and local accounts |
| Git integration | 13 | Repository review, changed index, branch changes, UI contributions and message resources |
| Core and language services | 60 | Run, code navigation, Kotlin and Java rename, fixes, multi-file review, project history and model simulation |
| Compiler | 5 | Kotlin compilation and Android packaging |
| Compose and editor | 32 | Git review and blocked actions, workspace, Code tools, agent panels, comparisons and history |
| Android 11 emulator | 5 | Git creation, staging, cancellation and local commit, workspace, Code tools, multi-file picker, Java sample build, install and debug bundle |

The downloaded artifact archives matched GitHub's SHA-256 digests. The runner and
the local verifier checked the signature, package, version, ZIP checksums, alignment,
advertising markers, IDE components, 20 DEX files and Android resource compiler
binaries for arm64-v8a, armeabi-v7a, x86 and x86_64.

**APK SHA-256** `0186d2bf6b94dfe4393fe900dbc78cab545fc1c55be7b846318622e5a11f4109`

**Certificate SHA-256** `3cf7f217414ee09d8f11172277c903adda8349eb95f2d511f4259300afce7a4c`

Each run creates a new test key. Use the exact APK above. Its certificate is the
default in `tools/verify_pocket.py`.

## Additional checks

[The initial candidate](https://github.com/israeldave23/CodeAssist/actions/runs/52907436853)
passed its tests. Its double-size preview revealed a heading that broke across
words. The tested build above uses a labeled close icon at large text sizes and
keeps each word intact. Only the final run contributes to the counts above.

These local checks are separate from the GitHub count.

- Ran 34 repository tests with the available JGit 7.2 library and an isolated test
  harness. The CI workflow used the project's pinned JGit 6.10.1. A temporary bare
  remote and two working copies exercised a successful pull and a rejected push.
- Rendered the Source panel in a standalone Compose harness, including double
  text size. With a simulated provider, preview made zero calls, Send made one,
  and insertion preserved the existing message body. Opening a staged diff,
  cancelling and drafting offline issued no further requests or commits.

## Limits and next phase

GitHub client tests use fixtures. The model test uses a loopback server. The Android
test covers the local Git flow. Live in-app sign-in, HTTPS sync, real model requests,
TalkBack, physical devices, upgrades and the generated Java app's first frame still
need checks. See [known issues](KNOWN_ISSUES.md) and [testing](TESTING.md).

The [roadmap](ROADMAP.md) proposes terminal feasibility, command output and
cancellation for Beta 01. [Alpha 09 verification](https://github.com/israeldave23/CodeAssist/blob/d7457b2b41688d91ea1fbd8f6557da90afa2714b/PROJECT_STATUS.md)
remains with the preceding build.
