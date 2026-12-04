# SafeHer Ethiopia — Trilingual Translation Review Log

All newly added and localized strings live in Android string resources:
- English: `app/src/main/res/values/strings.xml`
- Amharic (አማርኛ): `app/src/main/res/values-am/strings.xml`
- Afaan Oromoo: `app/src/main/res/values-om/strings.xml`

The following domain-specific, legal, technical, and safeguarding terms in **Amharic** and **Afaan Oromoo** should be reviewed by fluent native speakers / Ethiopian safeguarding advisors before production release:

## Amharic (`values-am/strings.xml`) Items Flagged for Native-Speaker Review
1. **Legal / Safety Disclaimer (`ai_indicator_disclaimer`, `find_help_disclaimer`, `stalking_pattern_meta`)**:
   - Distinction between "safety indicator" (`የደህንነት ምልክት`) vs. "proof of a crime" (`ወንጀል መፈጸሙን አያረጋግጥም`).
   - Verify culturally sensitive phrasing for `stalking_pattern_notice`: `"እነዚህ መዝገቦች ተደጋጋሚ ያልተፈለገ ግንኙነት አዝማሚያ ሊያመለክቱ ይችላሉ..."`.
2. **Non-Consensual Content Sharing & Minors Guidance (`incident_cat_ncii`, `pcp_sec1_*`, `pcp_sec5_*`)**:
   - Sensitive terms for non-consensual intimate content (`ያለፈቃድ የግል ይዘት ማጋራት` / `የግል ፎቶዎች`) and child-safeguarding phrasing (`ታዳጊዎች` / `ከ18 ዓመት በታች`) should be reviewed by local GBV / child protection counselors for clarity and trauma-informed tone.
3. **Technical Android Terms (`agent_perm_*`, `settings_audit_*`, `vault_*`)**:
   - Loanwords/transliterations such as `Accessibility`, `NotificationListenerService`, `MediaProjection`, `SHA-256`, `AES-256-GCM`, `PDF`, `URL` are retained in Latin script alongside Amharic explanations for technical accuracy; verify readability for non-technical users.
4. **Incident Categories (`incident_cat_doxxing`, `incident_cat_cyberstalking`)**:
   - `የግል መረጃ ማጋለጥ (Doxxing)` and `የሳይበር ክትትል (Cyberstalking)` combine plain Amharic phrases with English terms in parentheses; verify whether pure Amharic equivalents are preferred.

## Afaan Oromoo (`values-om/strings.xml`) Items Flagged for Native-Speaker Review
1. **Safety & Pattern Disclaimers (`ai_indicator_disclaimer`, `stalking_pattern_notice`, `stalking_pattern_meta`)**:
   - `stalking_pattern_notice`: `"Galmeewwan kuni haala quunnamtii hin barbaadamne irra deddeebi'amaa agarsiisuu danda'u..."` and `ai_indicator_disclaimer`: `"Bu'aan AI akeektota nageenyaa qofa — yakka ta'uu isaa hin mirkaneessu..."` — confirm naturalness and regional dialect neutrality (Qubee Afaan Oromoo).
2. **Digital Safety Terminology (`incident_cat_blackmail`, `incident_cat_doxxing`, `incident_cat_cyberstalking`, `incident_cat_ncii`)**:
   - Terms like `Doorsisa Dijitaalaa (Blackmail)`, `Hordoffii Saayibarii`, `Odeeffannoo dhuunfaa saaxiluu` — verify standard Qubee spelling and clarity for everyday users.
3. **Safeguarding & Minors Guidance (`pcp_sec5_title`, `pcp_sec5_body`)**:
   - Verify trauma-informed tone for `Daa'imman` / `Umurii 18 Gadi` and phrasing around reporting to `991` or safeguarding contacts.
4. **Notification & Privacy Shield Controls (`shield_*`, `notif_*`, `nav_*`)**:
   - Confirm short UI labels (`Eegduu`, `Kuusaa`, `Sakatta'aa`, `Gulaali`, `Balleessi`) fit naturally and accurately across compact button surfaces.

## Dynamic Localization Files Flagged for Native Review
- `app/src/main/java/com/example/ai/LocalizedExplanations.kt` (`buildLowConfidenceLocalLanguageExplanation`, `buildIndicatorDisclaimer`, `ThreatCategory.UNCLEAR_HARMFUL` strings in Amharic & Afaan Oromoo).

## Grammarly-Style Live Protection, Onboarding & Health Strings Added for Review
- **Amharic (`values-am/strings.xml`)**:
  - `nav_safety_hub` (`ደህንነት ማዕከል`), `shield_potentially_harmful_category` (`ጎጂ ሊሆን የሚችል ይዘት፡ ይህ %1$s ሊሆን ይችላል`), `msg_evidence_captured_zero_ncii` (`በZero-NCII መመሪያ መሰረት የግል ሚዲያ አልተቀመጠም`), `block_sms_title` / `block_sms_body` / `block_sms_steps`, `onboarding_*`, `health_*`, `allowlist_*`, and `settings_hide_high_notif_*` — confirm clarity of Android system permission loanwords (`Overlay`, `Accessibility`, `Notification Listener`, `Share Sheet`) and non-alarmist tone for pre-blurred warnings.
- **Afaan Oromoo (`values-om/strings.xml`)**:
  - `nav_safety_hub` (`Wiirtuu Nageenyaa`), `shield_potentially_harmful_category` (`Qabiyyee miidhaa qabu ta'uu danda'a: kun %1$s ta'uu danda'a`), `msg_evidence_captured_zero_ncii`, `settings_floating_overlay_*` (`Kaardii Akeekkachiisa Bololii`), `onboarding_*`, `health_*`, and `allowlist_*` — confirm Qubee Afaan Oromoo spelling and natural phrasing for `shafaxsiisuu` (blur), `bololii` (floating), and `duubaa` (background).

## Suspect Identity, Encrypted Backup, Disguise & NCII Additions (Features A–D)
- **Amharic (`values-am/strings.xml`)**:
  - `suspect_*` (`የተጠርጣሪ መለያ ካርድ`, `suspect_sha256_honesty_disclaimer`, `suspect_no_auto_id_honesty`): Verify legal distinction between file-integrity checksum vs. legal proof of authenticity or attacker identity, and verify platform guide clarity for Telegram, WhatsApp, Facebook, Instagram, TikTok, SMS/Calls.
  - `backup_*` (`የተመሰጠረ ምትኬ`, `DEK`, `.shbak`, `backup_cannot_recover_checkbox`): Confirm non-technical clarity for key-wrapping (`የተጠቀለለ DEK`), secret-free recovery card (`ያለ ምስጢር የማገገሚያ ካርድ`), and non-recovery warning.
  - `disguise_*`, `notif_discreet_*`, `quick_exit_btn` (`ፈጣን መውጫ`, `ገለልተኛ ማሳወቂያዎች`): Confirm `ፈጣን ማስታወሻ` (`Quick Notes`) and `ካልኩሌተር` (`Calculator`) feel natural on Ethiopian Android launchers and neutral notifications (`የስርዓት አስታዋሽ`) do not look suspicious.
  - `pcp_*` (`StopNCII`, `TakeItDown`, `pcp_legal_disclaimer`, `pcp_safety_plan_*`): Verify trauma-informed phrasing and local legal disclaimer wording.
- **Afaan Oromoo (`values-om/strings.xml`)**:
  - `suspect_*` (`Kaardii Eenyummaa Shakkamaa`, `suspect_sha256_honesty_disclaimer`): Confirm Qubee spelling (`piroofaayilii`, `cheeksaamiin`, `dhuunfaa hin taane`) and naturalness of capture checklists.
  - `backup_*` (`Kuusaa Icciitii fi Deebisaa`, `DEK marame`, `backup_cannot_recover_checkbox`): Verify clear everyday comprehension for non-recoverable passphrase warnings and Merge vs. Replace actions.
  - `disguise_*`, `notif_discreet_*`, `quick_exit_btn` (`Ba'iinsa Ariifachiisaa`, `Beeksisawwan Giddugaleessaa`): Confirm `Yaadannoo` / `Kaalkuleetara` alias labels and neutral notification phrasing.
  - `pcp_*` (`StopNCII`, `TakeItDown`, `pcp_legal_disclaimer`, `pcp_safety_plan_*`): Verify local legal aid / safeguarding terminology and Qubee punctuation.

## External URLs & Participating Platform List — Verify Before Release
- `https://stopncii.org` and partner list in `PrivateContentResources.kt` (`PARTNER_LIST_CHECKED_DATE = "2026-04"`, explicitly noting Telegram & WhatsApp are not on the checked list) — re-verify current StopNCII partner roster before production release.
- `https://takeitdown.ncmec.org` (`pcp_minors_verify_note`) — verify availability, scope for under-18 NCII removal, and terms for users in Ethiopia before release.
- `https://support.google.com/websearch/answer/6302812` — verify current official Google Search NCII removal help article URL and availability before release.

## Tasks 1–8 Updates: Rule-Based Engine, Inline Warnings, Discreet Mode & Guided Setup
- **Amharic (`values-am/strings.xml`) — Flagged for Native-Speaker Review**:
  - `crash_recovery_title` (`ችግር ተፈጥሯል`) and `notif_discreet_title` / `notif_discreet_body` (`SafeHer መመልከት የሚገባው ነገር አስተውሏል`) — confirm calm, non-alarmist, neutral wording.
  - `alerts_confidence_format` (`የህግ ግጥሚያ፡ %1$d%%`), `settings_engine_footer_fmt`, `settings_clear_rules_btn` (`የተማሩ ህጎችን አጽዳ`), `warning_not_harmful`, `inline_media_shield_headline` (`SafeHer፡ ይህ ምስል ወሲባዊ ይዘት ሊኖረው ይችላል`).
  - `onboarding_step_fmt`, `onboarding_impact_step_1..4`, `onboarding_summary_*`, `test_protection_btn`, `sample_*`, `helper_mode_*`, `helper_step_1..4_*`, `settings_fallback_notif_*`.
- **Afaan Oromoo (`values-om/strings.xml`) — Flagged for Native-Speaker Review**:
  - `crash_recovery_title` (`Rakkoon uumameera`) and `notif_discreet_title` / `notif_discreet_body` (`SafeHer waan ilaaluun barbaachisu argeera`) — confirm neutral lock-screen phrasing without revealing chat context.
  - `alerts_confidence_format` (`Walsimmaa seeraa: %1$d%%`), `settings_engine_footer_fmt`, `settings_clear_rules_btn`, `warning_not_harmful`, `inline_media_shield_headline` (`SafeHer: suuraan kuni qabiyyee saalqunnamtii qabaachuu danda'a`).
  - `onboarding_step_fmt`, `onboarding_impact_step_1..4`, `onboarding_summary_*`, `test_protection_btn`, `sample_*`, `helper_mode_*`, `helper_step_1..4_*`, `settings_fallback_notif_*`.
- **Editable Rule Lexicons (`app/src/main/assets/lexicons/{en,am_geez,am_romanized,om}.json`)**:
  - Have fluent Amharic and Afaan Oromoo speakers review romanized Amharic variants (`am_romanized.json`) and Qubee Afaan Oromoo threat/blackmail/coercion phrases (`om.json`) to expand authentic dialect coverage and avoid false positives on harmless idioms.
  - AfriHate Oromo Lexicon Terms: Slurs (`sharmuxaa`, `sharmuuxtuu`) and mild abusive terms (`gowwaa`, `doofaa`, `xuraawaa`, `callisi ati`) adapted under research/open evaluation guidelines; requires native-speaker review for regional dialect nuances across Oromia.
  - Trilingual Normalization Pipeline: Ge'ez letter unification (ሐ,ኀ→ሀ, ሠ→ሰ, ዐ→አ, ፀ→ጸ across all 7 orders), punctuation stripping, suffix variation matching (ሽ/ሻ vs. ህ/ሃ), and Afaan Oromoo single/double letter equivalence (`ajjeesa = ajeesa`, `baasa = basa`) via canonical collapsed representation.
  - Scoring thresholds: Score < 3 = SAFE/LOW (silenced, zero alerts to user), 3..5 = MEDIUM, >= 6 = HIGH. Repeat sender within 24h adds +1 weight. Strong insults score 3, mild insults score 0 alone (+1 with other signals, 3 if compounded). Coercive control requires 2+ signals (max MEDIUM). Negation (አል…ም / hin + verb) and reported speech (ዛቻ ደርሶብኛል / he told me / na doorsise) multiply score by 0.

## Stabilization & Recovery Strings Added for Native-Speaker & Security Review
- **Amharic (`values-am/strings.xml`) & Afaan Oromoo (`values-om/strings.xml`)**:
  - Loading / error / retry UI: `state_loading_data`, `btn_retry`, `error_generic_title`, `error_keystore_hint`, `evidence_load_error_title`, `evidence_partial_decrypt_warning_fmt`, `vault_decrypt_error_title`, `vault_retry_unlock`.
  - Vault PIN lockout & biometrics fallback: `vault_pin_lockout_fmt` (countdown after 5 failed attempts), `vault_biometric_unavailable_msg`, `msg_vault_pin_saved`, `msg_vault_pin_wrong`, `msg_vault_pin_format_error`.
  - Vault manual capture & localized feedback: `vault_add_manual_btn`, `vault_add_dialog_title`, `vault_field_*`, `vault_field_required_msg`, `msg_vault_*` (`item_saved`, `save_failed`, `screenshot_attached`, `attach_failed`, `export_ok`, `export_failed`, `deleted`, `report_saved`, `report_failed`).
  - Private Content Protection & Diagnostics: `pcp_section_expand`, `pcp_section_collapse`, `pcp_invalid_url_msg`, `msg_evidence_screenshot_unreadable`, `settings_diagnostics_loading`, `settings_diagnostics_refresh`.
  - **Security & Legal Review Note**: Verify Keystore error explanations (`error_keystore_hint`, `vault_decrypt_error_title`) clearly warn the user without causing panic and align with offline Backup/Restore recovery steps.

## Part 1: Platform-Specific Evidence Capture & Unified Timeline Review
- **Amharic (`values-am/strings.xml`) & Afaan Oromoo (`values-om/strings.xml`)**:
  - Field stability badges (`badge_field_stable`, `badge_field_can_change`) and strength meter (`strength_strong_label`, `strength_medium_label`, `strength_weak_label`): Confirm plain-language comprehension of `"ቋሚ"` vs. `"ሊቀየር የሚችል"` and `"Dhaabbataa"` vs. `"Jijjiiramuu danda'a"`.
  - Platform "How to find it" strings (`howto_tg_*`, `howto_wa_*`, `howto_fb_*`, `howto_ig_*`, `howto_tt_*`, `howto_sms_*`, `howto_other_*`): Verify step-by-step UI navigation words match current Ethiopian Amharic and Afaan Oromoo phone usage (many menu buttons on Telegram/WhatsApp/Facebook remain English inside Ethiopian user phones).
  - Multi-attachment & Zero-NCII warnings (`evidence_zero_ncii_warning`, `evidence_ncii_category_media_blocked`, `msg_video_blocked_ncii`, `evidence_video_large_warning`): Confirm trauma-informed clarity and clear warning that large videos (> 25 MB) take time to chunk-encrypt locally.

## Part 2: Streak Mode Camouflage, Coded Notifications & Neutral Labels Review
- **Amharic (`values-am/strings.xml`) & Afaan Oromoo (`values-om/strings.xml`)**:
  - Neutral Android service labels (`accessibility_service_label`, `accessibility_service_description`, `notification_listener_label`): Confirm they accurately describe on-device inspection without sounding deceptive or revealing `"SafeHer"` if an attacker opens Android Accessibility/Notification settings.
  - Coded notifications & Code Legend (`coded_notif_*`, `code_legend_*`, `notif_channel_daily_reminders*`): Verify that `"የ7 ቀን ተከታታይ ግብ ተጠናቋል!"` / `"Walitti fufiinsi guyyaa 7 xumurameera!"` and `"አዲስ የግብ ደረጃ ተከፍቷል"` sound like ordinary habit-tracker reminders in everyday Ethiopian usage without arousing suspicion.
  - Streak Tracker front (`streak_front_subtitle`, `streak_counter_fmt`, `streak_item_meta_fmt`, `streak_default_habit_title`, `streak_unlock_*`): Have native speakers check that the Habit Tracker feels culturally natural and zero safety terminology leaks onto the front screen.
  - **Legal & Security Review Note**:
    - Review `consent_owner_dialog_body` and `streak_honest_disclosure` to confirm device-owner consent language clearly states no stalkerware behavior (no uninstall block, no Device Admin) and honestly discloses Android OS visibility in Settings -> Apps and Play Store history.
    - Verify `CamouflageConfig` secret entrance timing (`2000ms` long-press + silent wrong-PIN return) works reliably for users under stress without accidental triggers.

## Find Help in Ethiopia & Immediate Crisis Support Review
- **Immediate Crisis or Confidential Support (`find_help_crisis_*`, `crisis_gbv_*`, `crisis_police_*`)**:
  - **National GBV Helpline (7711)**: Toll-free helpline operated by the Ethiopian Women Lawyers Association (EWLA) in partnership with Ethio Telecom. Provides free legal aid, counseling, and referral for gender-based violence (GBV) survivors in Amharic, Afaan Oromoo, and Tigrinya.
  - **Police Emergency (991)**: Emergency response for immediate physical danger and life threats.
  - Native speakers should verify trauma-informed tone for crisis hotline titles, service descriptions, and dial button labels in `values-am/strings.xml` and `values-om/strings.xml`.
- **Directory Disclaimer & Verification Notice (`find_help_disclaimer`, `hub_card_find_help_desc`, `help_not_yet_verified`)**:
  - English: *"Please verify these contacts before relying on them. Not every organization handles every type of complaint."*
  - Amharic: *"እባክዎ ከመጠቀምዎ በፊት እነዚህን አድራሻዎች ያረጋግጡ። ሁሉም ድርጅት ሁሉንም ዓይነት ቅሬታዎች ላያስተናግድ ይችላል።"*
  - Afaan Oromoo: *"Maaloo isaanitti fayyadamuun dura teessoo quunnamtii kana mirkaneessaa. Dhaabbanni hundi gosa himannaa hundaa fudhachuu dhiisuu danda'a."*
  - All directory entries have `verified=false` and `lastVerified=""` with a prominent "Not yet verified" badge until formally confirmed with the respective agencies.
- **Ethiopian Women Lawyers Association (EWLA) Directory Entry (`help_org_ewla_*`)**:
  - Free legal aid, counseling, representation, and referral for GBV survivors.
  - **Landline Number Notice**: The landline number is intentionally left EMPTY (`null`) and marked with note `help_org_ewla_note` (*"Landline needs verification (two sources disagree — not listed). Call via 7711 National GBV Helpline."*) because public sources disagree on the active office number. SafeHer never guesses phone numbers.
  - Direct action button dials the linked 7711 National GBV Helpline via `Intent.ACTION_DIAL`.
- **Per-Organization Languages and Preparation Guidance (`help_org_*_languages`, `help_org_*_prepare`, `help_label_*`)**:
  - Added specific supported language lists and actionable "how to prepare before reporting" guidance for ETHIO-CERT, INSA, Federal Police, Hiwot Ethiopia, and EWLA.
  - Native speakers should verify that IT/legal phrasing in Amharic and Afaan Oromoo is accessible to low-literacy users while remaining accurate.

