# SafeHer Ethiopia

**SafeHer Ethiopia** is a privacy-first, fully offline Android application built to protect women and girls from online abuse, harassment, blackmail, threats, cyberstalking, and non-consensual image/content sharing (NCII). Designed with the threat model of a shared family phone in mind, all data processing, threat detection, and encrypted storage remain strictly on your device.

---

## 🔒 Core Privacy & Security Guarantees
1. **Zero Internet & Cloud (Hard Rule)**: The app has **no internet permission (`android.permission.INTERNET`)**. No data, logs, alerts, or backups are ever uploaded to any server or cloud.
2. **Local Encryption**: All sensitive notes, incident records, and suspect identity profiles are encrypted locally using AES-256-GCM backed by the Android Keystore and optional passphrase-wrapped Data Encryption Keys (DEK).
3. **Zero-NCII Policy**: Intimate images are strictly prohibited from being attached or uploaded; only metadata, secure URLs, and hashes are processed.
4. **Disguised Entry**: The app launches into a neutral habit and streak tracker by default. Access to protected SafeHer screens is guarded by a secret trigger (e.g. long-press or configured PIN/time).

---

## 🧭 Key Features & Usage

### 1. Habit Streak Front & Secret Entrance
- **Public Facade**: Appears as a neutral habit and streak tracker on your home screen and recent apps list.
- **Secret Entrance**: Long-press the streak counter or enter your secure PIN/time trigger to unlock SafeHer's protected features.
- **Coded Notifications**: Optional discreet reminders look like everyday habit goals.

### 2. Evidence Assistant & Evidence Vault
- **Incident Documentation**: Record harassment, blackmail, threats, or cyberstalking incidents with timestamps, categories, platforms, and descriptions.
- **Permanent ID Capture**: Collect stable platform identifiers (Telegram numeric user IDs, Facebook profile numeric IDs, WhatsApp/SMS international numbers) with guidance on desktop settings, page sources, and chat exports.
- **Provenance Tracking**: Mark capture methods and verify profile reopening status.
- **Encrypted Vault**: Store unedited screenshots and chat exports securely. Export audit-ready PDF reports with SHA-256 file integrity digests and non-confrontational legal disclaimers.

### 3. Safety Center & Find Help Directory
- **Platform Collection Guides**: Step-by-step instructions for Telegram, WhatsApp, Facebook, Instagram, TikTok, and SMS evidence gathering before blocking or deleting chats.
- **Ethiopian Crisis & Legal Directory**: Direct dial buttons for trusted support hotlines:
  - **National GBV Helpline (7711)**: Toll-free legal aid and counseling operated by the Ethiopian Women Lawyers Association (EWLA) in partnership with Ethio Telecom.
  - **Police Emergency (991)**: Immediate physical danger response.

### 4. Trilingual Threat Detection Engine
- **Multilingual Support**: Fully localized in **English**, **Amharic (Ge'ez script)**, and **Afaan Oromoo (Latin Qubee)** with robust code-switching support.
- **Rule-Based Analysis**: Offline lexicon engine detects blackmail, threats, harassment, and controlling behaviors with context guards (negation, reported speech, affection) to prevent false positives on harmless idioms.
- **Inline Warnings**: Discreet warnings appear over suspicious messages with safe action options (Report, Block, Ignore, Proceed).

### 5. Encrypted Backup & Restore
- Export your encrypted local database as a `.shbak` file and save it securely to your device storage, Telegram Saved Messages, or local folder using a recovery passphrase (PBKDF2-HMAC-SHA256 with 600,000 iterations).

---

## 📱 Getting Started
1. **Initial Setup**: Open the app, complete the guided 3-step permission setup, and configure your secure PIN or secret entrance.
2. **Logging Incidents**: Use the Evidence Assistant to record threats or harassment before blocking or reporting.
3. **Exporting Reports**: Generate encrypted PDF incident reports from the Vault to share directly with legal counsel, law enforcement, or trusted platforms.
