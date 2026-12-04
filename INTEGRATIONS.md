# SafeHer Ethiopia — Integrations, Security & Offline Architecture

## 1. Zero-Cloud / Offline Architecture
- **No Network Permission**: `android.permission.INTERNET` is intentionally omitted from `AndroidManifest.xml`, guaranteeing at the Android OS level that private messages, screenshots, photos, videos, audio files, and evidence records cannot be uploaded anywhere.
- **No Cloud Backup**: `android:allowBackup="false"`, `backup_rules.xml`, and `data_extraction_rules.xml` exclude all app files, Room databases, and DataStore preferences from cloud backup and device-to-device transfer.
- **Local Encryption**: All reported evidence payloads and attached screenshots/media are encrypted with **AES-256-GCM** using a 256-bit key stored in **Android Keystore** (`SafeHerVaultMasterKey`), stored strictly inside `filesDir/vault_encrypted/`, and verified with **SHA-256** integrity digests.

## 2. Supported Integrations & Honest Android Limitations

| Application | Integration Status | Supported Capabilities | Known Android Limitations |
| :--- | :--- | :--- | :--- |
| **WhatsApp** | Supported | Notification text analysis, optional scoped Accessibility chat text inspection, Android Share Sheet (`ACTION_SEND`) for text/images/videos/audio | End-to-end encrypted media cannot be scanned before download; share or scan saved media locally. |
| **Telegram** | Supported | Notification text analysis, optional scoped Accessibility inspection, Android Share Sheet | Secret Chats with `FLAG_SECURE` block automatic capture; attach screenshots manually to Evidence Vault. |
| **Instagram** | Partial | DM notification text, visible DM threads via Accessibility, Share Sheet screenshots/videos | Vanishing photos and in-app media cannot be intercepted pre-download. |
| **TikTok** | Share Only | Comment/DM notifications, Share Sheet & Media Scanner for clips/screenshots | TikTok does not expose in-feed videos or encrypted DMs to third-party apps. |
| **Facebook Messenger** | Supported | Notification message previews, visible chat inspection, Share Sheet | Chat heads and encrypted media require Share Sheet or Media Scanner. |
| **SMS Messaging** | Supported | Incoming SMS notification inspection without requesting broad `READ_SMS` permissions | OTPs, Telebirr/CBE banking PINs, and verification codes are automatically skipped by the credential filter. |
| **Other Compatible Apps** | Share Only | Zero-permission Android Share Menu (`ACTION_SEND`) & Android Photo Picker (`PickVisualMedia`) | Background monitoring applies only to explicitly enabled apps. |

## 3. On-Device AI & Media Protection
- **Text Engine (`EthiopianTextThreatEngine`)**: Classifies Harassment, Threats, Blackmail, Cyberstalking, Sexual Harassment, Coercion, Impersonation, and Manipulative messages across **English**, **Amharic (አማርኛ)**, and **Afaan Oromo**, with credential/OTP filtering, affectionate/consensual disambiguation, and local false-positive learning.
- **Image & Video (`ImageSafetyAnalyzer`, `VideoSafetyAnalyzer`)**: Evaluates local bitmaps and `MediaMetadataRetriever` keyframes on-device, blurring flagged previews until the user explicitly taps `PROCEED`.
- **Voice & Audio (`AudioSafetyAnalyzer`)**: Inspects user-selected audio files locally and analyzes transcripts (via user input or user-triggered offline `SpeechRecognizer`) without ever activating the microphone in the background.
