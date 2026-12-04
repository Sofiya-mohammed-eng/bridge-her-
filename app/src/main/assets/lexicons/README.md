# SafeHer Ethiopia Editable Lexicons

This directory contains transparent, rule-based offline lexicons used by `RuleBasedThreatEngine`
(when `BuildConfig.ENABLE_NEURAL_CLASSIFIER == false`, which is the default).

## Files
- `en.json`: English abuse, extortion, threat, stalking, doxxing, and context guards
- `am_geez.json`: Amharic (Ge'ez script / ፊደል) rules and context guards
- `am_romanized.json`: Romanized Amharic transliteration rules and context guards
- `om.json`: Afaan Oromoo (Qubee preserving `dh, ch, ny, ph, q, x, '`) rules and context guards

## Design Rules
1. **Default is `SAFE`**: Unmatched messages or single common words (`photo`, `money`, `birr`, `love`, `suuraa`, `ፎቶ`) NEVER trigger a warning alone (`requiresCoSignal = true` on weak nouns).
2. **Multi-Signal & Context Guards**: Weak asset words only trigger when paired with an exposure/extortion/coercion co-signal across clauses or languages, and negation/quotes/awareness/idiom guards prevent false positives.
3. **`SAFE` and `LOW` show NOTHING** to the user. Warnings only show on `MEDIUM`, `HIGH`, or `CRITICAL`.

## Optional External Corpus Note (AfriHate)
SafeHer does not bundle external datasets inside the APK without verified licensing. To audit or expand Amharic and Afaan Oromoo lexicon coverage offline before a release build:
1. Inspect the **AfriHate** repository at `https://github.com/AfriHate/AfriHate` (`data/amh/` and `data/orm/` or the current branch layout).
2. Check the repository's `LICENSE` file and any dataset-specific terms before importing or deriving terms.
3. Have fluent native Amharic and Afaan Oromoo reviewers approve every candidate phrase (filtering political commentary/news headlines/idioms) before adding it to `am_geez.json`, `am_romanized.json`, or `om.json`.
4. Log any newly drafted or unverified AM/OM terms in `/TRANSLATION_REVIEW.md`.
