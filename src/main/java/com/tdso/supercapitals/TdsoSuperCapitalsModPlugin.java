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
    public void onApplicationLoad() {
        com.tdso.supercapitals.campaign.WormholeTechConfig.reload();
    }

    @Override
    public void onGameLoad(boolean newGame) {
        Restoration.migrate();
        com.tdso.supercapitals.campaign.SystemDamage.clear();
        if (!Global.getSector().hasScript(RestorationScript.class)) {
            Global.getSector().addScript(new RestorationScript());
            LOG.info("tdso_supercapitals: restoration script attached");
        }
        if (!Global.getSector().hasScript(CitadelCampaignScript.class)) {
            Global.getSector().addScript(new CitadelCampaignScript());
        }
        // Citadel loss: watch battles, open the wreck's own dialog, replace the respawn if the fleet died with her.
        Global.getSector().addTransientListener(new com.tdso.supercapitals.campaign.wreck.CitadelLossListener());
        // The Citadel status panel (on-screen display and its buttons).
        com.tdso.supercapitals.campaign.ui.CitadelPanel.register();
        // Trade run: beating the thief that robbed the freighter gets the cargo back.
        Global.getSector().addTransientListener(new com.tdso.supercapitals.campaign.TradeRun.RecoveryListener());
        // The Pale Wake infestation (wormhole start): its script, battle hook and test-build cheat key.
        if (!Global.getSector().hasScript(com.tdso.supercapitals.campaign.wake.WakeScript.class)) {
            Global.getSector().addScript(new com.tdso.supercapitals.campaign.wake.WakeScript());
        }
        Global.getSector().addTransientListener(new com.tdso.supercapitals.campaign.wake.WakeBattleListener());
        Global.getSector().getListenerManager().addListener(new com.tdso.supercapitals.campaign.wake.WakeDebug.Hotkey(), true);
        if (com.tdso.supercapitals.campaign.wake.WakeState.peek() != null
                && com.tdso.supercapitals.campaign.wake.WakeState.peek().seeded) {
            com.tdso.supercapitals.campaign.wake.WakeIntel.ensure();            if (com.tdso.supercapitals.campaign.wake.WakeState.peek().supernovas > 0) {
                com.tdso.supercapitals.campaign.wake.Supernova.scrubOrphans();
            }
        }
        Global.getSector().unregisterPlugin(com.tdso.supercapitals.campaign.wreck.TdsoCampaignPlugin.ID);
        Global.getSector().registerPlugin(new com.tdso.supercapitals.campaign.wreck.TdsoCampaignPlugin());
        tagCitadels();
        stripOldPermaMod();
        fixWeaponGroups();
        refreshRepairRecords();

        if (CitadelOps.playerHasCitadel()) {
            CitadelCampaignScript.grantAbilities(true);
            RedLineIntel.ensure();
            com.tdso.supercapitals.campaign.RestorationIntel.ensure();
        }
        com.tdso.supercapitals.campaign.wreck.CitadelWreck w = com.tdso.supercapitals.campaign.wreck.CitadelWreck.get();
        if (w != null) LOG.info("tdso_supercapitals: Citadel wreck waiting to be reclaimed");
        LOG.info("tdso_supercapitals: loaded, " + Restoration.registry().size() + " Citadel repair records");
    }

    /**
     * Before v0.16 the wormhole start added Wormhole Tech (then "Wormhole Damage") as a perma-mod and
     * removed it when repairs were done. It is now built into every Citadel hull, so drop the old copy.
     */
    private static void stripOldPermaMod() {
        try {
            java.util.List<com.fs.starfarer.api.fleet.FleetMemberAPI> members =
                    new java.util.ArrayList<>(Global.getSector().getPlayerFleet().getFleetData().getMembersListCopy());
            com.tdso.supercapitals.campaign.wreck.CitadelWreck w = com.tdso.supercapitals.campaign.wreck.CitadelWreck.get();
            if (w != null && w.member != null) members.add(w.member);
            for (com.fs.starfarer.api.fleet.FleetMemberAPI m : members) {
                if (CitadelOps.isCitadel(m) && m.getVariant().getPermaMods().contains(Restoration.HULLMOD)) {
                    m.getVariant().removePermaMod(Restoration.HULLMOD);
                    m.updateStats();
                }
            }
        } catch (Throwable t) {
            LOG.warn("tdso_supercapitals: could not update the Wormhole Tech mod on older saves", t);
        }
    }

    /** The game's weapon group screen only handles this many groups; more crashes the refit screen. */
    static final int MAX_WEAPON_GROUPS = 7;

    /**
     * Older Citadel variants had 8 weapon groups (flak and PD Vulcans apart). Saves keep their own copy of
     * each ship's loadout, so fixing the variant files isn't enough: fold any group past the 7th into the 7th,
     * for Citadels in the fleet, her wreck, and storage.
     */
    private static void fixWeaponGroups() {
        try {
            java.util.List<com.fs.starfarer.api.fleet.FleetMemberAPI> members =
                    new java.util.ArrayList<>(Global.getSector().getPlayerFleet().getFleetData().getMembersListCopy());
            com.tdso.supercapitals.campaign.wreck.CitadelWreck w = com.tdso.supercapitals.campaign.wreck.CitadelWreck.get();
            if (w != null && w.member != null) members.add(w.member);
            for (com.fs.starfarer.api.campaign.econ.MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
                com.fs.starfarer.api.campaign.econ.SubmarketAPI storage = market.getSubmarket(
                        com.fs.starfarer.api.impl.campaign.ids.Submarkets.SUBMARKET_STORAGE);
                if (storage != null && storage.getCargo() != null && storage.getCargo().getMothballedShips() != null) {
                    members.addAll(storage.getCargo().getMothballedShips().getMembersListCopy());
                }
            }
            for (com.fs.starfarer.api.fleet.FleetMemberAPI m : members) {
                if (!CitadelOps.isCitadel(m)) continue;
                java.util.List<com.fs.starfarer.api.loading.WeaponGroupSpec> groups = m.getVariant().getWeaponGroups();
                if (groups.size() <= MAX_WEAPON_GROUPS) continue;
                int before = groups.size();
                com.fs.starfarer.api.loading.WeaponGroupSpec keep = groups.get(MAX_WEAPON_GROUPS - 1);
                while (groups.size() > MAX_WEAPON_GROUPS) {
                    com.fs.starfarer.api.loading.WeaponGroupSpec extra = groups.remove(groups.size() - 1);
                    for (String slot : extra.getSlots()) {
                        if (!keep.getSlots().contains(slot)) keep.addSlot(slot);
                    }
                }
                LOG.info("tdso_supercapitals: " + m.getShipName() + " had " + before + " weapon groups; folded into "
                        + MAX_WEAPON_GROUPS);
            }
        } catch (Throwable t) {
            LOG.warn("tdso_supercapitals: could not fix the Citadel's weapon groups", t);
        }
    }

    /** Fills in each record's bay count from her hull, then relabels bays so offline ones are the last bays. */
    private static void refreshRepairRecords() {
        try {
            for (com.fs.starfarer.api.fleet.FleetMemberAPI m
                    : Global.getSector().getPlayerFleet().getFleetData().getMembersListCopy()) {
                if (CitadelOps.isCitadel(m) && Restoration.registry().containsKey(m.getId())) Restoration.getOrCreate(m);
            }
            Restoration.normalizeAll();
        } catch (Throwable t) {
            LOG.warn("tdso_supercapitals: could not refresh the Citadel repair records", t);
        }
    }

    /**
     * Belt and braces for older saves: the hull carries the UNBOARDABLE hint, but tag each Citadel's
     * variant as well so vanilla never offers it in the recovery screen.
     */
    private static void tagCitadels() {
        try {
            for (com.fs.starfarer.api.fleet.FleetMemberAPI m
                    : Global.getSector().getPlayerFleet().getFleetData().getMembersListCopy()) {
                if (CitadelOps.isCitadel(m)
                        && !m.getVariant().hasTag(com.fs.starfarer.api.impl.campaign.ids.Tags.VARIANT_UNBOARDABLE)) {
                    m.getVariant().addTag(com.fs.starfarer.api.impl.campaign.ids.Tags.VARIANT_UNBOARDABLE);
                }
            }
        } catch (Throwable t) {
            LOG.warn("tdso_supercapitals: could not tag the Citadel", t);
        }
    }
}
