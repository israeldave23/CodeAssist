# DGA Pocket IDE 2.0.0-alpha02 for Android

This ad-free build of CodeAssist 3.58.1 appears as **DGA Pocket IDE Preview**.
Its package ID is `com.dga.pocketide.preview`. The previous debug signing key was unavailable,
so this preview installs alongside Alpha 1. Keep Alpha 1 installed, export a copy of a project
and import it here. Verify the project opens before removing any old copy.
Profiles, credentials, local notes and fix history stay with their respective installations.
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
6. Tap **Save and use** to switch to that model. Use **Edit** to change or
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

Apply the complete patch to `israeldave23/CodeAssist` at
`dc8cb122aed92fa6d57e9f2987fe35f05d468c0b`. The patch includes the earlier ad removal.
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
