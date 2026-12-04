# SafeHer Ethiopia — On-Device Visual Safety Model Card (`nsfw_visual_classifier.tflite`)

## 1. Model Identity & Purpose
- **Asset path**: `app/src/main/assets/nsfw_visual_classifier.tflite` (labels in `app/src/main/assets/nsfw_visual_labels.txt`)
- **Runtime**: Executed 100% offline on-device via LiteRT / `TfliteFlatBufferExecutor` (`SafeHer-LiteRT-Visual-v1.0`). Zero image bytes or features are ever transmitted off-device.
- **Intended Use**: Pre-screening incoming notification thumbnails, shared photos/screenshots, video keyframes, and newly saved gallery media to apply SafeHer's CPU pre-blurred Privacy Shield **before** the user views potentially explicit or abusive visual content.

## 2. Architecture & Inputs
- **Network**: Compact 2-layer Multi-Layer Perceptron (`24 -> 24 (ReLU) -> 3 (Softmax)`), exported as a standard float32 `"TFL3"` FlatBuffer (~5.5 KB).
- **Input Vector (24 normalized floats)**:
  - Global & center-frame YCbCr skin-tone coverage (`skinExposureRatio`, `centerSkinRatio`, `warmFleshSaturation`)
  - Spatial edge transition density & unclad surface smoothness (`edgeDensity`, `lowClothingEdgeFlag`)
  - 4-quadrant skin density, center-to-border focus ratio, luminance mean/variance, nature/sky/document color ratios, and screenshot framing cues.
- **Output Classes**:
  1. `SAFE`
  2. `SUGGESTIVE_OR_EXPLICIT`
  3. `NCII_RISK_MEDIA` (high-risk framed/intimate media profile)

## 3. Training & Calibration Provenance & Licensing
- **Generator Script**: `scripts/train_export_nsfw_visual_model.py` (Apache-2.0 / project internal license, no external copyrighted datasets or internet downloads required).
- **Calibration Data**: Synthetic feature distributions calibrated across landscape, text/document screenshots, benign clothed portraits, dark scenes, high-exposure explicit profiles, and screenshot-framed intimate profiles. No real private user photographs were ever collected or included.

## 4. Limitations, Bias & Safety Safeguards
- **False Positives**: Clothed portraits under warm indoor lighting, close-up hand/face photos, or beige/terracotta backgrounds may score `MEDIUM` or higher. Users can always tap **SHOW ANYWAY** or **IGNORE** in the Privacy Shield.
- **Not Proof of Crime**: Model predictions are local safety indicators only. They do not verify legal illegality, consent, age, or attacker identity.
- **Strict Zero-NCII Storage Policy**: When an image is flagged as `NON_CONSENSUAL_SHARING` or sexually explicit media, SafeHer blocks storing raw image/video bytes in the Evidence Vault or Incident Assistant and records metadata/URLs/summaries only.
