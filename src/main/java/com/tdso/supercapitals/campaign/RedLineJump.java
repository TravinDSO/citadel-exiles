package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.util.Misc;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

/** Carries out a red-line jump: fuel, CR cost, charge reset, and the transition itself. */
public final class RedLineJump {

    private static final Logger LOG = Global.getLogger(RedLineJump.class);

    private RedLineJump() {
    }

    /** Returns a short result line for the dialog. */
    public static String execute(CampaignFleetAPI fleet, StarSystemAPI target) {
        CitadelOps ops = CitadelOps.get();
        FleetMemberAPI citadel = CitadelOps.findCitadel(fleet);
        if (citadel == null) return "The Citadel is not in your fleet.";

        boolean emergency = !ops.isCharged();
        float failChance = ops.emergencyFailChance();
        boolean failed = emergency && Math.random() < failChance;

        fleet.getCargo().removeFuel(CitadelOps.jumpFuelCost(fleet, target));
        float crCost = emergency ? CitadelOps.EMERGENCY_CR_COST : CitadelOps.JUMP_CR_COST;
        citadel.getRepairTracker().applyCREvent(-crCost, "tdso_red_line_jump",
                emergency ? "Emergency red-line jump" : "Red-line jump");
        ops.jumpCharge = 0f;
        ops.chargeAnnounced = false;
        ops.chargeQuarterAnnounced = 0;

        SectorEntityToken dest;
        String result;
        if (!failed) {
            PlanetAPI star = target.getStar();
            float r = CitadelOps.hazardRadius(target, star) + 600f;
            float angle = (float) (Math.random() * Math.PI * 2);
            dest = target.createToken(star.getLocation().x + (float) Math.cos(angle) * r,
                    star.getLocation().y + (float) Math.sin(angle) * r);
            result = "The Citadel jumps to " + target.getName() + ".";
        } else {
            Vector2f a = fleet.getLocationInHyperspace();
            Vector2f b = target.getLocation();
            float t = CitadelOps.DROP_MIN + (float) Math.random() * (CitadelOps.DROP_MAX - CitadelOps.DROP_MIN);
            dest = Global.getSector().getHyperspace().createToken(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t);
            result = "The jump collapses. The Citadel drops out in hyperspace, " + Math.round(t * 100f)
                    + "% of the way to " + target.getName() + ".";
        }
        LOG.info("tdso: red-line jump to " + target.getName() + (emergency ? " (emergency, fail chance "
                + failChance + ")" : "") + (failed ? " FAILED" : " ok"));
        Global.getSector().doHyperspaceTransition(fleet, fleet, new JumpPointAPI.JumpDestination(dest, target.getName()));
        Global.getSector().getCampaignUI().addMessage(result,
                failed ? Misc.getNegativeHighlightColor() : Misc.getPositiveHighlightColor());
        return result;
    }
}
