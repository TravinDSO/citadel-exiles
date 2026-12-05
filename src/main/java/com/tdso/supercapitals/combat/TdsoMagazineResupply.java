package com.tdso.supercapitals.combat;

import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.combat.WeaponAPI.WeaponType;
import com.fs.starfarer.api.util.IntervalUtil;
import com.tdso.supercapitals.campaign.Restoration;

/**
 * Magazine Resupply: every INTERVAL seconds, each missile launcher regains a share of
 * its full ammo. Weapons that regenerate ammo on their own (the nuke tubes) are skipped.
 *
 * A gentler cousin of vanilla's Missile Autoforge, which refills everything every 10-15 s.
 * Damaged (Wormhole Tech): the share restocked each cycle is scaled by the system's strength, read
 * at each resupply so a failure mid-battle takes effect at the next cycle. Offline (strength 0): nothing.
 */
public class TdsoMagazineResupply extends BaseHullMod {

    public static final float INTERVAL = 45f;       // seconds between resupplies
    public static final float FRACTION = 0.25f;     // share of max ammo restored each time

    private static final String KEY = "tdso_magazine_resupply_";

    public static class State {
        IntervalUtil interval = new IntervalUtil(INTERVAL, INTERVAL);
    }

    public void advanceInCombat(ShipAPI ship, float amount) {
        if (ship == null || !ship.isAlive() || ship.isHulk()) return;
        CombatEngineAPI engine = Global.getCombatEngine();
        if (engine == null) return;
        float strength = Restoration.strength(ship.getFleetMemberId(), Restoration.MAGAZINE);
        if (strength <= 0f) return;

        String key = KEY + ship.getId();
        State s = (State) engine.getCustomData().get(key);
        if (s == null) {
            s = new State();
            engine.getCustomData().put(key, s);
        }
        s.interval.advance(amount);
        if (!s.interval.intervalElapsed()) return;

        int reloaded = 0;
        List weapons = ship.getAllWeapons();
        for (int i = 0; i < weapons.size(); i++) {
            WeaponAPI w = (WeaponAPI) weapons.get(i);
            if (w.getType() != WeaponType.MISSILE || !w.usesAmmo()) continue;
            if (w.getAmmoPerSecond() > 0f) continue;   // regenerates by itself (nukes)
            int max = w.getMaxAmmo();
            if (w.getAmmo() >= max) continue;
            int add = Math.max(1, Math.round(max * FRACTION * strength));
            w.setAmmo(Math.min(max, w.getAmmo() + add));
            reloaded++;
        }
        if (reloaded > 0 && ship == engine.getPlayerShip()) {
            engine.addFloatingText(ship.getLocation(), "Magazines resupplied", 30f,
                    new java.awt.Color(255, 210, 120, 255), ship, 0.5f, 2f);
        }
    }

    public String getDescriptionParam(int index, HullSize hullSize) {
        if (index == 0) return "" + Math.round(INTERVAL);
        if (index == 1) return "" + Math.round(FRACTION * 100f) + "%";
        return null;
    }
}
