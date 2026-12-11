# UA Timer V2.0.3 — Portrait Removal + Extras

Base project: UA-TIMERV2, carrying forward the UA-Timer V2.0.2 UI update.

## Changes
- Locks the app to landscape orientation and removes the portrait/landscape selector.
- Places the timer clock in the center gap between the dual trigger pads.
- Adds a compact Scramble button beneath the clock to show/hide the scramble notation in the timer screen.
- Reworks UI customization into an in-app editor with element selection, horizontal/vertical position controls, 50–200% sizing, save, and reset.
- Removes the old per-view touch interception that could interfere with timer-pad gestures.
- Adds a last-result discard/reset action after a solve.
- Replaces the notation quiz's AlertDialog flow with an in-app quiz screen.
- Replaces the video wallpaper surface with TextureView, applies center-crop scaling for videos with different aspect ratios, and adds a 0–50% blur control (Android 12/API 31+).
- Renders all six faces of each cubie during CFOP animation turns so inner cubie faces remain visible while layers rotate.

## Build
- Application ID: com.uatimer.app
- Version code: 4
- Version name: UA-Timer V2.0.3 Portrait Removal + extras
- Build: GitHub Actions debug APK.

## Validation notes
The CI build verifies compilation, APK package/version metadata, and the bundled F2L/OLL/PLL algorithm counts. Physical-device testing of touch behavior, layout customization, video playback/blur, and CFOP animation is still required before a public release.
