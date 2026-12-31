# DGA Pocket IDE 2.0.0-alpha10 for Android

Alpha 10 uses Android 8.0 or later, version code 162 and package
`com.dga.pocketide.alpha10`. It is based on CodeAssist 3.58.1.

## Before installing

Install the new test APK alongside Alpha 9. Each version has separate app storage and
provider settings. Leave the previous installation intact until you have exported and tested
a copy of each project. The test certificate in the linked build belongs to that run alone.

## Review and sync Git changes

Open the project, save your edits and tap **Source** on the bottom bar. On a wide
screen, choose **Git** on the side rail. Enable the version-control plugin if the
entry is missing. Start with a disposable copy when learning the workflow.

1. Choose **Create repository** for an existing folder. To start from a remote,
   choose **Clone a repository** and supply its URL and destination folder.
   Open **GitHub** for accounts and private repository access. Device sign-in
   depends on the build's GitHub client configuration. Keep access tokens out of URLs.
2. Check the branch at the top. The branches screen lets you create or switch
   branches. Tap a changed file to review its diff. Stage selected files, or use
   **Stage all** only after checking the list for keys, local settings and outputs.
3. Choose **Review commit**. Check the staged and unstaged counts. Scroll down and
   tap each staged file for a preview of the saved changes. The comparison uses
   the Git index. Further edits need to be saved and staged again to be included.
4. Enter a message. If your Git identity is missing, enter a name and email for
   this commit. These become part of Git history. To keep defaults, use **Accounts**.
5. Tap **Commit locally**. Confirm the new summary in **History**. This step works
   offline. **Cancel** keeps the message for this project while the app stays open.

If you see **Review amend**, you can change the last local commit's message with
no new files staged. With staged files, select **Amend** in the review to include
them in the replacement commit. Amending changes the ID and retains the original
author. Avoid amending commits other people already use.

### Draft a title

Leave the first line blank and choose **Suggest offline** to insert a title based
on the staged filenames. Edit that title before committing.

With a configured AI provider, **Preview AI request** shows the destination, change
types and relative paths. Look for sensitive names. **Send to model** sends the
previewed list with a fixed writing instruction. File contents, diffs, your draft,
project notes and chat history stay out of the request. **Use title** or **Replace
title** inserts the suggestion while retaining the remaining lines. You still
control the final wording and the commit.

### Fetch, pull and push

Use **Fetch** to update remote information without merging. Counts describe the
last known state. With no remote, **Connect to GitHub** opens setup. Publishing
creates a repository and can send your commits, so check the account and visibility.

| Action | Check before confirming |
| --- | --- |
| Pull | Save, commit or stash pending work. The remote branch on the left will be integrated into the local branch on the right. |
| Push | Check the destination on the right. Push uses the local branch name, even when the upstream has a different name. Only commits are sent. |
| Rejected push | Keep the local commit. Fetch, inspect History, integrate incoming changes, resolve any conflicts and retry Push. |

If a review expires, refresh Source, check the branch and staged diffs and open a
new review. If a merge conflicts, edit and save each affected file, remove remaining
markers, then use **Mark resolved**. A remaining standard marker in a selected
conflicted file stops the group before staging. Check the staged result, build and
commit the resolution. Verify binary files and intentionally deleted files separately.

## Navigate the mobile workspace

Open a project and dismiss the keyboard to see the bottom bar. In a focused lesson,
full-screen preview or Zen mode, return to the regular editor first. A wide window
uses the existing side rails.

| Control | What opens |
| --- | --- |
| Files | The project tree, even if Search was the last drawer you used |
| Search | Project search |
| Source | Version control when its plugin is enabled |
| AI | Chat when it is the primary right-side tool |
| Build | The build console, including before the first build. Tapping Build never starts a build. |
| More | Code tools, file shortcuts, notifications and project tools |

Use **Back** to dismiss the active drawer, console or More sheet. The play button
still starts Run. A check, cross or dash on Build indicates success, failure or a
stopped build. Open the console for details. The badge on **More** shows `9+` when
there are ten or more unread notifications. Open **More** to check notifications.

### Return to work in progress

1. Use **More → Go to file** to find a file by name.
2. Open another file, then choose **More → Open files**. Expand the list to see
   your open tabs, most recent first. Check the folder if two files share a name.
3. Tap a file to return to its editor buffer. **Unsaved changes** means that tab
   still needs saving. Switching tabs does not save or reload the file.
4. Choose **More → Zen mode** with a file open to hide surrounding controls. Press
   **Back** or use the exit button to return to the normal editor.

Larger text can move the bottom controls into two rows. In short windows, scroll the
row sideways if needed. You can still open Files from the top bar or swipe up for Build.

## Navigate and rename code

Open a text file on a phone. Dismiss the keyboard, then tap **More → Code tools**.
The header shows the current filename and cursor position. The editor uses the open
buffer, including unsaved changes. These tools do not require an AI account.

| Tab | What to do |
| --- | --- |
| Outline | Filter this file's declarations by name or detail. Tap one to jump. Use **Search project symbols** for other files. |
| Usages | Put the cursor on a name before opening the sheet. Tap a resolved read, declaration or write to go there in this file. |
| Recent | Choose **Back**, **Forward**, **Last edit** or a listed location. A new jump clears Forward. Android Back dismisses the sheet. |

Enter `12` to jump to the start of line 12, or `12:3` for its third column. Tap the
result to move. Both numbers start at one. Columns count UTF-16 units, so a tab counts
as one and many emoji count as two. A jump cannot split a surrogate pair or land inside
a Windows line ending. Invalid input leaves the cursor alone.

### Rename a local variable

For example, consider this Kotlin function.

```kotlin
fun subtotal(price: Int): Int {
    val qty = 2
    return price * qty
}
```

1. Put the cursor on either occurrence of `qty`. Choose **More → Code tools → Usages**.
2. In **New variable name**, enter `quantity`. Tap **Preview rename**.
3. Check the minus and plus lines. Both the declaration and the read should change.
   **Edit name** or Android Back returns to the input. Closing cancels the preview.
4. Tap **Apply rename** after the last changed line. One editor **Undo** restores both
   names. Redo reapplies them. Save using your usual editor settings and run a build.

The rename edits this tab only. It uses language-service results with no text-search
fallback. Classes, fields and parameters need the existing refactoring commands.
If the rename field is missing, check that indexing finished, the file is editable and
the cursor is on a Kotlin or Java local variable. Reopen Code tools after resolving
any changes on disk. Choose a fresh name using ASCII letters, digits and underscores.
A name must be at most 80 characters, must not start with a digit and cannot consist
of underscores alone. Reserved words and names already in the file are blocked.

## Run a Java project

1. Create an Android App using Java or open a saved project. Save your edits.
2. Tap the play icon and choose **Run Debug · app**. The build console shows the compiler outcome.
3. For the built-in installer, allow installation from DGA Pocket IDE in Android Settings
   if prompted. Return to the IDE and approve the Android confirmation for your sample.
4. Check the console for Android’s install result and check the launched activity.
   If you decline, the APK can still be valid even though Run reports failure.
   The installer wait ends after ten minutes. Check the installed app before retrying.
   External installers confirm handoff only. Launching a screen is a separate operation.

## Move your work from an earlier alpha

1. Leave the old app installed. Save your edits and export a copy of each project.
2. Import a copy into Alpha 10. Check the files and build it before relying on the copy.
3. Use **Copy handoff** in the old version and follow the import steps below for each project's notes.
4. Recreate provider profiles separately. Saved keys and Auto-Fix history stay in the old app.

Multi-file review uses English labels and requires the AI plugin. Files, Build and
the workspace shortcuts also work with the plugin disabled.

## Review a multi-file edit

For example, open a small app with a cart and a corresponding unit test. Select both and
ask the model to change the default quantity from one to zero and update the test.

1. Save your files. In the **project editor**, open **AI → More (⋯) → Multi-file edit**.
   The AI tab on the home screen is a different tool. Choose your model in the chat header.
2. Enter a specific task and select one to four saved Kotlin, Java or XML files. Filter by
   folder or filename to narrow the list. Include the root `AGENTS.md` only when its contents
   are appropriate to share. It is optional and read-only.
3. Tap **Preview request** and expand each file to check the text. Check the destination
   and model. Remove passwords, keys and confidential information yourself. The automatic
   checks only recognize some patterns.
4. **Send to model** sends the task, selected relative paths and contents and any guidance
   you enabled. The request omits prior messages and project memory, even when sharing is on.
   It uses your chosen provider or gateway, including 9Router, without dispatching tools.
   Provider fees and normal key failover can apply. Closing the dialog cannot recall data
   that has already been transmitted.
5. Use the numbered file buttons or **Next file** to switch proposals. Inspect **Before**
   and **After**. Tap **Apply this change** only for edits you want. A check marks each
   selected file. Moving to another file cannot approve it. Check **Selected for saving**
   before continuing. **Plan only** blocks saving. **Auto accept** still requires approval
   in this dialog. **Edit request** returns to your task and file choices, discarding
   proposals and approvals. Android Back has the same effect during an idle review.
6. Use **Apply selected** or choose a non-installing build under **After approval** and tap
   **Apply and build**. The IDE requests that build once. It does not repeat model calls
   after a failed build. You can investigate a specific error with **AI Auto-Fix**.
7. Open **Build → Fix history** to compare or restore the approved set together, even
   after reopening the project. The journal keeps up to ten file records and retires
   whole groups together. A four-file edit takes four slots.

The combined source limit is 24,000 characters. The task limit is 1,500 characters and
the optional guidance limit is 4,000. The model can propose one contiguous replacement
per selected file. A missing or non-unique match, duplicate slot, unknown file, provider
switch or stale editor buffer blocks the change. Refresh the review after correcting it.
The catalog skips hidden paths, symlinks and common build and vendor folders.

### Read a code comparison

A minus sign marks the current snippet and a plus sign marks the replacement. On a wide
screen the snippets sit side by side. A narrow screen or larger text stacks them. For
undo, **Applied** shows the recorded edit and **Restore** shows what would replace it.
Check the entire snippet, including the context around the highlighted range.

Use **Show whitespace** to display spaces (·), tabs (→) and line breaks (↵). Turn it off
before copying code. These symbols never go into the saved file. The same control appears
in **AI Auto-Fix** and **Fix history**. An empty replacement removes the indicated text.

## Previous changes in Alpha 6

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
Single-file fixes in unrelated files can be restored independently. Grouped edits must be restored together.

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

Use the current `dga/pocket-v2` branch. It includes the preceding phases.

Use the SDK and JDK setup in the root README. Put Android Build Tools on PATH.
Keep the keystore used to sign your own builds outside Git. To install updates over an
existing build, its package, signing identity and version code must be compatible.

```sh
./gradlew :ide-core:test --tests 'dev.ide.core.agent.Pocket*' --tests 'dev.ide.core.PocketRunTest' --tests 'dev.ide.core.PocketCodeEngineTest'
./gradlew :ide-core:test --tests 'dev.ide.core.PocketGitBackendTest' --tests 'dev.ide.core.backend.Vcs*' --tests 'dev.ide.core.VcsUiContributionTest'
./gradlew :vcs-impl:test :vcs-ui:desktopTest --tests '*PocketGitReviewTest'
./gradlew :agent-ui:desktopTest --tests '*PocketPanelsTest'
./gradlew :ide-ui-components:desktopTest --tests '*PocketHistoryUiTest' --tests '*PocketComparisonTest'
./gradlew :ide-ui-screens:desktopTest --tests '*PocketWorkspaceTest' --tests '*PocketCodeToolsTest'
./gradlew :ide-core:test --tests 'dev.ide.core.Android*BuildTest' --tests 'dev.ide.core.AndroidPureKotlinActivityTest'
./gradlew :ide-android:assembleProfile -Pcodeassist.r8=false
python3 tools/verify_ad_free.py app/ide-android/build/outputs/apk/profile/*.apk
```

The commands below use the certificate for the Alpha 10 APK listed in PROJECT_STATUS.md.
For your own build, replace the fingerprint with the SHA-256 digest from your trusted signing key.
With `--device`, put Android Platform Tools on PATH and choose a dedicated, booted test device.
The check reinstalls with `adb install -r` and stops the current app process, so save any open
work first. It never uninstalls an existing package.

```sh
python3 tools/verify_pocket.py DGA-Pocket-IDE-2.0.0-alpha10.apk --certificate 3cf7f217414ee09d8f11172277c903adda8349eb95f2d511f4259300afce7a4c
python3 tools/verify_pocket.py DGA-Pocket-IDE-2.0.0-alpha10.apk --certificate 3cf7f217414ee09d8f11172277c903adda8349eb95f2d511f4259300afce7a4c --device emulator-5554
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
two temporary Kotlin files and a simulated build result. For emulator results see
[phase status](../PROJECT_STATUS.md). A live provider requires its own check.
