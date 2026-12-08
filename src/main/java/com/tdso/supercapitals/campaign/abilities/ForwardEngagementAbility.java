package com.tdso.supercapitals.campaign.abilities;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;
import com.tdso.supercapitals.campaign.ForwardEngagement;

/** Launches one of her fighter wings at the fleet the player is heading for; used again while it is out, recalls it. */
public class ForwardEngagementAbility extends InstantAbility {

    @Override
    protected void activateImpl() {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null || !fleet.isPlayerFleet()) return;
        CitadelOps ops = CitadelOps.get();
        if (ForwardEngagement.isOut(ops)) ForwardEngagement.recall(ops);
        else ForwardEngagement.launch(fleet);
    }

    @Override
    public boolean isUsable() {
        CampaignFleetAPI fleet = getFleet();
        CitadelOps ops = CitadelOps.get();
        if (fleet == null || ops == null || ops.terminal) return false;
        if (ForwardEngagement.isOut(ops)) return ForwardEngagement.canRecall(ops);
        return ForwardEngagement.blocker(fleet) == null && super.isUsable();
    }

    @Override
    public boolean hasTooltip() {
        return true;
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded) {
        java.awt.Color h = Misc.getHighlightColor();
        tooltip.addTitle("Forward Engagement");
        tooltip.addPara("Click a hostile fleet on the map to set course for it, then launch one of the Citadel's "
                + "fighter wings at it. The wing runs the target down and pins it, cutting its burn, for up to %s "
                + "while the Citadel catches up. When she engages, the wing rejoins her air group for the fight.",
                10f, h, (int) ForwardEngagement.HOLD_DAYS + " days");
        tooltip.addPara("Engage in time, or the wing is overwhelmed and lost: replacing it takes %s days and %s "
                + "supplies. Targets within %s units.", 10f, h, (int) ForwardEngagement.REBUILD_DAYS + "",
                (int) ForwardEngagement.LOSS_SUPPLIES + "", (int) ForwardEngagement.LAUNCH_RANGE + "");
        CampaignFleetAPI fleet = getFleet();
        CitadelOps ops = CitadelOps.get();
        if (fleet == null || ops == null) return;
        if (ForwardEngagement.isOut(ops)) {
            tooltip.addPara(ForwardEngagement.statusLine(ops) + ". Use again to recall it.", h, 10f);
            return;
        }
        String b = ForwardEngagement.blocker(fleet);
        if (b != null) {
            tooltip.addPara(b, Misc.getNegativeHighlightColor(), 10f);
            return;
        }
        CampaignFleetAPI t = ForwardEngagement.target(fleet);
        tooltip.addPara("Target: %s. The Citadel would reach it in about %s days at her current speed.", 10f, h,
                t.getName(), String.format("%.1f", ForwardEngagement.citadelEta(fleet, t)));
    }

    @Override
    protected void applyEffect(float amount, float level) {
    }

    @Override
    protected void deactivateImpl() {
    }

    @Override
    protected void cleanupImpl() {
    }
}
