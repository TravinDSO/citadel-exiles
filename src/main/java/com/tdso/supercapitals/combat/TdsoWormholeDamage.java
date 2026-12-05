package com.tdso.supercapitals.combat;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.AmmoTrackerAPI;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.FighterLaunchBayAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipSystemAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.IntervalUtil;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.Restoration;

import java.awt.Color;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Wormhole Tech (id tdso_wormhole_damage, kept for saves): built into every Citadel hull.
 * Weakens or switches off her special systems according to her saved Restoration record, and records
 * the damage she takes in combat so the battle can knock systems out (SystemDamage).
 *
 * A damaged system works at its strength (Restoration.strength: 1 undamaged, 0 offline, in between
 * while partly repaired). Systems can fail mid-battle, so strength is read live; only the things the
 * game fixes at ship creation (bay count, missile ammo) use the strength at deployment.
 *
 * Damage Control Parties and Magazine Resupply scale themselves (TdsoDamageControl,
 * TdsoMagazineResupply), as does the Siege Drive's burn (TdsoSiegeDriveStats).
 */
public class TdsoWormholeDamage extends BaseHullMod {

    public static final String NUKE_WEAPON = "tdso_nuke_launcher";
    /** Seconds between live checks of bays and nuke tubes. */
    public static final float TICK = 0.25f;
    /**
     * Replacement-rate floor for a bay at strength 0. Not 0: we don't know how the engine divides by
     * the rate, and 1% already means one wing refit takes most of an hour.
     */
    public static final float DEAD_BAY_RATE = 0.01f;
    /** The tooltip lists each damaged bay's repair only up to this many bays. */
    public static final int BAY_LIST_MAX = 6;

    private static final String KEY = "tdso_wormhole_damage_";
    private static final String STATUS_BAYS = KEY + "bays";
    private static final String ICON = "graphics/icons/intel/damage.png";
    /** One readout key per system, built once rather than every frame. */
    private static final String[] STATUS_KEYS = new String[Restoration.SYSTEMS.length];

    static {
        for (int i = 0; i < Restoration.SYSTEMS.length; i++) STATUS_KEYS[i] = KEY + Restoration.SYSTEMS[i].id;
    }

    public static class State {
        IntervalUtil tick = new IntervalUtil(TICK, TICK);
        /** Each nuke tube's own rearm rate, saved the first time we slow it, so we never stack changes. */
        Map<WeaponAPI, Float> nukeBaseRate = new HashMap<>();
    }

    public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
        String memberId = stats.getFleetMember() == null ? null : stats.getFleetMember().getId();
        Restoration r = Restoration.forMember(memberId);
        if (r == null) return;

        int bays = r.offlineBays();
        if (bays > 0) stats.getNumFighterBays().modifyFlat(id, -bays);

        // Cancels the built-in Expanded Missile Racks (+100%) in proportion to the damage. Max ammo is
        // fixed at creation, so racks that fail mid-battle keep their ammo until the next fight.
        float racks = r.strength(Restoration.MISSILE_RACKS);
        if (racks < 1f) stats.getMissileAmmoBonus().modifyPercent(id, -100f * (1f - racks));
    }

    public void advanceInCombat(ShipAPI ship, float amount) {
        com.tdso.supercapitals.campaign.SystemDamage.track(ship, amount);
        if (!ship.isAlive()) return;
        CombatEngineAPI engine = Global.getCombatEngine();
        if (engine == null) return;
        Restoration r = Restoration.forMember(ship.getFleetMemberId());

        // Offline Siege Drive: held on cooldown for the rest of the battle. Partial: TdsoSiegeDriveStats.
        if (r != null && !r.isWorking(Restoration.SIEGE_DRIVE)) {
            ShipSystemAPI sys = ship.getSystem();
            if (sys != null) {
                if (sys.isActive()) sys.deactivate();
                sys.setCooldownRemaining(10f);
            }
        }

        String key = KEY + ship.getId();
        State s = (State) engine.getCustomData().get(key);
        if (s == null) {
            s = new State();
            engine.getCustomData().put(key, s);
        }
        s.tick.advance(amount);
        if (s.tick.intervalElapsed()) {
            updateNukes(ship, r, s);
            if (r != null) updateBays(ship, r);
        }

        if (r != null && ship == engine.getPlayerShip()) showStatus(engine, ship, r);
    }

    /**
     * Offline tubes are disabled. Damaged ones rearm slower: the ammo tracker's rate is set to the tube's
     * own rate times the strength, always from the saved original, so nothing compounds frame to frame.
     */
    private void updateNukes(ShipAPI ship, Restoration r, State s) {
        float strength = r == null ? 1f : r.strength(Restoration.NUKES);
        List<WeaponAPI> weapons = ship.getAllWeapons();
        for (int i = 0; i < weapons.size(); i++) {
            WeaponAPI w = weapons.get(i);
            if (!NUKE_WEAPON.equals(w.getId())) continue;
            if (strength <= 0f) {
                if (!w.isPermanentlyDisabled()) w.disable(true);
                continue;
            }
            AmmoTrackerAPI ammo = w.getAmmoTracker();
            if (ammo == null) continue;
            Float base = s.nukeBaseRate.get(w);
            if (base == null) {
                if (strength >= 1f) continue; // never touched: nothing to restore
                base = ammo.getAmmoPerSecond();
                s.nukeBaseRate.put(w, base);
            }
            float target = base * strength;
            if (Math.abs(ammo.getAmmoPerSecond() - target) > 1e-6f) ammo.setAmmoPerSecond(target);
        }
    }

    /**
     * Damaged bays rebuild their wings slower: each bay's replacement rate is held at no more than its
     * strength. Never raised above what the game set. Bay n is launch bay n - 1; bays cut at creation
     * (offline before the battle) are simply not in the list.
     */
    private void updateBays(ShipAPI ship, Restoration r) {
        if (r.damagedBays() == 0) return;
        List<FighterLaunchBayAPI> bays = ship.getLaunchBaysCopy();
        for (int n = 1; n <= bays.size(); n++) {
            float strength = r.bayStrength(n);
            if (strength >= 1f) continue;
            float cap = Math.max(DEAD_BAY_RATE, strength);
            FighterLaunchBayAPI bay = bays.get(n - 1);
            if (bay.getCurrRate() > cap) bay.setCurrRate(cap);
        }
    }

    /** One line per damaged system (Damage Control shows its own), and one for the bays. */
    private void showStatus(CombatEngineAPI engine, ShipAPI ship, Restoration r) {
        for (int i = 0; i < Restoration.SYSTEMS.length; i++) {
            Restoration.Sys sys = Restoration.SYSTEMS[i];
            if (sys == Restoration.SYS_DAMAGE_CONTROL || r.isOnline(sys.id)) continue;
            engine.maintainStatusForPlayerShip(STATUS_KEYS[i], ICON, sys.name, stateText(r.strength(sys.id)), true);
        }
        int damaged = r.damagedBays();
        if (damaged > 0) {
            engine.maintainStatusForPlayerShip(STATUS_BAYS, ICON, "Fighter bays",
                    baySummary(r.offlineBays(), damaged, totalBays(ship, r)), true);
        }
    }

    private static String stateText(float strength) {
        return strength <= 0f ? "offline" : "working at " + pct(strength);
    }

    private static String pct(float f) {
        return Math.round(f * 100f) + "%";
    }

    private static int totalBays(ShipAPI ship, Restoration r) {
        int n = 0;
        try {
            n = ship.getHullSpec().getFighterBays();
        } catch (Throwable ignored) {
        }
        return Math.max(n, Math.max(r.totalBays, r.damagedBays()));
    }

    /** "2 of 16 offline, 1 damaged"; the damaged count is the bays that still work. */
    private static String baySummary(int offline, int damaged, int total) {
        int working = damaged - offline;
        if (offline > 0 && working > 0) return offline + " of " + total + " offline, " + working + " damaged";
        if (offline > 0) return offline + " of " + total + " offline";
        return working + " of " + total + " damaged";
    }

    public boolean shouldAddDescriptionToTooltip(HullSize hullSize, ShipAPI ship, boolean isForModSpec) {
        return true;
    }

    public void addPostDescriptionSection(TooltipMakerAPI tooltip, HullSize hullSize, ShipAPI ship,
                                          float width, boolean isForModSpec) {
        if (ship == null || isForModSpec) return;
        float pad = 10f;
        Restoration r = Restoration.forMember(ship.getFleetMemberId());
        if (r == null) {
            tooltip.addPara("All Wormhole Tech systems online.", Misc.getPositiveHighlightColor(), pad);
            return;
        }
        Color hl = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        tooltip.addPara("Damaged:", bad, pad);
        // Data (names, percentages) only ever goes in as %s arguments, never into the format string:
        // a raw % there crashes the tooltip.
        for (Restoration.Job j : r.jobs) {
            if (j.done || j.id.startsWith(Restoration.BAY_PREFIX)) continue;
            float strength = r.strength(j.id);
            String format = j.needsDock ? "  - %s: %s, %s repaired (needs a dock)" : "  - %s: %s, %s repaired";
            tooltip.addPara(format, 2f, new Color[]{hl, strength <= 0f ? bad : hl, hl},
                    j.name, stateText(strength), pct(j.fraction()));
        }

        int damaged = r.damagedBays();
        if (damaged == 0) return;
        int offline = r.offlineBays();
        tooltip.addPara("  - Fighter bays: %s", 2f, offline > 0 ? bad : hl,
                baySummary(offline, damaged, totalBays(ship, r)));
        if (damaged > BAY_LIST_MAX) return;
        StringBuilder sb = new StringBuilder();
        for (Restoration.Job j : r.jobs) {
            if (j.done || !j.id.startsWith(Restoration.BAY_PREFIX)) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append("bay ").append(j.id.substring(Restoration.BAY_PREFIX.length())).append(" ").append(pct(j.fraction()));
            if (r.strength(j.id) <= 0f) sb.append(" (offline)");
        }
        tooltip.addPara("    Repaired: %s", 2f, hl, sb.toString());
    }
}
