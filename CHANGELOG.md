# Pocket IDE changes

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
