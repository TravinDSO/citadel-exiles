package com.tdso.supercapitals.campaign.abilities;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.impl.campaign.abilities.BaseToggleAbility;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelCampaignScript;
import com.tdso.supercapitals.campaign.CitadelOps;

import java.awt.Color;

/** Toggle: while the fleet holds still, the air group flies picket patrols (effect applied by the campaign script). */
public class PicketScreenAbility extends BaseToggleAbility {

    @Override
    protected void activateImpl() {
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

    @Override
    public boolean isUsable() {
        CampaignFleetAPI fleet = getFleet();
        if (isActive()) return true;
        CitadelOps ops = CitadelOps.peek();
        if (ops != null && ops.terminal) return false;
        return fleet != null && CitadelOps.findCitadel(fleet) != null
                && CitadelOps.sysStrength(fleet, com.tdso.supercapitals.campaign.Restoration.PICKET_CONTROL) > 0f
                && super.isUsable();
    }

    @Override
    public boolean hasTooltip() {
        return true;
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded) {
        Color h = Misc.getHighlightColor();
        tooltip.addTitle("Picket Screen");
        tooltip.addPara("While the fleet holds position in a star system, the Citadel's fighters fly patrols "
                + "around it: sensor range up to %s, scaled by how many fighter bays are online. Costs %s supply "
                + "a day while working. Runs alongside any crew duty.", 10f, h,
                "+" + (int) CitadelOps.PICKET_SENSOR_PERCENT + "%", "" + (int) CitadelOps.PICKET_SUPPLIES_PER_DAY);
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null) return;
        float strength = CitadelCampaignScript.picketStrength(fleet);
        tooltip.addPara("With the bays online now: %s sensor range.", 10f, h,
                "+" + Math.round(CitadelOps.PICKET_SENSOR_PERCENT * strength) + "%");
        if (isActive()) {
            if (CitadelCampaignScript.picketWorking(fleet)) {
                tooltip.addPara("Patrols are out.", Misc.getPositiveHighlightColor(), 3f);
            } else {
                tooltip.addPara("Patrols recalled until the fleet holds position in a star system.",
                        Misc.getGrayColor(), 3f);
            }
        }
    }
}
