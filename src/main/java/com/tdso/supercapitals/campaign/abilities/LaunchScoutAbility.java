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
        Global.getSector().getCampaignUI().showInteractionDialog(
                new SystemPickerDialog(SystemPickerDialog.Mode.SCOUT), fleet);
    }

    @Override
    public boolean isUsable() {
        CampaignFleetAPI fleet = getFleet();
        CitadelOps ops = CitadelOps.get();
        return fleet != null && ops != null && !ops.terminal && !ops.isScoutOut() && ops.scoutCooldown <= 0f
                && CitadelOps.findCitadel(fleet) != null && super.isUsable();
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
        if (ops.isScoutOut()) {
            tooltip.addPara("The wing is out" + (ops.scoutTargetName == null ? "" : ", headed for "
                    + ops.scoutTargetName) + (ops.scoutReturning ? " (returning)" : "") + ".", h, 10f);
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
