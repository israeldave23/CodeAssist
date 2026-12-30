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
