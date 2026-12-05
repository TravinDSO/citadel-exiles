package com.tdso.supercapitals.campaign.abilities;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;
import com.tdso.supercapitals.campaign.HyperJump;
import com.tdso.supercapitals.campaign.HyperJumpDialog;

import java.awt.Color;

/** Jumps the fleet into hyperspace at the course set on the map, once the drive is charged. */
public class HyperJumpAbility extends InstantAbility {

    @Override
    protected void activateImpl() {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null || !fleet.isPlayerFleet()) return;
        Global.getSector().getCampaignUI().showInteractionDialog(new HyperJumpDialog(), fleet);
    }

    @Override
    public boolean isUsable() {
        CampaignFleetAPI fleet = getFleet();
        CitadelOps ops = CitadelOps.get();
        return fleet != null && ops != null && !ops.terminal && ops.isCharged()
                && CitadelOps.findCitadel(fleet) != null && super.isUsable();
    }

    @Override
    public boolean hasTooltip() {
        return true;
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded) {
        CampaignFleetAPI fleet = getFleet();
        Color h = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        tooltip.addTitle("Hyperspace Jump");
        tooltip.addPara("Set a course on the map, then use the charged jump drive to come out in hyperspace at "
                + "that destination. Costs the full charge, %s CR and fuel for the distance.", 10f, h,
                Math.round(CitadelOps.JUMP_CR_COST * 100f) + "%");
        tooltip.addPara("Within the drive's range it is safe. Beyond it, the chance of success is range / "
                + "distance. A failure drops the fleet at the edge of range, and the same share of her systems as "
                + "the chance of failure, and the jump drive itself, take that share of a full repair's worth of "
                + "damage.", 10f);
        tooltip.addPara("Works from inside hyperspace too: charge the drive in a storm, then jump across it.",
                Misc.getGrayColor(), 10f);
        if (fleet == null) return;
        String blocker = HyperJump.blocker(fleet);
        SectorEntityToken target = HyperJump.target();
        if (target != null) {
            float distance = HyperJump.distanceLY(fleet, target);
            float range = CitadelOps.fullRangeLY(fleet);
            float chance = HyperJump.successChance(distance, range);
            tooltip.addPara("Course: %s, %s. Range %s.", 10f, h, HyperJump.describe(target),
                    String.format("%.1f light-years", distance), String.format("%.1f light-years", range));
            if (chance >= 1f) {
                tooltip.addPara("Within range: safe.", Misc.getPositiveHighlightColor(), 3f);
            } else {
                tooltip.addPara("Chance of success: %s.", 3f, bad, Math.round(chance * 100f) + "%");
            }
        }
        if (blocker != null) tooltip.addPara(blocker, bad, 10f);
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
