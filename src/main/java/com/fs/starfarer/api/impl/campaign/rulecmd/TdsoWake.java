package com.fs.starfarer.api.impl.campaign.rulecmd;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;
import com.tdso.supercapitals.campaign.wake.Beacons;
import com.tdso.supercapitals.campaign.wake.WakeConfig;
import com.tdso.supercapitals.campaign.wake.WakeOverlayPlugin;
import com.tdso.supercapitals.campaign.wake.WakeScript;
import com.tdso.supercapitals.campaign.wake.WakeState;

import java.awt.Color;
import java.util.List;
import java.util.Map;

/**
 * Rules for the Pale Wake, at a planet, a stable location or a star:
 * <ul>
 * <li>{@code TdsoWake infected}: condition, the target is an infected planet.</li>
 * <li>{@code TdsoWake purgeMenu} / {@code purgeStart}: show the purge's cost, then start it.</li>
 * <li>{@code TdsoWake canInstall}: condition, a Wake Beacon can be installed here.</li>
 * <li>{@code TdsoWake install}: install it.</li>
 * </ul>
 */
public class TdsoWake extends BaseCommandPlugin {

    public static final String BACK = "tdsoWakeBack";

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
                           Map<String, MemoryAPI> memoryMap) {
        if (dialog == null || dialog.getInteractionTarget() == null || params.isEmpty()) return false;
        if (!WakeScript.running()) return false;
        String what = params.get(0).getString(memoryMap);
        SectorEntityToken target = dialog.getInteractionTarget();
        WakeState st = WakeState.get();
        switch (what) {
            case "infected":
                // Other factions' colonies are cleared with vanilla tactical bombardment (the Spore Colony target).
                return target instanceof PlanetAPI && st.isInfected((PlanetAPI) target)
                        && !WakeScript.usesTacticalBombard((PlanetAPI) target);
            case "purgeMenu":
                purgeMenu(dialog, st, (PlanetAPI) target);
                return true;
            case "purgeStart":
                purgeStart(dialog, st, (PlanetAPI) target);
                return true;
            case "canInstall":
                return Beacons.canInstallAt(target) && hasBeacon();
            case "install":
                install(dialog, target);
                return true;
            default:
                return false;
        }
    }

    private static boolean hasBeacon() {
        return Global.getSector().getPlayerFleet().getCargo().getCommodityQuantity(WakeConfig.BEACON_ITEM) >= 1f;
    }

    private static void purgeMenu(InteractionDialogAPI dialog, WakeState st, PlanetAPI p) {
        TextPanelAPI text = dialog.getTextPanel();
        OptionPanelAPI opts = dialog.getOptionPanel();
        Color h = Misc.getHighlightColor();
        int fuel = WakeScript.purgeFuel(p);
        text.addPara("Pale spore mats cover " + p.getName() + ". An orbital bombardment can burn them off.");
        text.addPara("Cost: %s fuel.", h, "" + fuel);
        if (p.getMarket() != null && !p.getMarket().isPlanetConditionMarketOnly()) {
            text.addPara("Your gunners aim at the spore mats only. The colony is spared.", Misc.getPositiveHighlightColor());
        }
        opts.clearOptions();
        float have = Global.getSector().getPlayerFleet().getCargo().getFuel();
        opts.addOption("Bombard the spores (" + fuel + " fuel)", "tdsoWakePurgeGo");
        if (have < fuel) {
            opts.setEnabled("tdsoWakePurgeGo", false);
            opts.setTooltip("tdsoWakePurgeGo", "Not enough fuel: " + (int) have + " of " + fuel + ".");
        }
        opts.addOption("Back", BACK);
    }

    /** Pays, clears the planet, closes the dialog; the overlay plays the bombardment as the haze burns off. */
    private static void purgeStart(InteractionDialogAPI dialog, WakeState st, PlanetAPI p) {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        fleet.getCargo().removeFuel(WakeScript.purgeFuel(p));
        WakeOverlayPlugin.playPurge(p);
        WakeScript.finishPurge(st, p);
        dialog.dismiss();
    }
    private static void install(InteractionDialogAPI dialog, SectorEntityToken target) {
        SectorEntityToken beacon = Beacons.install(target);
        dialog.getOptionPanel().clearOptions();
        if (beacon == null) {
            dialog.getTextPanel().addPara("The beacon could not be installed here.", Misc.getNegativeHighlightColor());
        } else {
            Global.getSector().getPlayerFleet().getCargo().removeCommodity(WakeConfig.BEACON_ITEM, 1f);
            StarSystemAPI s = (StarSystemAPI) beacon.getContainingLocation();
            dialog.getTextPanel().addPara("The Wake Beacon is anchored and its eight lights come on. " + s.getName()
                    + " can no longer be infected, and any spore carrier that arrives is cleaned.",
                    Misc.getPositiveHighlightColor());
            String lights = Beacons.describeLights(WakeState.get(), beacon);
            dialog.getTextPanel().addPara("Lights: " + lights + ".", Misc.getHighlightColor());
            // The stable location this replaced is gone, so leave rather than go back to its menu.
            dialog.getOptionPanel().addOption("Leave", "tdsoWakeLeave");
            return;
        }
        // Stable locations and stars have no PopulateOptions menu to go back to.
        dialog.getOptionPanel().addOption("Leave", "tdsoWakeLeave");
    }
}
