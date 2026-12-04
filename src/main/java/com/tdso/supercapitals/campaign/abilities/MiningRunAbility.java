package com.tdso.supercapitals.campaign.abilities;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.impl.campaign.abilities.BaseToggleAbility;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;

import java.awt.Color;

/** Toggle: the fleet stops and the crews mine the asteroids for supplies instead of making field repairs. */
public class MiningRunAbility extends BaseToggleAbility {

    @Override
    protected void activateImpl() {
    }

    @Override
    protected void applyEffect(float amount, float level) {
        CampaignFleetAPI fleet = getFleet();
        if (fleet != null && level > 0f) fleet.goSlowOneFrame(true);
    }

    @Override
    protected void deactivateImpl() {
    }

    @Override
    protected void cleanupImpl() {
    }

    @Override
    public boolean isUsable() {
        CampaignFleetAPI fleet = getFleet();
        if (isActive()) return true;
        return fleet != null && !fleet.isInHyperspace() && CitadelOps.findCitadel(fleet) != null && super.isUsable();
    }

    @Override
    public boolean hasTooltip() {
        return true;
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded) {
        Color h = Misc.getHighlightColor();
        tooltip.addTitle("Mining Run");
        tooltip.addPara("The fleet stops while the Citadel's crews cut ore from an asteroid belt, field or ring "
                + "and turn it into supplies: %s a day, wearing out %s heavy machinery a day. Needs at least %s "
                + "heavy machinery as tools.", 10f, h,
                "" + (int) CitadelOps.MINING_SUPPLIES_PER_DAY, "" + CitadelOps.MINING_MACHINERY_WEAR_PER_DAY,
                "" + (int) CitadelOps.MINING_MACHINERY_REQUIRED);
        tooltip.addPara("Slow, crude work, the worst mining in the Sector. While the crews are mining, field repairs "
                + "stop.", Misc.getGrayColor(), 10f);
        CampaignFleetAPI fleet = getFleet();
        CitadelOps ops = CitadelOps.get();
        if (fleet == null || ops == null) return;
        String rocks = CitadelOps.asteroidsHere(fleet);
        if (isActive() && ops.miningStatus != null && !ops.miningStatus.isEmpty()) {
            tooltip.addPara("%s", 10f, h, ops.miningStatus);
        } else if (rocks != null) {
            tooltip.addPara("Asteroids here: " + rocks + ".", Misc.getPositiveHighlightColor(), 10f);
        } else {
            tooltip.addPara("No asteroids here.", Misc.getNegativeHighlightColor(), 10f);
        }
    }
}
