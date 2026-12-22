# Colour Store Retouch (Experimental)

Minimal offline Android app for professional-style portrait skin retouching.

**Direct APK download (debug, Mode A only):**  
https://github.com/Danishcolourstore/colour-store-retouch/releases/download/debug-13/app-debug.apk

Release page: https://github.com/Danishcolourstore/colour-store-retouch/releases/tag/debug-13

## Modes

- **Mode A — Classical** (functional in the APK): MediaPipe multiclass selfie segmentation (face skin class 3 + body skin class 2) + independent mathematical frequency separation + local luminance correction + edge-aware mask blending. No generative AI.
- **Mode B — Neural (ABPN)**: Disabled in the UI. Not implemented. Do not treat as functional.

## Features

- Import photo
- Auto retouch (Mode A)
- Intensity slider
- Before / After
- Export (timestamped, never overwrites source, preserves original dimensions)

## Build status

- Successful cloud compilation on GitHub Actions.
- Gradle 8.10.2 + JDK 17 bootstrapped in CI.
- MediaPipe model downloaded automatically in CI.
- APK published to GitHub Releases.

**Distinction**:
- Compilation: successful (check latest release for the force-close fix).
- Automated testing: none beyond the build itself.
- Physical-device testing on Samsung Galaxy S23 Ultra: not performed. Please test and report.

## Models & Licenses

- MediaPipe `selfie_multiclass_256x256.tflite`: Apache-2.0 (Google).
- Class indices verified: 0=background, 1=hair, 2=body skin, 3=face skin, 4=clothes, 5=others.
- ABPN models: Apache-2.0 (not yet integrated).

## Notes

Independent implementation. High-resolution safety: processing is capped at ~3000 px on the long side then scaled back to original dimensions for memory safety on the S23 Ultra.

No production apps were modified. No subscriptions or cloud processing in the app itself.
