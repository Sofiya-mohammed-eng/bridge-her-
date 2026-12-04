# SafeHer Ethiopia — Multilingual AI & Offline Capability Report

## 1. Architecture & Privacy Guarantees
- **Zero-Network Execution**: `AndroidManifest.xml` enforces `<uses-permission android:name="android.permission.INTERNET" tools:node="remove" />` and disables cloud backup (`android:allowBackup="false"`).
- **Local-First Evidence Vault**: Flagged items are encrypted using Android Keystore + AES-256-GCM (`KeystoreCryptoManager`) with SHA-256 tamper verification (`Sha256Integrity`) in Room.
- **Credential Protection**: OTPs and banking credentials (Telebirr, CBE, Awash, Dashen, verification codes) are excluded before threat inference.

## 2. Features Working 100% Offline Today
1. **LiteRT (`MultilingualThreatEngine`) Tokenization & Neural Classification**:
   - **Bundled `.tflite` Models**: Ships `multilingual_lang_detector.tflite` (multi-label sigmoid language/code-switching detector) and `multilingual_threat_classifier.tflite` (10-class softmax threat neural classifier) alongside `multilingual_vocab.txt` in `app/src/main/assets/`, executed via **Google AI Edge LiteRT (`CompiledModel`, `Accelerator.CPU`)** confined to a single-thread background dispatcher with zero external API calls.
   - **Multilingual Tokenization (`MultilingualTokenizer`)**: Performs subword tokenization, Ethiopic Ge'ez (`\u1200-\u137F`) 2/3-gram extraction, and Afaan Oromo orthographic tokenization preserving `dh`, `ch`, `ny`, `ph`, `q`, `x`, and apostrophes (`'`, `’`).
   - **Code-Switching Detection**: Multi-label sigmoid inference detects English, Amharic, Afaan Oromo, and mixed-language combinations simultaneously without requiring translation.
   - **Contextual & Slot-Based Intent Analysis**: Fuses LiteRT neural predictions with cross-lingual `SemanticSlot` checks, sarcasm/awareness disambiguation, and user false-positive feedback across Blackmail, Threats, Harassment, Sexual Harassment, Cyberstalking, Coercion, Impersonation, Doxxing, and Suspicious Manipulation.
2. **Language-Specific Explanations & Persistent Language Preference**:
   - Automatically generates explanations and action guidance in Amharic (`አማርኛ`), Afaan Oromo (`Afaan Oromoo`), or English based on the detected message language or the user's explicit selector persisted in DataStore (`AUTO`, `ENGLISH`, `AMHARIC`, `AFAAN_OROMO`).
3. **Offline Image & Video Latin OCR (`MlKitLatinOcrEngine` + `ImageSafetyAnalyzer` + `VideoSafetyAnalyzer`)**:
   - Bundled ML Kit Text Recognition v2 extracts **English** and **Afaan Oromo** text from screenshots, images, and sampled video keyframes (`MediaMetadataRetriever`) completely offline, alongside YCbCr skin-exposure screening.
4. **Offline Audio Container Inspection & Speech Intent (`AudioSafetyAnalyzer`)**:
   - Verifies local audio duration, codec, and sample rate via `MediaMetadataRetriever` / `MediaExtractor` and configures `RecognizerIntent.ACTION_RECOGNIZE_SPEECH` with `EXTRA_PREFER_OFFLINE = true` for `en-US`, `am-ET`, and `om-ET`.

## 3. Capabilities Requiring Additional Bundled Models or Training Data
1. **Ethiopic / Ge'ez Script OCR (`አማርኛ` in Images & Video Frames)**:
   - Google ML Kit Text Recognition v2 only bundles Latin, Chinese, Devanagari, Japanese, and Korean script recognizers; **Ethiopic (Ge'ez) script is not supported**.
   - **Mitigation today**: Users can paste or type Ge'ez screenshot text into the Media Scanner caption box for full Amharic LiteRT analysis.
   - **Next model needed**: Bundle Tesseract (`tess-two` / native JNI) with `amh.traineddata`, or a quantized LiteRT Ethiopic text detection + CRNN recognition model.
2. **Universal Offline Audio-File Transcription (Amharic & Afaan Oromo Voice Notes)**:
   - Android's `SpeechRecognizer` with `EXTRA_PREFER_OFFLINE = true` relies on OEM/Google offline speech packs pre-installed on the user's device, which are frequently unavailable for `om-ET` (Afaan Oromo) and missing on some devices for `am-ET` (Amharic), and `SpeechRecognizer` does not natively transcribe arbitrary `.ogg`/`.m4a` voice note files across all Android devices.
   - **Next model needed**: Bundle a quantized on-device ASR model (e.g., LiteRT/Whisper-tiny fine-tuned for `am`/`om`, or Vosk small Ethiopian acoustic models) to transcribe audio files offline without OEM speech packs.
3. **Larger Labeled Dialect Corpus for Transformer Distillation**:
   - The bundled `.tflite` MLP models are trained on our curated synthetic/seed Ethiopian safety corpus (`384`-dim subword/ngram vocabulary).
   - **Next dataset/model needed**: Curate a larger labeled Ethiopian GBV/cyberharassment corpus across regional Amharic & Afaan Oromo social media slang to distill a quantized LiteRT transformer (MobileBERT / XLM-R tiny) with expanded vocabulary coverage.
