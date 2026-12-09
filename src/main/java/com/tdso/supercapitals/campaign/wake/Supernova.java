package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.NascentGravityWellAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Clean-up for saves from the first test build, where a drained star destroyed its system and its
 * neighbors. Stars now collapse into darkstars instead (see {@link Darkstar}); this only removes hyperspace
 * leftovers (jump points, gravity wells, anchors, constellation entries) of systems that no longer exist.
 */
public final class Supernova {

    private Supernova() {
    }

    public static void scrubOrphans() {
        LocationAPI hyper = Global.getSector().getHyperspace();
        Set<StarSystemAPI> live = new HashSet<>(Global.getSector().getStarSystems());
        List<SectorEntityToken> remove = new ArrayList<>();
        for (SectorEntityToken curr : hyper.getJumpPoints()) {
            JumpPointAPI jp = (JumpPointAPI) curr;
            for (JumpPointAPI.JumpDestination d : jp.getDestinations()) {
                StarSystemAPI s = d.getDestination() == null ? null : d.getDestination().getStarSystem();
                if (s != null && !live.contains(s)) {
                    remove.add(curr);
                    break;
                }
            }
        }
        for (NascentGravityWellAPI w : hyper.getGravityWells()) {
            StarSystemAPI s = w.getTarget() == null ? null : w.getTarget().getStarSystem();
            if (s != null && !live.contains(s)) remove.add(w);
        }
        for (SectorEntityToken e : hyper.getAllEntities()) {
            if (e instanceof CampaignFleetAPI || remove.contains(e)) continue;
            StarSystemAPI s = e.getStarSystem();
            if (s != null && !live.contains(s)) remove.add(e);
        }
        for (SectorEntityToken e : remove) hyper.removeEntity(e);
        for (StarSystemAPI s : live) {
            if (s.getConstellation() != null) s.getConstellation().getSystems().removeIf(x -> !live.contains(x));
        }
        if (!remove.isEmpty()) {
            Global.getLogger(Supernova.class).info("tdso wake: removed " + remove.size() + " hyperspace leftovers of destroyed systems");
        }
    }
}
