# Alpha 08 verification

Use a clean checkout and an Android SDK with platforms 36 and 36.1 and Build Tools
36.0.0. See [the build guide](docs/pocket-v2.md#build-and-check-from-source) for the
JVM, UI, compiler and APK commands. The Pocket Android workflow builds the profile
variant without R8, checks its signature against the runner key, tests ZIP integrity,
advertising markers, alignment, native compilers and IDE classes, then runs regression
tests. A downloadable artifact alone does not establish that the test job passed.

## On a dedicated emulator

1. Use the verifier with the expected signing fingerprint and device serial. It checks
   process stability and the foreground activity. Use a disposable emulator for UI tests.
2. Run the following tests on that emulator. The Java test creates a project, approves
   installation, returns to the IDE and builds a debug bundle. The picker test opens
   an editor project, navigates through AI chat and checks the local file selection screen.
   The workspace test opens Files, Build and More from the compact bar, checks
   button bounds and uses Android Back after each panel.

   ```sh
   ./gradlew :ide-android-e2e:connectedProfileAndroidTest -Pcodeassist.r8=false \
     '-Pandroid.testInstrumentationRunnerArguments.class=dev.ide.android.e2e.AndroidBuildTest#javaAndroidAppBuildsInstallsAndBundles,dev.ide.android.e2e.PocketReviewTest'
   ```

3. Manually confirm that the sample activity is visible. Edit its label, save, stop the
   IDE, reopen the project and verify that the next Run shows the new label.
4. Stop midway through a large transfer. Check for no new prompt, then rerun. Reject
   installation once and check for a failed Run and a successful compilation.
5. Try a missing dependency, then fix its version and retry. For 13 or more unresolved
   entries check the remaining count. Repeat on a low-memory device.
6. For live 9Router testing, use an approved test endpoint and profile. Check both the
   model and tool responses. Never record credentials or private prompts in reports.

## Multi-file review

```sh
./gradlew :ide-core:test --tests 'dev.ide.core.agent.Pocket*' \
  :agent-ui:desktopTest --tests '*PocketPanelsTest' \
  :ide-ui-components:desktopTest --tests '*PocketHistoryUiTest' --tests '*PocketComparisonTest' \
  :ide-ui-screens:desktopTest --tests '*PocketWorkspaceTest'
```

The CI run saves the test result XML and Compose previews in `Pocket-reports`.
`Pocket-device-tests` contains emulator results. Use an empty local directory for
`SNAPSHOT_DIR` to capture the UI previews when running the desktop tests locally.

| Suite | Coverage |
| --- | --- |
| PocketEditsTest | Source boundaries, duplicate or invalid slots, guidance changes, stale buffers, partial writes, group recovery and retention |
| PocketHistoryTest | Backwards-compatible single fixes, damaged history, build outcomes and offline restore |
| PocketIntegrationTest | Real IDE services and a loopback model endpoint, provider changes, consent, Plan only, selective apply and undo |
| PocketPanelsTest and PocketHistoryUiTest | Narrow-screen previews, history interactions and grouped restore UI |
| PocketReviewTest | Android navigation, target bounds, Back and local file picker without credentials |
| PocketWorkspaceTest | Button actions at 320 dp, normal and double text size, optional tools absent, 3 and 14 notifications, size changes |
| PocketComparisonTest | Exact highlighted range, insertion, deletion, emoji, whitespace and wide and narrow previews |

### Mobile workspace checks

| Area | Exercise | Expected result |
| --- | --- | --- |
| Compact bar | Disable optional tools, reopen the project, then restore them. Try larger text in portrait and a short split window. | Visible buttons remain reachable. A second row or sideways scroll preserves tap targets. |
| Notification badge | Compare `workspace-large.png` and `workspace-large-count.png` at 200% text size. | The three dots, the count (`3` or `9+`) and the More label remain distinct. The action test taps the button. Inspect the images to check spacing. |
| More | Open two files with the same name in different folders, edit one, then switch with Open files. | Folder and unsaved state identify the buffer. Unsaved text survives. |
| Zen mode | Enter from More, press Back and then return to Files. | The editor restores the controls. No project closes. |
| AI review | Switch numbered files while only one is selected. Toggle whitespace and compare long lines on a tablet. | Only an explicit approval changes the selection. The saved file has no added display markers. |
| TalkBack | Traverse each bar item, approval and whitespace control. Check settings, error announcements, reading order and focus after Back. | One focus stop per control. State and file labels identify the action without color alone. |

The previews use Compose desktop rendering. They cannot confirm TalkBack output or how a
specific Android keyboard resizes the editor.

### Manual checks with an approved provider

1. Use a disposable copy of a project with a Kotlin class and a matching test. Save both.
2. Request a change to both files. Check the destination and preview each file.
   Cancel before sending and verify no provider request is logged.
3. Repeat with explicit approval. Inspect the proposed changes and approve just one.
   Verify the other file on disk, then undo from Fix history.
4. Request both changes again and select a debug build after approval. Check Build
   for the result. Reopen the project, disconnect the network and restore both together.
5. Repeat after changing one source outside the IDE. Confirm the stale preview is
   rejected and a newer change is never overwritten. Test with Plan only as well.
