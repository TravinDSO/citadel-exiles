package com.tdso.supercapitals.combat;

import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.tdso.supercapitals.campaign.wreck.CitadelWreck;

/** Citadel Lifeboat: a stripped shuttle hull with room for the survivors. */
public class TdsoLifeboat extends BaseHullMod {

    @Override
    public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
        float base = stats.getVariant() == null ? 30f : stats.getVariant().getHullSpec().getMaxCrew();
        stats.getMaxCrewMod().modifyFlat(id, Math.max(0f, CitadelWreck.LIFEBOAT_CREW - base));
        stats.getMinCrewMod().modifyMult(id, 0.5f);
    }

    @Override
    public String getDescriptionParam(int index, HullSize hullSize) {
        return index == 0 ? "" + CitadelWreck.LIFEBOAT_CREW : null;
    }

    @Override
    public boolean isApplicableToShip(ShipAPI ship) {
        return false;
    }
}
