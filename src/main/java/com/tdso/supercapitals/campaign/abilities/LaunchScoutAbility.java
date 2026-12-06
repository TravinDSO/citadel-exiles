package com.tdso.supercapitals.campaign.abilities;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.impl.campaign.abilities.BaseDurationAbility;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;
import com.tdso.supercapitals.campaign.SystemPickerDialog;

import java.awt.Color;

/** Sends the Citadel's scout wing to survey a nearby system. */
public class LaunchScoutAbility extends InstantAbility {

    @Override
    protected void activateImpl() {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null || !fleet.isPlayerFleet()) return;
        CitadelOps ops = CitadelOps.get();
        if (ops != null && ops.isScoutOut()) {
            // Out already: the button calls it back.
            com.tdso.supercapitals.campaign.ScoutMission.recall(ops);
            return;
        }
        Global.getSector().getCampaignUI().showInteractionDialog(
                new SystemPickerDialog(SystemPickerDialog.Mode.SCOUT), fleet);
    }

    @Override
    public boolean isUsable() {
        CampaignFleetAPI fleet = getFleet();
        CitadelOps ops = CitadelOps.get();
        if (fleet == null || ops == null || ops.terminal) return false;
        if (ops.isScoutOut()) return com.tdso.supercapitals.campaign.ScoutMission.canRecall(ops);
        return ops.scoutCooldown <= 0f && CitadelOps.findCitadel(fleet) != null
                && CitadelOps.sysStrength(fleet, com.tdso.supercapitals.campaign.Restoration.SCOUT_HANGAR) > 0f
                && super.isUsable();
    }

    @Override
    public boolean hasTooltip() {
        return true;
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded) {
        Color h = Misc.getHighlightColor();
        tooltip.addTitle("Launch Scout");
        tooltip.addPara("Send the Citadel's scout wing to sweep the system you're in, or another star system "
                + "within %s. It flies there, surveys it "
                + "for %s and flies back. The report (settlements, hostile fleets, salvage, asteroids and a "
                + "preliminary survey of every planet) appears on the Intel screen.", 10f, h,
                (int) CitadelOps.SCOUT_RANGE_LY + " light-years", (int) CitadelOps.SCOUT_SURVEY_DAYS + " days");
        tooltip.addPara("Sweeping the system you're in, it flies a loop instead and reports finds as it goes: "
                + "salvage, derelicts, caches and structures are marked on the map, and hidden things are uncovered "
                + "with luck, so another pass may turn up more. It keeps clear of anything hostile (but uncovers it) "
                + "and runs straight home if chased.", 10f);
        tooltip.addPara("The wing can be caught. Losing it costs %s supplies and %s days to rebuild.", 10f,
                Misc.getGrayColor(), h, (int) CitadelOps.SCOUT_LOSS_SUPPLIES + "",
                (int) CitadelOps.SCOUT_REBUILD_DAYS + "");
        CitadelOps ops = CitadelOps.get();
        if (ops == null) return;
        if (ops.terminal) {
            tooltip.addPara("The bays are offline until her systems are back online.",
                    Misc.getNegativeHighlightColor(), 10f);
            return;
        }
        if (!ops.isScoutOut() && CitadelOps.sysStrength(getFleet(),
                com.tdso.supercapitals.campaign.Restoration.SCOUT_HANGAR) <= 0f) {
            tooltip.addPara("The scout hangar is offline: repair it under Restoration.",
                    Misc.getNegativeHighlightColor(), 10f);
            return;
        }
        if (ops.isScoutOut()) {
            tooltip.addPara("The wing is out" + (ops.scoutTargetName == null ? "" : ", headed for "
                    + ops.scoutTargetName) + (ops.scoutReturning ? " (returning)" : "") + ".", h, 10f);
            if (!ops.scoutReturning) tooltip.addPara("Use again to recall it: it flies straight back to the Citadel.",
                    Misc.getGrayColor(), 3f);
        } else if (ops.scoutCooldown > 0f) {
            tooltip.addPara("Ready in %s days.", 10f, h, "" + (int) Math.ceil(ops.scoutCooldown));
        } else {
            tooltip.addPara("Ready to launch.", Misc.getPositiveHighlightColor(), 10f);
        }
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
