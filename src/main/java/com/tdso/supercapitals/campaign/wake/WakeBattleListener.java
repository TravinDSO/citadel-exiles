package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.campaign.BaseCampaignEventListener;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;

/** Beating a spore carrier in battle cleans it. Transient: registered on every game load. */
public class WakeBattleListener extends BaseCampaignEventListener {

    public WakeBattleListener() {
        super(false);
    }

    @Override
    public void reportBattleFinished(CampaignFleetAPI primaryWinner, BattleAPI battle) {
        if (battle == null || !battle.isPlayerInvolved()) return;
        // Only a win cleans them: a carrier that beat or drove off the player keeps its spores.
        if (primaryWinner == null || !battle.isOnPlayerSide(primaryWinner)) return;
        for (CampaignFleetAPI f : battle.getNonPlayerSideSnapshot()) {
            if (WakeScript.isCarrier(f)) WakeScript.clean(f);
        }
    }
}
