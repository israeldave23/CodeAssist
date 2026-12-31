# Alpha 10 limitations

- This preview uses a separate package and a disposable test certificate. Import a
  project copy and configure provider profiles in the new installation. Private history
  and keys stay in the original app. A future in-place update requires signing continuity.
- Git review is for the local Android backend. Remote IDE sessions retain the
  original controls. The new review uses English labels. Cancel preserves the
  message for the working copy in this process. Restarting can lose that draft.
- Review uses the saved Git index. Unsaved editor text and unstaged changes stay
  outside the commit. An external Git client can still change files while a command
  is running. Avoid simultaneous operations. Expanded diffs show up to 6,000 characters.
- The conflict guard checks unmerged files for standard markers at column zero.
  Literal markers such as a line of seven equals signs can also trip the guard.
  Inspect binary files, nonstandard marker widths and manually edited resolutions.
- The sync summary uses the last fetch. Check the remote configuration separately,
  especially on a fork. Push uses the local branch name. Pull uses its upstream
  when configured. A dirty tree blocks reviewed pull, including untracked files.
  Initial GitHub publication remains a separate action that can upload commits.
- AI draft previews support up to 40 staged paths and 2,400 characters, with no
  control or formatting characters. Filenames alone can reveal sensitive details.
  The provider can only infer intent from names and change types. Review the wording.
- Live phone sign-in, private HTTPS clone, GitHub publication, network push and
  pull, real model responses and physical-device behavior still need field testing.
- The Code tools sheet is on the compact layout. Wide layouts retain the existing
  menus and shortcuts. The new sheet uses English labels.
- Code tools skips outline and usage analysis above 300,000 UTF-16 units. Jumps
  still work by line. Availability depends on the active language service and
  indexing. A result list can be incomplete for broken or unsupported code.
- The reviewed rename is for resolved local variables in `.kt` and `.java` only.
  It accepts simple ASCII names and at most 500 occurrences. It can reject a
  harmless name that also occurs in a comment or another scope. It does not
  prove that a rename preserves program behavior. Inspect the preview and build.
- A project edit can move a recorded location. History tracks offsets and merges
  multiple stops on the same line. Undo depends on the open editor session.
- The compact bar hides during ordinary keyboard input, a focused lesson, Zen mode
  or a full-screen preview. In a short or very narrow split window, scroll the row
  sideways to see the other buttons. The wide editor still uses its side rails.
- Comparison highlights mark one continuous range, which can include unchanged
  text between separate differences. Line numbers refer to the displayed snippet.
  When Show whitespace is on, copying visible code can copy the display symbols.
  Turn it off before copying. Changing this setting never edits a file.
- File navigation and approval state last for the current review only. Returning to
  the request discards proposals. Closing the dialog or leaving the project can
  discard the draft. Save source edits separately.
- Large-text layouts have automated preview coverage. TalkBack, switch access,
  third-party color schemes and vendor-specific font scaling still need device checks.
- The provider tests use local simulated responses. Live provider authentication,
  provider billing, private gateways and model-specific answer quality need separate checks.
- Multi-file review operates on up to four existing text sources and 24,000 combined
  characters. It has one contiguous change per file. It cannot create, move or delete
  files. Search stops at 3,000 results, 12,000 visited entries or 32 levels of nesting.
- Every selected source is sent in full after confirmation. The credential detector is
  heuristic. Inspect the text and any optional guidance before sharing.
- File saves are separate writes. An OS shutdown, full disk or concurrent edit can
  interrupt recovery. Check the files and Fix history before retrying. Back up important
  work first. Changes on disk or in the editor can block group restore.
- Approval of only part of a related change can break the build. Check the diff and build
  the affected modules. A successful compile alone does not verify the behavior.
- Physical device memory pressure, cancellation under storage pressure, first-frame
  contents of generated apps and recovery of unsaved buffers still need testing.
