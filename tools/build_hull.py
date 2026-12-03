"""Generate the Citadel hull file, its placeholder sprite and the mission icon.

One source of truth for geometry: slot positions, bounds and the sprite are all
drawn from the tables below, so they cannot drift apart.

Ship coordinates (Starsector convention): x = forward (toward the nose),
y = left. The sprite is drawn nose-up.

Run:  python -I tools/build_hull.py      (from the repository root)
"""
import json
import math
import os


from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MOD = os.path.join(ROOT, "mod")

HULL_ID = "tdso_citadel"
W, H = 520, 1200            # sprite width (across) and height (length)
CX, CY = W // 2, H // 2     # center, measured from bottom-left like the game

# --- hull outline (ship coords), one side; mirrored for the other -------------
SPINE = [(590, 0), (520, 70), (300, 110), (-480, 120), (-580, 100), (-598, 60)]
POD = [(380, 140), (350, 250), (-240, 250), (-270, 140)]          # left pod
BOUNDS_HALF = [(590, 0), (520, 70), (400, 100), (380, 140), (350, 250),
               (-240, 250), (-275, 125), (-480, 120), (-580, 100), (-598, 60)]

# --- weapon slots: (id, type, size, mount, x, y, angle, arc) -------------------
def mirrored(prefix, typ, size, mount, pts, arc):
    out, n = [], 0
    for x, y, ang in pts:
        out.append((f"{prefix} {n:02d}", typ, size, mount, x, y, ang, arc)); n += 1
        if y != 0:
            out.append((f"{prefix} {n:02d}", typ, size, mount, x, -y, -ang, arc)); n += 1
    return out

SLOTS = []
SLOTS += mirrored("NK", "MISSILE", "LARGE", "HARDPOINT", [(560, 30, 0)], 10)
SLOTS += [("LG 00", "BALLISTIC", "LARGE", "TURRET", 440, 0, 0, 270),
          ("LG 01", "BALLISTIC", "LARGE", "TURRET", 250, 0, 0, 300),
          ("LG 02", "BALLISTIC", "LARGE", "TURRET", 30, 0, 180, 300),
          ("LG 03", "BALLISTIC", "LARGE", "TURRET", -180, 0, 180, 270),
          ("LG 04", "BALLISTIC", "LARGE", "TURRET", -420, 80, 120, 200),
          ("LG 05", "BALLISTIC", "LARGE", "TURRET", -420, -80, -120, 200)]
# Flak batteries. Keep the first 12 in this order: existing variants use FK 00-11.
SLOTS += mirrored("FK", "BALLISTIC", "MEDIUM", "TURRET",
                  [(480, 55, 45), (300, 232, 90), (110, 232, 90), (-80, 232, 90),
                   (-210, 232, 100), (-540, 80, 150),
                   (205, 232, 90), (15, 232, 90), (-145, 232, 95), (-360, 105, 110)], 180)
SLOTS += mirrored("PD", "BALLISTIC", "SMALL", "TURRET",
                  [(365, 195, 30), (-255, 195, 150), (-590, 30, 180)], 180)
# Missile batteries: large launchers on the spine, medium pods down its edges.
SLOTS += mirrored("LM", "MISSILE", "LARGE", "TURRET",
                  [(150, 55, 90), (-60, 55, 90)], 270)
SLOTS += mirrored("MM", "MISSILE", "MEDIUM", "TURRET",
                  [(250, 95, 90), (80, 95, 90), (-100, 95, 90), (-280, 95, 90),
                   (-500, 100, 110)], 180)

_LAUNCH_X = (300, 180, 60, -60, -160, -230)
BAYS = [("BAY 00", [(x, 250) for x in _LAUNCH_X], 90),
        ("BAY 01", [(x, -250) for x in _LAUNCH_X], -90)]

ENGINES = [(-598, y, 44, 150) for y in (-80, -28, 28, 80)] + \
          [(-268, y, 30, 100) for y in (-210, -170, 170, 210)]


def full(half):
    """Mirror a half outline (nose → stern on the left side) into a closed loop."""
    right = [(x, -y) for x, y in reversed(half) if y != 0]
    return list(half) + right


def to_px(x, y, s=1):
    """Ship coords -> image pixel (top-left origin), at supersample factor s."""
    return ((CX - y) * s, (H - (CY + x)) * s)


def build_ship_json():
    slots = []
    for sid, typ, size, mount, x, y, ang, arc in SLOTS:
        slots.append({"angle": ang, "arc": arc, "id": sid, "locations": [x, y],
                      "mount": mount, "size": size, "type": typ})
    for sid, locs, ang in BAYS:
        slots.append({"angle": ang, "arc": 5, "id": sid,
                      "locations": [c for p in locs for c in p],
                      "mount": "HIDDEN", "size": "LARGE", "type": "LAUNCH_BAY"})
    ids = [s["id"] for s in slots]
    assert len(ids) == len(set(ids)), "duplicate slot id"
    return {
        "bounds": [c for p in full(BOUNDS_HALF) for c in p],
        "builtInMods": ["reinforcedhull", "armoredweapons", "distributed_fire_control",
                        "missleracks", "tdso_damage_control", "tdso_magazine_resupply",
                        "tdso_citadel_command"],
        "builtInWeapons": {},
        "center": [CX, CY],
        "collisionRadius": 600,
        "coversColor": "",
        "engineSlots": [{"angle": 180, "contrailSize": int(w * 3), "length": ln,
                         "location": [x, y], "style": "LOW_TECH", "width": w}
                        for x, y, w, ln in ENGINES],
        "height": H,
        "hullId": HULL_ID,
        "hullName": "Citadel",
        "hullSize": "CAPITAL_SHIP",
        "shieldCenter": [0, 0],
        "shieldRadius": 590,
        "spriteName": f"graphics/ships/{HULL_ID}/{HULL_ID}.png",
        "style": "LOW_TECH",
        "viewOffset": 0,
        "weaponSlots": slots,
        "width": W,
    }


def draw_sprite():
    s = 3  # supersample, then downscale for clean edges
    img = Image.new("RGBA", (W * s, H * s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    poly = lambda pts: [to_px(x, y, s) for x, y in pts]

    hull_dark, hull, hull_lt = (70, 74, 80, 255), (112, 117, 124, 255), (150, 155, 160, 255)
    pod_col, deck = (92, 96, 102, 255), (58, 60, 64, 255)

    # pylons joining pods to the spine
    for sign in (1, -1):
        for x0 in (300, -150):
            d.polygon(poly([(x0, 100 * sign), (x0 - 70, 100 * sign),
                            (x0 - 70, 150 * sign), (x0, 150 * sign)]), fill=hull_dark)
    # flight pods
    for sign in (1, -1):
        p = [(x, y * sign) for x, y in POD]
        d.polygon(poly(p), fill=pod_col, outline=hull_dark)
        # flight deck strip with landing marks
        d.polygon(poly([(330, 205 * sign), (330, 240 * sign), (-215, 240 * sign),
                        (-215, 205 * sign)]), fill=deck)
        for x in range(300, -210, -40):
            d.line(poly([(x, 222 * sign), (x - 18, 222 * sign)]), fill=(200, 180, 60, 255), width=2 * s)
        # hangar doors (launch points)
        for x in _LAUNCH_X:
            d.polygon(poly([(x + 16, 251 * sign), (x - 16, 251 * sign),
                            (x - 16, 243 * sign), (x + 16, 243 * sign)]), fill=(30, 30, 34, 255))
    # spine
    d.polygon(poly(full(SPINE)), fill=hull, outline=hull_dark)
    # dorsal ridge and armor plating lines
    d.polygon(poly(full([(560, 0), (500, 30), (-560, 40)])), fill=hull_lt)
    for x in range(480, -580, -60):
        half = 70 if x > 300 else 110
        d.line(poly([(x, half), (x, -half)]), fill=hull_dark, width=s)
    # turret rings
    for sid, typ, size, mount, x, y, ang, arc in SLOTS:
        r = {"LARGE": 26, "MEDIUM": 16, "SMALL": 10}[size]
        cx, cy = to_px(x, y, s)
        if mount == "TURRET":
            d.ellipse([cx - r * s, cy - r * s, cx + r * s, cy + r * s], fill=hull_dark, outline=(40, 42, 46, 255), width=s)
        else:
            d.rectangle([cx - 10 * s, cy - 30 * s, cx + 10 * s, cy + 10 * s], fill=(40, 42, 46, 255))
    # engine bells
    for x, y, w, ln in ENGINES:
        d.polygon(poly([(x + 20, y - w / 2), (x + 20, y + w / 2), (x, y + w / 2 + 4),
                        (x, y - w / 2 - 4)]), fill=(50, 50, 54, 255))
    img = img.resize((W, H), Image.LANCZOS)
    return img


def main():
    ship = build_ship_json()
    hull_dir = os.path.join(MOD, "data", "hulls")
    os.makedirs(hull_dir, exist_ok=True)
    with open(os.path.join(hull_dir, f"{HULL_ID}.ship"), "w", encoding="utf-8") as f:
        json.dump(ship, f, indent=4)

    sprite = draw_sprite()
    spr_dir = os.path.join(MOD, "graphics", "ships", HULL_ID)
    os.makedirs(spr_dir, exist_ok=True)
    sprite.save(os.path.join(spr_dir, f"{HULL_ID}.png"))

    # mission icon: the sprite turned sideways on a dark background
    icon = Image.new("RGB", (300, 150), (12, 14, 20))
    side = sprite.rotate(-90, expand=True)
    side.thumbnail((280, 130))
    icon.paste(side, ((300 - side.width) // 2, (150 - side.height) // 2), side)
    mdir = os.path.join(MOD, "data", "missions", "tdso_citadel_trial")
    os.makedirs(mdir, exist_ok=True)
    icon.save(os.path.join(mdir, "icon.jpg"), quality=90)

    print("slots:", len(ship["weaponSlots"]), "| sprite", sprite.size)
    print(" ".join(sid for sid, *_ in SLOTS))


if __name__ == "__main__":
    main()
