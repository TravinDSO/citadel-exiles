package com.tdso.supercapitals.campaign.wreck;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCampaignEventListener;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;

/** Watches the player's battles for the Citadel going down. Added (transient) on every game load. */
public class CitadelLossListener extends BaseCampaignEventListener {

    public CitadelLossListener() {
        super(false);
    }

    @Override
    public void reportBattleOccurred(CampaignFleetAPI primaryWinner, BattleAPI battle) {
        if (battle == null || !battle.isPlayerInvolved()) return;
        try {
            CitadelWreck.checkAfterBattle();
        } catch (Throwable t) {
            Global.getLogger(CitadelLossListener.class).error("tdso: Citadel loss check failed", t);
        }
    }
}
