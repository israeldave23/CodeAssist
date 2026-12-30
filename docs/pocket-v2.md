# DGA Pocket IDE 2.0.0-alpha03 for Android

This ad-free build of CodeAssist 3.58.1 appears as **DGA Pocket IDE Alpha 3**.
Its package ID is `com.dga.pocketide.alpha03`. The Alpha 2 signing key was unavailable.
This version installs alongside Alpha 2. Keep your existing app installed while you
export each project and import a copy here. Check that the project opens and builds.
Use **Copy handoff** in Alpha 2 to transfer notes using the steps below.
Recreate provider profiles separately. Credentials and fix history stay in the old installation.
The new controls are in English. Leave the AI plugin enabled to use them.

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

The Alpha 3 patch applies to `israeldave23/CodeAssist` at
`45332b6d02407be0eb5ce24406e7aad5e2a1a979` on `dga/pocket-v2-alpha02`.
From a clean checkout of that commit, run `git am /path/to/DGA-Pocket-IDE-2.0.0-alpha03.patch`.
Use the Android SDK and JDK setup in the root README.

```sh
./gradlew :ide-core:test --tests 'dev.ide.core.agent.Pocket*'
./gradlew :agent-ui:desktopTest --tests '*PocketPanelsTest'
./gradlew :ide-ui-components:desktopTest --tests '*PocketHistoryUiTest'
./gradlew :ide-android:assembleProfile -Pcodeassist.r8=false
python3 tools/verify_ad_free.py app/ide-android/build/outputs/apk/profile/*.apk
```

The integration test starts a temporary loopback server, uses synthetic credentials and edits a
temporary Kotlin file. No personal account is needed. Keep the signing key from your own builds
for subsequent updates.
