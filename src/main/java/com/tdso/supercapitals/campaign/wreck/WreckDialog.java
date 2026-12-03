package com.tdso.supercapitals.campaign.wreck;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.util.Misc;
import org.lwjgl.input.Keyboard;

import java.awt.Color;
import java.util.Map;

/** The Citadel wreck: only the player's fleet can reclaim her. */
public class WreckDialog implements InteractionDialogPlugin {

    private static final String RECLAIM = "tdso_reclaim";
    private static final String EMERGENCY = "tdso_reclaim_emergency";
    private static final String LEAVE = "tdso_leave";
    private InteractionDialogAPI dialog;

    public void init(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        CitadelWreck w = CitadelWreck.get();
        TextPanelAPI text = dialog.getTextPanel();
        if (w == null || w.member == null) {
            text.addPara("Scattered debris. Nothing here can be reclaimed.");
            leaveOnly();
            return;
        }
        try {
            dialog.getVisualPanel().showFleetMemberInfo(w.member);
        } catch (Throwable ignored) {
        }
        Color h = Misc.getHighlightColor();
        text.addPara("The wreck of the %s drifts where she fell, dark and cold. Nothing built in this galaxy "
                + "knows what to make of her; no one else has touched her.", h, w.member.getShipName());
        text.addPara("The keel is sound. The crews can seal her hull and restart her reactors on minimum power. "
                + "She comes back terminal: no jump drive, bays or work crews, limping at burn %s, and so dark "
                + "she is nearly impossible to detect. In a star system the crews bring her systems back online.",
                h, "" + (int) Terminal.LIMP_BURN);
        text.addPara("With %s supplies and %s heavy machinery she comes back with %s of her hull and needs %s "
                + "in a star system. Without them the crews strip what they need from the wreck itself: %s hull "
                + "and %s.", h,
                "" + (int) CitadelWreck.RECLAIM_SUPPLIES, "" + (int) CitadelWreck.RECLAIM_MACHINERY,
                Math.round(CitadelWreck.RECLAIM_HULL * 100f) + "%", (int) Terminal.ONLINE_DAYS_SUPPLIED + " days",
                Math.round(Terminal.EMERGENCY_HULL * 100f) + "%", (int) Terminal.ONLINE_DAYS_EMERGENCY + " days");
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        String blocker = CitadelWreck.reclaimBlocker(fleet);
        OptionPanelAPI opts = dialog.getOptionPanel();
        opts.clearOptions();
        opts.addOption("Reboot the " + w.member.getShipName() + " with the fleet's supplies and machinery", RECLAIM);
        if (blocker != null) {
            opts.setEnabled(RECLAIM, false);
            opts.setTooltip(RECLAIM, blocker);
        }
        opts.addOption("Emergency reboot: strip the wreck for what she needs", EMERGENCY);
        opts.setTooltip(EMERGENCY, "Always possible. Costs nothing, but she comes back with "
                + Math.round(Terminal.EMERGENCY_HULL * 100f) + "% hull and needs "
                + (int) Terminal.ONLINE_DAYS_EMERGENCY + " days in a star system to bring her systems online.");
        opts.addOption("Leave", LEAVE);
        opts.setShortcut(LEAVE, Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    private void leaveOnly() {
        OptionPanelAPI opts = dialog.getOptionPanel();
        opts.clearOptions();
        opts.addOption("Leave", LEAVE);
        opts.setShortcut(LEAVE, Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    public void optionSelected(String optionText, Object optionData) {
        boolean paid = RECLAIM.equals(optionData);
        if (paid || EMERGENCY.equals(optionData)) {
            CitadelWreck w = CitadelWreck.get();
            String name = w != null && w.member != null ? w.member.getShipName() : "Citadel";
            CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
            if (!paid || CitadelWreck.reclaimBlocker(fleet) == null) {
                CitadelWreck.reclaim(fleet, paid);
                dialog.getTextPanel().addPara("Emergency lighting flickers on, deck by deck. The %s is back with "
                        + "the fleet, running dark. Limp her to a star system so the crews can bring her systems "
                        + "back online.", Misc.getPositiveHighlightColor(), name);
                leaveOnly();
                return;
            }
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
