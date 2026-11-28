#!/usr/bin/env python3
"""
Generate the smoke textures used by the orb: app/src/main/res/drawable-nodpi/orb_smoke_a.webp and orb_smoke_b.webp.

Needs numpy and Pillow (with WebP support).

    python3 tools/generate_orb_textures.py
    python3 tools/generate_orb_textures.py --preview /tmp/preview   # also writes a PNG showing the orb at two moments

Each texture is a still picture of soft lime smoke (colour + transparency) that fades out towards its round edge.
The app (ui/components/OrbView.kt) draws them as layers inside the sphere and moves them slowly in code,
the same way Outrun animates its map pin from still images. Nothing here is a video or a frame sequence.
"""
import argparse
import pathlib

import numpy as np
from PIL import Image

SIZE = 768          # texture size (px)
GRID = 256          # smoke is computed at this size and scaled up (it is soft)
LIME = np.array([0xE4, 0xFF, 0x4F]) / 255.0


def _hash(ix, iy, seed):
    with np.errstate(over="ignore"):
        h = (ix.astype(np.uint32) * np.uint32(73856093)) ^ (iy.astype(np.uint32) * np.uint32(19349663)) \
            ^ np.uint32(seed * 83492791 & 0xFFFFFFFF)
        h = (h ^ (h >> np.uint32(13))) * np.uint32(1274126177)
        h = h ^ (h >> np.uint32(16))
    return (h & np.uint32(0xFFFF)).astype(np.float32) / 65535.0


def noise(x, y, seed):
    x0 = np.floor(x); y0 = np.floor(y)
    fx = x - x0; fy = y - y0
    fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy)
    ix = x0.astype(np.int64); iy = y0.astype(np.int64)
    a = _hash(ix, iy, seed); b = _hash(ix + 1, iy, seed)
    c = _hash(ix, iy + 1, seed); d = _hash(ix + 1, iy + 1, seed)
    return (a + (b - a) * fx) * (1 - fy) + (c + (d - c) * fx) * fy


def fbm(x, y, seed, octaves=5):
    v = np.zeros_like(x); amp = 0.5
    for o in range(octaves):
        f = 2 ** o
        v += amp * noise(x * f + 17.3 * o, y * f + 9.1 * o, seed + o)
        amp *= 0.5
    return v


def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def make_texture(seed):
    yy, xx = np.mgrid[0:GRID, 0:GRID].astype(np.float32)
    c = (GRID - 1) / 2.0
    ux = (xx - c) / c; uy = (yy - c) / c                 # -1..1 over the texture
    p_x = ux * 2.25 + seed * 3.7; p_y = uy * 2.25 - seed * 2.1
    qx = fbm(p_x, p_y, seed); qy = fbm(p_x + 5.2, p_y + 1.3, seed + 20)
    wx = fbm(p_x + 2.5 * qx + 1.7, p_y + 2.5 * qy + 9.2, seed + 40)
    wy = fbm(p_x + 2.5 * qx + 8.3, p_y + 2.5 * qy + 2.8, seed + 60)
    f = fbm(p_x + 2.8 * wx, p_y + 2.8 * wy, seed + 80)
    dens = smoothstep(0.50, 0.84, f)
    ridge = 1.0 - np.abs(2.0 * fbm(p_x * 1.3 + 3.0 * wx, p_y * 1.3 + 3.0 * wy, seed + 100) - 1.0)
    dens *= 0.5 + 0.5 * ridge
    dens *= 1.0 - smoothstep(0.80, 1.0, np.hypot(ux, uy))   # fade out to nothing at the round edge
    a = np.asarray(Image.fromarray(dens.astype(np.float32), mode="F").resize((SIZE, SIZE), Image.BICUBIC))
    a = np.clip(a, 0, 1)
    tint = LIME * 0.7 + 0.3
    rgba = np.zeros((SIZE, SIZE, 4), np.uint8)
    rgba[..., :3] = (tint * 255).astype(np.uint8)
    rgba[..., 3] = (a * 0.8 * 255 + 0.5).astype(np.uint8)
    return Image.fromarray(rgba, mode="RGBA")


def preview(tex_a, tex_b, out_dir):
    """Rough stand-in for what OrbView draws, to judge the look without a phone."""
    W = 512
    r = W / 2 * 0.76
    yy, xx = np.mgrid[0:W, 0:W].astype(np.float32)
    d = np.hypot(xx - W / 2, yy - W / 2) / r
    DEEP = np.array([0x26, 0x2E, 0x00]) / 255; MID = np.array([0x6E, 0x84, 0x00]) / 255
    BRIGHT = np.array([0xD0, 0xEC, 0x00]) / 255; GLOW = np.array([0xF1, 0xFF, 0x7A]) / 255
    stops = [(0, DEEP), (0.72, DEEP), (0.87, MID), (0.94, BRIGHT), (1.0, GLOW)]
    body = np.stack([np.interp(np.clip(d, 0, 1), [s[0] for s in stops], [s[1][ch] for s in stops]) for ch in range(3)], -1)
    glow_a = np.interp(d, [0, 0.825, 1.5], [0.42, 0.14, 0.0])
    mask = np.clip(r - d * r + 0.5, 0, 1)
    sheet = Image.new("RGB", (W * 2, W))
    for k, t in enumerate((0.0, 1.2)):
        base = Image.fromarray((body * 255).astype(np.uint8), "RGB").convert("RGBA")
        S = int(3.0 * r)
        layers = [
            (tex_a, (0.18 * r * np.cos(3 * t), 0.18 * r * np.sin(4 * t)), 14 * np.sin(2 * t), 0.8),
            (tex_b, (0.2 * r * np.sin(5 * t + 1), 0.2 * r * np.cos(3 * t)), -16 * np.sin(3 * t + 2), 0.7),
            (tex_a.transpose(Image.FLIP_LEFT_RIGHT), (0.16 * r * np.sin(4 * t + 2), 0.16 * r * np.cos(5 * t)), 12 * np.sin(4 * t + 1), 0.55),
        ]
        for tex, (ox, oy), rot, al in layers:
            im = tex.resize((S, S), Image.BICUBIC).rotate(rot, resample=Image.BICUBIC)
            arr = np.array(im); arr[..., 3] = (arr[..., 3] * al).astype(np.uint8)
            im = Image.fromarray(arr, "RGBA")
            base.alpha_composite(im, (int(W / 2 - S / 2 + ox), int(W / 2 - S / 2 + oy)))
        b = np.array(base.convert("RGB")).astype(np.float32) / 255
        lime = LIME
        out = mask[..., None] * b + (1 - mask[..., None]) * (glow_a[..., None] * lime)
        sheet.paste(Image.fromarray((np.clip(out, 0, 1) * 255).astype(np.uint8), "RGB"), (k * W, 0))
    pathlib.Path(out_dir).mkdir(parents=True, exist_ok=True)
    sheet.save(pathlib.Path(out_dir) / "orb_preview.png")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=str(pathlib.Path(__file__).resolve().parent.parent / "app/src/main/res/drawable-nodpi"))
    ap.add_argument("--preview")
    args = ap.parse_args()
    a = make_texture(1); b = make_texture(7)
    out = pathlib.Path(args.out); out.mkdir(parents=True, exist_ok=True)
    for name, im in (("orb_smoke_a.webp", a), ("orb_smoke_b.webp", b)):
        im.save(out / name, format="WEBP", quality=90, method=6)
        print(f"wrote {out / name} ({(out / name).stat().st_size / 1024:.0f} KB)")
    if args.preview:
        preview(a, b, args.preview)


if __name__ == "__main__":
    main()
