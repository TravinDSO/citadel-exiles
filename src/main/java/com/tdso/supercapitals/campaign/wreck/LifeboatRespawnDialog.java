package com.tdso.supercapitals.campaign.wreck;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.OfficerDataAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.impl.campaign.fleets.FleetFactoryV3;
import com.fs.starfarer.api.impl.campaign.ids.Abilities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.Misc;
import org.lwjgl.input.Keyboard;
import org.lwjgl.util.vector.Vector2f;

import java.util.Map;

/**
 * Replaces the game's respawn when the whole fleet went down with the Citadel: the survivors are a fleet
 * of lifeboats, drifting near the wreck. Modeled on vanilla's StandardRespawnDialogPluginImpl.
 */
public class LifeboatRespawnDialog implements InteractionDialogPlugin {

    private static final String CONTINUE = "tdso_continue";
    /** A little of what the lifeboats carry, enough to reach help. */
    public static final float SUPPLIES_PER_BOAT = 10f;
    public static final float FUEL_PER_BOAT = 25f;

    private InteractionDialogAPI dialog;

    public void init(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        try {
            dialog.getVisualPanel().showImagePortion("illustrations", "space_wreckage", 640, 400, 0, 0, 480, 300);
        } catch (Throwable ignored) {
        }
        CitadelWreck w = CitadelWreck.get();
        String name = w != null && w.member != null ? w.member.getShipName() : "the Citadel";
        dialog.getTextPanel().addPara("The last thing you remember is the lifeboat's launch rails slamming you "
                + "into your seat as the %s goes dark around you.", Misc.getHighlightColor(), name);
        dialog.getTextPanel().addPara("Your whole fleet is gone, but she isn't destroyed: her wreck still drifts "
                + "where she fell, and nothing in this galaxy can claim her. Some of her crew made it out. Find "
                + "supplies and heavy machinery, and come back for her.");
        OptionPanelAPI opts = dialog.getOptionPanel();
        opts.clearOptions();
        opts.addOption("Continue", CONTINUE);
        opts.setShortcut(CONTINUE, Keyboard.KEY_RETURN, false, false, false, true);
    }

    public void optionSelected(String optionText, Object optionData) {
        try {
            createLifeboatFleet();
        } catch (Throwable t) {
            Global.getLogger(LifeboatRespawnDialog.class).error("tdso: could not create the lifeboat fleet", t);
        }
        dialog.dismiss();
    }

    private void createLifeboatFleet() {
        CitadelWreck w = CitadelWreck.get();
        CampaignFleetAPI old = Global.getSector().getPlayerFleet();
        LocationAPI loc = w != null && w.wreck != null && w.wreck.getContainingLocation() != null
                ? w.wreck.getContainingLocation() : old.getContainingLocation();
        Vector2f at = w != null && w.wreck != null ? new Vector2f(w.wreck.getLocation())
                : new Vector2f(old.getLocation());
        at = Misc.getPointAtRadius(at, 600f);

        for (CampaignFleetAPI other : loc.getFleets()) {
            MemoryAPI mem = other.getMemoryWithoutUpdate();
            if (mem.getBoolean(MemFlags.MEMORY_KEY_MAKE_HOSTILE_WHILE_TOFF)) {
                mem.removeAllRequired(MemFlags.MEMORY_KEY_MAKE_HOSTILE_WHILE_TOFF);
            }
        }

        CampaignFleetAPI fleet = FleetFactoryV3.createEmptyFleet(Factions.PLAYER, null, null);
        fleet.setName("Fleet");
        for (OfficerDataAPI officer : old.getFleetData().getOfficersCopy()) {
            fleet.getFleetData().addOfficer(officer);
        }
        int survivors = w != null ? w.survivors : CitadelWreck.LIFEBOAT_CREW;
        int boats = CitadelWreck.addLifeboats(fleet, survivors);
        fleet.getCargo().addSupplies(SUPPLIES_PER_BOAT * boats);
        fleet.getCargo().addFuel(Math.min(fleet.getCargo().getMaxFuel(), FUEL_PER_BOAT * boats));

        loc.addEntity(fleet);
        fleet.setLocation(at.x, at.y);
        Global.getSector().setCurrentLocation(loc);
        Global.getSector().setPlayerFleet(fleet);
        if (old != fleet && old.getContainingLocation() != null) {
            old.getContainingLocation().removeEntity(old);
        }
        Global.getSector().setLastPlayerBattleTimestamp(Long.MIN_VALUE);
        Global.getSector().setLastPlayerBattleWon(false);

        for (String id : Global.getSector().getCharacterData().getAbilities()) {
            fleet.addAbility(id);
        }
        if (fleet.getAbility(Abilities.TRANSPONDER) != null) {
            fleet.getAbility(Abilities.TRANSPONDER).activate();
        }
        Global.getSector().setPaused(true);
        Global.getSector().getCampaignUI().resetViewOffset();
        Misc.clearAreaAroundPlayer(2000f);

        if (w != null) w.respawnPending = false;
        Global.getLogger(LifeboatRespawnDialog.class).info("tdso: whole fleet lost with the Citadel; "
                + boats + " lifeboats with " + survivors + " crew placed near the wreck in " + loc.getName());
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
