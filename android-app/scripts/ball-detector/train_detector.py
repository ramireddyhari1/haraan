"""Train Haraan's ball detector on Kaggle's free GPU (or any machine with TensorFlow).

Input : balls-*.npz from make_dataset.py (96x96 crops, 3 channels = grey t-1, t, t+1).
Output: ball_detector.keras, ball_detector_int8.tflite (for the phone), report.txt.

The model answers two things per crop: "is the ball in here?" (probability) and "where,
exactly?" (offset of the ball from the crop centre). It is a tiny CNN, well under the
1 M parameter / 3 ms budget in haraan-ai-design.md 2.2, so it can run on 10-20 crops per
frame on the phone.

Honest scoring: one whole clip is held out (default: the last clip in the file) and never
trained on. The report's numbers come from that clip only. With the v0 set (2 clips, 158
labelled balls) expect it to be a proof that the pipeline works, not a better tracker - the
gain comes from labelling thousands more balls across nets, gully, turf and night.

On Kaggle:  Add Data -> your uploaded dataset, Settings -> Accelerator -> GPU T4,
            then  !python train_detector.py /kaggle/input/<dataset>/balls-v0.npz /kaggle/working
Locally:    python train_detector.py balls-v0.npz out/   (slow without a GPU, but works)
"""
import sys
from pathlib import Path

import numpy as np
import tensorflow as tf

import os
EPOCHS = int(os.environ.get("EPOCHS", 40))
BATCH = 128
# clip ids to hold out, comma-separated (HOLDOUT=m1203c_796,m1031_402); unset = last clip in the file
HOLDOUT = [h for h in os.environ.get("HOLDOUT", "").split(",") if h]


def load(path):
    d = np.load(path)
    x, y, clip = d["x"], d["y"], d["clip"]
    clips = list(dict.fromkeys(clip.tolist()))
    hold = HOLDOUT or [clips[-1]]
    missing = [h for h in hold if h not in clips]
    if missing:
        sys.exit(f"HOLDOUT names clips not in {path}: {missing}")
    va = np.isin(clip, hold); tr = ~va
    hold = ",".join(hold)
    print(f"clips {clips}; holding out {hold}: train {tr.sum()} / val {va.sum()} crops")
    return (x[tr], y[tr]), (x[va], y[va]), hold


def augment(x, y):
    x = tf.cast(x, tf.float32) / 255.0
    flip = tf.random.uniform([]) < 0.5
    x = tf.cond(flip, lambda: tf.image.flip_left_right(x), lambda: x)
    y = tf.cond(flip, lambda: tf.stack([y[0], -y[1], y[2]]), lambda: y)
    # light and camera variety: brightness, contrast, sensor noise, and the same scene darker
    x = tf.image.random_brightness(x, 0.25)
    x = tf.image.random_contrast(x, 0.6, 1.4)
    x = tf.cond(tf.random.uniform([]) < 0.3, lambda: x * tf.random.uniform([], 0.4, 1.0), lambda: x)
    x = x + tf.random.normal(tf.shape(x), stddev=tf.random.uniform([], 0.0, 0.04))
    return tf.clip_by_value(x, 0.0, 1.0), y


def plain(x, y):
    return tf.cast(x, tf.float32) / 255.0, y


def model():
    inp = tf.keras.Input((96, 96, 3))
    x = inp
    for f in (16, 24, 32, 48):
        x = tf.keras.layers.Conv2D(f, 3, padding="same", use_bias=False)(x)
        x = tf.keras.layers.BatchNormalization(momentum=0.9)(x)
        x = tf.keras.layers.ReLU(6.0)(x)
        x = tf.keras.layers.SeparableConv2D(f, 3, padding="same", use_bias=False)(x)
        x = tf.keras.layers.BatchNormalization(momentum=0.9)(x)
        x = tf.keras.layers.ReLU(6.0)(x)
        x = tf.keras.layers.MaxPool2D()(x)
    x = tf.keras.layers.GlobalAveragePooling2D()(x)
    x = tf.keras.layers.Dense(64, activation="relu")(x)
    prob = tf.keras.layers.Dense(1, activation="sigmoid", name="ball")(x)
    off = tf.keras.layers.Dense(2, activation="tanh", name="offset")(x)
    return tf.keras.Model(inp, tf.keras.layers.Concatenate(name="out")([prob, off]))


def loss(y, p):
    bce = tf.keras.losses.binary_crossentropy(y[:, :1], p[:, :1])
    # where the ball is only counts on crops that hold one
    huber = tf.reduce_sum(tf.keras.losses.huber(y[:, 1:, None], p[:, 1:, None], delta=0.1), -1)
    return bce + 4.0 * y[:, 0] * huber


def report(m, x, y, hold):
    p = m.predict(x.astype(np.float32) / 255.0, batch_size=256, verbose=0)
    has = y[:, 0] == 1
    lines = [f"held-out clip: {hold}  ({has.sum()} ball crops, {(~has).sum()} empty crops)"]
    for t in (0.5, 0.7, 0.9):
        said = p[:, 0] >= t
        tp, fp = (said & has).sum(), (said & ~has).sum()
        rec = tp / max(1, has.sum()); prec = tp / max(1, tp + fp)
        lines.append(f"threshold {t}: recall {rec:.1%}  precision {prec:.1%}  false alarms {fp}")
    err = np.hypot(*(((p[has, 1:] - y[has, 1:]) * 48).T))
    lines.append(f"centre error on ball crops: median {np.median(err):.1f} px, p90 {np.percentile(err, 90):.1f} px"
                 " (720x1280 analysis frame)")
    return "\n".join(lines)


def main(data, out):
    out = Path(out); out.mkdir(parents=True, exist_ok=True)
    (xt, yt), (xv, yv), hold = load(data)
    tr = (tf.data.Dataset.from_tensor_slices((xt, yt)).shuffle(len(xt), seed=7)
          .map(augment, num_parallel_calls=tf.data.AUTOTUNE).batch(BATCH).prefetch(2))
    va = tf.data.Dataset.from_tensor_slices((xv, yv)).map(plain).batch(256)
    m = model()
    m.summary(print_fn=lambda s: print(s) if "params" in s else None)
    m.compile(tf.keras.optimizers.Adam(2e-3), loss=loss)
    m.fit(tr, validation_data=va, epochs=EPOCHS, verbose=2, callbacks=[
        tf.keras.callbacks.ReduceLROnPlateau(patience=4, factor=0.5),
        tf.keras.callbacks.EarlyStopping(patience=10, restore_best_weights=True)])
    m.save(out / "ball_detector.keras")

    text = report(m, xv, yv, hold)
    (out / "report.txt").write_text(text + "\n")
    print(text)

    # int8 TFLite for the phone; calibrated on real crops so the scale fits camera frames
    def rep():
        for i in np.random.default_rng(1).choice(len(xt), 300, replace=False):
            yield [xt[i:i + 1].astype(np.float32) / 255.0]
    conv = tf.lite.TFLiteConverter.from_keras_model(m)
    conv.optimizations = [tf.lite.Optimize.DEFAULT]
    conv.representative_dataset = rep
    conv.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS_INT8]
    conv.inference_input_type = tf.uint8
    (out / "ball_detector_int8.tflite").write_bytes(conv.convert())
    print(f"saved to {out}: ball_detector.keras, ball_detector_int8.tflite, report.txt")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(*sys.argv[1:])
