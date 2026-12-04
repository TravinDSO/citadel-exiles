"""Generate the campaign effect sprites for the wormhole arrival and the alarm lights.

    mod/graphics/fx/tdso_rift.png     the rift (from Codex art: art/codex/fx/tdso_rift_raw.png)
    mod/graphics/fx/tdso_glow.png     soft round glow (fire, sparks, alarm lights)
    mod/graphics/fx/tdso_smoke.png    soft lumpy smoke puff
    mod/graphics/fx/tdso_debris0..2   small hull fragments

All are white or grey with an alpha channel, so the game can tint them. The rift art is painted
on black for additive blending; here black becomes transparent.

Run:  python -I tools/build_fx.py      (from the repository root)
"""
import math
import os
import random

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "mod", "graphics", "fx")
RIFT_RAW = os.path.join(ROOT, "art", "codex", "fx", "tdso_rift_raw.png")


def rift():
    """Black-background art -> straight alpha: alpha = brightest channel, color un-premultiplied."""
    src = Image.open(RIFT_RAW).convert("RGB").resize((512, 512), Image.LANCZOS)
    out = Image.new("RGBA", src.size)
    px, po = src.load(), out.load()
    for y in range(src.height):
        for x in range(src.width):
            r, g, b = px[x, y]
            a = max(r, g, b)
            if a < 6:
                po[x, y] = (0, 0, 0, 0)
                continue
            k = 255.0 / a
            po[x, y] = (min(255, int(r * k)), min(255, int(g * k)), min(255, int(b * k)), a)
    return out


def glow(size=64):
    img = Image.new("RGBA", (size, size))
    p = img.load()
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            d = math.hypot(x - c, y - c) / c
            a = max(0.0, 1.0 - d) ** 2.2
            p[x, y] = (255, 255, 255, int(255 * a))
    return img


def smoke(size=128, seed=3):
    rng = random.Random(seed)
    mask = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(mask)
    for _ in range(14):
        r = rng.uniform(size * 0.12, size * 0.24)
        a = rng.uniform(0, math.tau)
        dist = rng.uniform(0, size * 0.18)
        cx, cy = size / 2 + math.cos(a) * dist, size / 2 + math.sin(a) * dist
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=rng.randint(120, 200))
    mask = mask.filter(ImageFilter.GaussianBlur(size * 0.07))
    img = Image.new("RGBA", (size, size), (255, 255, 255, 0))
    img.putalpha(mask)
    return img


def debris(seed, size=32):
    rng = random.Random(seed)
    s = 4
    img = Image.new("RGBA", (size * s, size * s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size * s / 2
    n = rng.randint(5, 7)
    pts = []
    for i in range(n):
        a = math.tau * i / n + rng.uniform(-0.3, 0.3)
        r = rng.uniform(0.45, 0.95) * c * 0.9
        pts.append((c + math.cos(a) * r, c + math.sin(a) * r * rng.uniform(0.5, 1.0)))
    d.polygon(pts, fill=(150, 150, 150, 255), outline=(70, 70, 70, 255))
    d.line([pts[0], pts[n // 2]], fill=(100, 100, 100, 255), width=s)       # a panel seam
    return img.resize((size, size), Image.LANCZOS)


def main():
    os.makedirs(OUT, exist_ok=True)
    rift().save(os.path.join(OUT, "tdso_rift.png"))
    glow().save(os.path.join(OUT, "tdso_glow.png"))
    smoke().save(os.path.join(OUT, "tdso_smoke.png"))
    for i in range(3):
        debris(11 + i).save(os.path.join(OUT, f"tdso_debris{i}.png"))
    print("fx sprites written to", OUT)


if __name__ == "__main__":
    main()
