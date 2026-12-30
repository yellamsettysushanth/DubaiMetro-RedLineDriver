"""
prepare_skyline.py - builds assets/skyline.png from a photo of the Dubai skyline.

This is the one-off helper we used to turn our reference photo (sky.jpg) into the
transparent skyline strip that SkyRenderer draws behind the 3D world. It is NOT
needed to build or run the game; the finished PNG is already in assets/.

Steps:
 1. Model the sky colour row by row (polynomial fit of each row's median colour,
    using the top rows where there are no buildings).
 2. Pixels that differ from the sky model are buildings -> opaque; pixels that
    match are sky -> transparent. A soft ramp (alpha = (d - 14) / 24) avoids
    jagged edges.
 3. Clean the mask (median filter 5, Gaussian blur 0.8).
 4. Patch out a few areas that had cranes / watermark text by copying nearby columns.
 5. Crop below the skyline and resize to 1800 px wide.

Usage:  python3 tools/prepare_skyline.py sky.jpg assets/skyline.png
Needs:  Pillow and NumPy  (pip install pillow numpy)
"""
import sys

import numpy as np
from PIL import Image, ImageFilter

SKY_ROWS = 380                 # rows above this are mostly sky: used to fit the sky model
RAMP_START, RAMP_WIDTH = 14, 24
CROP_HEIGHT = 640
OUT_WIDTH = 1800

# (x0, x1, source_x, max_y): replace columns x0..x1 with columns copied from source_x, rows 0..max_y
PATCHES = [
    (1548, 1622, 1474, 560),
    (285, 378, 378, 640),
    (118, 248, 0, 640),
]


def sky_model(rgb):
    """Fit a quadratic to each channel's row medians over the sky rows."""
    h = rgb.shape[0]
    ys = np.arange(min(SKY_ROWS, h))
    model = np.zeros((h, 3), dtype=np.float32)
    for c in range(3):
        med = np.median(rgb[: len(ys), :, c], axis=1)
        coef = np.polyfit(ys, med, 2)
        model[:, c] = np.polyval(coef, np.arange(h))
    return model


def main(src, dst):
    img = Image.open(src).convert("RGB")
    rgb = np.asarray(img).astype(np.float32)

    model = sky_model(rgb)
    diff = np.sqrt(((rgb - model[:, None, :]) ** 2).sum(axis=2))
    alpha = np.clip((diff - RAMP_START) / RAMP_WIDTH, 0.0, 1.0)

    mask = Image.fromarray((alpha * 255).astype(np.uint8), "L")
    mask = mask.filter(ImageFilter.MedianFilter(5)).filter(ImageFilter.GaussianBlur(0.8))

    rgba = np.dstack([rgb.astype(np.uint8), np.asarray(mask)])
    for x0, x1, sx, max_y in PATCHES:
        w = x1 - x0
        rgba[:max_y, x0:x1] = rgba[:max_y, sx:sx + w]

    out = Image.fromarray(rgba, "RGBA").crop((0, 0, rgba.shape[1], min(CROP_HEIGHT, rgba.shape[0])))
    out = out.resize((OUT_WIDTH, round(out.height * OUT_WIDTH / out.width)), Image.LANCZOS)
    out.save(dst)
    print("wrote", dst, out.size)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit("usage: prepare_skyline.py <photo.jpg> <out.png>")
    main(sys.argv[1], sys.argv[2])
