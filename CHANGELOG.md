# Pocket IDE changes

## 2.0.0-alpha10 (162)

- Added a Source review with the current branch, staged paths, expandable diffs,
  a commit message, one-time identity fields and an explicit amend warning.
- Local commits and sync have separate confirmations. Push shows its same-name
  target and warns when tracking a different branch. Pull requires a clean tree.
- Recheck the exact staged content before committing. Refuse unresolved markers
  in conflicted files before adding any path in the requested group.
- Suggest a title offline, or preview staged paths and change types for an optional
  model request. Inserting a suggestion preserves the message body.
- Extended CI to include real JGit repositories, GitHub client and account tests,
  Source previews and an Android repository, stage, cancel and commit flow.
- The APK uses `com.dga.pocketide.alpha10` and a separate test key.

## 2.0.0-alpha09 (161)

- Added **More → Code tools** for phones. Search declarations in the current
  buffer or enter a one-based line and optional column.
- Added in-file usage navigation and quick access to Back, Forward, Last edit and
  recent locations. A failed file open no longer moves the cursor in a different tab.
- Added a local variable rename preview for Kotlin and Java. Review all affected
  lines and apply them to the open tab as one undoable edit.
- Added tests for the language services, editor history, input validation, undo,
  phone controls and Android Back. Updated the APK checks for the new editor tools.
- The preview uses `com.dga.pocketide.alpha09` and a separate test key.

## 2.0.0-alpha08 (160)

- Put Files and Build in the compact editor bar. Keep all buttons in the same order
  as a build starts or finishes. Give large text a second row when space allows.
- Added Go to file, Open files and Zen mode to More. Open tabs show their folders
  and unsaved changes. Selecting a tab uses the existing editor buffer.
- Added one comparison at a time, numbered file navigation, a summary of selected
  files and a separate whitespace display. Auto-Fix and undo use the same comparison.
- Added accessible names and states, larger tap targets and tests for narrow and
  enlarged layouts, navigation, comparisons and Android Back behavior.
- Placed unread counts beside the More icon so that `9+` stays legible at double
  text size. The accessible label includes the full count.
- Use `com.dga.pocketide.alpha08` so the previous test build can stay installed.

## 2.0.0-alpha07 (159)

- Added **AI → More → Multi-file edit** with local source search, optional project
  guidance and a preview before sharing.
- Added per-file approval, one optional verification build and grouped restore in Fix history.
- Added project, provider, editor and disk checks and guarded rollback on a failed save.
- Added loopback provider integration coverage, narrow-screen previews and Android picker
  coverage. CI now saves test reports with the APK.
- Changed the preview package to `com.dga.pocketide.alpha07` so Alpha 6 can stay installed.

## 2.0.0-alpha06 (158)

- Added progress and cancellation during system installer staging. Reject empty files
  and mismatched byte counts. Ignore callbacks without a matching session ID.
- Limit unresolved dependency messages to 12 examples and show how many remain.
- Added six JVM tests and a branch workflow for profile APK verification and regression tests.
- Run the Java Android test through onboarding without shell access to IDE preferences.

## 2.0.0-alpha05 (157)

Limited indexing concurrency on constrained devices and tracked installer results.

## Alpha 03–04

Added 9Router tool checks, private handoff import, profile guards and Android package checks.
