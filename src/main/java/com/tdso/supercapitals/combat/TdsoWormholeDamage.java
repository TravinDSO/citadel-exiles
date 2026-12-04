package com.tdso.supercapitals.combat;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.combat.ShipSystemAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.Restoration;

import java.util.List;

/**
 * Wormhole Tech (id tdso_wormhole_damage, kept for saves): built into every Citadel hull.
 * Switches her special systems off according to her saved Restoration record, and records the
 * damage she takes in combat so the battle can knock systems offline (SystemDamage).
 */
public class TdsoWormholeDamage extends BaseHullMod {

    public static final String NUKE_WEAPON = "tdso_nuke_launcher";

    public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
        String memberId = stats.getFleetMember() == null ? null : stats.getFleetMember().getId();
        Restoration r = Restoration.forMember(memberId);
        if (r == null) return;

        int bays = r.offlineBays();
        if (bays > 0) stats.getNumFighterBays().modifyFlat(id, -bays);

        // Cancels the built-in Expanded Missile Racks (+100%).
        if (!r.isOnline(Restoration.MISSILE_RACKS)) stats.getMissileAmmoBonus().modifyPercent(id, -100f);
    }

    public void advanceInCombat(ShipAPI ship, float amount) {
        com.tdso.supercapitals.campaign.SystemDamage.track(ship, amount);
        Restoration r = Restoration.forMember(ship.getFleetMemberId());
        if (r == null || !ship.isAlive()) return;

        if (!r.isOnline(Restoration.SIEGE_DRIVE)) {
            ShipSystemAPI sys = ship.getSystem();
            if (sys != null) {
                if (sys.isActive()) sys.deactivate();
                sys.setCooldownRemaining(10f); // held on cooldown for the whole battle
            }
        }
        if (!r.isOnline(Restoration.NUKES)) {
            List<WeaponAPI> weapons = ship.getAllWeapons();
            for (WeaponAPI w : weapons) {
                if (NUKE_WEAPON.equals(w.getId()) && !w.isPermanentlyDisabled()) w.disable(true);
            }
        }

        CombatEngineAPI engine = Global.getCombatEngine();
        if (engine != null && ship == engine.getPlayerShip()) {
            engine.maintainStatusForPlayerShip("tdso_wormhole_damage", "graphics/icons/intel/damage.png",
                    "Wormhole Tech", r.offlineCount() + " subsystems offline", true);
        }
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
        tooltip.addPara("Offline:", Misc.getNegativeHighlightColor(), pad);
        for (Restoration.Job j : r.jobs) {
            if (j.done) continue;
            String where = j.needsDock ? " (needs a dock)" : "";
            tooltip.addPara("  - %s%s, %s repaired", 2f, Misc.getHighlightColor(),
                    j.name, where, Math.round(j.fraction() * 100f) + "%");
        }
    }
}
