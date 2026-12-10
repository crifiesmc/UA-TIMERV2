# UA Timer V2

Android speedcubing timer and CFOP learning app.

## Source and build

The Android application source is committed directly in this repository. GitHub Actions builds the APK from the checked-in Gradle project; the build does not import an archive or patch Java source files.

- Package: `com.uatimer.app`
- Version: `2.0.0` (versionCode `2`)
- Build: Gradle 8.9, JDK 17, Android SDK 35
- Output: debug APK uploaded as the `UA-TIMERV2-2.0.0-debug` Actions artifact

Push to `main` or manually run the Android build workflow from the Actions tab.

## App features

- Solve timer with simultaneous two-finger start/stop pads; stopping is immediate on the second finger press.
- Optional inspection with an explicit **Start Solve?** action.
- Scramble display and interactive 3D cube.
- F2L, OLL, and PLL algorithms bundled locally (41 + 57 + 21 = 119).
- Expandable inline algorithm walkthrough cards with play, pause/resume, reset, and playback-speed controls.
- F2L target-pair highlighting; OLL and PLL show the fully colored cube.
- Cube brand and WCA puzzle-event selectors.
- Solve history, sessions, statistics, penalties, and settings.

## Verification

The build workflow checks the package ID, versionCode/versionName, and the algorithm counts embedded in the APK. A successful build does not replace runtime testing on a physical Android device; rendering and touch behavior should still be checked on-device.
