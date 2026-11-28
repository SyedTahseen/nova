#!/usr/bin/env python3
"""
Generate app/src/main/res/raw/orb_smoke.webp: the seamless looping animation of the glowing smoke orb.

Needs numpy and Pillow (with WebP support).

    python3 tools/generate_orb_smoke.py
    python3 tools/generate_orb_smoke.py --preview /tmp/preview   # also writes a few PNG frames to look at

How it looks (matches the design): a sphere with a bright glowing edge (outer ~13% of the radius), soft smoke
streaks moving inside, and a slightly clearer centre. The image is square; the sphere radius is 38% of the width
(the same 0.76 factor the app used when it drew the orb itself) and the soft outer glow fills the rest.

The loop is seamless because the noise is periodic in time (its time lattice wraps around).
"""
import argparse
import pathlib

import numpy as np
from PIL import Image

W = 512            # output size (px)
N = 192            # smoke is computed at this size and scaled up (it is soft, so nobody can tell)
FRAMES = 96
FPS = 16           # 96 frames / 16 fps = 6 s loop
TIME_CELLS = 2     # how many noise "cells" the smoke evolves through per loop (bigger = faster change)

DEEP = np.array([0x26, 0x2E, 0x00]) / 255.0
MID = np.array([0x6E, 0x84, 0x00]) / 255.0
BRIGHT = np.array([0xD0, 0xEC, 0x00]) / 255.0
GLOW = np.array([0xF1, 0xFF, 0x7A]) / 255.0
LIME = np.array([0xE4, 0xFF, 0x4F]) / 255.0


# ---------- periodic value noise ----------
def _hash(ix, iy, iz):
    with np.errstate(over="ignore"):
        h = (ix.astype(np.uint32) * np.uint32(73856093)) ^ (iy.astype(np.uint32) * np.uint32(19349663)) \
            ^ (iz.astype(np.uint32) * np.uint32(83492791))
        h = (h ^ (h >> np.uint32(13))) * np.uint32(1274126177)
        h = h ^ (h >> np.uint32(16))
    return (h & np.uint32(0xFFFF)).astype(np.float32) / 65535.0


def noise3(x, y, z, zperiod):
    x0 = np.floor(x); y0 = np.floor(y); z0 = np.floor(z)
    fx = x - x0; fy = y - y0; fz = z - z0
    fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy); fz = fz * fz * (3 - 2 * fz)
    ix = x0.astype(np.int64); iy = y0.astype(np.int64)
    iz0 = np.mod(z0.astype(np.int64), zperiod); iz1 = np.mod(iz0 + 1, zperiod)

    def lerp(a, b, t):
        return a + (b - a) * t

    c = {}
    for dz, iz in ((0, iz0), (1, iz1)):
        a = _hash(ix, iy, iz); b = _hash(ix + 1, iy, iz)
        cc = _hash(ix, iy + 1, iz); d = _hash(ix + 1, iy + 1, iz)
        c[dz] = lerp(lerp(a, b, fx), lerp(cc, d, fx), fy)
    return lerp(c[0], c[1], fz)


def fbm(x, y, z, octaves=4):
    v = np.zeros_like(x); amp = 0.5
    for o in range(octaves):
        f = 2 ** o
        v += amp * noise3(x * f + 17.3 * o, y * f + 9.1 * o, z * f, TIME_CELLS * f)
        amp *= 0.5
    return v


def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


# ---------- one frame ----------
def smoke_density(uvx, uvy, tau):
    z = tau * TIME_CELLS
    ang = 2 * np.pi * tau
    px = uvx * 1.5 + 0.35 * np.cos(ang)          # slow circular drift on top of the evolving noise
    py = uvy * 1.5 + 0.35 * np.sin(ang)
    qx = fbm(px, py, z); qy = fbm(px + 5.2, py + 1.3, z + 0.37)
    wx = fbm(px + 2.5 * qx + 1.7, py + 2.5 * qy + 9.2, z + 0.61)
    wy = fbm(px + 2.5 * qx + 8.3, py + 2.5 * qy + 2.8, z + 0.83)
    f = fbm(px + 2.8 * wx, py + 2.8 * wy, z + 0.11)
    dens = smoothstep(0.28, 0.70, f)
    ridge = 1.0 - np.abs(2.0 * fbm(px * 1.3 + 3.0 * wx, py * 1.3 + 3.0 * wy, z + 0.29) - 1.0)   # thin streaks
    return dens * (0.5 + 0.5 * ridge)


def base_layers():
    yy, xx = np.mgrid[0:W, 0:W].astype(np.float32)
    cx = cy = (W - 1) / 2.0
    r = W / 2.0 * 0.76
    dist = np.hypot(xx - cx, yy - cy)
    d = dist / r

    # body gradient: dark through the middle 72%, colour and glow only at the edge
    stops = [(0.0, DEEP), (0.72, DEEP), (0.87, MID), (0.94, BRIGHT), (1.0, GLOW)]
    body = np.zeros((W, W, 3), np.float32)
    dd = np.clip(d, 0, 1)
    for ch in range(3):
        body[..., ch] = np.interp(dd, [s[0] for s in stops], [s[1][ch] for s in stops])

    # soft outer glow (lime), fading out to 1.5r
    glow_a = np.interp(d, [0.0, 0.55 * 1.5, 1.5], [0.42, 0.14, 0.0]).astype(np.float32)

    mask = np.clip(r - dist + 0.5, 0, 1).astype(np.float32)       # anti-aliased sphere edge
    return d, body, glow_a, mask


def small_grid():
    yy, xx = np.mgrid[0:N, 0:N].astype(np.float32)
    c = (N - 1) / 2.0
    r = N / 2.0 * 0.76
    return (xx - c) / r, (yy - c) / r


def render_frame(tau, d, body, glow_a, mask, sx, sy, cvec):
    dens_small = smoke_density(sx, sy, tau).astype(np.float32)
    dens = np.asarray(Image.fromarray(dens_small, mode="F").resize((W, W), Image.BICUBIC))
    dens = np.clip(dens, 0, 1)
    dens *= 0.45 + 0.55 * smoothstep(0.0, 0.55, d)                # centre is a little clearer
    tint = LIME * 0.7 + 1.0 * 0.3                                  # lime with a touch of white
    a = (dens * 0.88)[..., None]
    inside = body + (tint[None, None, :] - body) * a
    m = mask[..., None]
    ga = glow_a[..., None]
    prem = m * inside + (1 - m) * ga * LIME[None, None, :]
    alpha = m + (1 - m) * ga
    rgb = np.where(alpha > 1e-4, prem / np.maximum(alpha, 1e-4), 0)
    out = np.concatenate([np.clip(rgb, 0, 1), np.clip(alpha, 0, 1)], axis=-1)
    return Image.fromarray((out * 255 + 0.5).astype(np.uint8), mode="RGBA")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=str(pathlib.Path(__file__).resolve().parent.parent
                                         / "app/src/main/res/raw/orb_smoke.webp"))
    ap.add_argument("--preview", help="directory for a few PNG preview frames")
    ap.add_argument("--quality", type=int, default=80)
    args = ap.parse_args()

    d, body, glow_a, mask = base_layers()
    sx, sy = small_grid()
    frames = []
    for i in range(FRAMES):
        frames.append(render_frame(i / FRAMES, d, body, glow_a, mask, sx, sy, None))
        if i % 16 == 0:
            print(f"frame {i}/{FRAMES}", flush=True)

    if args.preview:
        p = pathlib.Path(args.preview); p.mkdir(parents=True, exist_ok=True)
        for i in (0, FRAMES // 4, FRAMES // 2, 3 * FRAMES // 4):
            bg = Image.new("RGBA", frames[i].size, (0, 0, 0, 255))
            bg.alpha_composite(frames[i])
            bg.convert("RGB").save(p / f"frame_{i:03d}.png")

    out = pathlib.Path(args.out); out.parent.mkdir(parents=True, exist_ok=True)
    frames[0].save(out, format="WEBP", save_all=True, append_images=frames[1:],
                   duration=int(1000 / FPS), loop=0, quality=args.quality, method=4)
    print(f"wrote {out} ({out.stat().st_size / 1024:.0f} KB)")


if __name__ == "__main__":
    main()
