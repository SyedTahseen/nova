#!/usr/bin/env python3
"""
Split the design frame of the orb (tools/orb_design_frame.png) into the two images the app animates:

  app/src/main/res/drawable-nodpi/orb_base.webp     glowing edge + bloom, with a plain dark body (no ribbons)
  app/src/main/res/drawable-nodpi/orb_ribbons.webp  the glowing ribbons from inside the sphere, as colour + transparency

Drawn together, untransformed, they give back the design frame. OrbView.kt then moves the ribbons layer(s) in code.
(The orb is made of overlapping translucent light ribbons, not smoke.)

Needs numpy and Pillow (with WebP).
    python3 tools/generate_orb_assets.py [--preview DIR]
"""
import argparse
import pathlib

import numpy as np
from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
SRC = HERE / "orb_design_frame.png"
RES = HERE.parent / "app/src/main/res/drawable-nodpi"

CX, CY, R = 577.5, 667.0, 443.0      # sphere centre and radius in the design frame (px)
SIDE = 1170                           # square crop around the sphere (includes the outer glow)
CORE_IN, CORE_OUT = 0.72, 0.82        # ribbons fade out / the original edge band takes over between these (x R)
RIB_SIDE = 780                        # ribbons texture size (px), same scale as the frame
LIME = np.array([228.0, 255.0, 30.0])


def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def main():
    ap = argparse.ArgumentParser(); ap.add_argument("--preview")
    args = ap.parse_args()

    full = np.array(Image.open(SRC).convert("RGB")).astype(np.float64)
    H, W, _ = full.shape
    x0 = int(round(CX - SIDE / 2)); y0 = int(round(CY - SIDE / 2))
    pad = np.zeros((SIDE, SIDE, 3))
    sx0, sy0 = max(x0, 0), max(y0, 0)
    sx1, sy1 = min(x0 + SIDE, W), min(y0 + SIDE, H)
    pad[sy0 - y0:sy1 - y0, sx0 - x0:sx1 - x0] = full[sy0:sy1, sx0:sx1]
    p = pad
    yy, xx = np.mgrid[0:SIDE, 0:SIDE].astype(np.float64)
    d = np.hypot(xx - SIDE / 2, yy - SIDE / 2) / R           # distance in sphere radii

    # dark body colour of the sphere (median of the dark middle)
    inner = (d < 0.5)
    dark = np.array([np.percentile(p[..., c][inner], 10) for c in range(3)])

    # ---- ribbons: how much "lime light" is at each pixel inside the sphere
    g = p[..., 1]
    a_rib = np.clip((g - dark[1]) / (LIME[1] - dark[1]), 0, 1)
    # colour: dark + a*(C - dark) == p  ->  keep the pixel's own hue where it is bright
    w = smoothstep(CORE_IN, CORE_OUT, d)                      # 0 inside, 1 at the edge band
    a_rib = a_rib * (1 - w)

    # ---- base: exact frame outside, plain dark body inside, soft handover in between
    body = np.broadcast_to(dark, p.shape)
    base_rgb = w[..., None] * p + (1 - w[..., None]) * body
    # to transparency: outside the sphere the frame is "light over black" -> colour lime, alpha from brightness
    cover = np.clip(R + 1.0 - d * R, 0, 1)                    # 1 inside the sphere, 0 outside (anti-aliased)
    a_out = np.clip(g / 255.0, 0, 1)
    alpha = cover + (1 - cover) * a_out
    prem = base_rgb                                           # frame values already are light over black
    prem = np.where(cover[..., None] >= 1.0, base_rgb, prem)
    rgb = np.where(alpha[..., None] > 1e-4, prem / np.maximum(alpha[..., None], 1e-4), 0)
    base = np.concatenate([np.clip(rgb, 0, 255), (alpha * 255)[..., None]], axis=-1)
    base_img = Image.fromarray(np.round(base).astype(np.uint8), "RGBA")

    # ---- ribbons texture: square of RIB_SIDE around the centre; colour is the lime hue, alpha is the amount
    c0 = (SIDE - RIB_SIDE) // 2
    sl = (slice(c0, c0 + RIB_SIDE), slice(c0, c0 + RIB_SIDE))
    rib = np.zeros((RIB_SIDE, RIB_SIDE, 4))
    C = p[sl] / np.maximum(p[sl][..., 1:2], 1.0) * 255.0       # the pixel's own hue, brightened to full (stable, no colour ring)
    rib[..., :3] = np.clip(C, 0, 255)
    rib[..., 3] = a_rib[sl] * 255
    rib_img = Image.fromarray(np.round(rib).astype(np.uint8), "RGBA")

    RES.mkdir(parents=True, exist_ok=True)
    base_img.save(RES / "orb_base.webp", format="WEBP", quality=92, method=6, alpha_quality=100)
    rib_img.save(RES / "orb_ribbons.webp", format="WEBP", quality=92, method=6, alpha_quality=100)
    for n in ("orb_base.webp", "orb_ribbons.webp"):
        print(n, f"{(RES / n).stat().st_size / 1024:.0f} KB")

    if args.preview:
        out = pathlib.Path(args.preview); out.mkdir(parents=True, exist_ok=True)
        bg = Image.new("RGBA", (SIDE, SIDE), (0, 0, 0, 255))
        # 1) t = 0 reconstruction
        im0 = bg.copy(); im0.alpha_composite(base_img); im0.alpha_composite(rib_img, (c0, c0))
        # 2) rough moment later: main ribbons rotated, plus mirrored/rotated extras
        im1 = bg.copy(); im1.alpha_composite(base_img)
        def layer(img, deg, alpha, mirror=False, zoom=1.0):
            t = img.transpose(Image.FLIP_LEFT_RIGHT) if mirror else img
            t = t.rotate(deg, resample=Image.BICUBIC)
            if zoom != 1.0:
                s = int(RIB_SIDE * zoom); t = t.resize((s, s), Image.BICUBIC)
            arr = np.array(t); arr[..., 3] = (arr[..., 3] * alpha).astype(np.uint8)
            t = Image.fromarray(arr, "RGBA")
            return t
        mask = Image.new("L", (SIDE, SIDE), 0)
        for deg, al, mir, zm in ((14, 1.0, False, 1.03), (-18, 0.3, True, 1.0), (170, 0.25, False, 1.06)):
            t = layer(rib_img, deg, al, mir, zm)
            im1.alpha_composite(t, (SIDE // 2 - t.size[0] // 2, SIDE // 2 - t.size[1] // 2))
        sheet = Image.new("RGB", (SIDE * 2, SIDE))
        sheet.paste(im0.convert("RGB"), (0, 0)); sheet.paste(im1.convert("RGB"), (SIDE, 0))
        sheet.resize((SIDE, SIDE // 2), Image.LANCZOS).save(out / "orb_assets_preview.png")


if __name__ == "__main__":
    main()
