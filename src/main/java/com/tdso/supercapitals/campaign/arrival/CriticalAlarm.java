package com.tdso.supercapitals.campaign.arrival;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;

/**
 * Critical hull: from the wormhole start until repairs bring the Citadel's hull up to
 * {@link #CLEAR_AT_HULL}, red alarm lights flash on her. The lights are an effect entity that
 * follows the player fleet from location to location.
 *
 * Saved with the game: fields must stay serializable.
 */
public class CriticalAlarm implements EveryFrameScript {

    public static final String ENTITY = "tdso_alarm_fx";
    public static final float CLEAR_AT_HULL = 0.25f;

    private SectorEntityToken lights;
    private boolean done = false;

    public boolean isDone() {
        return done;
    }

    public boolean runWhilePaused() {
        return true;   // keep the lights on the fleet while paused
    }

    public void advance(float amount) {
        if (done) return;
        if (Global.getCurrentState() != GameState.CAMPAIGN || Global.getSector().isInNewGameAdvance()) return;
        try {
            CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
            FleetMemberAPI c = fleet == null ? null : CitadelOps.findCitadel(fleet);
            if (c == null) {
                removeLights();          // not with the fleet (lost, or stored): no lights, keep waiting
                return;
            }
            if (c.getStatus().getHullFraction() >= CLEAR_AT_HULL) {
                removeLights();
                done = true;
                com.tdso.supercapitals.campaign.ui.CitadelLog.post("The " + c.getShipName()
                        + "'s hull is out of the critical range. The alarms go quiet.",
                        Misc.getPositiveHighlightColor());
                return;
            }
            LocationAPI here = fleet.getContainingLocation();
            if (lights == null || lights.getContainingLocation() != here) {
                removeLights();
                lights = here.addCustomEntity(null, null, ENTITY, Factions.NEUTRAL, null);
            }
            lights.setLocation(fleet.getLocation().x, fleet.getLocation().y);
            AlarmLightsPlugin p = (AlarmLightsPlugin) lights.getCustomPlugin();
            p.shipRadius = fleet.getRadius();
            p.facing = fleet.getFacing();
        } catch (Throwable e) {
            Global.getLogger(CriticalAlarm.class).warn("tdso: alarm lights failed; turning them off", e);
            removeLights();
            done = true;
        }
    }

    private void removeLights() {
        if (lights != null && lights.getContainingLocation() != null) {
            lights.getContainingLocation().removeEntity(lights);
        }
        lights = null;
    }
}
