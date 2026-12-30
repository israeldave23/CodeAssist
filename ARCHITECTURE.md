# Android build and run path

- The Android host in `app/ide-android` supplies the system installer and the launch bridge.
  The IDE can run a build in an isolated process. Android UI work is forwarded to the host.
- The core BuildService checks unresolved dependencies across the module closure, runs the
  selected build graph and passes a successful APK to the installer for Run Debug.
- `PocketRun.kt` contains the diagnostic formatter, transfer helper, install result and
  post-build handling. The formatter consumes a sequence and retains at most 12 examples.
- ApkInstallerImpl checks APK provenance and permission, then writes a system session in
  64 KiB chunks. The session owner closes the streams, syncs, registers the receiver and
  submits only after a cancellation check. Failure during preparation abandons the session.
- Android owns confirmation. A matching success callback requests launch through
  PackageLaunchBridge or ApkLauncher. The callback cannot prove that a frame rendered.
  External installers report handoff only.
- The agent UI lives in services/agent-ui. Provider profiles, handoffs and reviewed fixes
  use the core agent services. Tests use synthetic profiles and loopback responses.

## Reviewed edits in Alpha 07

The Compose chat menu opens `MultiFilePanel` on hosts that expose `PocketAgent`.
The local `PocketTools` interface returns preview text and opaque identifiers. It has no
remote IDE RPC. Project changes reset the dialog and clear the backend draft.

1. `ReviewedEdits.catalog` walks regular project sources without following child links.
   `prepare` validates each selection against the physical root, saved bytes and editor
   buffer. The optional guide is read only from the project's root. Provider credentials
   remain in the engine.
2. `PocketActions` binds one draft to its open project, source snapshots and selected
   provider configuration. `AgentBackend.requestEdits` uses the existing model client and
   key pool with a 90-second timeout, a 4,096-token output budget and a bounded response.
   The request has no tool definitions or chat transcript.
3. The response identifies files by numeric slots. Each slot can supply one unique,
   exact match. The parser maps LF-normalized offsets back to the original source and
   preserves line endings. A malformed edit invalidates the response before any save.
4. On explicit approval, the engine rechecks the provider, mode, project, active jobs,
   disk and buffers. It accepts only the approved proposal IDs and an optional target
   from the current non-installing build list. The model cannot specify paths or commands.
5. `FixHistory` stores approved spans and hashes before saving. On a write failure it
   tries to restore its own writes in reverse, retaining recovery records if necessary.
   A batch is a logical group across files. Each disk write remains a separate operation.
   Review the journal after a process interruption. A group restore checks all records
   before writing and preserves newer edits on conflicts.
6. Build observation records a matching outcome only while the affected file hashes
   still match. The history UI groups records by approval and evicts whole groups.
