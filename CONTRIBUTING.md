# Contributing to ploop

Feature requests, bug reports, and pull requests are welcome.

This is an early, vibe-coded app. Clear reproductions help more than perfect patches.

## Ways to help

- Open an issue for a bug, a confusing screen, or a missing feature.
- Open a pull request for a fix, a test, or a small improvement.
- Try the app on hardware we have not tested and report what happened.

## Before you open a pull request

1. Keep the core experience working without an account, cloud, or AI.
2. Do not add telemetry, mandatory sign-in, or a subscription.
3. Do not commit API keys, device dumps, health exports, or personal data.
4. Leave scoring formulas unchanged unless the issue is specifically about scoring.
5. Label sample data as sample. Do not present synthetic nights as real readings.

## Build

JDK 21 and Android SDK 35.

```sh
./gradlew :shared:jvmTest :androidApp:assembleDebug
```

The debug APK lands at `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.

Tagged releases are built by GitHub Actions. Push a `vMAJOR.MINOR.PATCH` tag to publish an APK.

## Design

Product and UI work should follow `DESIGN_GUIDELINES.md`. Insight copy stays evidence-backed. Scores need units, dates, and a way to see how they were calculated.
