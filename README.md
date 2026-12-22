# Colour Store Retouch (Experimental)

Minimal offline Android app for professional-style portrait skin retouching.

## Modes

- **Mode A — Classical**: MediaPipe multiclass selfie segmentation (face/body skin) + independent mathematical frequency separation + local luminance correction + edge-aware blending. No generative AI. Preserves pores, texture, Indian/Fitzpatrick IV–VI tones, identity, makeup.
- **Mode B — Neural (ABPN)**: Placeholder for Alibaba ABPN ONNX models (Apache-2.0). Whitening stage disabled by design (`whitening_degree=0`). Not yet fully integrated; Mode A is the deliverable.

## Features

- Import photo
- Auto retouch
- Toggle Mode A / Mode B
- Intensity slider
- Before / After
- Export

## Build

GitHub Actions attempts to build a debug APK on push to main. Artifacts appear on the Actions run if the build succeeds.

**Known build notes**: The Gradle wrapper (`gradlew`) is not yet committed. Open the project in Android Studio once to generate the wrapper, or add the wrapper files, then re-push. Model is downloaded automatically in CI.

Local: Open in Android Studio or generate wrapper then `./gradlew assembleDebug`.

## Models & Licenses

- MediaPipe `selfie_multiclass_256x256.tflite`: Apache-2.0 (Google). Downloaded automatically in CI from official storage; place manually in `app/src/main/assets/` for local builds.
- ABPN / ModelScope skin retouching weights: Apache-2.0. See [aoguai/skin-retouching-onnxruntime](https://github.com/aoguai/skin-retouching-onnxruntime). Export the ONNX models yourself. Set whitening_degree=0 to disable the whitening stage.

## Status (transparent)

- Mode A: Classical FS + luminance implemented independently. Skin mask extraction from MediaPipe category mask is a functional placeholder (full buffer sampling needs on-device verification and refinement). Untested photographic results — please test and report.
- Mode B: Not implemented. Requires exporting ABPN ONNX models, integrating ONNX Runtime, verifying no whitening, and constraining to skin regions. Does not block Mode A.
- NPU / QNN: Not started (CPU only, as requested).
- High-res / full-resolution: Basic CPU path; may be slow or OOM on very large images. No tiling yet.
- No production MirrorAI code was modified.

## Notes

Independent mathematical implementation. No AGPL code copied. No subscriptions, authentication, or cloud infrastructure.

Provide real photographic before/after results after device testing so further refinement can proceed.
