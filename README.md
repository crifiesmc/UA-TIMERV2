# UA Timer

Android speedcubing timer and CFOP learning app.

## Build with GitHub Actions

The repository workflow imports `UA-Timer-Android-Project.zip`, extracts the `uatimer/` project at the repository root, and builds `app-debug.apk` with Gradle 8.9 and JDK 17. Push to `main` or run the workflow manually from the Actions tab.

## Included

- Monotonic-clock solve timer with dual-trigger controls and optional WCA-style inspection.
- Explicit **Start Solve?** confirmation before inspection begins.
- 3D assembled cube renderer with animated algorithm playback.
- F2L, OLL, and PLL algorithm library loaded from `app/src/main/assets/algorithms.csv`.
- F2L visualization keeps Blue, Red, Yellow, and White target stickers colored while other stickers are black; OLL remains fully colored.
- Square Minecraft screenshot launcher icon.
- Solve history, sessions, statistics, settings, and customizable backgrounds.

## Notes

The 3D cube is rendered natively in Java. Sticker faces are drawn nearly edge-to-edge to make the cube read as one assembled physical puzzle. Device testing is still needed to verify visual proportions across different screen sizes.
