#!/usr/bin/env python3
"""
Build the looping animation frames of the orb from tools/orb_source.png (the orb without background).

Writes app/src/main/res/drawable-nodpi/orb_f00.webp ... orb_f23.webp. Frame 0 is the design exactly; the others flow
the ribbons inside the sphere with a smooth warp, and frame 24 would equal frame 0, so OrbView loops without a jump.
The glowing rim is held still. (The outer bloom is drawn in code by OrbView.)

    python3 tools/generate_orb_frames.py [--preview DIR]
Needs numpy, opencv-python, Pillow (with WebP).
"""
import argparse, pathlib
import numpy as np, cv2
from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
SRC = HERE / "orb_source.png"
RES = HERE.parent / "app/src/main/res/drawable-nodpi"
N = 24          # frames per loop
SIDE = 576      # output size, sphere fills the square
WORK = 1152     # warp resolution (then downscaled for quality)


def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def main():
    ap = argparse.ArgumentParser(); ap.add_argument("--preview")
    args = ap.parse_args()

    im = Image.open(SRC).convert("RGBA")
    a = np.array(im)
    ys, xs = np.where(a[..., 3] > 10)
    cx, cy = (xs.min() + xs.max()) / 2, (ys.min() + ys.max()) / 2
    R = ((xs.max() - xs.min()) + (ys.max() - ys.min())) / 4
    half = R + 2
    im = im.crop((int(round(cx - half)), int(round(cy - half)), int(round(cx + half)), int(round(cy + half))))
    im = im.resize((WORK, WORK), Image.LANCZOS)
    # premultiply so edges don't pick up fringes while warping
    src = np.array(im).astype(np.float32) / 255
    src[..., :3] *= src[..., 3:4]

    yy, xx = np.mgrid[0:WORK, 0:WORK].astype(np.float32)
    c = (WORK - 1) / 2
    Rw = WORK / 2 - 2 * WORK / (2 * half)
    u, v = (xx - c) / Rw, (yy - c) / Rw              # sphere coordinates, rim at r = 1
    r = np.sqrt(u * u + v * v)
    # interior weight: full inside, zero from the rim band outward (rim glow stays put)
    w = 1 - smoothstep(0.62, 0.90, r)

    rng = np.random.default_rng(7)
    waves = []
    for i in range(6):
        ang = rng.uniform(0, 2 * np.pi); k = rng.uniform(1.6, 3.4)
        waves.append((k * np.cos(ang), k * np.sin(ang), rng.uniform(0, 6.28), rng.integers(1, 3) * rng.choice([-1, 1]),
                      rng.uniform(0, 6.28), rng.uniform(0.03, 0.055)))

    def field(th):
        du = np.zeros_like(u); dv = np.zeros_like(u)
        for j, (kx, ky, ph, m, dirang, amp) in enumerate(waves):
            s = np.sin(kx * u + ky * v + ph + m * th) - np.sin(kx * u + ky * v + ph)   # 0 at th = 0, 2pi-periodic
            du += amp * np.cos(dirang) * s; dv += amp * np.sin(dirang) * s
        return du, dv

    out_dir = pathlib.Path(args.preview) if args.preview else None
    if out_dir: out_dir.mkdir(parents=True, exist_ok=True)
    for f in range(N):
        th = 2 * np.pi * f / N
        du, dv = field(th)
        swirl = np.deg2rad(14) * np.sin(th) * (1 - smoothstep(0.0, 0.95, r))      # slow turning of the core
        cs, sn = np.cos(swirl), np.sin(swirl)
        us = u * cs - v * sn - u; vs = u * sn + v * cs - v
        mu = u + (du + us) * w; mv = v + (dv + vs) * w
        frame = cv2.remap(src, (mu * Rw + c).astype(np.float32), (mv * Rw + c).astype(np.float32),
                          cv2.INTER_CUBIC, borderMode=cv2.BORDER_CONSTANT)
        # gentle breathing of the ribbons' brightness, zero at th = 0
        gain = 1 + 0.07 * np.sin(th) * w[..., None]
        frame[..., :3] *= gain
        frame = np.clip(frame, 0, 1)
        al = frame[..., 3:4]
        rgb = np.where(al > 1e-4, frame[..., :3] / np.maximum(al, 1e-4), 0)
        rgba = np.concatenate([np.clip(rgb, 0, 1), al], -1)
        img = Image.fromarray((rgba * 255 + .5).astype(np.uint8), "RGBA").resize((SIDE, SIDE), Image.LANCZOS)
        img.save(RES / f"orb_f{f:02d}.webp", quality=88, method=6)
        if out_dir and f % 4 == 0:
            bg = Image.new("RGBA", img.size, (8, 8, 8, 255)); bg.alpha_composite(img); bg.convert("RGB").save(out_dir / f"f{f:02d}.png")


if __name__ == "__main__":
    main()
