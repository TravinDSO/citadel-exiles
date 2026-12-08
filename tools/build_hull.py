"""Generate the Citadel hull designs: hull files, placeholder sprites and data rows.

The Citadel comes in several designs (looks). All designs share one stat block and
one list of slot IDs, so one loadout fits every design. Only the shape, the slot
positions, the launch points and the engines change.

One source of truth for geometry: slot positions, bounds and the sprite of each
design are all drawn from the tables below, so they cannot drift apart.

Ship coordinates (Starsector convention): x = forward (toward the nose),
y = left. Sprites are drawn nose-up. Every design is 1200 px long.

Outputs, per design:
    mod/data/hulls/<hull>.ship
    mod/graphics/ships/<hull>/<hull>.png
For every design except the base one, also (copied from the base hull):
    a row in mod/data/hulls/ship_data.csv
    a row in mod/data/strings/descriptions.csv
    mod/data/variants/<hull>_Standard.variant
Plus the mission icon, drawn from the base design.

Run:  python -I tools/build_hull.py      (from the repository root)
"""
import csv
import io
import json
import math
import os
import random

from PIL import Image, ImageChops, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MOD = os.path.join(ROOT, "mod")
TEX_DIR = os.path.join(ROOT, "art", "codex")   # painted textures, one per design (optional)

BASE_HULL = "tdso_citadel"   # owns the stat row, the description and the variant template
H = 1200                     # sprite length, every design
CY = H // 2
SS = 3                       # supersample, then downscale for clean edges

TURRET_R = {"LARGE": 26, "MEDIUM": 16, "SMALL": 10}

# --- colors ---------------------------------------------------------------------
HULL_DARK = (70, 74, 80, 255)
HULL = (112, 117, 124, 255)
HULL_LT = (150, 155, 160, 255)
PLATE = (92, 96, 102, 255)
DECK = (52, 54, 58, 255)
DOOR = (30, 30, 34, 255)
STRIPE = (200, 180, 60, 255)
ROCK = (118, 108, 98, 255)
ROCK_DARK = (86, 78, 70, 255)
ROCK_LT = (146, 136, 124, 255)


# --- geometry helpers -----------------------------------------------------------
def mirrored(prefix, typ, size, mount, pts, arc):
    out, n = [], 0
    for x, y, ang in pts:
        out.append((f"{prefix} {n:02d}", typ, size, mount, x, y, ang, arc)); n += 1
        if y != 0:
            out.append((f"{prefix} {n:02d}", typ, size, mount, x, -y, -ang, arc)); n += 1
    return out


def build_slots(nk, lg, fk, pd, lm, mm):
    """The shared slot list. Counts are fixed so every design has the same IDs:
    nk 1, fk 10, pd 3, lm 2, mm 5 points (each mirrored), lg 6 explicit."""
    assert (len(nk), len(lg), len(fk), len(pd), len(lm), len(mm)) == (1, 6, 10, 3, 2, 5)
    assert all(y != 0 for pts in (nk, fk, pd, lm, mm) for _, y, _ in pts)
    s = []
    s += mirrored("NK", "MISSILE", "LARGE", "HARDPOINT", nk, 10)
    s += [(f"LG {i:02d}", "BALLISTIC", "LARGE", "TURRET", x, y, a, arc)
          for i, (x, y, a, arc) in enumerate(lg)]
    # Keep the flak order: existing variants use FK 00-11 first.
    s += mirrored("FK", "BALLISTIC", "MEDIUM", "TURRET", fk, 180)
    s += mirrored("PD", "BALLISTIC", "SMALL", "TURRET", pd, 180)
    s += mirrored("LM", "MISSILE", "LARGE", "TURRET", lm, 270)
    s += mirrored("MM", "MISSILE", "MEDIUM", "TURRET", mm, 180)
    return s


def full(half):
    """Mirror a half outline (nose -> stern on the left side) into a closed loop."""
    right = [(x, -y) for x, y in reversed(half) if y != 0]
    return list(half) + right


def arc_pts(cx, cy, r, a0, a1, step=8):
    """Points on a circle (ship coords), angle 0 = forward, 90 = left, a0 -> a1."""
    n = max(2, int(abs(a1 - a0) / step) + 1)
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / (n - 1))),
             cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / (n - 1)))) for i in range(n)]


def system_slots(outline, n=16, inset=40):
    """Hidden SYSTEM slots for the right-click Canister Flak, which fires from every SYSTEM slot.
    Spaced evenly along the hull edge (starting at the nose), pulled inset px toward the centre,
    each facing straight out from its stretch of hull."""
    edges = [(outline[i], outline[(i + 1) % len(outline)]) for i in range(len(outline))]
    lens = [math.hypot(q[0] - p[0], q[1] - p[1]) for p, q in edges]
    total, out = sum(lens), []
    for i in range(n):
        d, k = total * i / n, 0
        while d > lens[k]:
            d -= lens[k]; k += 1
        (x1, y1), (x2, y2) = edges[k]
        ex, ey = (x2 - x1) / lens[k], (y2 - y1) / lens[k]
        x, y = x1 + ex * d, y1 + ey * d
        r = math.hypot(x, y)
        x, y = x - x / r * inset, y - y / r * inset
        ang = round(math.degrees(math.atan2(-ex, ey)), 1)   # outward normal (outline runs counter-clockwise)
        if abs(y) < 1:                                       # on the centreline: dead ahead or astern
            ang = 0.0 if x > 0 else 180.0
        assert inside((x, y), outline)
        out.append({"angle": ang, "arc": 30, "id": f"SYS {i:02d}",
                    "locations": [round(x, 1), round(y, 1)],
                    "mount": "HIDDEN", "size": "SMALL", "type": "SYSTEM"})
    return out


def footprint(slot):
    """Rough radius a slot's art takes up (hardpoints are 20 px wide boxes)."""
    return 10 if slot[3] == "HARDPOINT" else TURRET_R[slot[2]]


def inside(pt, poly):
    x, y = pt
    hit = False
    for i in range(len(poly)):
        x1, y1 = poly[i]
        x2, y2 = poly[(i + 1) % len(poly)]
        if (y1 > y) != (y2 > y) and x < x1 + (y - y1) * (x2 - x1) / (y2 - y1):
            hit = not hit
    return hit


# --- drawing --------------------------------------------------------------------
class Canvas:
    """A supersampled RGBA layer that takes ship coordinates."""

    def __init__(self, w):
        self.w, self.cx = w, w // 2
        self.img = Image.new("RGBA", (w * SS, H * SS), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.img)

    def px(self, x, y):
        return ((self.cx - y) * SS, (H - (CY + x)) * SS)

    def poly(self, pts, fill, outline=None, width=1):
        p = [self.px(*q) for q in pts]
        self.d.polygon(p, fill=fill)
        if outline:
            self.d.line(p + [p[0]], fill=outline, width=width * SS, joint="curve")

    def line(self, pts, fill, width=1):
        self.d.line([self.px(*q) for q in pts], fill=fill, width=max(1, int(width * SS)))

    def circle(self, x, y, r, fill=None, outline=None, width=1):
        cx, cy = self.px(x, y)
        self.d.ellipse([cx - r * SS, cy - r * SS, cx + r * SS, cy + r * SS],
                       fill=fill, outline=outline, width=width * SS)

    def rect(self, x0, x1, y0, y1, fill, outline=None):
        self.poly([(x1, y0), (x1, y1), (x0, y1), (x0, y0)], fill, outline)

    def overlay(self, layer, clip_to_self=True):
        """Paint another layer on top, clipped to what is already drawn here."""
        top = layer.img
        if clip_to_self:
            top = top.copy()
            top.putalpha(ImageChops.multiply(top.getchannel("A"), self.img.getchannel("A")))
        self.img = Image.alpha_composite(self.img, top)
        self.d = ImageDraw.Draw(self.img)

    def final(self):
        return self.img.resize((self.w, H), Image.LANCZOS)


def draw_fittings(c, design):
    """Turret rings, hardpoints, hangar doors and engine bells: the same on every design.
    These are the only mounts on a sprite: painted textures are made without any."""
    if design.mount_plates:                  # bolted plates under the turrets, cut to the hull
        plates = Canvas(design.w)
        for sid, typ, size, mount, x, y, ang, arc in design.slots:
            if mount != "TURRET":
                continue
            p = TURRET_R[size] + 10
            plates.rect(x - p, x + p, y - p, y + p, fill=(96, 92, 86, 255), outline=(40, 38, 36, 255))
            for bx in (x - p + 4, x + p - 4):
                for by in (y - p + 4, y + p - 4):
                    plates.circle(bx, by, 1.6, fill=(150, 144, 132, 255))
        c.overlay(plates)
    for sid, typ, size, mount, x, y, ang, arc in design.slots:
        r = TURRET_R[size]
        if mount == "TURRET":
            # a worn metal collar wide enough to cover small offsets in painted textures
            c.circle(x, y, r + 4, fill=(84, 80, 74, 255), outline=(36, 34, 32, 255))
            c.circle(x, y, r, fill=(44, 44, 46, 255), outline=(30, 30, 32, 255))
            c.circle(x, y, r * 0.45, fill=(58, 60, 66, 255))
        else:
            c.rect(x - 10, x + 30, y - 10, y + 10, fill=(40, 42, 46, 255))
    for sid, locs, ang in design.bays:
        a = math.radians(ang)
        for x, y in locs:
            # a door 32 wide across the launch direction, 10 deep
            ux, uy = math.cos(a), math.sin(a)
            vx, vy = -uy, ux
            pts = [(x + vx * 16 + ux * 2, y + vy * 16 + uy * 2), (x - vx * 16 + ux * 2, y - vy * 16 + uy * 2),
                   (x - vx * 16 - ux * 8, y - vy * 16 - uy * 8), (x + vx * 16 - ux * 8, y + vy * 16 - uy * 8)]
            c.poly(pts, fill=DOOR)
    for x, y, w, ln in design.engines:
        c.poly([(x + 22, y - w / 2), (x + 22, y + w / 2), (x, y + w / 2 + 4), (x, y - w / 2 - 4)],
               fill=(50, 50, 54, 255))
        c.poly([(x + 6, y - w / 2 + 6), (x + 6, y + w / 2 - 6), (x, y + w / 2 - 4), (x, y - w / 2 + 4)],
               fill=(150, 110, 70, 255))


def plating(c, design, xs, half, color=HULL_DARK, width=1):
    """Cross-hull armor seams, clipped to the hull."""
    layer = Canvas(design.w)
    for x in xs:
        layer.line([(x, half), (x, -half)], fill=color, width=width)
    c.overlay(layer)


# --- the designs ----------------------------------------------------------------
class Design:
    def __init__(self, key, hull_id, label, w, outline, slots, bays, engines, paint, blurb,
                 mount_plates=False):
        self.key, self.hull_id, self.label, self.w = key, hull_id, label, w
        self.outline, self.slots, self.bays, self.engines = outline, slots, bays, engines
        self.paint, self.blurb = paint, blurb
        self.mount_plates = mount_plates   # bolt a square plate under each turret (bare rock)

    def check(self):
        bad = [s[0] for s in self.slots if not inside((s[4], s[5]), self.outline)]
        bad += [f"{sid}@{p}" for sid, locs, _ in self.bays for p in locs if not inside(p, self.outline)]
        assert not bad, f"{self.key}: outside the hull: {bad}"
        for x, y in self.outline:
            px = self.w // 2 - y
            assert 0 <= px <= self.w and -CY <= x <= CY, f"{self.key}: outline point {(x, y)} off the sprite"
        warn = []
        for i, a in enumerate(self.slots):
            for b in self.slots[i + 1:]:
                gap = math.hypot(a[4] - b[4], a[5] - b[5]) - footprint(a) - footprint(b)
                if gap < 0:
                    warn.append(f"{a[0]}/{b[0]} ({gap:.0f})")
        if warn:
            print(f"  {self.key}: turrets overlap: {', '.join(warn)}")

    def ship_json(self):
        slots = [{"angle": ang, "arc": arc, "id": sid, "locations": [x, y],
                  "mount": mount, "size": size, "type": typ}
                 for sid, typ, size, mount, x, y, ang, arc in self.slots]
        for sid, locs, ang in self.bays:
            slots.append({"angle": ang, "arc": 5, "id": sid,
                          "locations": [round(c, 1) for p in locs for c in p],
                          "mount": "HIDDEN", "size": "LARGE", "type": "LAUNCH_BAY"})
        slots += system_slots(self.outline)
        ids = [s["id"] for s in slots]
        assert len(ids) == len(set(ids)), "duplicate slot id"
        reach = max(math.hypot(x, y) for x, y in self.outline)
        return {
            "bounds": [round(c, 1) for p in self.outline for c in p],
            "builtInMods": ["reinforcedhull", "armoredweapons", "distributed_fire_control",
                            "missleracks", "tdso_damage_control", "tdso_magazine_resupply",
                            "tdso_wormhole_damage", "tdso_citadel_command"],
            "builtInWeapons": {},
            "center": [self.w // 2, CY],
            "collisionRadius": int(math.ceil(reach + 10)),
            "coversColor": "",
            "engineSlots": [{"angle": 180, "contrailSize": int(w * 3), "length": ln,
                             "location": [x, y], "style": "LOW_TECH", "width": w}
                            for x, y, w, ln in self.engines],
            "height": H,
            "hullId": self.hull_id,
            "hullName": "Citadel",
            "hullSize": "CAPITAL_SHIP",
            "shieldCenter": [0, 0],
            "shieldRadius": int(reach),
            "spriteName": f"graphics/ships/{self.hull_id}/{self.hull_id}.png",
            "style": "LOW_TECH",
            "viewOffset": 0,
            "weaponSlots": slots,
            "width": self.w,
        }

    def sprite(self):
        c = Canvas(self.w)
        if not apply_texture(c, self):
            self.paint(c, self)          # no painted texture yet: flat placeholder art
        draw_fittings(c, self)
        return c.final()


def apply_texture(c, d):
    """Paint art/codex/<hull>_raw.png onto the hull, if it exists.

    The texture is a painted version of this design's placeholder sprite (made with Codex
    image generation, black background). Its non-black area is stretched over the hull's
    bounding box, then cut to the exact outline, so bounds and slots stay where this file
    puts them. Turrets, doors and engines are drawn on top afterwards.
    """
    path = os.path.join(TEX_DIR, f"{d.hull_id}_raw.png")
    if not os.path.exists(path):
        return False
    raw = Image.open(path).convert("RGB")
    box = raw.convert("L").point(lambda v: 255 if v > 24 else 0).getbbox()
    raw = raw.crop(box)
    # The background: near-black pixels joined to the image border. Dark areas inside the
    # ship (hangar floors, trenches) are not joined to the border, so they stay.
    bg = raw.convert("L").point(lambda v: 255 if v > 12 else 0)
    for corner in ((0, 0), (bg.width - 1, 0), (0, bg.height - 1), (bg.width - 1, bg.height - 1)):
        if bg.getpixel(corner) == 0:
            ImageDraw.floodfill(bg, corner, 128)
    keep = bg.point(lambda v: 0 if v == 128 else 255)
    # Where the painting is narrower than the outline, the placeholder art shows instead.
    d.paint(c, d)
    xs = [p[0] for p in d.outline]
    ys = [p[1] for p in d.outline]
    left, top = c.px(max(xs), max(ys))
    right, bottom = c.px(min(xs), min(ys))
    size = (int(round(right - left)), int(round(bottom - top)))
    at = (int(round(left)), int(round(top)))
    layer = Image.new("RGBA", c.img.size, (0, 0, 0, 0))
    layer.paste(raw.resize(size, Image.LANCZOS), at)
    painted = Image.new("L", c.img.size, 0)
    painted.paste(keep.resize(size, Image.LANCZOS), at)
    mask = Image.new("L", c.img.size, 0)
    ImageDraw.Draw(mask).polygon([c.px(*p) for p in d.outline], fill=255)
    layer.putalpha(ImageChops.multiply(mask, painted))
    c.img = Image.alpha_composite(c.img, layer)
    c.d = ImageDraw.Draw(c.img)
    p = [c.px(*q) for q in d.outline]
    c.d.line(p + [p[0]], fill=(38, 36, 34, 255), width=2 * SS, joint="curve")
    return True


# Keep: a thick spine run through a broad hangar ring. Uses the original hull ID,
# so saves made before the designs existed load as a Keep.
KEEP_RX, KEEP_RO, KEEP_RI = -20, 270, 190
KEEP_SPINE = [(600, 0), (540, 60), (420, 95), (-480, 110), (-600, 100)]


def _keep_outline():
    x_front = KEEP_RX + math.sqrt(KEEP_RO ** 2 - 95 ** 2)
    x_back = KEEP_RX - math.sqrt(KEEP_RO ** 2 - 110 ** 2)
    t0 = math.degrees(math.atan2(95, x_front - KEEP_RX))
    t1 = math.degrees(math.atan2(110, x_back - KEEP_RX))
    half = [(600, 0), (540, 60), (420, 95)] + arc_pts(KEEP_RX, 0, KEEP_RO, t0, t1, 10) + \
           [(-480, 110), (-600, 100)]
    return full(half)


def _ring(r, deg):
    return (KEEP_RX + r * math.cos(math.radians(deg)), r * math.sin(math.radians(deg)), deg)


def paint_keep(c, d):
    c.circle(KEEP_RX, 0, KEEP_RO, fill=PLATE, outline=HULL_DARK)
    c.circle(KEEP_RX, 0, KEEP_RI, fill=DECK, outline=HULL_DARK, width=2)
    for deg in range(30, 360, 60):           # spokes
        (x0, y0, _), (x1, y1, _) = _ring(60, deg), _ring(KEEP_RI, deg)
        c.line([(x0, y0), (x1, y1)], fill=PLATE, width=26)
    seams = Canvas(d.w)                      # ring segment seams
    for deg in range(0, 360, 15):
        (x0, y0, _), (x1, y1, _) = _ring(KEEP_RI, deg), _ring(KEEP_RO, deg)
        seams.line([(x0, y0), (x1, y1)], fill=HULL_DARK, width=1)
    c.overlay(seams)
    c.poly(full(KEEP_SPINE), fill=HULL, outline=HULL_DARK)
    c.poly(full([(570, 0), (520, 26), (-570, 34)]), fill=HULL_LT)
    plating(c, d, range(480, -600, -60), 96)


KEEP = Design(
    "keep", BASE_HULL, "Keep", 560, _keep_outline(),
    build_slots(
        nk=[(560, 28, 0)],
        lg=[(440, 0, 0, 270), (130, 0, 0, 300), (-170, 0, 180, 300), (-380, 0, 180, 270),
            (-470, 75, 135, 200), (-470, -75, -135, 200)],
        fk=[_ring(245, a) for a in (28, 48, 68, 88, 108, 128, 148)] +
           [(470, 70, 40), (-420, 100, 110), (-560, 85, 150)],
        pd=[(390, 82, 30), (-510, 98, 150), (-590, 30, 180)],
        lm=[(200, 60, 90), (-240, 60, 90)],
        mm=[_ring(215, a) for a in (40, 80, 120)] + [(-330, 95, 110), (-530, 70, 140)],
    ),
    bays=[("BAY 00", [_ring(266, a)[:2] for a in (38, 58, 78, 98, 118, 138)], 90),
          ("BAY 01", [(x, -y) for x, y, _ in (_ring(266, a) for a in (38, 58, 78, 98, 118, 138))], -90)],
    engines=[(-600, y, 44, 150) for y in (-72, -24, 24, 72)],
    paint=paint_keep,
    blurb="Keep pattern: a thick armored spine run through a broad hangar ring.",
)


# Spearhead: a wide wedge. The air group launches from bays across the stern.
SPEAR_HALF = [(600, 0), (560, 25), (-490, 250), (-600, 250)]


def paint_spear(c, d):
    c.poly(full(SPEAR_HALF), fill=HULL, outline=HULL_DARK)
    detail = Canvas(d.w)
    for sign in (1, -1):                     # darker armor strakes along both edges
        detail.poly([(560, 25 * sign), (-480, 250 * sign), (-480, 205 * sign), (540, 18 * sign)],
                    fill=PLATE)
    detail.poly([(-520, 95), (-520, -95), (-600, -95), (-600, 95)], fill=PLATE)  # engine block
    for sign in (1, -1):                     # stern hangar deck
        detail.poly([(-505, 100 * sign), (-505, 250 * sign), (-600, 250 * sign), (-600, 100 * sign)],
                    fill=DECK)
        for y in range(120, 250, 26):
            detail.line([(-512, y * sign), (-530, y * sign)], fill=STRIPE, width=2)
    c.overlay(detail)
    c.poly(full([(560, 0), (-500, 80)]), fill=HULL_LT)
    plating(c, d, range(480, -500, -70), 250)


SPEARHEAD = Design(
    "spearhead", "tdso_citadel_spearhead", "Spearhead", 520, full(SPEAR_HALF),
    build_slots(
        nk=[(530, 16, 0)],
        lg=[(420, 0, 0, 270), (150, 0, 0, 300), (-80, 0, 180, 300), (-300, 0, 180, 300),
            (-450, 170, 150, 200), (-450, -170, -150, 200)],
        fk=[(380, 38, 75), (260, 64, 78), (140, 90, 80), (20, 116, 85), (-100, 142, 90),
            (-220, 168, 95), (-340, 194, 100), (-430, 222, 110), (-490, 232, 130), (-585, 150, 170)],
        pd=[(470, 28, 20), (-470, 120, 150), (-590, 60, 180)],
        lm=[(60, 60, 90), (-210, 70, 90)],
        mm=[(200, 50, 80), (-40, 85, 85), (-160, 110, 90), (-280, 140, 95), (-380, 160, 100)],
    ),
    bays=[("BAY 00", [(-596, y) for y in (110, 135, 160, 185, 210, 235)], 180),
          ("BAY 01", [(-596, -y) for y in (110, 135, 160, 185, 210, 235)], 180)],
    engines=[(-600, y, 44, 150) for y in (-75, -25, 25, 75)],
    paint=paint_spear,
    blurb="Spearhead pattern: a broad armored wedge, its air group launching from hangars across the stern.",
)


# Monolith: a chamfered slab with a sunken launch trench down the centerline.
MONO_HALF = [(600, 0), (600, 150), (555, 200), (-555, 200), (-600, 155)]


def paint_mono(c, d):
    c.poly(full(MONO_HALF), fill=HULL, outline=HULL_DARK)
    detail = Canvas(d.w)
    for sign in (1, -1):
        detail.poly([(555, 200 * sign), (-555, 200 * sign), (-555, 170 * sign), (555, 170 * sign)],
                    fill=PLATE)
        detail.line([(560, 130 * sign), (-560, 130 * sign)], fill=HULL_DARK, width=1)
    c.overlay(detail)
    plating(c, d, range(520, -600, -80), 200)
    c.rect(-545, 545, -44, 44, fill=HULL_DARK)
    c.rect(-540, 540, -38, 38, fill=DECK)
    for x in range(520, -540, -40):
        c.line([(x, 0), (x - 20, 0)], fill=STRIPE, width=2)
    for sign in (1, -1):
        for x in range(500, -540, -60):
            c.circle(x, 34 * sign, 2.5, fill=(170, 160, 110, 255))


MONOLITH = Design(
    "monolith", "tdso_citadel_monolith", "Monolith", 440, full(MONO_HALF),
    build_slots(
        nk=[(570, 95, 0)],
        lg=[(440, 110, 0, 270), (440, -110, 0, 270), (-60, 115, 90, 300), (-60, -115, -90, 300),
            (-460, 110, 150, 220), (-460, -110, -150, 220)],
        fk=[(500, 180, 60), (380, 182, 75), (260, 182, 90), (140, 182, 90), (20, 182, 90),
            (-100, 182, 90), (-220, 182, 95), (-340, 182, 105), (-500, 180, 120), (-570, 150, 150)],
        pd=[(565, 160, 40), (-20, 150, 90), (-590, 78, 180)],
        lm=[(250, 110, 90), (-260, 110, 90)],
        mm=[(340, 70, 90), (140, 70, 90), (-160, 70, 90), (-360, 70, 100), (-510, 70, 130)],
    ),
    bays=[("BAY 00", [(x, 20) for x in (400, 240, 80, -80, -240, -400)], 0),
          ("BAY 01", [(x, -20) for x in (400, 240, 80, -80, -240, -400)], 0)],
    engines=[(-600, y, 48, 160) for y in (-115, -40, 40, 115)],
    paint=paint_mono,
    blurb="Monolith pattern: a chamfered slab of armor, launching its air group down a sunken trench.",
)


# Asteroid: a hollowed rock with ship parts bolted on. Deliberately lopsided.
ROCK_OUTLINE = [
    (600, 10), (570, 70), (500, 140), (400, 190), (260, 230), (120, 265), (-40, 255),
    (-180, 275), (-320, 250), (-430, 230), (-520, 175), (-585, 110), (-600, 90),
    (-600, -90), (-575, -120), (-500, -185), (-400, -235), (-260, -260), (-100, -270),
    (60, -250), (200, -240), (330, -200), (440, -150), (530, -90), (585, -40),
]
ROCK_BAY_X = (265, 150, 10, -130, -270, -395)


def paint_rock(c, d):
    c.poly(ROCK_OUTLINE, fill=ROCK, outline=ROCK_DARK, width=2)
    rng = random.Random(7)
    detail = Canvas(d.w)
    for _ in range(26):                      # craters
        x, y, r = rng.uniform(-560, 560), rng.uniform(-260, 260), rng.uniform(10, 34)
        detail.circle(x + 3, y - 3, r, fill=ROCK_LT)
        detail.circle(x, y, r, fill=ROCK_DARK)
    for _ in range(40):                      # fractures
        x, y = rng.uniform(-560, 560), rng.uniform(-260, 260)
        a, ln = rng.uniform(0, math.pi), rng.uniform(30, 90)
        detail.line([(x, y), (x + ln * math.cos(a), y + ln * math.sin(a))], fill=ROCK_DARK, width=2)
    for sign in (1, -1):                     # a bolted hangar box behind each launch door
        for x in ROCK_BAY_X:
            detail.rect(x - 34, x + 34, 165 * sign, 240 * sign, fill=PLATE, outline=HULL_DARK)
    detail.rect(-600, -530, -100, 100, fill=PLATE, outline=HULL_DARK)    # engine block
    detail.rect(-540, 500, -20, 20, fill=HULL, outline=HULL_DARK)        # armored keel
    for sid, typ, size, mount, x, y, ang, arc in d.slots:                # gun mounting plates
        r = TURRET_R[size] + 8
        detail.rect(x - r, x + r, y - r, y + r, fill=PLATE, outline=HULL_DARK)
    c.overlay(detail)


ASTEROID = Design(
    "asteroid", "tdso_citadel_asteroid", "Asteroid", 560, ROCK_OUTLINE,
    build_slots(
        nk=[(560, 25, 0)],
        lg=[(430, 0, 0, 270), (180, 0, 0, 300), (-80, 0, 180, 300), (-320, 0, 180, 300),
            (-470, 120, 150, 200), (-470, -120, -150, 200)],
        fk=[(470, 105, 45), (360, 160, 60), (220, 200, 80), (80, 205, 90), (-60, 205, 95),
            (-200, 205, 100), (-340, 200, 110), (-450, 170, 130), (-540, 120, 150), (-580, 60, 170)],
        pd=[(510, 70, 30), (-120, 140, 90), (300, 110, 60)],
        lm=[(60, 110, 90), (-220, 110, 90)],
        mm=[(380, 60, 60), (180, 120, 90), (-60, 120, 90), (-350, 120, 110), (-490, 60, 140)],
    ),
    bays=[("BAY 00", [(x, 210) for x in ROCK_BAY_X], 90),
          ("BAY 01", [(x, -210) for x in ROCK_BAY_X], -90)],
    engines=[(-600, y, 40, 140) for y in (-70, -24, 24, 70)],
    paint=paint_rock,
    blurb="Asteroid pattern: a hollowed rock, its guns, hangars and drives bolted straight onto the stone.",
    mount_plates=True,
)

DESIGNS = [KEEP, SPEARHEAD, MONOLITH, ASTEROID]


# --- data rows ------------------------------------------------------------------
def read_csv(path):
    with open(path, encoding="utf-8", newline="") as f:
        return list(csv.reader(f))


def write_csv(path, rows):
    buf = io.StringIO()
    csv.writer(buf, lineterminator="\n").writerows(rows)
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write(buf.getvalue())


def sync_rows(path, make_row):
    """Replace this script's rows (the non-base designs) with fresh copies of the base row."""
    rows = read_csv(path)
    ours = {d.hull_id for d in DESIGNS if d.hull_id != BASE_HULL}
    header, id_col = rows[0], rows[0].index("id")
    base = next(r for r in rows if len(r) > id_col and r[id_col] == BASE_HULL)
    kept = [r for r in rows if not (len(r) > id_col and r[id_col] in ours)]
    at = kept.index(base) + 1
    new = [make_row(list(base), header, d) for d in DESIGNS if d.hull_id != BASE_HULL]
    write_csv(path, kept[:at] + new + kept[at:])


def ship_row(row, header, d):
    row[header.index("id")] = d.hull_id
    row[header.index("designation")] = f"Battle Carrier ({d.label})"
    row[header.index("codex variant id")] = ""
    return row


def desc_row(row, header, d):
    row[header.index("id")] = d.hull_id
    t = header.index("text1")
    row[t] = d.blurb + "\n\n" + row[t]
    return row


def write_variant(d):
    src = os.path.join(MOD, "data", "variants", f"{BASE_HULL}_Standard.variant")
    with open(src, encoding="utf-8") as f:
        v = json.load(f)
    v["hullId"] = d.hull_id
    v["variantId"] = f"{d.hull_id}_Standard"
    with open(os.path.join(MOD, "data", "variants", f"{d.hull_id}_Standard.variant"), "w",
              encoding="utf-8") as f:
        json.dump(v, f, indent=4)


def main():
    ids = [s[0] for s in DESIGNS[0].slots]
    for d in DESIGNS:
        assert [s[0] for s in d.slots] == ids, f"{d.key}: slot IDs differ from {DESIGNS[0].key}"
        d.check()

    for d in DESIGNS:
        hull_dir = os.path.join(MOD, "data", "hulls")
        with open(os.path.join(hull_dir, f"{d.hull_id}.ship"), "w", encoding="utf-8") as f:
            json.dump(d.ship_json(), f, indent=4)
        spr_dir = os.path.join(MOD, "graphics", "ships", d.hull_id)
        os.makedirs(spr_dir, exist_ok=True)
        img = d.sprite()
        img.save(os.path.join(spr_dir, f"{d.hull_id}.png"))
        if d.hull_id != BASE_HULL:
            write_variant(d)
        if d is KEEP:
            # mission icon: the base sprite turned sideways on a dark background
            icon = Image.new("RGB", (300, 150), (12, 14, 20))
            side = img.rotate(-90, expand=True)
            side.thumbnail((280, 130))
            icon.paste(side, ((300 - side.width) // 2, (150 - side.height) // 2), side)
            icon.save(os.path.join(MOD, "data", "missions", "tdso_citadel_trial", "icon.jpg"), quality=90)
        print(f"{d.key:10s} {d.hull_id:24s} slots {len(d.slots)}  sprite {img.size}")

    sync_rows(os.path.join(MOD, "data", "hulls", "ship_data.csv"), ship_row)
    sync_rows(os.path.join(MOD, "data", "strings", "descriptions.csv"), desc_row)


if __name__ == "__main__":
    main()
