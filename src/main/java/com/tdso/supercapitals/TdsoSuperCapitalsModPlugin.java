package com.tdso.supercapitals;

import com.fs.starfarer.api.BaseModPlugin;
import com.fs.starfarer.api.Global;
import com.tdso.supercapitals.campaign.CitadelCampaignScript;
import com.tdso.supercapitals.campaign.CitadelOps;
import com.tdso.supercapitals.campaign.RedLineIntel;
import com.tdso.supercapitals.campaign.Restoration;
import com.tdso.supercapitals.campaign.RestorationScript;
import org.apache.log4j.Logger;

public class TdsoSuperCapitalsModPlugin extends BaseModPlugin {

    private static final Logger LOG = Global.getLogger(TdsoSuperCapitalsModPlugin.class);

    @Override
    public void onGameLoad(boolean newGame) {
        Restoration r = Restoration.get();
        if (r != null && !r.complete && !Global.getSector().hasScript(RestorationScript.class)) {
            Global.getSector().addScript(new RestorationScript());
            LOG.info("tdso_supercapitals: restoration script re-attached");
        }
        if (!Global.getSector().hasScript(CitadelCampaignScript.class)) {
            Global.getSector().addScript(new CitadelCampaignScript());
        }
        // Citadel loss: watch battles, open the wreck's own dialog, replace the respawn if the fleet died with her.
        Global.getSector().addTransientListener(new com.tdso.supercapitals.campaign.wreck.CitadelLossListener());
        Global.getSector().unregisterPlugin(com.tdso.supercapitals.campaign.wreck.TdsoCampaignPlugin.ID);
        Global.getSector().registerPlugin(new com.tdso.supercapitals.campaign.wreck.TdsoCampaignPlugin());
        tagCitadels();

        if (CitadelOps.playerHasCitadel()) {
            CitadelCampaignScript.grantAbilities(true);
            RedLineIntel.ensure();
        }
        com.tdso.supercapitals.campaign.wreck.CitadelWreck w = com.tdso.supercapitals.campaign.wreck.CitadelWreck.get();
        if (w != null) LOG.info("tdso_supercapitals: Citadel wreck waiting to be reclaimed");
        LOG.info("tdso_supercapitals: loaded" + (r == null ? "" : ", restoration " + r.offlineCount() + " jobs left"));
    }

    /**
     * Belt and braces for older saves: the hull carries the UNBOARDABLE hint, but tag each Citadel's
     * variant as well so vanilla never offers it in the recovery screen.
     */
    private static void tagCitadels() {
        try {
            for (com.fs.starfarer.api.fleet.FleetMemberAPI m
                    : Global.getSector().getPlayerFleet().getFleetData().getMembersListCopy()) {
                if (CitadelOps.HULL_ID.equals(m.getHullId())
                        && !m.getVariant().hasTag(com.fs.starfarer.api.impl.campaign.ids.Tags.VARIANT_UNBOARDABLE)) {
                    m.getVariant().addTag(com.fs.starfarer.api.impl.campaign.ids.Tags.VARIANT_UNBOARDABLE);
                }
            }
        } catch (Throwable t) {
            LOG.warn("tdso_supercapitals: could not tag the Citadel", t);
        }
    }
}
