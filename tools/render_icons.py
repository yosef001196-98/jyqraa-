"""Renders three adaptive-icon candidates for JY Story on the launcher mask.

Everything is drawn at 4x and downsampled, so edges stay crisp at 48dp.
The art stays inside the central safe zone of the adaptive layer (72 of 108), which is
what the launcher keeps no matter whether it masks with a circle, a squircle or a
rounded square.
"""

from PIL import Image, ImageDraw, ImageFilter
import math
import os

S = 1024                      # working canvas (the full 108dp adaptive layer)
MASK_N = 4.0                  # superellipse exponent: Pixel-like squircle
SAFE = int(S * 72 / 108)      # 72dp of 108dp is guaranteed visible
SAFE_OFF = (S - SAFE) // 2

SKY = (56, 189, 248)
SKY_DEEP = (2, 132, 199)
SUN = (255, 210, 31)
INK = (17, 17, 17)
PAPER = (250, 252, 255)
PAPER_SHADE = (214, 232, 244)


def vertical_gradient(size, top, bottom):
    w, h = size
    img = Image.new("RGB", (1, h))
    d = ImageDraw.Draw(img)
    for y in range(h):
        t = y / max(1, h - 1)
        d.point((0, y), (
            int(top[0] + (bottom[0] - top[0]) * t),
            int(top[1] + (bottom[1] - top[1]) * t),
            int(top[2] + (bottom[2] - top[2]) * t),
        ))
    return img.resize((w, h), Image.BILINEAR)


def squircle_mask(size, n=MASK_N, inset=0):
    mask = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(mask)
    cx = cy = size / 2
    r = size / 2 - inset
    pts = []
    steps = 720
    for i in range(steps):
        a = 2 * math.pi * i / steps
        ca, sa = math.cos(a), math.sin(a)
        x = cx + r * math.copysign(abs(ca) ** (2 / n), ca)
        y = cy + r * math.copysign(abs(sa) ** (2 / n), sa)
        pts.append((x, y))
    d.polygon(pts, fill=255)
    return mask


def soft_shadow(shape_mask, offset=(0, 18), blur=26, opacity=110):
    shadow = Image.new("L", shape_mask.size, 0)
    shadow.paste(shape_mask, offset)
    shadow = shadow.filter(ImageFilter.GaussianBlur(blur))
    shadow = shadow.point(lambda v: int(v * opacity / 255))
    return shadow


def backdrop(size):
    """A dark home screen so the icon is judged the way he will see it."""
    img = vertical_gradient((size, size), (32, 34, 40), (14, 15, 18)).convert("RGBA")
    glow = Image.new("L", (size, size), 0)
    ImageDraw.Draw(glow).ellipse(
        (-size * 0.2, -size * 0.35, size * 1.2, size * 0.75), fill=70
    )
    glow = glow.filter(ImageFilter.GaussianBlur(size * 0.12))
    img = Image.composite(Image.new("RGBA", (size, size), (60, 66, 80, 255)), img, glow)
    return img


# ---------------------------------------------------------------- candidate A
def candidate_a():
    """Open book, white pages, a yellow ribbon hanging out of it."""
    layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    layer.paste(vertical_gradient((S, S), (74, 199, 252), (10, 132, 199)), (0, 0))

    art = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(art)

    cx, cy = S / 2, S / 2 + 10
    half_w = SAFE * 0.455
    top = cy - SAFE * 0.275
    bottom = cy + SAFE * 0.255
    spine_w = SAFE * 0.035

    # Pages: two curved quadrilaterals meeting at the spine.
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
    shadow_mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(shadow_mask).polygon(left, fill=255)
    ImageDraw.Draw(shadow_mask).polygon(right, fill=255)
    art.paste(Image.new("RGBA", (S, S), (0, 0, 0, 120)), (0, 0), soft_shadow(shadow_mask, (0, 22), 30, 110))

    d.polygon(left, fill=PAPER)
    d.polygon(right, fill=PAPER)
    # Page shading where the pages fall away from the spine.
    d.polygon([left[0], left[1], (cx - half_w, top + SAFE * 0.10), (cx - spine_w, top + SAFE * 0.16)], fill=PAPER_SHADE)
    d.polygon([right[0], right[1], (cx + half_w, top + SAFE * 0.10), (cx + spine_w, top + SAFE * 0.16)], fill=PAPER_SHADE)
    # Spine
    d.rounded_rectangle(
        [cx - spine_w, top + 18, cx + spine_w, bottom - 8],
        radius=spine_w, fill=SKY_DEEP,
    )
    # Text lines on both pages, so it reads as a book of stories even at 48dp.
    line_col = (150, 176, 196)
    for i in range(3):
        y = top + SAFE * (0.14 + 0.09 * i)
        d.rounded_rectangle([cx - half_w + 34, y, cx - spine_w - 30, y + 13], radius=6, fill=line_col)
        d.rounded_rectangle([cx + spine_w + 30, y, cx + half_w - 34, y + 13], radius=6, fill=line_col)
    # Ribbon
    ribbon_x = cx + half_w * 0.44
    d.polygon(
        [(ribbon_x, top - 26), (ribbon_x + 58, top - 26), (ribbon_x + 58, bottom + 40),
         (ribbon_x + 29, bottom + 8), (ribbon_x, bottom + 40)],
        fill=SUN,
    )

    layer = Image.alpha_composite(layer, art)
    return layer


# ---------------------------------------------------------------- candidate B
def candidate_b():
    """A closed book standing upright with a bookmark hanging out, plus sound arcs."""
    layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    layer.paste(vertical_gradient((S, S), (12, 74, 120), (5, 30, 54)), (0, 0))

    art = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(art)

    cx, cy = S / 2 - SAFE * 0.06, S / 2 + SAFE * 0.02
    w = SAFE * 0.50
    h = SAFE * 0.64
    radius = 26

    cover = [cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2]
    page_edge = [cover[2] - 4, cover[1] + 14, cover[2] + SAFE * 0.075, cover[3] - 14]

    shadow_mask = Image.new("L", (S, S), 0)
    sm = ImageDraw.Draw(shadow_mask)
    sm.rounded_rectangle(cover, radius=radius, fill=255)
    sm.rounded_rectangle(page_edge, radius=10, fill=255)
    art.paste(Image.new("RGBA", (S, S), (0, 0, 0, 130)), (0, 0), soft_shadow(shadow_mask, (0, 26), 32, 140))

    # Page block first, then the cover over its left part: that is what gives a book thickness.
    d.rounded_rectangle(page_edge, radius=12, fill=PAPER)
    d.rounded_rectangle(
        [page_edge[0] + 10, page_edge[1] + 12, page_edge[2] - 6, page_edge[3] - 12], radius=8, fill=(224, 236, 245)
    )
    d.rounded_rectangle(cover, radius=radius, fill=SUN)
    # Spine
    d.rounded_rectangle([cover[0], cover[1], cover[0] + SAFE * 0.085, cover[3]], radius=radius, fill=(228, 172, 8))
    d.rectangle([cover[0] + SAFE * 0.06, cover[1] + 3, cover[0] + SAFE * 0.10, cover[3] - 3], fill=(228, 172, 8))
    # Bookmark hanging out of the bottom edge
    bx = cover[0] + w * 0.42
    d.polygon(
        [(bx, cover[3] - 12), (bx + SAFE * 0.085, cover[3] - 12),
         (bx + SAFE * 0.085, cover[3] + SAFE * 0.13),
         (bx + SAFE * 0.0425, cover[3] + SAFE * 0.09),
         (bx, cover[3] + SAFE * 0.13)],
        fill=SKY,
    )
    # Sound arcs from the top right
    ox, oy = page_edge[2] - SAFE * 0.01, cover[1] + SAFE * 0.05
    for i, r in enumerate((SAFE * 0.14, SAFE * 0.235, SAFE * 0.33)):
        box = [ox - r, oy - r, ox + r, oy + r]
        d.arc(box, start=-50, end=50, fill=PAPER if i == 0 else (150, 205, 235), width=21 - i * 4)

    layer = Image.alpha_composite(layer, art)
    return layer


# ---------------------------------------------------------------- candidate C
def candidate_c():
    """A single page with a folded corner and a ribbon: reads as a story page."""
    layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    layer.paste(vertical_gradient((S, S), (34, 36, 42), (12, 13, 16)), (0, 0))

    art = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(art)

    cx, cy = S / 2, S / 2 + 6
    w = SAFE * 0.60
    h = SAFE * 0.74
    left, top = cx - w / 2, cy - h / 2
    right, bottom = cx + w / 2, cy + h / 2
    fold = SAFE * 0.235

    page_mask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(page_mask).rounded_rectangle([left, top, right, bottom], radius=40, fill=255)
    art.paste(Image.new("RGBA", (S, S), (0, 0, 0, 140)), (0, 0), soft_shadow(page_mask, (0, 26), 34, 170))

    # Page with the top-right corner cut away
    page = [
        (left + 40, top), (right - fold, top), (right, top + fold),
        (right, bottom - 40), (right - 40, bottom), (left + 40, bottom), (left, bottom - 40), (left, top + 40),
    ]
    d.polygon(page, fill=PAPER)
    # Folded corner
    d.polygon([(right - fold, top), (right - fold, top + fold), (right, top + fold)], fill=(206, 224, 236))
    d.polygon([(right - fold, top), (right - fold, top + fold * 0.86), (right - fold * 0.86, top + fold)],
              fill=(178, 202, 220))

    # Story lines
    for i in range(4):
        y = top + SAFE * (0.34 + 0.082 * i)
        wl = 0.62 if i == 3 else 0.80
        d.rounded_rectangle([left + 44, y, left + 44 + (w - 96) * wl, y + 15], radius=7, fill=(140, 168, 190))

    # Ribbon marker coming out of the top
    rx = left + w * 0.24
    d.polygon(
        [(rx, top - 92), (rx + 58, top - 92), (rx + 58, top + 120), (rx + 29, top + 86), (rx, top + 120)],
        fill=SUN,
    )
    # Three audio bars at the foot of the page: reading plus sound, no letters.
    bar_x = right - 132
    for i, hh in enumerate((30, 52, 38)):
        d.rounded_rectangle(
            [bar_x + i * 30, bottom - 64 - hh, bar_x + i * 30 + 18, bottom - 64],
            radius=9, fill=SKY,
        )

    layer = Image.alpha_composite(layer, art)
    return layer


def present(layer, path):
    mask = squircle_mask(S)
    shadow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    shadow.paste(Image.new("RGBA", (S, S), (0, 0, 0, 170)), (0, 0), mask.filter(ImageFilter.GaussianBlur(30)))
    out = backdrop(S)
    out = Image.alpha_composite(out, shadow)
    out = Image.alpha_composite(out, Image.composite(layer, Image.new("RGBA", (S, S), (0, 0, 0, 0)), mask))
    out.convert("RGB").resize((512, 512), Image.LANCZOS).save(path, quality=95)
    return out


def main():
    os.makedirs("/downloads/jyq-icons", exist_ok=True)
    items = [
        ("icon_a_open_book.png", candidate_a()),
        ("icon_b_audiobook.png", candidate_b()),
        ("icon_c_story_page.png", candidate_c()),
    ]
    for name, layer in items:
        full = present(layer, os.path.join("/downloads/jyq-icons", name))
        # Legibility check at the size the launcher actually draws: 48dp.
        small = full.resize((48, 48), Image.LANCZOS).resize((192, 192), Image.NEAREST)
        small.save(os.path.join("/downloads/jyq-icons", "check48_" + name))
        print("wrote", name)


if __name__ == "__main__":
    main()
