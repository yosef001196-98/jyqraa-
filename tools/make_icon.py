"""Generates the JY Story launcher icon: the vector adaptive icon plus the legacy mipmaps.

One geometry, drawn twice: as path data for the adaptive foreground/background vectors
(API 26+), and as PNGs for the launchers that predate adaptive icons (API 24-25).

Coordinates are authored in the 1024x1024 space the design was drawn in, where the full
adaptive layer is 1024 and the 72dp safe zone is the central 682. Everything is scaled
from that one source, so the vector and the PNGs cannot drift apart.

Run from the repo root:  python3 tools/make_icon.py
"""

import math
import os

from PIL import Image, ImageDraw

S = 1024                       # the full 108dp adaptive layer, in design units
SAFE = int(S * 72 / 108)       # 72dp of 108dp is guaranteed visible under any mask
DP = S / 108.0                 # design units per dp

# The art is drawn filling the 72dp safe zone, then scaled down here so that after the launcher
# magnifies that zone to the whole tile (108/72) it lands at the size the approved preview showed:
# 61% of the tile. Without this the book runs to the very edge of a real launcher icon.
ART_FIT = 72.0 / 108.0

SKY_TOP = (74, 199, 252)
SKY_BOTTOM = (10, 132, 199)
SKY_DEEP = (2, 132, 199)
SUN = (255, 210, 31)
PAPER = (250, 252, 255)
PAPER_SHADE = (214, 232, 244)
LINE = (150, 176, 196)

RES = os.path.join("app", "src", "main", "res")
LEGACY = [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]


# ------------------------------------------------------------------ geometry
def shapes():
    """The foreground art, in draw order, in the 1024 space. No background here."""
    cx, cy = S / 2, S / 2 + 10
    half_w = SAFE * 0.455
    top = cy - SAFE * 0.275
    bottom = cy + SAFE * 0.255
    spine_w = SAFE * 0.035

    left = [
        (cx - spine_w, top + 34),
        (cx - half_w, top),
        (cx - half_w, bottom - 26),
        (cx - spine_w, bottom),
    ]
    right = [
        (cx + spine_w, top + 34),
        (cx + half_w, top),
        (cx + half_w, bottom - 26),
        (cx + spine_w, bottom),
    ]
    left_shade = [left[0], left[1], (cx - half_w, top + SAFE * 0.10), (cx - spine_w, top + SAFE * 0.16)]
    right_shade = [right[0], right[1], (cx + half_w, top + SAFE * 0.10), (cx + spine_w, top + SAFE * 0.16)]

    out = [
        ("poly", left, PAPER),
        ("poly", right, PAPER),
        ("poly", left_shade, PAPER_SHADE),
        ("poly", right_shade, PAPER_SHADE),
        # The spine reads as the fold between the two pages, in the app's deep blue.
        ("rrect", (cx - spine_w, top + 18, cx + spine_w, bottom - 8), spine_w, SKY_DEEP),
    ]
    # Text lines: the thing that makes it a book of stories and not a blank notebook.
    for i in range(3):
        y = top + SAFE * (0.14 + 0.09 * i)
        out.append(("rrect", (cx - half_w + 34, y, cx - spine_w - 30, y + 13), 6, LINE))
        out.append(("rrect", (cx + spine_w + 30, y, cx + half_w - 34, y + 13), 6, LINE))

    ribbon_x = cx + half_w * 0.44
    out.append((
        "poly",
        [
            (ribbon_x, top - 26),
            (ribbon_x + 58, top - 26),
            (ribbon_x + 58, bottom + 40),
            (ribbon_x + 29, bottom + 8),
            (ribbon_x, bottom + 40),
        ],
        SUN,
    ))
    return [fit(shape) for shape in out]


def fit(shape):
    """Shrinks a shape towards the centre of the layer by ART_FIT."""
    def f(v):
        return S / 2 + (v - S / 2) * ART_FIT

    if shape[0] == "poly":
        return ("poly", [(f(x), f(y)) for x, y in shape[1]], shape[2])
    x0, y0, x1, y1 = shape[1]
    return ("rrect", (f(x0), f(y0), f(x1), f(y1)), shape[2] * ART_FIT, shape[3])


# ------------------------------------------------------------------ vector output
def hex_color(c):
    return "#FF%02X%02X%02X" % c


def n(v):
    """Trim a coordinate to something readable in the XML."""
    return ("%.2f" % v).rstrip("0").rstrip(".")


def k(v):
    """Design units to the 108-unit vector viewport."""
    return v * 108.0 / S


def poly_path(points):
    parts = ["M%s,%s" % (n(k(points[0][0])), n(k(points[0][1])))]
    for x, y in points[1:]:
        parts.append("L%s,%s" % (n(k(x)), n(k(y))))
    parts.append("Z")
    return " ".join(parts)


def rrect_path(box, radius):
    x0, y0, x1, y1 = [k(v) for v in box]
    r = min(k(radius), (x1 - x0) / 2, (y1 - y0) / 2)
    return (
        "M%s,%s "
        "h%s a%s,%s 0 0 1 %s,%s "
        "v%s a%s,%s 0 0 1 %s,%s "
        "h%s a%s,%s 0 0 1 %s,%s "
        "v%s a%s,%s 0 0 1 %s,%s Z"
    ) % (
        n(x0), n(y0 + r),
        n(x1 - x0 - 2 * r), n(r), n(r), n(r), n(r),
        n(y1 - y0 - 2 * r), n(r), n(r), n(-r), n(r),
        n(-(x1 - x0 - 2 * r)), n(r), n(r), n(-r), n(-r),
        n(-(y1 - y0 - 2 * r)), n(r), n(r), n(r), n(-r),
    )


def foreground_xml():
    paths = []
    for shape in shapes():
        if shape[0] == "poly":
            data = poly_path(shape[1])
            color = shape[2]
        else:
            data = rrect_path(shape[1], shape[2])
            color = shape[3]
        paths.append('    <path\n        android:fillColor="%s"\n        android:pathData="%s" />' % (hex_color(color), data))
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<!-- Generated by tools/make_icon.py. Edit that, not this. -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp"\n'
        '    android:height="108dp"\n'
        '    android:viewportWidth="108"\n'
        '    android:viewportHeight="108">\n'
        + "\n".join(paths) + "\n"
        "</vector>\n"
    )


def background_xml():
    # The sky the book sits on, exactly as the approved render: lighter at the top.
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<!-- Generated by tools/make_icon.py. Edit that, not this. -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    xmlns:aapt="http://schemas.android.com/aapt"\n'
        '    android:width="108dp"\n'
        '    android:height="108dp"\n'
        '    android:viewportWidth="108"\n'
        '    android:viewportHeight="108">\n'
        '    <path android:pathData="M0,0h108v108h-108z">\n'
        '        <aapt:attr name="android:fillColor">\n'
        '            <gradient\n'
        '                android:type="linear"\n'
        '                android:startX="54" android:startY="0"\n'
        '                android:endX="54" android:endY="108"\n'
        '                android:startColor="%s"\n'
        '                android:endColor="%s" />\n'
        '        </aapt:attr>\n'
        '    </path>\n'
        '</vector>\n'
    ) % (hex_color(SKY_TOP), hex_color(SKY_BOTTOM))


# ------------------------------------------------------------------ raster output
def layer(size):
    """The full 108dp layer as a raster, for the legacy icons."""
    scale = size / S
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # Vertical gradient, drawn row by row then blurred a touch so it cannot band.
    grad = Image.new("RGB", (1, size))
    gd = ImageDraw.Draw(grad)
    for y in range(size):
        t = y / max(1, size - 1)
        gd.point((0, y), tuple(int(a + (b - a) * t) for a, b in zip(SKY_TOP, SKY_BOTTOM)))
    img.paste(grad.resize((size, size), Image.BILINEAR).convert("RGBA"), (0, 0))

    def sc(pts):
        return [(x * scale, y * scale) for x, y in pts]

    for shape in shapes():
        if shape[0] == "poly":
            d.polygon(sc(shape[1]), fill=shape[2])
        else:
            box = [v * scale for v in shape[1]]
            d.rounded_rectangle(box, radius=max(1, shape[2] * scale), fill=shape[3])
    return img


def mask(size, shape):
    m = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(m)
    if shape == "circle":
        d.ellipse((0, 0, size - 1, size - 1), fill=255)
        return m
    # Squircle, the shape a Pixel launcher draws.
    n_exp, steps, r = 4.0, 720, size / 2
    pts = []
    for i in range(steps):
        a = 2 * math.pi * i / steps
        ca, sa = math.cos(a), math.sin(a)
        pts.append((
            r + r * math.copysign(abs(ca) ** (2 / n_exp), ca),
            r + r * math.copysign(abs(sa) ** (2 / n_exp), sa),
        ))
    d.polygon(pts, fill=255)
    return m


def legacy_png(size, shape):
    """A legacy icon: the 72dp safe zone fills the tile, clipped to the launcher shape, so the art
    is the same size as it is on a launcher that supports adaptive icons."""
    big = int(size * 1.5)
    art = layer(big)
    off = (big - size) // 2
    art = art.crop((off, off, off + size, off + size))
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(art, (0, 0), mask(size, shape))
    return out


def main():
    with open(os.path.join(RES, "drawable", "ic_launcher_foreground.xml"), "w") as f:
        f.write(foreground_xml())
    with open(os.path.join(RES, "drawable", "ic_launcher_background.xml"), "w") as f:
        f.write(background_xml())
    for dens, size in LEGACY:
        folder = os.path.join(RES, "mipmap-" + dens)
        legacy_png(size, "squircle").save(os.path.join(folder, "ic_launcher.png"))
        legacy_png(size, "circle").save(os.path.join(folder, "ic_launcher_round.png"))
        print("wrote", folder, size)
    print("wrote drawable/ic_launcher_foreground.xml and ic_launcher_background.xml")


if __name__ == "__main__":
    main()
