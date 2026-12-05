package com.tdso.supercapitals.combat;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.ArmorGridAPI;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.util.IntervalUtil;
import com.tdso.supercapitals.campaign.Restoration;

/**
 * Damage Control Parties: field repairs that keep a lone battle carrier fighting.
 *
 * - Armor cells are patched back up to ARMOR_CAP of full.
 * - Hull is restored up to HULL_CAP of full. Damage below the caps stays for the yards.
 * - Both rates halve while the ship is under fire (took damage in the last few seconds).
 * - Disabled weapons and engines come back faster (same effect as Automated Repair Unit).
 *
 * Damaged (Wormhole Tech): armor and hull repair rates are scaled by the system's strength, read
 * live every tick so a failure mid-battle slows or stops the crews at once. The weapon/engine repair
 * bonus can only be set before the ship is created, so it uses the strength at deployment.
 * Offline (strength 0): does nothing.
 */
public class TdsoDamageControl extends BaseHullMod {

    // v0.6 (play test: "a little too tanky"): was 75% / 1%/s armor, 60% / 0.2%/s hull, 0.5 under fire.
    public static final float ARMOR_CAP = 0.60f;          // fraction of each cell's max
    public static final float ARMOR_RATE = 0.006f;        // fraction of cell max per second
    public static final float HULL_CAP = 0.50f;           // fraction of max hull
    public static final float HULL_RATE = 0.0012f;        // fraction of max hull per second
    public static final float UNDER_FIRE_MULT = 0.35f;
    public static final float UNDER_FIRE_SECONDS = 3f;
    public static final float WEAPON_ENGINE_REPAIR_BONUS = 50f; // percent faster

    private static final String KEY = "tdso_damage_control_";
    private static final String STATUS_KEY = KEY + "status";
    private static final String ICON = "graphics/icons/hullsys/damper_field.png";

    public static class State {
        IntervalUtil tick = new IntervalUtil(0.25f, 0.25f);
        float lastHull = -1f;
        float lastArmor = -1f;
        float sinceHit = 999f;
        // For the readout, refreshed each tick (the armor grid is too big to walk every frame).
        float armorFrac = -1f;
        float hullFrac = -1f;
        boolean atCaps;
        float strength = 1f;
    }

    public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
        String memberId = stats.getFleetMember() == null ? null : stats.getFleetMember().getId();
        float strength = Restoration.strength(memberId, Restoration.DAMAGE_CONTROL);
        if (strength <= 0f) return;
        // Stats can't change after creation, so a mid-battle failure keeps this bonus until the next fight.
        float mult = 1f - WEAPON_ENGINE_REPAIR_BONUS * 0.01f * strength;
        stats.getCombatEngineRepairTimeMult().modifyMult(id, mult);
        stats.getCombatWeaponRepairTimeMult().modifyMult(id, mult);
    }

    public void advanceInCombat(ShipAPI ship, float amount) {
        if (ship == null || !ship.isAlive() || ship.isHulk()) return;
        CombatEngineAPI engine = Global.getCombatEngine();
        if (engine == null || engine.isPaused()) return;

        String key = KEY + ship.getId();
        State s = (State) engine.getCustomData().get(key);
        if (s == null) {
            s = new State();
            engine.getCustomData().put(key, s);
        }

        s.sinceHit += amount;
        s.tick.advance(amount);
        // The first frame runs a measuring pass (dt 0) so the readout has numbers straight away.
        boolean elapsed = s.tick.intervalElapsed();
        if (!elapsed && s.armorFrac >= 0f) {
            showStatus(engine, ship, s);
            return;
        }
        float dt = elapsed ? s.tick.getIntervalDuration() : 0f;
        s.strength = Restoration.strength(ship.getFleetMemberId(), Restoration.DAMAGE_CONTROL);
        if (s.strength <= 0f && ship != engine.getPlayerShip()) return; // offline and nobody to show it to

        ArmorGridAPI grid = ship.getArmorGrid();
        float[][] cells = grid.getGrid();
        float armorTotal = 0f;
        int cellCount = 0;
        for (int x = 0; x < cells.length; x++) {
            for (int y = 0; y < cells[x].length; y++) {
                armorTotal += cells[x][y];
            }
            cellCount += cells[x].length;
        }

        // Took damage since the last tick? Then the crews work under fire.
        float hull = ship.getHitpoints();
        if ((s.lastHull >= 0f && hull < s.lastHull - 0.01f) ||
            (s.lastArmor >= 0f && armorTotal < s.lastArmor - 0.01f)) {
            s.sinceHit = 0f;
        }
        float mult = (s.sinceHit < UNDER_FIRE_SECONDS ? UNDER_FIRE_MULT : 1f) * s.strength;

        // Armor: patch every cell up to the cap.
        float cellMax = grid.getMaxArmorInCell();
        float cellCap = cellMax * ARMOR_CAP;
        float cellGain = cellMax * ARMOR_RATE * mult * dt;
        boolean below = false;
        boolean changed = false;
        for (int x = 0; x < cells.length; x++) {
            for (int y = 0; y < cells[x].length; y++) {
                float v = cells[x][y];
                if (v < cellCap) {
                    below = true;
                    if (cellGain <= 0f) continue;
                    float nv = Math.min(cellCap, v + cellGain);
                    grid.setArmorValue(x, y, nv);
                    armorTotal += nv - v;
                    changed = true;
                }
            }
        }
        if (changed) ship.syncWithArmorGridState();

        // Hull: restore up to the cap.
        float maxHull = ship.getMaxHitpoints();
        if (hull < maxHull * HULL_CAP) {
            below = true;
            if (mult > 0f) {
                hull = Math.min(maxHull * HULL_CAP, hull + maxHull * HULL_RATE * mult * dt);
                ship.setHitpoints(hull);
            }
        }

        // Remember post-repair values so our own repairs are not read as damage next tick.
        s.lastHull = hull;
        s.lastArmor = armorTotal;
        s.armorFrac = cellCount > 0 && cellMax > 0f ? armorTotal / (cellCount * cellMax) : 1f;
        s.hullFrac = maxHull > 0f ? hull / maxHull : 1f;
        s.atCaps = !below;
        showStatus(engine, ship, s);
    }

    /** Armor and hull now against their caps, and what the crews are doing. Player's ship only. */
    private void showStatus(CombatEngineAPI engine, ShipAPI ship, State s) {
        if (ship != engine.getPlayerShip()) return;
        String state;
        if (s.strength <= 0f) state = "offline";
        else if (s.atCaps) state = "at caps";
        else if (s.sinceHit < UNDER_FIRE_SECONDS) state = "slowed: under fire";
        else state = "repairing";
        if (s.strength > 0f && s.strength < 1f) state += " (crews at " + Math.round(s.strength * 100f) + "%)";
        String text = "armor " + Math.round(s.armorFrac * 100f) + "% / " + Math.round(ARMOR_CAP * 100f)
                + "%, hull " + Math.round(s.hullFrac * 100f) + "% / " + Math.round(HULL_CAP * 100f) + "%, " + state;
        engine.maintainStatusForPlayerShip(STATUS_KEY, ICON, "Damage control", text, s.strength < 1f);
    }

    public String getDescriptionParam(int index, HullSize hullSize) {
        if (index == 0) return "" + Math.round(ARMOR_CAP * 100f) + "%";
        if (index == 1) return "" + Math.round(HULL_CAP * 100f) + "%";
        if (index == 2) return "" + Math.round((1f - UNDER_FIRE_MULT) * 100f) + "%";
        if (index == 3) return "" + Math.round(WEAPON_ENGINE_REPAIR_BONUS) + "%";
        return null;
    }
}
