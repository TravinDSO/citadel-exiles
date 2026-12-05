package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.Map;

/** Confirms a Hyperspace Jump: where, how far, the odds, and what a failure costs. */
public class HyperJumpDialog implements InteractionDialogPlugin {

    private static final String JUMP = "tdso_hyper_jump_go";
    private static final String CLOSE = "tdso_close";
    private InteractionDialogAPI dialog;

    public void init(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        dialog.setPromptText("");
        show();
    }

    private void show() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        TextPanelAPI text = dialog.getTextPanel();
        OptionPanelAPI opts = dialog.getOptionPanel();
        Color h = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        opts.clearOptions();

        text.addPara("The drive can throw the fleet into hyperspace at the course you set on the map, instead of "
                + "into a star system.");
        String blocker = HyperJump.blocker(fleet);
        SectorEntityToken target = HyperJump.target();
        if (target != null) {
            float distance = HyperJump.distanceLY(fleet, target);
            float range = CitadelOps.fullRangeLY(fleet);
            float chance = HyperJump.successChance(distance, range);
            text.addPara("Destination: %s, %s away. Drive range: %s.", h, HyperJump.describe(target),
                    String.format("%.1f light-years", distance), String.format("%.1f light-years", range));
            text.addPara("Cost: the full charge, %s CR and %s fuel.", h,
                    Math.round(CitadelOps.JUMP_CR_COST * 100f) + "%", "" + (int) HyperJump.fuelCost(fleet, distance));
            if (chance >= 1f) {
                text.addPara("Within range: the jump is safe.", Misc.getPositiveHighlightColor());
            } else if (chance > 0f) {
                float fail = 1f - chance;
                int systems = Restoration.SYSTEMS.length + CitadelOps.findCitadel(fleet).getHullSpec().getFighterBays();
                int hits = Math.max(1, Math.round(fail * systems));
                text.addPara("Beyond range: %s chance of success.", bad, Math.round(chance * 100f) + "%");
                text.addPara("If it fails (%s), she drops out at the edge of the drive's range, and the overloaded "
                        + "drive tears through her: about %s of her %s systems (each fighter bay counts as one) and the "
                        + "jump drive itself take %s of a full repair's worth of damage. Badly damaged systems go "
                        + "offline; the drive and the heavier systems need a dock.", bad,
                        Math.round(fail * 100f) + "%", "" + hits, "" + systems, Math.round(fail * 100f) + "%");
            }
        }
        if (blocker != null) {
            text.addPara(blocker, bad);
        } else {
            opts.addOption("Jump", JUMP);
        }
        opts.addOption("Cancel", CLOSE);
        opts.setShortcut(CLOSE, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    public void optionSelected(String optionText, Object optionData) {
        if (JUMP.equals(optionData)) {
            String blocker = HyperJump.blocker(Global.getSector().getPlayerFleet());
            dialog.dismiss();
            if (blocker == null) HyperJump.execute(Global.getSector().getPlayerFleet());
            return;
        }
        dialog.dismiss();
    }

    public void optionMousedOver(String optionText, Object optionData) {
    }

    public void advance(float amount) {
    }

    public void backFromEngagement(EngagementResultAPI battleResult) {
    }

    public Object getContext() {
        return null;
    }

    public Map<String, MemoryAPI> getMemoryMap() {
        return null;
    }
}
