# DGA Pocket IDE 2.0.0-alpha06 for Android

Alpha 6 uses Android 8.0 or later, version code 158 and package
`com.dga.pocketide.testing`. It is based on CodeAssist 3.58.1.

## Before installing

Export projects and verify the copies first. This version shares the Alpha 5 package ID.
A different test certificate prevents an in-place update. If Android reports a conflict,
keep your existing installation and use a separate test device or rebuild with your original key.
Provider credentials and private history do not move with an exported project.

## Run a Java project

1. Create an Android App using Java or open a saved project. Save your edits.
2. Tap the play icon and choose **Run Debug · app**. The build console shows the compiler outcome.
3. For the built-in installer, allow installation from DGA Pocket IDE in Android Settings
   if prompted. Return to the IDE and approve the Android confirmation for your sample.
4. Check the console for Android’s install result and check the launched activity.
   If you decline, the APK can still be valid even though Run reports failure.
   The installer wait ends after ten minutes. Check the installed app before retrying.
   External installers confirm handoff only. Launching a screen is a separate operation.

## Move your work from Alpha 3

1. Leave the old app installed. Save your edits and export a copy of each project.
2. Import a copy into Alpha 6. Check the files and build it before relying on the copy.
3. Use **Copy handoff** in Alpha 3 and follow the import steps below for each project's notes.
4. Recreate provider profiles separately. Saved keys and Auto-Fix history stay in the old app.

The new controls are in English. Leave the AI plugin enabled to use them.

## What changed in Alpha 6

- Run Debug shows progress while copying the APK to the built-in installer. At 100% the
  transfer is complete. Wait for Android to confirm installation before judging the result.
- Stop during transfer cancels staging. Empty or incomplete files fail before submission.
  Once Android accepts the request, use its own dialog to cancel.
- The console lists up to 12 unresolved dependencies. Review the remaining entries in
  Dependencies, check connectivity, repository declarations and versions, then retry.

## Previous changes in Alpha 5

- On low-memory Android devices or devices reporting at most two processors, the
  IDE serializes background indexing and limits concurrent segment loading.
  Larger 64-bit devices keep parallel indexing.
- The default installer checks the session ID and waits for Android’s response.
  Stop cancels the wait. An install failure or timeout no longer counts as a successful Run.
- The new PocketRunTest suite covers concurrency limits, session identity, duplicate
  results, timeout, rejection, cancellation and success.

## Previous changes in Alpha 4

- Saving or deleting a profile checks the saved list against the version loaded by this session.
  If the list changed, restart the IDE to reload it. If the stored list is unreadable, the IDE
  refuses to replace it. Keep app data intact while you check the device's storage and keystore.
- A tool test fails if the final reply contains more than 256 characters, including whitespace.
  The model must return only the requested code.
- The new verification script checks the APK identity, signing certificate, archive, ad SDK
  markers, IDE classes and bundled Android resource compilers. It can also check a cold launch.

## Connect 9Router

1. Start [9Router](https://github.com/decolua/9router) separately and enable a model.
2. In **Settings → AI → Manage**, expand **9Router** and tap **Add 9Router profile**.
3. Name it and check the base URL. For a server on the same phone, the default is
   `http://127.0.0.1:20128/v1`. Use HTTPS for a server on a different machine.
4. Enter the server's API key if needed. **Test connection** requests the model list.
   It sends no project content. A returned list only checks discovery and access.
5. Select a model or type its exact ID. **Test model** sends a short sample prompt to the
   displayed endpoint using the draft credentials. It checks for a nonempty text reply within
   30 seconds. It leaves the active profile, saved key, project, memory and chat untouched.
   The provider can bill the request. This check does not exercise tool calling.
6. **Test tool calling** is optional. It asks the draft model to call a single sample function,
   `pocket_ping`, then checks that the model repeats a freshly generated code from its result.
   The check uses up to two model turns, which the provider may bill. The transport can retry
   a connection failure. The check times out after 45 seconds. **Cancel test** stops waiting,
   though the server may already have accepted a request.
   No IDE tools run. The check sends no project content, notes or chat history.
   A text-only reply, invalid arguments, or failure to return the code will fail this check.
   Check the model's function calling support and the gateway's tool settings. A failed check
   does not prevent saving a profile or using text chat. Passing this sample does not guarantee
   that a model can work with every tool.
7. Tap **Save and use** to switch to that model. Use **Edit** to change or
   delete a profile. Switching profiles keeps the conversation, so start a fresh chat before
   switching if the next server should not see earlier messages.

The Android Keystore protects a separate encrypted profile store. A saved key is never silently
reused at a different address. If the server changes, re-enter the key or deselect **Keep saved key**.
The app includes no 9Router server, credentials or model subscription. Provider billing can apply.

## Keep project notes

Open a project, open the AI chat menu and choose **Project memory**, or send `/memory`.
Record architecture, conventions, work completed and next steps. Each field holds up to 1,500
characters. Tap **Save memory**. Notes are stored in app preferences for that project path.
They stay out of source control and do not travel with an exported project. Avoid putting secrets
here. Clear notes before reusing a directory for a different project.

**Share with AI chat** starts off. Enabling it adds notes to normal project chat requests.
Turning it off stops adding them to future prompts. It cannot recall information already sent
or quoted in a reply. Existing project instructions and file-based agent memory are separate.

**Copy handoff** copies the nonempty sections currently on screen as Markdown. You can paste
them into another session or a project document. Your path and sharing preference are omitted.
This action uses the system clipboard, which other apps or synced devices may be able to read.
Save the notes separately if you want changes to persist here.

### Bring notes into another project or installation

1. In the destination project, open **Project memory → Import handoff** and paste the
   Markdown yourself. The IDE does not automatically read the clipboard.
2. Check the destination project and the combined preview. Each included section replaces
   that section of your draft. Omitted sections keep their current contents. **Cancel import**
   returns to the original draft.
3. Tap **Use draft** to bring the combined notes into the editor with sharing switched off.
   Check the text and tap **Save memory**. Closing without saving leaves the stored notes
   and their previous sharing setting unchanged.

Use the exact second-level headings from **Copy handoff**. Empty, repeated, unrecognized
or oversized sections are rejected. For extra headings inside a section, use `###` or
plain text. A line starting with `## ` always begins a new section.

## Review a compiler fix

1. Run a build. In the build console, tap **AI Auto-Fix** when a Kotlin, Java or XML error
   has a source file and line. Use **Previous** or **Next** to pick one error.
2. Check the provider, file, diagnostic and up to 17 lines of surrounding code. Avoid sharing
   credentials or confidential content. The automatic check catches only some common secrets.
3. Tap **Request a fix** to send that sample to the selected model. This request omits chat
   history and project memory. It gives the model no tools.
4. Review **Before** and **After**. Close the dialog to discard the suggestion. **Plan only**
   blocks applying changes. Pick a build target or **Apply only**. **Apply and rebuild** runs
   one verification build without installing the result or retrying the fix.
5. Open **Fix history** in the build console to see the outcome of a requested rebuild.
   A failure can show the number of compiler errors. A stopped build or a missing result is
   distinct from a pass. A later manual build does not certify an **Apply only** edit.
   Passing the build does not establish that the change behaves correctly.

Save edits and rebuild before requesting help for a stale error. Generated or hidden paths,
links, files larger than 512 KiB and changes outside the preview are excluded. The model can
still suggest incorrect code. Inspect the change and check the new build output.

## Compare and restore

The Android preview saves up to 10 approved changes per project, newest first. Tap **Fix history**,
choose an entry, and compare **Applied** with **Restore**. Tap **Restore previous code** to undo
that change and remove its record. You can do this offline after closing and reopening the project.
Rebuild manually after a restore. If multiple fixes touched one file, restore its newest fix first.
Other files can be restored independently.

Both the editor buffer and the on-disk file must match the approved result. Restore refuses
changed files, links, generated folders and a different project. **Plan only** also blocks
restore. Stop any build or AI request before writing. If an edit conflicts, review your current
work and use the displayed code to resolve the difference manually.

The app keeps only changed spans, their positions, file fingerprints, the relative path, time and
build metadata in a private directory excluded from Android backups. The journal contains source
text. It omits the model request, credentials, diagnostic and explanation. **Clear history** asks
for confirmation and removes these records for this project without changing source files.
The IDE’s separate file history is unaffected. Clear the journal before recycling a project path.
The desktop test host can inject the same storage. Hosts without a storage directory keep records
in memory for the session.

## Build and check from source

Use the current `dga/pocket-v2-alpha02` branch. It includes the preceding phases.

Use the SDK and JDK setup in the root README. Put Android Build Tools on PATH.
Keep the keystore used to sign your own builds outside Git. To install updates over an
existing build, its package, signing identity and version code must be compatible.

```sh
./gradlew :ide-core:test --tests 'dev.ide.core.agent.Pocket*' --tests 'dev.ide.core.PocketRunTest'
./gradlew :agent-ui:desktopTest --tests '*PocketPanelsTest'
./gradlew :ide-ui-components:desktopTest --tests '*PocketHistoryUiTest'
./gradlew :ide-core:test --tests 'dev.ide.core.Android*BuildTest' --tests 'dev.ide.core.AndroidPureKotlinActivityTest'
./gradlew :ide-android:assembleProfile -Pcodeassist.r8=false
python3 tools/verify_ad_free.py app/ide-android/build/outputs/apk/profile/*.apk
```

The commands below use the certificate for the Alpha 6 APK from CI run 52762975829.
For your own build, replace the fingerprint with the SHA-256 digest from your trusted signing key.
With `--device`, put Android Platform Tools on PATH and choose a dedicated, booted test device.
The check reinstalls with `adb install -r` and stops the current app process, so save any open
work first. It never uninstalls an existing package.

```sh
python3 tools/verify_pocket.py DGA-Pocket-IDE-2.0.0-alpha06.apk --certificate a1ef6c9a5752c954764ec83f50d11aed2f57ee39d1de9c29a9c3a63237f8692f
python3 tools/verify_pocket.py DGA-Pocket-IDE-2.0.0-alpha06.apk --certificate a1ef6c9a5752c954764ec83f50d11aed2f57ee39d1de9c29a9c3a63237f8692f --device emulator-5554
```

To check a sample on a disposable emulator, set `POCKET_SAMPLE_APK` to a new absolute file
path ending in `.apk` before running the mixed Java/Kotlin test. The parent directory must
exist. The test copies the debug APK once and refuses to replace an existing file. This
example assumes a clean emulator without `com.example.app`.

```sh
export POCKET_SAMPLE_APK="$PWD/sample.apk"
./gradlew :ide-core:test --rerun --tests 'dev.ide.core.AndroidKotlinBuildTest.assemblesAnApkWithKotlinAndJavaInterop'
adb -s emulator-5554 install "$POCKET_SAMPLE_APK"
adb -s emulator-5554 shell am start -W -n com.example.app/.MainActivity
unset POCKET_SAMPLE_APK
```

The activity should display **hello from kotlin**. The sample uses the IDE build system
on the host with an installed SDK. The phone uses its own bundled tools.

A passing startup check verifies that the process stayed alive and the IDE was in the
foreground. Check onboarding, project creation, typing, building, installing and reopening
on a phone as well. The integration test uses a loopback server, synthetic credentials,
a temporary Kotlin file and a simulated build result. Live 9Router access and the
on-device build pipeline need separate verification.
