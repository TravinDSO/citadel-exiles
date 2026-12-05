package com.tdso.supercapitals.campaign.abilities;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.TradeRun;
import com.tdso.supercapitals.campaign.TradeRunDialog;

/** Sends the Citadel's freighter to sell cargo at a friendly market. */
public class TradeRunAbility extends InstantAbility {

    @Override
    protected void activateImpl() {
        CampaignFleetAPI fleet = getFleet();
        if (fleet == null || !fleet.isPlayerFleet()) return;
        Global.getSector().getCampaignUI().showInteractionDialog(new TradeRunDialog(), fleet);
    }

    @Override
    public boolean isUsable() {
        return getFleet() != null && TradeRun.get().blocker(getFleet()) == null && super.isUsable();
    }

    @Override
    public boolean hasTooltip() {
        return true;
    }

    @Override
    public void createTooltip(TooltipMakerAPI tooltip, boolean expanded) {
        tooltip.addTitle("Trade Run");
        tooltip.addPara("Send the freighter with up to %s of cargo to a friendly market within %s, to sell it at "
                + "base price. It flies alone: if hostiles catch it and win, they take the cargo.", 10f,
                Misc.getHighlightColor(), (int) TradeRun.CAPACITY + " units", (int) TradeRun.RANGE_LY + " light-years");
        String b = getFleet() == null ? null : TradeRun.get().blocker(getFleet());
        if (b != null) tooltip.addPara(b, Misc.getNegativeHighlightColor(), 10f);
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
