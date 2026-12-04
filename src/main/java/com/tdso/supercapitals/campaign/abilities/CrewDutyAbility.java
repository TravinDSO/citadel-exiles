package com.tdso.supercapitals.campaign.abilities;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.impl.campaign.abilities.BaseDurationAbility;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;
import com.tdso.supercapitals.campaign.CrewDutyDialog;

/** Opens the crew duty menu; the tooltip shows the current duty and how it's going. */
public class CrewDutyAbility extends InstantAbility {

    @Override
    protected void activateImpl() {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null || !fleet.isPlayerFleet()) return;
        Global.getSector().getCampaignUI().showInteractionDialog(new CrewDutyDialog(), fleet);
    }

    @Override
    public boolean isUsable() {
        CampaignFleetAPI fleet = getFleet();
        return fleet != null && CitadelOps.findCitadel(fleet) != null && super.isUsable();
    }

    @Override
    public boolean hasTooltip() {
        return true;
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded) {
        tooltip.addTitle("Crew Duty");
        tooltip.addPara("Choose what the Citadel's crews work on each day: Restoration, mining, fuel skimming, "
                + "readiness drills, fabrication, survey prep or refining. Only one at a time; Restoration in the field pauses while "
                + "they're on anything else.", 10f);
        CitadelOps ops = CitadelOps.get();
        if (ops == null) return;
        tooltip.addPara("Current duty: %s", 10f, Misc.getHighlightColor(), CitadelOps.dutyName(ops.duty()));
        if (ops.dutyStatus != null && !ops.dutyStatus.isEmpty()) {
            tooltip.addPara("%s", 3f, Misc.getGrayColor(), ops.dutyStatus);
        }
        if (getFleet() != null && (CitadelOps.DUTY_MINING.equals(ops.duty()) || (CitadelOps.DUTY_REPAIRS.equals(ops.duty())
                && com.tdso.supercapitals.campaign.PlanetMining.planetHere(getFleet()) != null))) {
            com.tdso.supercapitals.campaign.MiningPlan.forDuty(getFleet(), ops.duty()).addTo(tooltip, 10f);
        }
        tooltip.addPara("Spare airframes: %s / %s", 3f, Misc.getHighlightColor(), "" + ops.airframes,
                "" + CitadelOps.AIRFRAMES_MAX);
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
