package com.tdso.supercapitals.campaign.wreck;

import com.fs.starfarer.api.PluginPick;
import com.fs.starfarer.api.campaign.BaseCampaignPlugin;
import com.fs.starfarer.api.campaign.CampaignPlugin;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.SectorEntityToken;

/**
 * Opens the Citadel wreck's own dialog instead of the usual salvage screen, and replaces the game's
 * respawn when the whole fleet went down with the Citadel. Registered (transient) on every game load.
 */
public class TdsoCampaignPlugin extends BaseCampaignPlugin {

    public static final String ID = "tdso_campaign_plugin";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public boolean isTransient() {
        return true;
    }

    @Override
    public PluginPick<InteractionDialogPlugin> pickInteractionDialogPlugin(SectorEntityToken target) {
        if (target != null && target.hasTag(CitadelWreck.WRECK_TAG)) {
            return new PluginPick<InteractionDialogPlugin>(new WreckDialog(), CampaignPlugin.PickPriority.MOD_SPECIFIC);
        }
        return null;
    }

    @Override
    public PluginPick<InteractionDialogPlugin> pickRespawnPlugin() {
        CitadelWreck w = CitadelWreck.get();
        if (w != null && w.respawnPending) {
            return new PluginPick<InteractionDialogPlugin>(new LifeboatRespawnDialog(),
                    CampaignPlugin.PickPriority.MOD_SPECIFIC);
        }
        return null;
    }
}
