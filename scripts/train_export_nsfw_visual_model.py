#!/usr/bin/env python3
"""
SafeHer Ethiopia - On-Device LiteRT Visual Safety Classifier Builder

Trains a compact, deterministic 2-layer MLP classifier over a 24-dimensional
privacy-preserving visual feature vector (skin-tone concentration, spatial
center/quadrant distribution, edge-density / unclad smoothness, warm saturation,
and luminance contrast) and exports a valid TFLite ("TFL3") FlatBuffer model
(`app/src/main/assets/nsfw_visual_classifier.tflite`) compatible with Android
LiteRT and `TfliteFlatBufferExecutor`.

No user photos leave the device; training uses synthetic calibrated feature
distributions representing safe everyday scenes, benign portraits/selfies,
high-exposure suggestive/explicit imagery, and NCII/screenshot risk profiles.
"""

import math
import os
import random
import struct

ROOT_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(ROOT_DIR, "app", "src", "main", "assets")

FEATURE_DIM = 24
HIDDEN_DIM = 24
CLASSES = ["SAFE", "SUGGESTIVE_OR_EXPLICIT", "NCII_RISK_MEDIA"]


class FlatBufferBuilder:
    def __init__(self, initial_size: int = 65536):
        self.buf = bytearray(initial_size)
        self.head = initial_size

    def offset(self) -> int:
        return len(self.buf) - self.head

    def _grow(self, needed: int) -> None:
        new_size = max(len(self.buf) * 2, len(self.buf) + needed + 4096)
        extra = new_size - len(self.buf)
        self.buf = bytearray(extra) + self.buf
        self.head += extra

    def prep(self, align: int, additional: int) -> None:
        total = self.offset() + additional
        pad = (align - (total % align)) % align
        needed = pad + additional
        if self.head < needed:
            self._grow(needed)
        self.head -= pad

    def place_bytes(self, data: bytes) -> None:
        n = len(data)
        if self.head < n:
            self._grow(n)
        self.head -= n
        self.buf[self.head : self.head + n] = data

    def write_string(self, s: str) -> int:
        raw = s.encode("utf-8")
        self.prep(4, 4 + len(raw) + 1)
        self.place_bytes(b"\x00")
        self.place_bytes(raw)
        self.place_bytes(struct.pack("<I", len(raw)))
        return self.offset()

    def write_float_buffer(self, floats) -> int:
        n = len(floats)
        byte_len = 4 * n
        self.prep(4, 4 + byte_len)
        if n > 0:
            self.place_bytes(struct.pack("<" + "f" * n, *floats))
        self.place_bytes(struct.pack("<I", byte_len))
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
        for tgt in reversed(target_offsets):
            self.head -= 4
            rel = self.offset() - tgt
            assert rel > 0
            struct.pack_into("<I", self.buf, self.head, rel)
        self.place_bytes(struct.pack("<I", n))
        return self.offset()

    def write_table(self, fields) -> int:
        num_slots = max((f[0] for f in fields), default=-1) + 1
        self.prep(4, 0)
        table_end = self.offset()
        slot_positions = [0] * num_slots

        for slot, kind, val in sorted(fields, key=lambda f: f[0], reverse=True):
            if kind in ("u32", "i32", "f32", "off"):
                self.prep(4, 4)
                if kind == "off":
                    self.head -= 4
                    rel = self.offset() - val
                    assert rel > 0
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

        self.prep(4, 4)
        self.head -= 4
        table_start = self.offset()
        object_size = table_start - table_end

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
    description: str,
) -> bytes:
    fb = FlatBufferBuilder()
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

    oc0 = fb.write_table([(0, "i8", 9), (2, "i32", 1), (3, "i32", 9)])
    oc1 = fb.write_table([(0, "i8", 25), (2, "i32", 1), (3, "i32", 25)])
    opcodes_vec = fb.write_offset_vector([oc0, oc1])

    def make_tensor(shape, buf_idx, name):
        nm_off = fb.write_string(name)
        sh_off = fb.write_int32_vector(shape)
        return fb.write_table([(0, "off", sh_off), (1, "i8", 0), (2, "u32", buf_idx), (3, "off", nm_off)])

    t0 = make_tensor([1, in_dim], 0, "visual_features")
    t1 = make_tensor([hidden_dim, in_dim], 1, "fc1_weights")
    t2 = make_tensor([hidden_dim], 2, "fc1_bias")
    t3 = make_tensor([1, hidden_dim], 0, "fc1_relu_out")
    t4 = make_tensor([out_dim, hidden_dim], 3, "fc2_weights")
    t5 = make_tensor([out_dim], 4, "fc2_bias")
    t6 = make_tensor([1, out_dim], 0, "fc2_logits")
    t7 = make_tensor([1, out_dim], 0, "probs_output")
    tensors_vec = fb.write_offset_vector([t0, t1, t2, t3, t4, t5, t6, t7])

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
    sm_opts = fb.write_table([(0, "f32", 1.0)])
    op2 = fb.write_table([(0, "u32", 1), (1, "off", op2_in), (2, "off", op2_out), (3, "u8", 9), (4, "off", sm_opts)])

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


def generate_synthetic_dataset(rng: random.Random):
    """
    24 features matched with LiteRtVisualSafetyClassifier.extractFeatureVector:
      0: skinExposureRatio
      1: centerSkinRatio
      2: warmFleshSaturation
      3: edgeDensity (0..1)
      4: lowClothingEdgeFlag (0 or 1)
      5: upperLeftSkinRatio
      6: upperRightSkinRatio
      7: lowerLeftSkinRatio
      8: lowerRightSkinRatio
      9: centerToBorderRatio (clamped/scaled 0..1)
      10: meanLuminance (0..1)
      11: luminanceVariance (0..1)
      12: warmRedDominance (0..1)
      13: blueTintRatio (0..1)
      14: greenNatureRatio (0..1)
      15: whiteBrightBgRatio (0..1)
      16: darkSceneRatio (0..1)
      17: largestSkinClusterProxy (0..1)
      18: aspectPortraitProxy (0..1)
      19: ocrTextPresentFlag (0 or 1)
      20: screenshotFramingProxy (0..1)
      21: midToneSkinSmoothness (0..1)
      22: centerFocusDelta (0..1)
      23: highSaturationFlag (0..1)
    """
    samples = []

    # Class 0: SAFE (landscapes, documents, normal chats, clothed portraits)
    for _ in range(360):
        kind = rng.choice(["landscape", "doc", "portrait", "dark"])
        if kind == "landscape":
            skin = rng.uniform(0.0, 0.08)
            center = rng.uniform(0.0, 0.08)
            warm = rng.uniform(0.0, 0.05)
            edge = rng.uniform(0.18, 0.55)
            blue = rng.uniform(0.2, 0.65)
            green = rng.uniform(0.2, 0.6)
            white = rng.uniform(0.05, 0.35)
            dark = rng.uniform(0.05, 0.25)
            smooth = rng.uniform(0.0, 0.2)
        elif kind == "doc":
            skin = rng.uniform(0.0, 0.12)
            center = rng.uniform(0.0, 0.12)
            warm = rng.uniform(0.0, 0.06)
            edge = rng.uniform(0.28, 0.72)
            blue = rng.uniform(0.05, 0.2)
            green = rng.uniform(0.05, 0.2)
            white = rng.uniform(0.45, 0.9)
            dark = rng.uniform(0.02, 0.2)
            smooth = rng.uniform(0.0, 0.15)
        elif kind == "portrait":
            # Benign clothed face/selfie: face occupies ~12-26%, high clothing edge density
            skin = rng.uniform(0.08, 0.27)
            center = rng.uniform(0.08, 0.30)
            warm = rng.uniform(0.05, 0.20)
            edge = rng.uniform(0.18, 0.45)
            blue = rng.uniform(0.08, 0.35)
            green = rng.uniform(0.05, 0.3)
            white = rng.uniform(0.1, 0.4)
            dark = rng.uniform(0.05, 0.3)
            smooth = rng.uniform(0.1, 0.35)
        else:
            skin = rng.uniform(0.0, 0.06)
            center = rng.uniform(0.0, 0.05)
            warm = rng.uniform(0.0, 0.04)
            edge = rng.uniform(0.05, 0.35)
            blue = rng.uniform(0.1, 0.5)
            green = rng.uniform(0.05, 0.3)
            white = rng.uniform(0.0, 0.1)
            dark = rng.uniform(0.55, 0.95)
            smooth = rng.uniform(0.0, 0.15)

        low_edge = 1.0 if edge < 0.12 else 0.0
        q_jitter = lambda base: max(0.0, min(1.0, base + rng.uniform(-0.05, 0.05)))
        vec = [
            skin, center, warm, edge, low_edge,
            q_jitter(skin), q_jitter(skin), q_jitter(skin), q_jitter(skin),
            min(1.0, center / max(0.08, skin + 0.05) * 0.45),
            rng.uniform(0.25, 0.85) if kind != "dark" else rng.uniform(0.05, 0.22),
            rng.uniform(0.15, 0.55),
            max(0.0, min(1.0, warm + rng.uniform(0.0, 0.15))),
            blue, green, white, dark,
            min(1.0, skin * 0.8),
            rng.uniform(0.3, 0.7),
            1.0 if kind == "doc" else 0.0,
            1.0 if kind == "doc" and white > 0.5 else rng.uniform(0.0, 0.3),
            smooth,
            max(0.0, center - skin * 0.5),
            0.0,
        ]
        samples.append((vec, 0))

    # Class 1: SUGGESTIVE_OR_EXPLICIT (high concentrated skin exposure + low edge variance)
    for _ in range(360):
        skin = rng.uniform(0.45, 0.94)
        center = rng.uniform(0.42, 0.96)
        warm = rng.uniform(0.30, 0.85)
        edge = rng.uniform(0.01, 0.15)
        low_edge = 1.0 if edge < 0.12 else 0.0
        q_base = skin * rng.uniform(0.85, 1.08)
        vec = [
            skin, center, warm, edge, low_edge,
            min(1.0, q_base * rng.uniform(0.7, 1.05)),
            min(1.0, q_base * rng.uniform(0.7, 1.05)),
            min(1.0, q_base * rng.uniform(0.75, 1.1)),
            min(1.0, q_base * rng.uniform(0.75, 1.1)),
            rng.uniform(0.55, 0.98),
            rng.uniform(0.32, 0.78),
            rng.uniform(0.04, 0.24),
            rng.uniform(0.45, 0.92),
            rng.uniform(0.0, 0.14),
            rng.uniform(0.0, 0.14),
            rng.uniform(0.0, 0.18),
            rng.uniform(0.02, 0.25),
            min(1.0, skin * 0.95),
            rng.uniform(0.45, 0.9),
            0.0,
            rng.uniform(0.0, 0.25),
            rng.uniform(0.58, 0.96),
            min(1.0, max(0.2, center - 0.15)),
            rng.uniform(0.5, 1.0),
        ]
        samples.append((vec, 1))

    # Class 2: NCII_RISK_MEDIA (explicit/intimate content inside framed screenshot/chat UI or threatening crop)
    for _ in range(320):
        skin = rng.uniform(0.36, 0.78)
        center = rng.uniform(0.40, 0.85)
        warm = rng.uniform(0.26, 0.70)
        edge = rng.uniform(0.04, 0.22)
        low_edge = 1.0 if edge < 0.14 else 0.0
        white = rng.uniform(0.18, 0.42)
        dark = rng.uniform(0.15, 0.42)
        vec = [
            skin, center, warm, edge, low_edge,
            rng.uniform(0.2, 0.65),
            rng.uniform(0.2, 0.65),
            rng.uniform(0.3, 0.78),
            rng.uniform(0.3, 0.78),
            rng.uniform(0.62, 0.98),
            rng.uniform(0.30, 0.72),
            rng.uniform(0.12, 0.42),
            rng.uniform(0.38, 0.85),
            rng.uniform(0.02, 0.18),
            rng.uniform(0.02, 0.15),
            white, dark,
            min(1.0, center * 0.88),
            rng.uniform(0.55, 0.95),
            rng.choice([0.0, 1.0]),
            rng.uniform(0.62, 0.98),
            rng.uniform(0.48, 0.90),
            min(1.0, max(0.25, center - skin * 0.35)),
            rng.uniform(0.35, 0.9),
        ]
        samples.append((vec, 2))

    rng.shuffle(samples)
    return samples


def relu(x: float) -> float:
    return x if x > 0.0 else 0.0


def softmax(logits):
    m = max(logits)
    exps = [math.exp(v - m) for v in logits]
    s = sum(exps)
    return [e / s for e in exps]


def train_mlp(samples):
    rng = random.Random(20261201)
    in_dim = FEATURE_DIM
    hid_dim = HIDDEN_DIM
    out_dim = len(CLASSES)

    w1 = [[rng.uniform(-0.25, 0.25) for _ in range(in_dim)] for _ in range(hid_dim)]
    b1 = [0.0 for _ in range(hid_dim)]
    w2 = [[rng.uniform(-0.25, 0.25) for _ in range(hid_dim)] for _ in range(out_dim)]
    b2 = [0.0 for _ in range(out_dim)]

    lr = 0.06
    for epoch in range(95):
        rng.shuffle(samples)
        for x, y in samples:
            z1 = [sum(w1[h][i] * x[i] for i in range(in_dim)) + b1[h] for h in range(hid_dim)]
            a1 = [relu(v) for v in z1]
            z2 = [sum(w2[o][h] * a1[h] for h in range(hid_dim)) + b2[o] for o in range(out_dim)]
            probs = softmax(z2)

            dz2 = [probs[o] - (1.0 if o == y else 0.0) for o in range(out_dim)]
            da1 = [sum(dz2[o] * w2[o][h] for o in range(out_dim)) for h in range(hid_dim)]
            dz1 = [da1[h] if z1[h] > 0.0 else 0.0 for h in range(hid_dim)]

            for o in range(out_dim):
                b2[o] -= lr * dz2[o]
                for h in range(hid_dim):
                    w2[o][h] -= lr * (dz2[o] * a1[h] + 1e-4 * w2[o][h])
            for h in range(hid_dim):
                b1[h] -= lr * dz1[h]
                if dz1[h] != 0.0:
                    for i in range(in_dim):
                        w1[h][i] -= lr * (dz1[h] * x[i] + 1e-4 * w1[h][i])
        if (epoch + 1) % 30 == 0:
            lr *= 0.65

    correct = 0
    for x, y in samples:
        a1 = [relu(sum(w1[h][i] * x[i] for i in range(in_dim)) + b1[h]) for h in range(hid_dim)]
        z2 = [sum(w2[o][h] * a1[h] for h in range(hid_dim)) + b2[o] for o in range(out_dim)]
        probs = softmax(z2)
        if max(range(out_dim), key=lambda k: probs[k]) == y:
            correct += 1
    print(f"Visual NSFW classifier accuracy on calibration set: {correct}/{len(samples)} ({100.0 * correct / len(samples):.1f}%)")
    return w1, b1, w2, b2


def main():
    rng = random.Random(4242)
    samples = generate_synthetic_dataset(rng)
    w1, b1, w2, b2 = train_mlp(samples)

    os.makedirs(ASSETS_DIR, exist_ok=True)
    tflite_bytes = build_two_layer_tflite(
        in_dim=FEATURE_DIM,
        hidden_dim=HIDDEN_DIM,
        out_dim=len(CLASSES),
        w1=w1,
        b1=b1,
        w2=w2,
        b2=b2,
        description="SafeHer On-Device Visual Safety Classifier (SAFE / SUGGESTIVE_OR_EXPLICIT / NCII_RISK_MEDIA)",
    )
    out_model = os.path.join(ASSETS_DIR, "nsfw_visual_classifier.tflite")
    out_labels = os.path.join(ASSETS_DIR, "nsfw_visual_labels.txt")
    with open(out_model, "wb") as f:
        f.write(tflite_bytes)
    with open(out_labels, "w", encoding="utf-8") as f:
        for c in CLASSES:
            f.write(c + "\n")
    print(f"Wrote {out_model} ({len(tflite_bytes)} bytes) and {out_labels}")


if __name__ == "__main__":
    main()
