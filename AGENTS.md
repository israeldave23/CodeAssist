# DGA Pocket IDE maintenance

Use `dga/pocket-v2` for development. Read PROJECT_STATUS.md and KNOWN_ISSUES.md
and check the active Git branch. Preserve project data, the ad-free configuration
and system install confirmation. Keep credentials, signing keys, local SDK configuration
and generated APKs out of Git.

For every phase, update PROJECT_STATUS.md, CHANGELOG.md, ROADMAP.md and KNOWN_ISSUES.md.
Review ARCHITECTURE.md, TESTING.md, README.md and docs/pocket-v2.md for changes.
Keep the version code, version name, Android label and startup error label synchronized.
Run applicable checks in TESTING.md. Record failures and untested paths separately from
passes. Verify the remote commit and workflow outcome before reporting release status.

For a new phase, check the latest commit on GitHub and the existing verification run
before starting another build. Use the tested APK and certificate from that run in all
links. Keep the verification results for provider simulation, live access and device
behavior separate. Change the test package only when signing continuity requires it.
When changing the application ID, also update the emulator harness, its manifest queries
and the APK verifier. Only the user may decide to remove an older install.

For workspace changes, test the compact layout with and without the optional tools
and at normal and double text size. Keep the editor's reserved space in sync with
the dock. Check that changing the displayed file or whitespace never grants approval.
Review the Android navigation test and the Compose snapshots before updating status.

For Code tools, keep navigation on the live editor document. Require resolved local
references and a current editable tab before applying a reviewed rename. Run the two
language-service fixtures, the editor and UI checks and the Android Code tools test
listed in TESTING.md. Verify one-step Undo and Redo and inspect the large-text preview.

For Source, keep the local commit and network sync confirmations separate. Recheck
the root, branch, HEAD, index and selected remote before applying an approval. Keep
commit-title requests opt-in and limited to previewed staged paths and change types.
Use disposable repositories and loopback fixtures for automated tests. Include the
VCS engine, account store, backend, panel and Android Git flow in TESTING.md.
Inspect the 320 dp Git preview at double text size with the actual application
theme. The heading and Cancel action must remain usable together.
