#!/usr/bin/env python3
"""Generates the HDR Studio launcher icon and in-app logo (original artwork)."""
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app/src/main/res"
MASTER = 1024


def background(size=MASTER):
    yy, xx = np.mgrid[0:size, 0:size].astype(np.float32) / size
    t = np.clip(0.55 * xx + 0.78 * yy, 0, 1)
    stops = [(0.0, (5, 15, 31)), (0.48, (9, 47, 91)), (1.0, (13, 82, 137))]
    rgb = np.zeros((size, size, 3), dtype=np.float32)
    for i in range(len(stops) - 1):
        a, ca = stops[i]
        b, cb = stops[i + 1]
        m = (t >= a) & (t <= b)
        f = ((t - a) / (b - a))[..., None]
        seg = np.array(ca, dtype=np.float32) * (1 - f) + np.array(cb, dtype=np.float32) * f
        rgb[m] = seg[m]

    def glow(cx, cy, r, color, strength):
        nonlocal rgb
        d = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2) / r
        fall = np.clip(1 - d, 0, 1) ** 2.2
        rgb += np.array(color, dtype=np.float32) * fall[..., None] * strength

    glow(0.78, 0.16, 0.58, (36, 188, 255), 0.50)
    glow(0.82, 0.73, 0.50, (255, 126, 40), 0.34)
    glow(0.14, 0.80, 0.60, (92, 70, 255), 0.30)
    rgb = np.clip(rgb, 0, 255).astype(np.uint8)
    return Image.fromarray(rgb, "RGB").convert("RGBA")


def rounded_mask(size, radius, circle=False):
    mask = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(mask)
    if circle:
        d.ellipse((0, 0, size - 1, size - 1), fill=255)
    else:
        d.rounded_rectangle((0, 0, size - 1, size - 1), radius=radius, fill=255)
    return mask


def draw_h(size=MASTER, ss=2):
    """Returns a transparent foreground layer with a glassy H and a luminous horizon band."""
    w = size * ss
    s = w / 1024.0

    def box(x0, y0, x1, y1, r=0):
        return tuple(int(round(v * s)) for v in (x0, y0, x1, y1))

    def radius(r):
        return int(round(r * s))

    def rrect(drawer, coords, r, fill):
        drawer.rounded_rectangle(coords, radius=radius(r), fill=fill)

    # H silhouette = two capsules + crossbar.
    mask = Image.new("L", (w, w), 0)
    md = ImageDraw.Draw(mask)
    rrect(md, box(298, 228, 410, 796), 56, 255)
    rrect(md, box(614, 228, 726, 796), 56, 255)
    rrect(md, box(350, 458, 674, 566), 54, 255)

    # Navy drop shadow.
    shadow = Image.new("RGBA", (w, w), (0, 0, 0, 0))
    smask = mask.filter(ImageFilter.GaussianBlur(26 * s))
    shadow.putalpha(smask.point(lambda v: int(v * 0.55)))
    shadow = shadow.filter(ImageFilter.GaussianBlur(8 * s))
    layer = Image.new("RGBA", (w, w), (0, 0, 0, 0))
    layer.alpha_composite(shadow, (int(8 * s), int(20 * s)))

    # Soft cyan halo behind the glyph.
    halo = Image.new("RGBA", (w, w), (0, 0, 0, 0))
    hm = mask.filter(ImageFilter.GaussianBlur(42 * s))
    halo.putalpha(hm.point(lambda v: int(v * 0.40)))
    halo_color = Image.new("RGBA", (w, w), (40, 195, 255, 255))
    halo_color.putalpha(halo.getchannel("A"))
    layer.alpha_composite(halo_color)

    # Vertical pearl gradient for the H body.
    yy = np.linspace(0, 1, w, dtype=np.float32)[:, None]
    top = np.array([250, 253, 255], dtype=np.float32)
    bottom = np.array([196, 222, 255], dtype=np.float32)
    grad = (top[None, None, :] * (1 - yy[..., None]) + bottom[None, None, :] * yy[..., None])
    body_rgb = np.repeat(grad, w, axis=1).astype(np.uint8)
    body = Image.fromarray(body_rgb, "RGB").convert("RGBA")
    body.putalpha(mask)
    layer.alpha_composite(body)

    # A bright, colorful HDR horizon band clipped to the H.
    band_mask = Image.new("L", (w, w), 0)
    bd = ImageDraw.Draw(band_mask)
    rrect(bd, box(244, 448, 780, 576), 58, 255)
    band_mask = Image.fromarray(
        np.minimum(np.array(mask), np.array(band_mask)), mode="L"
    )
    # Horizontal cyan -> white -> warm orange gradient.
    xx = np.linspace(0, 1, w, dtype=np.float32)[None, :]
    c0 = np.array([24, 207, 255], dtype=np.float32)
    c1 = np.array([255, 255, 255], dtype=np.float32)
    c2 = np.array([255, 166, 56], dtype=np.float32)
    f1 = np.clip((xx - 0.22) / 0.28, 0, 1)[..., None]
    f2 = np.clip((xx - 0.50) / 0.28, 0, 1)[..., None]
    left_rgb = c0[None, None, :] * (1 - f1) + c1[None, None, :] * f1
    right_rgb = c1[None, None, :] * (1 - f2) + c2[None, None, :] * f2
    band = np.where((xx < 0.5)[..., None], left_rgb, right_rgb)
    band = np.repeat(band, w, axis=0).astype(np.uint8)
    band_img = Image.fromarray(band, "RGB").convert("RGBA")
    band_img.putalpha(band_mask)
    layer.alpha_composite(band_img)

    # Inner top highlight for a glass-like edge.
    highlight = Image.new("RGBA", (w, w), (0, 0, 0, 0))
    hd = ImageDraw.Draw(highlight)
    rrect(hd, box(316, 242, 392, 270), 14, (255, 255, 255, 160))
    rrect(hd, box(632, 242, 708, 270), 14, (255, 255, 255, 160))
    highlight = highlight.filter(ImageFilter.GaussianBlur(3 * s))
    highlight.putalpha(Image.fromarray(np.minimum(np.array(highlight.getchannel("A")), np.array(mask)), mode="L"))
    layer.alpha_composite(highlight)

    return layer.resize((size, size), Image.LANCZOS)


def draw_mono_h(size=MASTER, ss=2):
    w = size * ss
    s = w / 1024.0

    def box(x0, y0, x1, y1):
        return tuple(int(round(v * s)) for v in (x0, y0, x1, y1))

    mask = Image.new("L", (w, w), 0)
    md = ImageDraw.Draw(mask)
    for coords, r in [((298, 228, 410, 796), 56), ((614, 228, 726, 796), 56), ((350, 458, 674, 566), 54)]:
        md.rounded_rectangle(box(*coords), radius=int(round(r * s)), fill=255)
    white = Image.new("RGBA", (w, w), (255, 255, 255, 255))
    white.putalpha(mask)
    return white.resize((size, size), Image.LANCZOS)


def composite_icon(background_img, foreground, rounded=True, circle=False, size=MASTER):
    out = background_img.copy()
    out.alpha_composite(foreground)
    if rounded:
        out.putalpha(rounded_mask(size, int(size * 0.235), circle=circle))
    return out


def main():
    bg = background(MASTER)
    fg = draw_h(MASTER)

    # Legacy raster icons are not needed: the app's minSdk is 29, so every
    # supported Android version understands adaptive icons.
    circle = composite_icon(bg, fg, circle=True)

    # Adaptive background and foreground.
    bg.resize((432, 432), Image.LANCZOS).save(RES / "drawable-xxxhdpi/ic_launcher_background.png")
    # The safe zone of an adaptive icon is the central 66/108; scale the artwork
    # down a little so the corners of the H never get clipped by a circle mask.
    safe_fg = Image.new("RGBA", (MASTER, MASTER), (0, 0, 0, 0))
    scaled = fg.resize((int(MASTER * 0.82), int(MASTER * 0.82)), Image.LANCZOS)
    safe_fg.alpha_composite(scaled, ((MASTER - scaled.width) // 2, (MASTER - scaled.height) // 2))
    safe_fg.resize((432, 432), Image.LANCZOS).save(RES / "drawable-xxxhdpi/ic_launcher_foreground.png")

    # A single-colour glyph for Android 13+ themed icons.
    mono = draw_mono_h(MASTER)
    safe_mono = Image.new("RGBA", (MASTER, MASTER), (0, 0, 0, 0))
    mono_scaled = mono.resize((int(MASTER * 0.82), int(MASTER * 0.82)), Image.LANCZOS)
    safe_mono.alpha_composite(mono_scaled, ((MASTER - mono_scaled.width) // 2, (MASTER - mono_scaled.height) // 2))
    safe_mono.resize((432, 432), Image.LANCZOS).save(RES / "drawable-xxxhdpi/ic_launcher_monochrome.png")

    # In-app logo (no launcher mask; already rounded).
    logo = composite_icon(bg, fg).resize((512, 512), Image.LANCZOS)
    logo.save(RES / "drawable-nodpi/logo_hdr_studio.png")
    (ROOT / "docs").mkdir(exist_ok=True)
    logo.save(ROOT / "docs/icon.png")

    # Preview sheet for maintainers.
    preview = Image.new("RGB", (768, 384), "#F4F7FC")
    preview.paste(logo.resize((256, 256), Image.LANCZOS), (64, 64), logo.resize((256, 256), Image.LANCZOS))
    circle_small = circle.resize((192, 192), Image.LANCZOS)
    preview.paste(circle_small, (432, 96), circle_small)
    (ROOT / "docs").mkdir(exist_ok=True)
    preview.save(ROOT / "docs/icon-preview.png")
    print("icons written")


if __name__ == "__main__":
    main()
