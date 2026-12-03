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
 * Offline (does nothing) while the wormhole start's repair job for it is unfinished.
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
    private static final String ICON = "graphics/icons/hullsys/damper_field.png";

    public static class State {
        IntervalUtil tick = new IntervalUtil(0.25f, 0.25f);
        float lastHull = -1f;
        float lastArmor = -1f;
        float sinceHit = 999f;
    }

    public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
        String memberId = stats.getFleetMember() == null ? null : stats.getFleetMember().getId();
        if (Restoration.isOffline(memberId, Restoration.DAMAGE_CONTROL)) return;
        float mult = 1f - WEAPON_ENGINE_REPAIR_BONUS * 0.01f;
        stats.getCombatEngineRepairTimeMult().modifyMult(id, mult);
        stats.getCombatWeaponRepairTimeMult().modifyMult(id, mult);
    }

    public void advanceInCombat(ShipAPI ship, float amount) {
        if (ship == null || !ship.isAlive() || ship.isHulk()) return;
        CombatEngineAPI engine = Global.getCombatEngine();
        if (engine == null || engine.isPaused()) return;
        if (Restoration.isOffline(ship.getFleetMemberId(), Restoration.DAMAGE_CONTROL)) return;

        String key = KEY + ship.getId();
        State s = (State) engine.getCustomData().get(key);
        if (s == null) {
            s = new State();
            engine.getCustomData().put(key, s);
        }

        s.sinceHit += amount;
        s.tick.advance(amount);
        if (!s.tick.intervalElapsed()) {
            showStatus(engine, ship, s);
            return;
        }
        float dt = s.tick.getIntervalDuration();

        ArmorGridAPI grid = ship.getArmorGrid();
        float[][] cells = grid.getGrid();
        float armorTotal = 0f;
        for (int x = 0; x < cells.length; x++) {
            for (int y = 0; y < cells[x].length; y++) {
                armorTotal += cells[x][y];
            }
        }

        // Took damage since the last tick? Then the crews work under fire.
        float hull = ship.getHitpoints();
        if ((s.lastHull >= 0f && hull < s.lastHull - 0.01f) ||
            (s.lastArmor >= 0f && armorTotal < s.lastArmor - 0.01f)) {
            s.sinceHit = 0f;
        }
        float mult = s.sinceHit < UNDER_FIRE_SECONDS ? UNDER_FIRE_MULT : 1f;

        // Armor: patch every cell up to the cap.
        float cellMax = grid.getMaxArmorInCell();
        float cellCap = cellMax * ARMOR_CAP;
        float cellGain = cellMax * ARMOR_RATE * mult * dt;
        boolean changed = false;
        for (int x = 0; x < cells.length; x++) {
            for (int y = 0; y < cells[x].length; y++) {
                float v = cells[x][y];
                if (v < cellCap) {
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
            hull = Math.min(maxHull * HULL_CAP, hull + maxHull * HULL_RATE * mult * dt);
            ship.setHitpoints(hull);
        }

        // Remember post-repair values so our own repairs are not read as damage next tick.
        s.lastHull = hull;
        s.lastArmor = armorTotal;
        showStatus(engine, ship, s);
    }

    private void showStatus(CombatEngineAPI engine, ShipAPI ship, State s) {
        if (ship != engine.getPlayerShip()) return;
        boolean underFire = s.sinceHit < UNDER_FIRE_SECONDS;
        engine.maintainStatusForPlayerShip(KEY + "status", ICON, "Damage control",
                underFire ? "repairing under fire (reduced rate)" : "repairing armor and hull", false);
    }

    public String getDescriptionParam(int index, HullSize hullSize) {
        if (index == 0) return "" + Math.round(ARMOR_CAP * 100f) + "%";
        if (index == 1) return "" + Math.round(HULL_CAP * 100f) + "%";
        if (index == 2) return "" + Math.round((1f - UNDER_FIRE_MULT) * 100f) + "%";
        if (index == 3) return "" + Math.round(WEAPON_ENGINE_REPAIR_BONUS) + "%";
        return null;
    }
}
