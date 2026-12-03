"""Check every variant in mod/data/variants against its hull, without the game.

Checks: each weapon fits its slot (size and type), every slot id exists, the
OP total fits the hull, the wing count matches the fighter bays, and vents and
capacitors stay within the capital limit.

Run:  python -I tools/check_variant.py      (from the repository root)
Needs the game's data folder: set STARSECTOR_DIR, or starsectorDir in local.properties.
"""
import csv
import glob
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def _starsector_dir():
    if os.environ.get("STARSECTOR_DIR"):
        return os.environ["STARSECTOR_DIR"]
    props = os.path.join(ROOT, "local.properties")
    if os.path.exists(props):
        with open(props, encoding="utf-8") as f:
            for line in f:
                key, sep, value = line.partition("=")
                if sep and key.strip() == "starsectorDir":
                    return value.strip()
    sys.exit("Set STARSECTOR_DIR, or starsectorDir in local.properties, to the Starsector install folder.")


CORE = os.path.join(_starsector_dir(), "starsector-core", "data")
MOD = os.path.join(ROOT, "mod", "data")
MAX_VENTS_CAPS = {"CAPITAL_SHIP": 50, "CRUISER": 30, "DESTROYER": 20, "FRIGATE": 10}
COST_COL = {"CAPITAL_SHIP": "cost_capital", "CRUISER": "cost_cruiser",
            "DESTROYER": "cost_dest", "FRIGATE": "cost_frigate"}


def rows(rel):
    """Vanilla rows overlaid by mod rows with the same id."""
    out = {}
    for base in (CORE, MOD):
        p = os.path.join(base, rel)
        if os.path.exists(p):
            for r in csv.DictReader(open(p, encoding="utf-8")):
                if r.get("id"):
                    out[r["id"]] = r
    return out


def wpn_spec(wid):
    for base in (MOD, CORE):
        p = os.path.join(base, "weapons", f"{wid}.wpn")
        if os.path.exists(p):
            t = open(p, encoding="utf-8", errors="replace").read()
            return (re.search(r'"size"\s*:\s*"(\w+)"', t).group(1),
                    re.search(r'"type"\s*:\s*"(\w+)"', t).group(1))
    return None


def fits(slot_type, wtype):
    if slot_type == wtype:
        return True
    hybrid = {"HYBRID": {"BALLISTIC", "ENERGY"}, "COMPOSITE": {"BALLISTIC", "MISSILE"},
              "SYNERGY": {"ENERGY", "MISSILE"}, "UNIVERSAL": {"BALLISTIC", "ENERGY", "MISSILE"}}
    return wtype in hybrid.get(slot_type, set())


def main():
    weapons, wings = rows("weapons/weapon_data.csv"), rows("hulls/wing_data.csv")
    hullmods, ships = rows("hullmods/hull_mods.csv"), rows("hulls/ship_data.csv")
    bad = 0
    for vpath in glob.glob(os.path.join(MOD, "variants", "*.variant")):
        var = json.load(open(vpath, encoding="utf-8"))
        ship_path = os.path.join(MOD, "hulls", f"{var['hullId']}.ship")
        if not os.path.exists(ship_path):
            # A skin of a vanilla hull (such as the lifeboat): its slots live in the game's files.
            print(f"skip  {os.path.basename(vpath)}: {var['hullId']} is a skin, not one of this mod's hulls")
            continue
        hull = json.load(open(ship_path, encoding="utf-8"))
        row = ships[var["hullId"]]
        slots = {s["id"]: s for s in hull["weaponSlots"]}
        errs, op, used = [], 0, set()
        for g in var["weaponGroups"]:
            for sid, wid in g["weapons"].items():
                used.add(sid)
                s, spec = slots.get(sid), wpn_spec(wid)
                if not s:
                    errs.append(f"slot {sid} not on hull"); continue
                if not spec or wid not in weapons:
                    errs.append(f"{sid}: weapon {wid} not found"); continue
                if spec[0] != s["size"] or not fits(s["type"], spec[1]):
                    errs.append(f"{sid} is {s['size']} {s['type']}, {wid} is {spec[0]} {spec[1]}")
                op += int(weapons[wid]["OPs"])
        wop = sum(int(wings[w]["op cost"]) for w in var.get("wings", []))
        hop = sum(int(hullmods[m][COST_COL[hull["hullSize"]]]) for m in var.get("hullMods", []))
        vc = var["fluxVents"] + var["fluxCapacitors"]
        total, limit = op + wop + hop + vc, int(row["ordnance points"])
        bays = int(row["fighter bays"] or 0)
        cap = MAX_VENTS_CAPS[hull["hullSize"]]
        if total > limit: errs.append(f"OP {total} > {limit}")
        if len(var.get("wings", [])) > bays: errs.append(f"{len(var['wings'])} wings > {bays} bays")
        if max(var["fluxVents"], var["fluxCapacitors"]) > cap: errs.append(f"vents/caps over {cap}")
        empty = [k for k, s in slots.items() if s["type"] not in ("LAUNCH_BAY", "DECORATIVE", "SYSTEM")
                 and s["mount"] != "HIDDEN" and k not in used]
        print(f"{var['variantId']}: weapons {op} + wings {wop} ({len(var.get('wings', []))}/{bays} bays)"
              f" + hullmods {hop} + vents/caps {vc} = {total}/{limit} OP")
        if empty: print("  empty slots:", " ".join(empty))
        for e in errs: print("  ERROR", e)
        bad += len(errs)
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
