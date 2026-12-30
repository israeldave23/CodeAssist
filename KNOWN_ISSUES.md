# Alpha 06 limitations

- This test build has a different certificate from Alpha 05. Use a separate test device.
  Export and verify all projects before removing any installation. Uninstalling clears
  app-private projects, profiles and history. The disposable CI key is unsuitable for
  future in-place upgrades. Configure a persistent private key before a stable release.
- Host compiler tests do not cover every phone. Physical device memory pressure, cancelling
  large APKs on a phone and restoring unsaved editor buffers after process death still need testing.
- External installers only report handoff. A successful Android installation alone cannot
  confirm that the sample app rendered its first screen.
- The agent integration tests use synthetic credentials and loopback responses. A live
  9Router model and tool check remains outstanding.
