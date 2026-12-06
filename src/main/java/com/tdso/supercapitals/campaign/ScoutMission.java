package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.Script;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.listeners.FleetEventListener;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;
import org.apache.log4j.Logger;

/**
 * The Citadel's scout wing: a small player-faction fleet that flies to a system, surveys it,
 * files a report and flies home. It can be caught and destroyed on the way.
 */
public final class ScoutMission {

    private static final Logger LOG = Global.getLogger(ScoutMission.class);
    public static final String[] SCOUT_VARIANTS = {"wolf_Starting", "kite_Interceptor"};

    private ScoutMission() {
    }

    public static String launch(CampaignFleetAPI player, StarSystemAPI target) {
        CitadelOps ops = CitadelOps.get();
        if (ops.isScoutOut()) return "The scout wing is already out.";
        if (ops.scoutCooldown > 0f) return "The scout wing is not ready yet.";
        if (CitadelOps.sysStrength(player, Restoration.SCOUT_HANGAR) <= 0f) {
            return "The scout hangar is offline: repair it under Restoration.";
        }
        // The system she is in: fly a sweep and report finds as they turn up.
        if (target == player.getStarSystem() && !player.isInHyperspace()) return ScoutSweep.launch(player, target);

        CampaignFleetAPI scout = createScout(player);
        SectorEntityToken star = target.getStar() != null ? target.getStar() : target.getCenter();
        scout.addAssignment(FleetAssignment.GO_TO_LOCATION, star, 200f, "scouting " + target.getBaseName());
        scout.addAssignment(FleetAssignment.ORBIT_PASSIVE, star, CitadelOps.SCOUT_SURVEY_DAYS,
                "surveying " + target.getBaseName(), new SurveyDone(target.getId()));
        scout.addAssignment(FleetAssignment.GO_TO_LOCATION, player, 300f, "returning to the Citadel",
                new Returned());

        ops.scoutFleet = scout;
        ops.scoutGoneDays = 0f;
        ops.scoutTargetId = target.getId();
        ops.scoutTargetName = target.getBaseName();
        ops.scoutReturning = false;
        ScoutSweep.reset(ops);
        LOG.info("tdso: scout launched to " + target.getName());
        return "The scout wing launches for " + target.getBaseName() + ". Its report will appear on the Intel "
                + "screen once it has surveyed the system.";
    }

    /** True while the wing is out and could still be called back (not already heading home). */
    public static boolean canRecall(CitadelOps ops) {
        return ops != null && ops.scoutFleet != null && ops.scoutFleet.isAlive() && !ops.scoutReturning;
    }

    /**
     * Calls the wing back: it drops what it's doing and flies straight to the Citadel. A sweep files what it
     * found so far; a survey of another system that hasn't finished files nothing.
     */
    public static String recall(CitadelOps ops) {
        if (!canRecall(ops)) return "The scout wing is not out, or already on its way back.";
        CampaignFleetAPI scout = ops.scoutFleet;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (ops.scoutSweep && scout.getContainingLocation() instanceof StarSystemAPI) {
            ScoutSweep.finishPass(ops, (StarSystemAPI) scout.getContainingLocation(), true);
        }
        ops.scoutReturning = true;
        scout.clearAssignments();
        scout.addAssignment(FleetAssignment.GO_TO_LOCATION, player, 300f, "returning to the Citadel", new Returned());
        LOG.info("tdso: scout recalled");
        String msg = "Scout wing recalled: flying straight back to the Citadel.";
        com.tdso.supercapitals.campaign.ui.CitadelLog.post(msg, Misc.getHighlightColor());
        return msg;
    }

    /** The scout wing's fleet, launched beside the player and listened to for loss. */
    static CampaignFleetAPI createScout(CampaignFleetAPI player) {
        CampaignFleetAPI scout = Global.getFactory().createEmptyFleet(Factions.PLAYER, "Citadel Scout", true);
        for (String v : SCOUT_VARIANTS) {
            FleetMemberAPI m = Global.getFactory().createFleetMember(FleetMemberType.SHIP, v);
            scout.getFleetData().addFleetMember(m);
            m.getRepairTracker().setCR(m.getRepairTracker().getMaxCR());
        }
        scout.setNoFactionInName(true);
        scout.setName("Citadel Scout");
        scout.setNoAutoDespawn(true);
        scout.setTransponderOn(true);
        player.getContainingLocation().addEntity(scout);
        scout.setLocation(player.getLocation().x, player.getLocation().y);
        scout.addEventListener(new ScoutListener());
        return scout;
    }

    /**
     * Called every frame from the campaign script: cooldowns, arrival, and a fallback for a fleet that
     * vanished without the listener hearing about it. Loss is normally reported by ScoutListener.
     */
    public static void track(CitadelOps ops, float days) {
        if (ops.scoutCooldown > 0f) ops.scoutCooldown = Math.max(0f, ops.scoutCooldown - days);
        ScoutSweep.clearMarks(ops, days);
        CampaignFleetAPI scout = ops.scoutFleet;
        if (scout == null) return;

        if (!scout.isAlive() && !scout.isInHyperspaceTransition()) {
            ops.scoutGoneDays += days;
            if (ops.scoutGoneDays >= 1f) {
                LOG.warn("tdso: scout fleet vanished without a despawn report (expired=" + scout.isExpired()
                        + ", members=" + scout.getFleetData().getNumMembers() + "); treating as lost");
                lost(ops, "contact lost");
            }
            return;
        }
        ops.scoutGoneDays = 0f;

        // Home: close to the player fleet on the way back.
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (ops.scoutReturning && player != null && scout.getContainingLocation() == player.getContainingLocation()
                && Misc.getDistance(scout, player) < player.getRadius() + 200f) {
            home(ops);
            return;
        }
        if (ops.scoutSweep && ops.scoutFleet != null) ScoutSweep.track(ops, scout, days);
    }

    static void home(CitadelOps ops) {
        CampaignFleetAPI scout = ops.scoutFleet;
        ops.scoutFleet = null;
        ops.scoutReturning = false;
        ops.scoutCooldown = CitadelOps.SCOUT_TURNAROUND_DAYS;
        ScoutSweep.reset(ops);
        if (scout != null && scout.isAlive()) scout.despawn(FleetDespawnReason.REACHED_DESTINATION, null);
        LOG.info("tdso: scout back aboard");
        com.tdso.supercapitals.campaign.ui.CitadelLog.post("The scout wing is back aboard the Citadel.",
                Misc.getPositiveHighlightColor());
    }

    static void lost(CitadelOps ops, String how) {
        String where = ops.scoutTargetName == null ? "" : " on the way to or from " + ops.scoutTargetName;
        ops.scoutFleet = null;
        ops.scoutReturning = false;
        ops.scoutsLost++;
        ScoutSweep.reset(ops);
        ops.scoutCooldown = CitadelOps.SCOUT_REBUILD_DAYS;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player != null) {
            float take = Math.min(CitadelOps.SCOUT_LOSS_SUPPLIES, player.getCargo().getSupplies());
            player.getCargo().removeSupplies(take);
        }
        com.tdso.supercapitals.campaign.ui.CitadelLog.post("Scout wing " + how + where
                + ". Rebuilding a new wing will take " + (int) CitadelOps.SCOUT_REBUILD_DAYS + " days and "
                + (int) CitadelOps.SCOUT_LOSS_SUPPLIES + " supplies.", Misc.getNegativeHighlightColor());
        LOG.info("tdso: scout lost (" + how + ")" + where);
    }

    /** Hears from the game why the scout fleet left the map, and about any battle it fights. Saved with the fleet. */
    public static class ScoutListener implements FleetEventListener {
        public void reportFleetDespawnedToListener(CampaignFleetAPI fleet, FleetDespawnReason reason, Object param) {
            CitadelOps ops = CitadelOps.get();
            LOG.info("tdso: scout fleet despawned, reason " + reason);
            if (ops == null || ops.scoutFleet != fleet) return; // our own despawn on arrival home
            if (reason == FleetDespawnReason.DESTROYED_BY_BATTLE || reason == FleetDespawnReason.NO_MEMBERS) {
                lost(ops, "destroyed");
            } else {
                // Removed for some other reason: don't charge the player for it.
                ops.scoutFleet = null;
                ops.scoutReturning = false;
                ScoutSweep.reset(ops);
                ops.scoutCooldown = CitadelOps.SCOUT_TURNAROUND_DAYS;
                com.tdso.supercapitals.campaign.ui.CitadelLog.post("The scout wing has returned to the Citadel.",
                        Misc.getPositiveHighlightColor());
            }
        }

        public void reportBattleOccurred(CampaignFleetAPI fleet, CampaignFleetAPI primaryWinner, BattleAPI battle) {
            String outcome = fleet == primaryWinner ? "won" : "lost";
            LOG.info("tdso: scout fleet fought a battle (" + outcome + "), " + fleet.getFleetData().getNumMembers()
                    + " ships left");
            com.tdso.supercapitals.campaign.ui.CitadelLog.post("The scout wing was attacked"
                    + (fleet.getFleetData().getNumMembers() > 0 ? " and got away." : "."),
                    Misc.getNegativeHighlightColor());
        }
    }

    /** Assignment callback: the survey is done. Saved with the fleet; keep it simple. */
    public static class SurveyDone implements Script {
        private final String systemId;

        public SurveyDone(String systemId) {
            this.systemId = systemId;
        }

        public void run() {
            StarSystemAPI sys = findSystem(systemId);
            CitadelOps ops = CitadelOps.get();
            if (ops != null) ops.scoutReturning = true;
            LOG.info("tdso: scout surveyed " + (sys == null ? systemId : sys.getName()) + ", returning");
            if (sys == null) return;
            for (PlanetAPI p : sys.getPlanets()) {
                MarketAPI m = p.getMarket();
                if (p.isStar() || m == null) continue;
                if (m.getSurveyLevel().ordinal() < MarketAPI.SurveyLevel.PRELIMINARY.ordinal()) {
                    m.setSurveyLevel(MarketAPI.SurveyLevel.PRELIMINARY);
                }
            }
            sys.setEnteredByPlayer(true);
            ScoutReportIntel.file(sys, ops == null ? null : ops.scoutFleet);
            com.tdso.supercapitals.campaign.ui.CitadelLog.post("Scout report filed: " + sys.getBaseName() + ".",
                    Misc.getHighlightColor());
        }
    }

    /** Assignment callback: reached the Citadel. */
    public static class Returned implements Script {
        public void run() {
            CitadelOps ops = CitadelOps.get();
            LOG.info("tdso: scout return assignment complete");
            if (ops != null && ops.scoutFleet != null) home(ops);
        }
    }

    static StarSystemAPI findSystem(String id) {
        if (id == null) return null;
        for (StarSystemAPI s : Global.getSector().getStarSystems()) {
            if (id.equals(s.getId())) return s;
        }
        return null;
    }
}
