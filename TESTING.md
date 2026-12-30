# Alpha 06 verification

Use a clean checkout and an Android SDK with platforms 36 and 36.1 and Build Tools
36.0.0. See [the build guide](docs/pocket-v2.md#build-and-check-from-source) for the
JVM, UI, compiler and APK commands. The Pocket Android workflow builds the profile
variant without R8, checks its signature against the runner key, tests ZIP integrity,
advertising markers, alignment, native compilers and IDE classes, then runs regression
tests. A downloadable artifact alone does not establish that the test job passed.

## On a dedicated emulator

1. Use the verifier with the expected signing fingerprint and device serial. It checks
   process stability and the foreground activity. Use a disposable emulator for UI tests.
2. Run the following test on that emulator. It creates a Java Android project, approves
   the installer prompt, returns to the IDE and builds a debug bundle.

```sh
./gradlew :ide-android-e2e:connectedProfileAndroidTest -Pcodeassist.r8=false \
  '-Pandroid.testInstrumentationRunnerArguments.class=dev.ide.android.e2e.AndroidBuildTest#javaAndroidAppBuildsInstallsAndBundles'
```

3. Manually confirm that the sample activity is visible. Edit its label, save, stop the
   IDE, reopen the project and verify that the next Run shows the new label.
4. Stop midway through a large transfer. Check for no new prompt, then rerun. Reject
   installation once and check for a failed Run and a successful compilation.
5. Try a missing dependency, then fix its version and retry. For 13 or more unresolved
   entries check the remaining count. Repeat on a low-memory device.
6. For live 9Router testing, use an approved test endpoint and profile. Check both the
   model and tool responses. Never record credentials or private prompts in reports.
