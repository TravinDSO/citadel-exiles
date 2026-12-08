package com.tdso.supercapitals.campaign.abilities;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.impl.campaign.abilities.BaseDurationAbility;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;
import com.tdso.supercapitals.campaign.SystemPickerDialog;

import java.awt.Color;

/** Opens the destination picker once the jump drive is charged. */
public class RedLineJumpAbility extends InstantAbility {

    @Override
    protected void activateImpl() {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null || !fleet.isPlayerFleet()) return;
        Global.getSector().getCampaignUI().showInteractionDialog(
                new SystemPickerDialog(SystemPickerDialog.Mode.JUMP), fleet);
    }

    @Override
    public boolean isUsable() {
        CampaignFleetAPI fleet = getFleet();
        CitadelOps ops = CitadelOps.get();
        return fleet != null && ops != null && !ops.terminal && (ops.isCharged() || ops.canEmergencyJump())
                && CitadelOps.findCitadel(fleet) != null
                && CitadelOps.driveStrength(CitadelOps.findCitadel(fleet)) > 0f && super.isUsable();
    }

    // The button fills up as the drive charges: orange while only an emergency jump (or nothing)
    // is possible, then the bar disappears and the button lights up when fully charged.
    @Override
    public boolean showProgressIndicator() {
        CitadelOps ops = CitadelOps.get();
        return ops != null && !ops.isCharged() && ops.jumpCharge > 0f;
    }

    @Override
    public float getProgressFraction() {
        CitadelOps ops = CitadelOps.get();
        return ops == null ? 0f : ops.chargeFraction();
    }

    @Override
    public Color getProgressColor() {
        CitadelOps ops = CitadelOps.get();
        if (ops != null && ops.canEmergencyJump()) return new Color(255, 160, 40, 200);
        return new Color(150, 150, 150, 200);
    }

    @Override
    public boolean hasTooltip() {
        return true;
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded) {
        CampaignFleetAPI fleet = getFleet();
        CitadelOps ops = CitadelOps.get();
        Color h = Misc.getHighlightColor();
        tooltip.addTitle("Red Line Jump");
        tooltip.addPara("Jump the fleet straight to another star system. Range (the red line) is %s at full "
                + "combat readiness, falling to %s at half readiness or less. Each jump costs the Citadel %s CR "
                + "and the fuel you would burn flying that distance.", 10f, h,
                (int) CitadelOps.RANGE_MAX_LY + " light-years", (int) CitadelOps.RANGE_MIN_LY + "",
                Math.round(CitadelOps.JUMP_CR_COST * 100f) + "%");
        tooltip.addPara("The drive charges over %s while the fleet holds still just outside a star's corona. "
                + "Moving away pauses the charge. In hyperspace it charges only inside a storm, and the jump "
                + "can be made from there.", 10f, h, (int) CitadelOps.CHARGE_DAYS + " days");
        tooltip.addPara("Passive charge: every light-year flown through hyperspace adds %s, anywhere, while the "
                + "drive is online.", 10f, h, Math.round(CitadelOps.PASSIVE_CHARGE_PER_LY * 100f) + "%");
        tooltip.addPara("Emergency jump: from %s charge, jump up to %s. The less charge, the more likely the jump "
                + "collapses and drops the fleet into hyperspace part way. Costs %s CR.", 10f, h,
                Math.round(CitadelOps.EMERGENCY_MIN_CHARGE * 100f) + "%",
                (int) CitadelOps.EMERGENCY_RANGE_LY + " light-years",
                Math.round(CitadelOps.EMERGENCY_CR_COST * 100f) + "%");
        if (ops == null || fleet == null) return;
        if (ops.terminal) {
            tooltip.addPara("%s", 10f, Misc.getNegativeHighlightColor(),
                    com.tdso.supercapitals.campaign.wreck.Terminal.status(fleet, ops) + " The jump drive is offline until then.");
            return;
        }
        tooltip.addPara("Range at current readiness: %s", 10f, h,
                String.format("%.1f light-years", CitadelOps.fullRangeLY(fleet)));
        float drive = CitadelOps.driveStrength(CitadelOps.findCitadel(fleet));
        if (drive <= 0f) {
            tooltip.addPara("The jump drive is offline: field repairs (Restoration duty) bring it back to 60%, a dock does the rest.",
                    Misc.getNegativeHighlightColor(), 3f);
        } else if (drive < 1f) {
            tooltip.addPara("The jump drive is damaged: working at %s, so range is cut to match.", 3f,
                    Misc.getNegativeHighlightColor(), Math.round(drive * 100f) + "%");
        }
        if (ops.isCharged()) {
            tooltip.addPara("Charged and ready.", Misc.getPositiveHighlightColor(), 3f);
        } else {
            tooltip.addPara("Charge: %s", 3f, h, Math.round(100f * ops.chargeFraction()) + "%");
            if (ops.canEmergencyJump()) {
                tooltip.addPara("Emergency jump possible: %s chance to fall short.", 3f,
                        Misc.getNegativeHighlightColor(), Math.round(100f * ops.emergencyFailChance()) + "%");
            }
            String blocker = CitadelOps.chargeBlocker(fleet);
            if (blocker == null) tooltip.addPara("Charging.", Misc.getPositiveHighlightColor(), 3f);
            else tooltip.addPara(blocker, Misc.getNegativeHighlightColor(), 3f);
        }
        tooltip.addPara("In hyperspace the Citadel can only make burn %s.", 10f, Misc.getGrayColor(), h,
                "" + Math.round(5 * CitadelOps.HYPER_BURN_MULT));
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
