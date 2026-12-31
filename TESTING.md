# Alpha 10 verification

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
   button bounds and uses Android Back after each panel. The Code tools test opens
   More, checks the three pages, opens Recent and uses Back to return to the editor.
   GitTest initializes a new project repository, stages the files, cancels the first
   review, reopens it and verifies the local commit summary and clean state.

   ```sh
   ./gradlew :ide-android-e2e:connectedProfileAndroidTest -Pcodeassist.r8=false \
     '-Pandroid.testInstrumentationRunnerArguments.class=dev.ide.android.e2e.AndroidBuildTest#javaAndroidAppBuildsInstallsAndBundles,dev.ide.android.e2e.PocketReviewTest,dev.ide.android.e2e.GitTest'
   ```

3. Manually confirm that the sample activity is visible. Edit its label, save, stop the
   IDE, reopen the project and verify that the next Run shows the new label.
4. Stop midway through a large transfer. Check for no new prompt, then rerun. Reject
   installation once and check for a failed Run and a successful compilation.
5. Try a missing dependency, then fix its version and retry. For 13 or more unresolved
   entries check the remaining count. Repeat on a low-memory device.
6. For live 9Router testing, use an approved test endpoint and profile. Check both the
   model and tool responses. Never record credentials or private prompts in reports.

## Git and GitHub

```sh
./gradlew :vcs-impl:test :vcs-ui:desktopTest --tests '*PocketGitReviewTest'
./gradlew :ide-core:test --tests 'dev.ide.core.PocketGitBackendTest' --tests 'dev.ide.core.backend.Vcs*' --tests 'dev.ide.core.VcsUiContributionTest' --tests 'dev.ide.core.agent.PocketIntegrationTest'
```

- Test init, branches, conflicts, delete resolutions, stashes, history, diffs,
  cloning, fetch, pull, push and rejection using temporary repositories. After
  restaging a path, check that an old confirmation cannot create a commit.
- Verify that the account store and GitHub client tests use fixtures. The loopback
  title test checks the actual payload, changed model refusal and multiline output.
  Keep live sign-in and real provider results separate from fixture results.
- Examine the five phone renders for the commit, missing identity, enlarged text,
  incoming changes and blocked pull. Confirm the blank form cannot write a commit.
- On a disposable branch, amend a local commit, compare the new ID, then test
  a dirty pull. Stage two conflicts with one marker still present and confirm
  neither file is marked resolved. Check a resolved merge and its parents.
- For a live test, use an authorized sandbox repository. Verify sign-in, clone,
  branch creation, fetch, push, pull, a rejected push and account removal without
  publishing tokens or private repository data. Repeat with TalkBack and a keyboard.

## Code tools

```sh
./gradlew :ide-core:test --tests 'dev.ide.core.PocketCodeEngineTest'
./gradlew :ide-ui-screens:desktopTest --tests '*PocketCodeToolsTest' --tests '*PocketWorkspaceTest'
```

- `PocketCodeEngineTest` checks the real Java and Kotlin services on temporary
  projects. Each fixture includes the same name in a second method or function,
  a comment and a string. Check the two expected offsets and a live outline edit.
- `PocketCodeToolsTest` checks UTF-16 boundaries, CRLF, invalid positions, history,
  usage validation, name collisions, preview grouping, stale buffers, Undo and
  Redo. Inspect `code-outline`, `code-jump`, `code-usages`, `code-recent`,
  `code-review` and `code-large` PNGs. The desktop scene uses sample results.
- `PocketReviewTest.openCodeToolsAndInspectRecentLocations` checks Android navigation.
  It does not perform a rename on the emulator.

For manual checks, follow the [rename example](docs/pocket-v2.md#rename-a-local-variable)
in a project copy. Verify a keyboard-driven jump, switch files, use Recent, then
preview and cancel. Apply once and try Undo and Redo before saving. Reopen and build.
Check a read-only tab, a file changed outside the editor and a narrow split window
with display text at 200%. Verify TalkBack announces actions and changed lines.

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
| PocketReviewTest | Android navigation, Code tools, target bounds, Back and local file picker without credentials |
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
