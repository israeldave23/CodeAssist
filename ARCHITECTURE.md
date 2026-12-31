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

## Mobile workspace in Alpha 08

`CompactLayout` gives `BuildDock` and the editor spacer the same measured bar height.
`workspaceLayout` takes the available width, height, system font scale and number of
visible tools. It uses two rows when one row is too narrow and there is room for a
second. In shorter windows each row can scroll horizontally. The wide layout retains
its side rails. A build only changes the Build icon and its accessible state.

| Entry | State owner | Action and return path |
| --- | --- | --- |
| Files, Search, Source | `IdeUiState` and the left drawer | Select a panel. Back dismisses it, while choosing a file returns to the editor. |
| AI | Right-side tool registry | Open the primary tool. Back dismisses it. |
| Build | `consoleOpen` and `BuildDock` | Open the console with the latest status. Starting a run remains a separate action. |
| More | `moreOpen` and `WorkspaceShortcuts` | Open the Files palette, expand live tabs by recency or enter Zen mode. Back dismisses the sheet or exits Zen mode. |
| Review edits | `MultiFilePanel` | Switch the visible proposal by index. Approval IDs are stored separately. Edit request discards proposals and preserves the task and file choices. |

`PocketComparison` is a display component shared by the AI plugin, Auto-Fix and Fix
history. It normalizes CRLF for display and compares a common prefix and a non-overlapping
suffix. The two inner spans determine the highlights. This is linear in snippet length.
Whitespace symbols are computed from those spans for display only. Original source
snapshots, approval and restore stay in the core services. Switching the displayed file
does not modify the selection or initiate a provider request.

## Editor tools in Alpha 09

`DestinationSheets` opens `CodeToolsSheet` from the compact More menu. The sheet
captures the active tab, its immutable `EditorDocument` and the starting caret.
`CodePanelState` owns the page, input and pending preview. Leaving the sheet drops
the draft. The editor session continues to own the actual text.

- **Outline** asks `EditorService.fileStructure` for declarations in the live text.
  Numeric positions use the document's line index. `IdeUiState.jumpInEditor` records
  the old position and moves the cursor without reopening or saving the file.
- **Recent** uses the existing `NavigationHistory` and the tab edit order. Opening
  another path checks the active path again before placing the cursor.
- **Usages** requests `usageHighlights` and `prepareRename`. The Java and Kotlin
  language services identify the target and its occurrences. The local rename
  requires the matching language and local kind, a declaration or write at the
  start, a hit at the caret, exact token text and ordered non-overlapping ranges.
- **Preview** groups changes by line. Confirmation checks tab identity, view mode,
  document identity, caret, read-only and stale flags, composition and inline editing.
  `LocalRename.applyTo` replaces the ranges from highest to lowest inside a single
  editor batch. The caret follows the selected reference. Normal dirty tracking,
  saving, Undo and Redo stay in the editor. No project-wide write or AI call runs.

## Local Git review in Alpha 10

`GitPanel` uses the local `PocketGit` extension on `VcsBackend`. The regular
`VcsService` and remote IDE protocol remain compatible. The host creates a
short-lived `GitReview` with the displayed status, author and target. Its callbacks
can read a selected staged diff or execute the reviewed action. Credentials remain
in the backend. The user can supply a missing Git identity for this commit only.

The existing repository mutex covers the comparison and command. The JGit revision
contains the working tree, full branch, HEAD, operation, merge parents and ordered
index entries with their paths, stages, modes and object IDs. A changed blob on a
previously staged path invalidates the review. Unstaged edits are excluded from the
commit. Reviewed push and pull also compare the remote, configured URLs and target
branch. Pull checks for a clean working tree again. Push uses a non-force refspec.
Other Git processes are outside this mutex.

Both Stage and Mark resolved validate selected unmerged index entries before the
first Git add or removal. A stream scan checks standard and diff3 marker lines
without buffering a whole file. Deletions are valid resolutions. Early NUL bytes
indicate binary content and symlinks are excluded from the text scan.

Offline titles use only local metadata. For the optional model draft, `PocketActions`
builds a bounded list of staged paths and change types. `AgentBackend` validates the
selected configuration again and sends that list with a fixed title instruction
through the one-shot client. There is no chat history, file body, project memory
or tool access in the request. A response has to finish within 45 seconds and yield
one plain line of at most 100 characters. Only an explicit tap changes the draft.
