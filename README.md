# Colour Store Retouch (Experimental)

Minimal offline Android app for professional-style portrait skin retouching.

## Modes

- **Mode A — Classical**: MediaPipe multiclass selfie segmentation (face/body skin) + independent mathematical frequency separation + local luminance correction + edge-aware blending. No generative AI. Preserves pores, texture, Indian/Fitzpatrick IV–VI tones, identity, makeup.
- **Mode B — Neural (ABPN)**: Placeholder for Alibaba ABPN ONNX models (Apache-2.0). Whitening stage disabled by design (`whitening_degree=0`). Not yet fully integrated; Mode A is functional.

## Features

- Import photo
- Auto retouch
- Toggle Mode A / Mode B
- Intensity slider
- Before / After
- Export

## Build

GitHub Actions builds a signed debug APK on push to main (artifacts available on the Actions run).

Local: Open in Android Studio or `./gradlew assembleDebug`.

## Models & Licenses

- MediaPipe `selfie_multiclass_256x256.tflite`: Apache-2.0 (Google). Download from official MediaPipe storage and place in `app/src/main/assets/`.
- ABPN / ModelScope skin retouching weights: Apache-2.0. See [aoguai/skin-retouching-onnxruntime](https://github.com/aoguai/skin-retouching-onnxruntime). Export ONNX yourself; do not enable whitening.

## Status

- Mode A: Implemented (CPU, classical). Untested on device in this delivery — verify photographic results yourself.
- Mode B: Stub only. Requires model export + ONNX Runtime integration + whitening verification. Not blocking.
- NPU / QNN: Not implemented (CPU first, as requested).
- High-res: Basic; may be slow or memory-limited on large images. Tile if needed.

## Notes

Independent implementation. Does not modify any other production app. No subscriptions, auth, or cloud.

Report real photographic results after testing.
