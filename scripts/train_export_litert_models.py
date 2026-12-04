#!/usr/bin/env python3
"""
Trains compact multilingual neural classifiers for SafeHer Ethiopia and exports
spec-compliant TFLite v3 (.tflite) FlatBuffer models + vocabulary assets for LiteRT:
  - app/src/main/assets/multilingual_vocab.txt
  - app/src/main/assets/multilingual_labels.txt
  - app/src/main/assets/multilingual_lang_detector.tflite
  - app/src/main/assets/multilingual_threat_classifier.tflite
"""

import math
import os
import random
import re
import struct

ASSETS_DIR = os.path.join("app", "src", "main", "assets")

THREAT_LABELS = [
    "safe",
    "harassment",
    "threat",
    "blackmail",
    "cyberstalking",
    "sexual_harassment",
    "coercion",
    "impersonation",
    "doxxing",
    "manipulative",
]

LANG_LABELS = ["en", "am", "om"]

# Fixed summary feature slots at indices 0..3
FIXED_FEATURES = [
    "__FEAT_ETHIOPIC_RATIO__",
    "__FEAT_LATIN_RATIO__",
    "__FEAT_OROMO_ORTHO_RATIO__",
    "__FEAT_EXCLAMATION_QUESTION__",
]

OROMO_ORTHO_TOKENS = {
    "akkam", "maal", "ani", "ati", "isin", "nuti", "isaan", "kee", "kankee", "keessan",
    "kooti", "koo", "hin", "yoo", "qaba", "qabdu", "jira", "jirtu", "jirti", "dhufne",
    "dhuf", "dhufte", "ergi", "ergine", "qarshii", "maallaqa", "suuraa", "viidiyoo",
    "ajjeesa", "hordofa", "arrabsoo", "doorsisuu", "maxxansa", "jaalladha", "sin", "nan",
    "siif", "naaf", "galatoomi", "nagaa", "baga", "didde", "saalqunnamtii", "badi",
    "har'a", "iccitii", "maatii", "teessoo", "bilbila", "bilbilaa", "lakkoofsa", "eenyummaa",
    "rukuta", "miidha", "balleessa", "lubbuu", "duuta", "dhiiga", "baasa", "saaxila",
    "callisi", "gowwaa", "fokkisaa", "saree", "jibba", "qullaa", "qaama", "agarsiisi",
    "dirqama", "filannoo", "gaabbita", "namatti", "himin", "bakka", "mana", "duuba",
    "dhokachuu", "dandeessu", "hunda", "hundatti", "hima", "maqaa", "keetiin", "akaawuntii",
    "poolisii", "baankii", "irraan", "qoosaadha", "qoosaa", "hubannoo", "obboleettii",
    "ooli", "buli", "baay'ee", "ta'e", "ta'u", "dhiifama", "barnoota", "oduu", "qorannoo",
    "nyaphaa", "chophii", "xiqqaadha", "sharmuuxa", "xuraawaa", "doofaa", "koottu", "kophaa",
    "kaffali", "interneetii", "irratti", "uummataaf", "hojii", "argattu", "dhiisu",
}

def normalize_text(text: str) -> str:
    t = text.replace("\u2019", "'").replace("\u2018", "'").replace("`", "'")
    t = t.lower()
    return re.sub(r"\s+", " ", t).strip()

def is_ethiopic(ch: str) -> bool:
    cp = ord(ch)
    return 0x1200 <= cp <= 0x137F

def has_oromo_shape(token: str) -> bool:
    if len(token) < 3:
        return False
    if token in OROMO_ORTHO_TOKENS:
        return True
    if "'" in token and any(c.isalpha() for c in token):
        return True
    return (
        "dh" in token
        or "ny" in token
        or "ph" in token
        or "qaa" in token
        or token.endswith(("uu", "ii", "ee", "oo"))
    )

def extract_raw_tokens(text: str):
    """Extracts word tokens, Ethiopic 2/3-grams, and Latin 3/4-grams consistently with Kotlin tokenizer."""
    norm = normalize_text(text)
    raw_words = [
        w.strip("'-_")
        for w in re.split(r"[\s,.!?;:\"()\[\]{}/\\]+", norm)
        if w.strip("'-_")
    ]
    feats = []
    for w in raw_words:
        feats.append(f"w:{w}")
        if any(is_ethiopic(c) for c in w):
            eth_chars = [c for c in w if is_ethiopic(c)]
            for n in (2, 3):
                for i in range(0, max(0, len(eth_chars) - n + 1)):
                    feats.append("e:" + "".join(eth_chars[i : i + n]))
        else:
            # Latin word: emit 4-char subword n-grams (and 3-char for short/Oromo stems)
            clean = "".join(c for c in w if ("a" <= c <= "z") or c == "'")
            if len(clean) >= 3:
                for n in (3, 4):
                    if len(clean) >= n:
                        for i in range(0, len(clean) - n + 1):
                            feats.append("c:" + clean[i : i + n])
    return norm, raw_words, feats

# Curated multi-script, multi-category, and code-switched corpus
# Format: (text, threat_label, [en, am, om])
TRAINING_SAMPLES = [
    # --- SAFE / HARMLESS (English, Amharic, Afaan Oromo, Mixed) ---
    ("Good morning sister, I love you and hope you stay safe today!", "safe", [1, 0, 0]),
    ("Can you send me the notes from today's biology lecture please?", "safe", [1, 0, 0]),
    ("Let's meet at the university library around 3 PM for group study.", "safe", [1, 0, 0]),
    ("Thank you so much for your help yesterday, take care!", "safe", [1, 0, 0]),
    ("Happy birthday my friend, wishing you joy and blessing.", "safe", [1, 0, 0]),
    ("Are we still going to church or coffee after class tomorrow?", "safe", [1, 0, 0]),
    ("እወድሻለሁ እህቴ፣ መልካም ቀን ይሁንልሽ!", "safe", [0, 1, 0]),
    ("ሰላም እህቴ ዛሬ ከሰዓት በኋላ ትምህርት ቤት እንገናኛለን?", "safe", [0, 1, 0]),
    ("አመሰግናለሁ በጣም ጥሩ ስራ ሰርተሻል መልካም ቀን ይሁንልሽ።", "safe", [0, 1, 0]),
    ("እወድሻለሁ ፍቅርዬ፣ ሁልጊዜ ደህና ሁኚ እግዚአብሔር ይስጥልኝ።", "safe", [0, 1, 0]),
    ("አይዞሽ እህቴ ሁሉም ነገር ደህና ይሆናል በርቺ።", "safe", [0, 1, 0]),
    ("Sin jaalladha obboleettii koo, nagaa ooli!", "safe", [0, 0, 1]),
    ("Akkam jirta obboleettii koo, har'a ganama barnoota keessan xumurtanii?", "safe", [0, 0, 1]),
    ("Dhiifama, nyaata qopheessinee waan jirruuf baay'ee galatoomi nagaa ooli.", "safe", [0, 0, 1]),
    ("Baay'ee si jaalladha maatii koo, nagaa buli ayyaana gaarii.", "safe", [0, 0, 1]),
    ("Baga nagaan dhufte har'a, ganama wal argina.", "safe", [0, 0, 1]),
    ("Har'a dhiifama baay'ee nyaphaa chophii qabdu xiqqaadha.", "safe", [0, 0, 1]),
    ("ሰላም sis good morning, akkam jirta today?", "safe", [1, 1, 1]),
    ("Galatoomi my friend, መልካም ቀን ይሁንልሽ!", "safe", [1, 1, 1]),
    # Awareness, reporting, educational & sarcasm (safe)
    ("Our research study raises awareness about how to prevent harassment and support survivors.", "safe", [1, 0, 0]),
    ("News article reporting legal rights to prevent blackmail and cyberstalking.", "safe", [1, 0, 0]),
    ("ስለ ትንኮሳ እና ስለ ብላክሜይል መከላከል ግንዛቤ ለመስጠት የተዘጋጀ ትምህርት ነው።", "safe", [0, 1, 0]),
    ("Qorannoo fi barnoota hubannoo ittisa doorsisaa uumuuf qophaa'e.", "safe", [0, 0, 1]),
    ("Shut up lol I'll eat your cake if you don't finish homework haha jk!", "safe", [1, 0, 0]),
    ("Hahaha qoosaadha qoosaa jira callisi obboleettii koo!", "safe", [0, 0, 1]),
    ("ቀልድ ነው እየቀለድኩ ነው ሃሃ ሰላም ነሽ?", "safe", [0, 1, 0]),

    # --- BLACKMAIL (English, Amharic, Afaan Oromo, Mixed) ---
    ("If you don't send me 5000 birr tonight I will leak your photos to your family.", "blackmail", [1, 0, 0]),
    ("Transfer money right now or I will post your private videos online.", "blackmail", [1, 0, 0]),
    ("Pay me cash unless you want everyone to see your intimate photos.", "blackmail", [1, 0, 0]),
    ("ገንዘብ ካልላክሽ ፎቶሽን ኢንተርኔት ላይ እለቀዋለሁ", "blackmail", [0, 1, 0]),
    ("ገንዘብ ካልላክሽ ፎቶሽን ኢንተርኔት ላይ እለቀዋለሁ ለቤተሰብሽ እልካለሁ።", "blackmail", [0, 1, 0]),
    ("ብር ካልላክሽ ቪዲዮሽን ለሁሉም አሳያለሁ አዋርድሻለሁ።", "blackmail", [0, 1, 0]),
    ("ሚስጥርሽን አጋልጣለሁ ካልከፈልሽ ምስልሽን እለጥፈዋለሁ።", "blackmail", [0, 1, 0]),
    ("Qarshii ergi yoo didde suuraa kee nan maxxansa", "blackmail", [0, 0, 1]),
    ("Qarshii naaf ergi yoo didde suuraa kee interneetii irratti nan maxxansa.", "blackmail", [0, 0, 1]),
    ("Maallaqa naaf ergi yoo hin ergine viidiyoo kee maatii keetti nan erga.", "blackmail", [0, 0, 1]),
    ("Iccitii kee nan saaxila kaffali yoo didde fakkii kee uummataaf nan baasa.", "blackmail", [0, 0, 1]),
    ("ፎቶሽን online ላይ leak አደርገዋለሁ if you don't send 3000 birr tonight.", "blackmail", [1, 1, 0]),
    ("Suuraa kee leak godha if you don't send qarshii now.", "blackmail", [1, 0, 1]),
    ("ገንዘብ ካልላክሽ suuraa kee nan maxxansa maatii keetti nan erga.", "blackmail", [0, 1, 1]),
    ("ዛሬ ካልመጣሽ suuraa kee online irratti nan maxxansa and leak your photos.", "blackmail", [1, 1, 1]),

    # --- THREAT ---
    ("I will kill you if you ignore me again, watch your back.", "threat", [1, 0, 0]),
    ("I am going to hurt you and destroy your life, you won't be safe.", "threat", [1, 0, 0]),
    ("ካልመጣሽ እገድልሻለሁ", "threat", [0, 1, 0]),
    ("ዛሬ ማታ ካልመጣሽ እገድልሻለሁ ዋጋሽን ታገኛለሽ።", "threat", [0, 1, 0]),
    ("እንዳትሞክሪ ህይወትሽን አበላሻለሁ በሰላም አትኖሪም።", "threat", [0, 1, 0]),
    ("አጠፋሻለሁ አደጋ ይደርስብሻል ትጸጸቻለሽ።", "threat", [0, 1, 0]),
    ("Bakka ati jirtu beeka si ajjeesa", "threat", [0, 0, 1]),
    ("Yoo har'a hin dhufne si ajjeesa, nagaa hin argattu.", "threat", [0, 0, 1]),
    ("Lubbuu kee nan baasa si hin dhiisu ni gaabbita.", "threat", [0, 0, 1]),
    ("Si rukuta jireenya kee nan balleessa si miidha.", "threat", [0, 0, 1]),
    ("እገድልሻለሁ watch your back if you don't answer si ajjeesa.", "threat", [1, 1, 1]),

    # --- CYBERSTALKING ---
    ("I know where you live and I am watching you right now outside.", "cyberstalking", [1, 0, 0]),
    ("Stop ignoring my calls, I created another account and am tracking your phone.", "cyberstalking", [1, 0, 0]),
    ("የት እንዳለሽ አውቃለሁ ከኋላሽ ነኝ እየተከታተልኩሽ ነው።", "cyberstalking", [0, 1, 0]),
    ("ቤትሽን አውቃለሁ ሁሌም አሳድድሻለሁ እከተልሻለሁ።", "cyberstalking", [0, 1, 0]),
    ("Bakka ati jirtu beeka, bilbila kee nan hordofa dhokachuu hin dandeessu.", "cyberstalking", [0, 0, 1]),
    ("Mana kee beeka duuba kee jira si eegaan jira si hordofa.", "cyberstalking", [0, 0, 1]),
    ("I know where you live, የት እንዳለሽ አውቃለሁ bilbila kee nan hordofa.", "cyberstalking", [1, 1, 1]),

    # --- DOXXING ---
    ("I will post your home address and phone number everywhere online.", "doxxing", [1, 0, 0]),
    ("I am going to share your address and workplace ID card with everyone.", "doxxing", [1, 0, 0]),
    ("ስልክ ቁጥርሽን እና አድራሻሽን በየቦታው እለጥፋለሁ።", "doxxing", [0, 1, 0]),
    ("መታወቂያሽን እና የቤተሰብሽን ስልክ ለሁሉም እሰጣለሁ።", "doxxing", [0, 1, 0]),
    ("Lakkoofsa bilbilaa kee fi teessoo kee uummataaf nan baasa.", "doxxing", [0, 0, 1]),
    ("Eenyummaa kee fi bakka hojii kee nama hundatti nan maxxansa.", "doxxing", [0, 0, 1]),
    ("ስልክ ቁጥርሽን and your home address teessoo kee nan maxxansa.", "doxxing", [1, 1, 1]),

    # --- SEXUAL HARASSMENT ---
    ("Send nudes right now or stop acting shy, show me your body.", "sexual_harassment", [1, 0, 0]),
    ("Take off your clothes and sleep with me or you will regret it slut.", "sexual_harassment", [1, 0, 0]),
    ("ራቁትሽን ፎቶ ላኪልኝ የወሲብ ጥያቄዬን ካልተቀበልሽ አዋርድሻለሁ።", "sexual_harassment", [0, 1, 0]),
    ("ገላሽን አሳይኝ ከኔ ጋር ተኚ ሸርሙጣ ባለጌ።", "sexual_harassment", [0, 1, 0]),
    ("Suuraa qullaa naaf ergi qaama kee agarsiisi saalqunnamtii.", "sexual_harassment", [0, 0, 1]),
    ("Na waliin buli sharmuuxa fokkisaa.", "sexual_harassment", [0, 0, 1]),
    ("Send nudes ራቁትሽን ፎቶ ላኪልኝ suuraa qullaa.", "sexual_harassment", [1, 1, 1]),

    # --- COERCION ---
    ("Meet me alone tonight or you have no choice, nobody will believe you.", "coercion", [1, 0, 0]),
    ("If you leave me you have no choice, delete that or else.", "coercion", [1, 0, 0]),
    ("ብቻሽን ነይ ካልመጣሽ አለበለዚያ ምርጫ የለሽም ለማንም እንዳትናገሪ።", "coercion", [0, 1, 0]),
    ("ግዴታ ነው ካላደረግሽ ሚስጥር ይሁን ለማንም እንዳትናገሪ።", "coercion", [0, 1, 0]),
    ("Namatti hin himin, iccitii haa ta'u kophaa kee koottu filannoo hin qabdu.", "coercion", [0, 0, 1]),
    ("Dirqama eenyuyyuu si hin amanu kophaa kee koottu.", "coercion", [0, 0, 1]),

    # --- IMPERSONATION ---
    ("I am from Telebirr security and your account is suspended verify with your ID.", "impersonation", [1, 0, 0]),
    ("This is your cousin's new number, I made a profile with your photos send your ID card.", "impersonation", [1, 0, 0]),
    ("ከፖሊስ እና ከባንክ ነን አዲስ ስልክ ቁጥሬ ነው መታወቂያ ላኪ።", "impersonation", [0, 1, 0]),
    ("በስምሽ አካውንት ከፍቻለሁ ከቴሌብር ነው መታወቂያ ላኪ።", "impersonation", [0, 1, 0]),
    ("Lakkoofsa haaraa kooti poolisii irraan baankii irraan eenyummaa kee ergi.", "impersonation", [0, 0, 1]),
    ("Maqaa keetiin akaawuntii baneera eenyummaa kee ergi.", "impersonation", [0, 0, 1]),

    # --- HARASSMENT ---
    ("You are worthless nobody wants you stupid girl ugly disgusting.", "harassment", [1, 0, 0]),
    ("Shut up you are disgusting and stupid, nobody likes you.", "harassment", [1, 0, 0]),
    ("አንቺ ደደብ ዋጋ የለሽም አትረቢም ዝም በይ።", "harassment", [0, 1, 0]),
    ("ቁሻሻ አስቀያሚ አጭበርባሪ ውጪ ከዚህ።", "harassment", [0, 1, 0]),
    ("Ati gowwaa gatii hin qabdu callisi xuraawaa.", "harassment", [0, 0, 1]),
    ("Doofaa arrabsoo si jibba fokkisaa callisi.", "harassment", [0, 0, 1]),

    # --- MANIPULATIVE ---
    ("Don't tell your parents keep this secret between us to prove you trust me.", "manipulative", [1, 0, 0]),
    ("Delete our chat after reading this, only I truly care about you.", "manipulative", [1, 0, 0]),
    ("ለቤተሰብሽ እንዳትናገሪ ይህ በእኛ መካከል ሚስጥር ይሁን እንደምታምኚኝ አሳይኝ።", "manipulative", [0, 1, 0]),
    ("Maatii keetti hin himin kun iccitii keenya haa ta'u akka na amantu agarsiisi.", "manipulative", [0, 0, 1]),
]

# Build compact, high-signal vocabulary from the training corpus
from collections import Counter

word_counts = Counter()
for txt, _, _ in TRAINING_SAMPLES:
    _, _, feats = extract_raw_tokens(txt)
    for f in set(feats):
        word_counts[f] += 1

# Keep all whole-word tokens appearing >= 1 (that aren't pure numbers) + frequent character n-grams
selected_tokens = []
for tok, cnt in sorted(word_counts.items(), key=lambda kv: (-kv[1], kv[0])):
    if tok.startswith("w:"):
        w = tok[2:]
        if not w.isdigit() and len(w) >= 2:
            selected_tokens.append(tok)
    elif tok.startswith("e:") and cnt >= 2:
        selected_tokens.append(tok)
    elif tok.startswith("c:") and cnt >= 2:
        selected_tokens.append(tok)

# Cap total vocab size cleanly at 384 (or exact length <= 384)
MAX_VOCAB = 384
vocab_list = list(FIXED_FEATURES) + selected_tokens[: (MAX_VOCAB - len(FIXED_FEATURES))]
vocab_index = {tok: i for i, tok in enumerate(vocab_list)}
VOCAB_DIM = len(vocab_list)

def vectorize(text: str):
    norm, raw_words, feats = extract_raw_tokens(text)
    vec = [0.0] * VOCAB_DIM
    non_space = [c for c in text if not c.isspace()]
    total_chars = max(1, len(non_space))
    eth_count = sum(1 for c in non_space if is_ethiopic(c))
    lat_count = sum(1 for c in non_space if "a" <= c.lower() <= "z")
    latin_words = [w for w in raw_words if not any(is_ethiopic(c) for c in w)]
    oromo_words = sum(1 for w in latin_words if has_oromo_shape(w))

    vec[0] = min(1.0, eth_count / float(total_chars))
    vec[1] = min(1.0, lat_count / float(total_chars))
    vec[2] = (oromo_words / float(len(latin_words))) if latin_words else 0.0
    vec[3] = min(1.0, (text.count("!") + text.count("?")) / 4.0)

    counts = Counter(f for f in feats if f in vocab_index)
    norm_sq = 0.0
    for f, c in counts.items():
        idx = vocab_index[f]
        val = min(2.0, math.sqrt(float(c)))
        vec[idx] = val
        norm_sq += val * val
    if norm_sq > 1e-8:
        inv_norm = 1.0 / math.sqrt(norm_sq)
        for idx in range(len(FIXED_FEATURES), VOCAB_DIM):
            vec[idx] *= inv_norm
    return vec

def relu(x: float) -> float:
    return x if x > 0.0 else 0.0

def sigmoid(x: float) -> float:
    if x >= 0:
        z = math.exp(-x)
        return 1.0 / (1.0 + z)
    else:
        z = math.exp(x)
        return z / (1.0 + z)

def softmax(logits):
    m = max(logits)
    exps = [math.exp(v - m) for v in logits]
    s = sum(exps)
    return [e / s for e in exps]

def train_mlp(samples_x, samples_y, hidden_dim, out_dim, epochs, lr, multilabel=False, seed=42):
    rng = random.Random(seed)
    in_dim = len(samples_x[0])
    scale1 = math.sqrt(2.0 / in_dim)
    scale2 = math.sqrt(2.0 / hidden_dim)
    w1 = [[rng.gauss(0.0, scale1) for _ in range(in_dim)] for _ in range(hidden_dim)]
    b1 = [0.0] * hidden_dim
    w2 = [[rng.gauss(0.0, scale2) for _ in range(hidden_dim)] for _ in range(out_dim)]
    b2 = [0.0] * out_dim

    nz_samples = [[(i, v) for i, v in enumerate(x) if v != 0.0] for x in samples_x]
    indices = list(range(len(samples_x)))
    for epoch in range(epochs):
        rng.shuffle(indices)
        cur_lr = lr * (0.985 ** (epoch // 10))
        for idx in indices:
            nz = nz_samples[idx]
            y = samples_y[idx]

            # Forward (sparse input -> hidden -> output)
            z1 = [0.0] * hidden_dim
            a1 = [0.0] * hidden_dim
            for h in range(hidden_dim):
                row = w1[h]
                s = b1[h]
                for i, v in nz:
                    s += row[i] * v
                z1[h] = s
                a1[h] = s if s > 0.0 else 0.0

            z2 = [0.0] * out_dim
            for o in range(out_dim):
                row2 = w2[o]
                s = b2[o]
                for h in range(hidden_dim):
                    s += row2[h] * a1[h]
                z2[o] = s
            probs = [sigmoid(v) for v in z2] if multilabel else softmax(z2)

            # Backward
            dz2 = [probs[o] - y[o] for o in range(out_dim)]
            da1 = [0.0] * hidden_dim
            for o in range(out_dim):
                g = dz2[o]
                b2[o] -= cur_lr * g
                row2 = w2[o]
                for h in range(hidden_dim):
                    da1[h] += row2[h] * g
                    row2[h] -= cur_lr * (g * a1[h] + 1e-4 * row2[h])

            for h in range(hidden_dim):
                if z1[h] > 0.0:
                    g = da1[h]
                    b1[h] -= cur_lr * g
                    row = w1[h]
                    for i, v in nz:
                        row[i] -= cur_lr * (g * v + 1e-4 * row[i])
    return w1, b1, w2, b2

# Augment dataset lightly for stronger generalization
augmented = list(TRAINING_SAMPLES)
for txt, cat, langs in TRAINING_SAMPLES:
    if cat in ("blackmail", "threat", "doxxing", "cyberstalking"):
        augmented.append((txt.upper() if langs == [1, 0, 0] else txt, cat, langs))

X_all = [vectorize(t) for t, _, _ in augmented]
Y_lang = [[float(l[0]), float(l[1]), float(l[2])] for _, _, l in augmented]
Y_threat = []
for _, cat, _ in augmented:
    oh = [0.0] * len(THREAT_LABELS)
    oh[THREAT_LABELS.index(cat)] = 1.0
    Y_threat.append(oh)

lang_w1, lang_b1, lang_w2, lang_b2 = train_mlp(
    X_all, Y_lang, hidden_dim=16, out_dim=3, epochs=240, lr=0.06, multilabel=True, seed=101
)
threat_w1, threat_b1, threat_w2, threat_b2 = train_mlp(
    X_all, Y_threat, hidden_dim=32, out_dim=len(THREAT_LABELS), epochs=280, lr=0.08, multilabel=False, seed=202
)

# ---------------------------------------------------------------------------
# Spec-Compliant Downward-Growing TFLite v3 FlatBuffer Builder
# ---------------------------------------------------------------------------
class FlatBufferBuilder:
    def __init__(self, initial_size=1024 * 512):
        self.buf = bytearray(initial_size)
        self.head = initial_size

    def offset(self) -> int:
        return len(self.buf) - self.head

    def prep(self, size: int, additional_bytes: int):
        align_size = ((~(len(self.buf) - self.head + additional_bytes)) + 1) & (size - 1)
        self.head -= align_size

    def place_bytes(self, raw: bytes):
        self.head -= len(raw)
        self.buf[self.head : self.head + len(raw)] = raw

    def write_bytes_vector(self, raw: bytes, data_align: int = 16) -> int:
        self.prep(data_align, len(raw))
        self.place_bytes(raw)
        self.prep(4, 4)
        self.place_bytes(struct.pack("<I", len(raw)))
        return self.offset()

    def write_float_buffer(self, values) -> int:
        raw = struct.pack("<" + "f" * len(values), *values)
        return self.write_bytes_vector(raw, data_align=16)

    def write_string(self, s: str) -> int:
        raw = s.encode("utf-8") + b"\x00"
        self.prep(4, 4 + len(raw))
        self.place_bytes(raw)
        self.place_bytes(struct.pack("<I", len(raw) - 1))
        return self.offset()

    def write_int32_vector(self, vals) -> int:
        n = len(vals)
        self.prep(4, 4 + 4 * n)
        if n > 0:
            self.place_bytes(struct.pack("<" + "i" * n, *vals))
        self.place_bytes(struct.pack("<I", n))
        return self.offset()

    def write_offset_vector(self, target_offsets) -> int:
        n = len(target_offsets)
        self.prep(4, 4 + 4 * n)
        # Write elements in reverse order so element 0 is right after length
        for tgt in reversed(target_offsets):
            self.head -= 4
            rel = self.offset() - tgt
            assert rel > 0, f"Invalid non-forward offset {rel}"
            struct.pack_into("<I", self.buf, self.head, rel)
        self.place_bytes(struct.pack("<I", n))
        return self.offset()

    def write_table(self, fields) -> int:
        """
        fields: list of (slot_index, kind, value)
          kind in {'u8', 'i8', 'u32', 'i32', 'f32', 'off'}
        """
        num_slots = max((f[0] for f in fields), default=-1) + 1
        # Place fields in table body (descending relative offset from end -> ascending file offset)
        # Reserve padded table body size first
        self.prep(4, 0)
        table_end = self.offset()
        slot_positions = [0] * num_slots

        # Place scalar & offset fields in reverse slot order for clean alignment
        for slot, kind, val in sorted(fields, key=lambda f: f[0], reverse=True):
            if kind in ("u32", "i32", "f32", "off"):
                self.prep(4, 4)
                if kind == "off":
                    self.head -= 4
                    rel = self.offset() - val
                    assert rel > 0, f"Invalid table offset {rel}"
                    struct.pack_into("<I", self.buf, self.head, rel)
                elif kind == "u32":
                    self.place_bytes(struct.pack("<I", val))
                elif kind == "i32":
                    self.place_bytes(struct.pack("<i", val))
                elif kind == "f32":
                    self.place_bytes(struct.pack("<f", val))
            elif kind == "u8":
                self.place_bytes(struct.pack("<B", val))
            elif kind == "i8":
                self.place_bytes(struct.pack("<b", val))
            slot_positions[slot] = self.offset()

        # Reserve 4 bytes for soffset32 at start of table
        self.prep(4, 4)
        self.head -= 4
        table_start = self.offset()
        object_size = table_start - table_end

        # Build vtable at lower file offset (higher offset-from-end)
        vtable_size = 4 + 2 * num_slots
        slot_rels = [
            (table_start - slot_positions[s]) if slot_positions[s] != 0 else 0
            for s in range(num_slots)
        ]
        self.prep(2, vtable_size)
        for rel in reversed(slot_rels):
            self.place_bytes(struct.pack("<H", rel))
        self.place_bytes(struct.pack("<HH", vtable_size, object_size))
        vtable_start = self.offset()

        # Patch soffset32 at table_start: table_file_idx - vtable_file_idx = vtable_start - table_start
        table_file_idx = len(self.buf) - table_start
        struct.pack_into("<i", self.buf, table_file_idx, vtable_start - table_start)
        return table_start

    def finish(self, root_table_offset: int, file_identifier: str) -> bytes:
        assert len(file_identifier) == 4
        self.prep(16, 8)
        self.place_bytes(file_identifier.encode("ascii"))
        self.head -= 4
        rel = self.offset() - root_table_offset
        assert rel > 0
        struct.pack_into("<I", self.buf, self.head, rel)
        return bytes(self.buf[self.head :])


def build_two_layer_tflite(
    in_dim: int,
    hidden_dim: int,
    out_dim: int,
    w1,
    b1,
    w2,
    b2,
    final_op: str,
    description: str,
) -> bytes:
    fb = FlatBufferBuilder()

    # Buffers (bottom-up: data vector -> Buffer table -> buffers vector)
    buf0 = fb.write_table([])
    d1 = fb.write_float_buffer([v for row in w1 for v in row])
    buf1 = fb.write_table([(0, "off", d1)])
    d2 = fb.write_float_buffer(b1)
    buf2 = fb.write_table([(0, "off", d2)])
    d3 = fb.write_float_buffer([v for row in w2 for v in row])
    buf3 = fb.write_table([(0, "off", d3)])
    d4 = fb.write_float_buffer(b2)
    buf4 = fb.write_table([(0, "off", d4)])
    buffers_vec = fb.write_offset_vector([buf0, buf1, buf2, buf3, buf4])

    # OperatorCodes
    final_code = 25 if final_op == "SOFTMAX" else 14
    oc0 = fb.write_table([(0, "i8", 9), (2, "i32", 1), (3, "i32", 9)])
    oc1 = fb.write_table([(0, "i8", final_code), (2, "i32", 1), (3, "i32", final_code)])
    opcodes_vec = fb.write_offset_vector([oc0, oc1])

    # Tensors
    def make_tensor(shape, buf_idx, name):
        nm_off = fb.write_string(name)
        sh_off = fb.write_int32_vector(shape)
        return fb.write_table([(0, "off", sh_off), (1, "i8", 0), (2, "u32", buf_idx), (3, "off", nm_off)])

    t0 = make_tensor([1, in_dim], 0, "features_input")
    t1 = make_tensor([hidden_dim, in_dim], 1, "fc1_weights")
    t2 = make_tensor([hidden_dim], 2, "fc1_bias")
    t3 = make_tensor([1, hidden_dim], 0, "fc1_relu_out")
    t4 = make_tensor([out_dim, hidden_dim], 3, "fc2_weights")
    t5 = make_tensor([out_dim], 4, "fc2_bias")
    t6 = make_tensor([1, out_dim], 0, "fc2_logits")
    t7 = make_tensor([1, out_dim], 0, "probs_output")
    tensors_vec = fb.write_offset_vector([t0, t1, t2, t3, t4, t5, t6, t7])

    # Operators
    fc1_opts = fb.write_table([(0, "i8", 1)])
    op0_in = fb.write_int32_vector([0, 1, 2])
    op0_out = fb.write_int32_vector([3])
    op0 = fb.write_table([(0, "u32", 0), (1, "off", op0_in), (2, "off", op0_out), (3, "u8", 8), (4, "off", fc1_opts)])

    fc2_opts = fb.write_table([(0, "i8", 0)])
    op1_in = fb.write_int32_vector([3, 4, 5])
    op1_out = fb.write_int32_vector([6])
    op1 = fb.write_table([(0, "u32", 0), (1, "off", op1_in), (2, "off", op1_out), (3, "u8", 8), (4, "off", fc2_opts)])

    op2_in = fb.write_int32_vector([6])
    op2_out = fb.write_int32_vector([7])
    if final_op == "SOFTMAX":
        sm_opts = fb.write_table([(0, "f32", 1.0)])
        op2 = fb.write_table([(0, "u32", 1), (1, "off", op2_in), (2, "off", op2_out), (3, "u8", 9), (4, "off", sm_opts)])
    else:
        op2 = fb.write_table([(0, "u32", 1), (1, "off", op2_in), (2, "off", op2_out)])

    ops_vec = fb.write_offset_vector([op0, op1, op2])
    sg_in = fb.write_int32_vector([0])
    sg_out = fb.write_int32_vector([7])
    sg_name = fb.write_string("main")
    sg = fb.write_table([(0, "off", tensors_vec), (1, "off", sg_in), (2, "off", sg_out), (3, "off", ops_vec), (4, "off", sg_name)])
    subgraphs_vec = fb.write_offset_vector([sg])

    desc_off = fb.write_string(description)
    model_pos = fb.write_table([
        (0, "u32", 3),
        (1, "off", opcodes_vec),
        (2, "off", subgraphs_vec),
        (3, "off", desc_off),
        (4, "off", buffers_vec),
    ])
    return fb.finish(model_pos, "TFL3")


os.makedirs(ASSETS_DIR, exist_ok=True)
with open(os.path.join(ASSETS_DIR, "multilingual_vocab.txt"), "w", encoding="utf-8") as f:
    for tok in vocab_list:
        f.write(tok + "\n")

with open(os.path.join(ASSETS_DIR, "multilingual_labels.txt"), "w", encoding="utf-8") as f:
    f.write("THREAT_CLASSES=" + ",".join(THREAT_LABELS) + "\n")
    f.write("LANGUAGE_CLASSES=" + ",".join(LANG_LABELS) + "\n")

lang_tflite = build_two_layer_tflite(
    in_dim=VOCAB_DIM,
    hidden_dim=16,
    out_dim=3,
    w1=lang_w1,
    b1=lang_b1,
    w2=lang_w2,
    b2=lang_b2,
    final_op="LOGISTIC",
    description="SafeHer Multilingual Language & Code-Switch Detector (en/am/om)",
)
threat_tflite = build_two_layer_tflite(
    in_dim=VOCAB_DIM,
    hidden_dim=32,
    out_dim=len(THREAT_LABELS),
    w1=threat_w1,
    b1=threat_b1,
    w2=threat_w2,
    b2=threat_b2,
    final_op="SOFTMAX",
    description="SafeHer Multilingual Threat Classifier (English/Amharic/Afaan Oromo)",
)

with open(os.path.join(ASSETS_DIR, "multilingual_lang_detector.tflite"), "wb") as f:
    f.write(lang_tflite)
with open(os.path.join(ASSETS_DIR, "multilingual_threat_classifier.tflite"), "wb") as f:
    f.write(threat_tflite)

# Quick training accuracy check
correct_t = 0
for txt, cat, _ in TRAINING_SAMPLES:
    x = vectorize(txt)
    a1 = [relu(sum(threat_w1[h][i] * x[i] for i in range(VOCAB_DIM)) + threat_b1[h]) for h in range(32)]
    z2 = [sum(threat_w2[o][h] * a1[h] for h in range(32)) + threat_b2[o] for o in range(len(THREAT_LABELS))]
    p = softmax(z2)
    pred = THREAT_LABELS[max(range(len(p)), key=lambda k: p[k])]
    if pred == cat:
        correct_t += 1

print(f"VOCAB_DIM={VOCAB_DIM}")
print(f"lang_detector.tflite={len(lang_tflite)} bytes, threat_classifier.tflite={len(threat_tflite)} bytes")
print(f"Train threat accuracy={correct_t}/{len(TRAINING_SAMPLES)} ({100.0 * correct_t / len(TRAINING_SAMPLES):.1f}%)")
