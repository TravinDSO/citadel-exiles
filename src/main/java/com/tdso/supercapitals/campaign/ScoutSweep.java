package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.Script;
import com.fs.starfarer.api.campaign.AsteroidAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.ai.FleetAssignmentDataAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.listeners.DiscoverEntityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The scout wing sweeping the system the fleet is in. It flies a loop past the system's objects and a few
 * open stretches, and reports what it sees:
 *
 * - Things already on the map (salvage, structures, planets worth working, jump points) are reported, and
 *   the salvage and structures are marked on the map until the fleet gets to them.
 * - Hidden things (derelicts, caches, debris, rare structures...) are only uncovered with luck: each pass
 *   gets one roll per hidden object it flies near, so a full sweep can take several passes. Uncovering uses
 *   the game's own discovery, as if the player had found it.
 * - Hostile fleets and stations are uncovered (shown on the map while the scout watches) but never
 *   approached: the route skips anything near them.
 * - If anything chases it, it breaks off and runs straight back to the Citadel.
 *
 * Asteroids are never marked. State lives in CitadelOps.
 */
public final class ScoutSweep {

    private static final Logger LOG = Global.getLogger(ScoutSweep.class);
    public static final String MARK_REASON = "tdso_scout";

    /** How far the scout sees things already on the map, and hidden things (which need a close pass). */
    public static final float SIGHT = 1600f;
    public static final float HIDDEN_SIGHT = 900f;
    /** Chance per pass to uncover a hidden object it flies near; rare finds are harder. */
    public static final float HIDDEN_CHANCE = 0.5f;
    public static final float RARE_CHANCE = 0.25f;
    /** Chance per pass that the route goes right past a given hidden object ("a hunch"). */
    public static final float HUNCH_CHANCE = 0.4f;
    /** Route points closer than this to a hostile fleet (beyond its radius) or hostile station are dropped. */
    public static final float KEEP_AWAY = 1500f;
    /** A hostile fleet this close (beyond both radii), or one heading for the scout, counts as a chase. */
    public static final float CHASE_RANGE = 500f;
    /** Open-space route points per pass, and the most route points in all. */
    public static final int OPEN_POINTS = 5;
    public static final int MAX_POINTS = 14;
    /** Map markers last this long, or until the fleet gets within MARK_CLEAR_RANGE. */
    public static final float MARK_DAYS = 90f;
    public static final float MARK_CLEAR_RANGE = 400f;
    /** Extra burn while running home. */
    public static final float RUN_BURN = 3f;
    private static final float SCAN_EVERY_DAYS = 0.05f;

    private ScoutSweep() {
    }

    // ---- launch -----------------------------------------------------------------------------

    public static String launch(CampaignFleetAPI player, StarSystemAPI sys) {
        CitadelOps ops = CitadelOps.get();
        CampaignFleetAPI scout = ScoutMission.createScout(player);
        List<SectorEntityToken> route = plan(player, scout, sys);
        for (SectorEntityToken p : route) {
            scout.addAssignment(FleetAssignment.GO_TO_LOCATION, p, 20f, "sweeping " + sys.getBaseName());
        }
        scout.addAssignment(FleetAssignment.GO_TO_LOCATION, player, 1f, "sweeping " + sys.getBaseName(),
                new PassDone(sys.getId()));
        scout.addAssignment(FleetAssignment.GO_TO_LOCATION, player, 300f, "returning to the Citadel",
                new ScoutMission.Returned());

        ops.scoutFleet = scout;
        ops.scoutGoneDays = 0f;
        ops.scoutTargetId = sys.getId();
        ops.scoutTargetName = sys.getBaseName();
        ops.scoutReturning = false;
        ops.scoutSweep = true;
        ops.scoutRunning = false;
        ops.sweepRolled = new HashSet<>();
        ops.sweepFound = new ArrayList<>();
        ops.sweepPasses++;
        LOG.info("tdso: scout sweep of " + sys.getName() + ", " + route.size() + " route points");
        return "The scout wing launches to sweep " + sys.getBaseName() + ". It reports what it finds as it flies, "
                + "keeps clear of anything hostile, and runs home if chased. Hidden things may take more than one "
                + "pass to turn up.";
    }

    /** The route: known objects worth a look, hunches about hidden ones, and open stretches; none near hostiles. */
    private static List<SectorEntityToken> plan(CampaignFleetAPI player, CampaignFleetAPI scout, StarSystemAPI sys) {
        List<SectorEntityToken> hunches = new ArrayList<>();
        List<SectorEntityToken> known = new ArrayList<>();
        List<SectorEntityToken> open = new ArrayList<>();
        float maxR = 3000f;
        Vector2f c = sys.getCenter() != null ? sys.getCenter().getLocation() : new Vector2f();
        for (SectorEntityToken e : sys.getAllEntities()) {
            if (e instanceof CampaignFleetAPI || e instanceof AsteroidAPI) continue;
            float r = Misc.getDistance(c, e.getLocation());
            if (!(e instanceof PlanetAPI) || !((PlanetAPI) e).isStar()) maxR = Math.max(maxR, Math.min(r, 25000f));
            if (kind(e) == null) continue;
            if (hidden(e)) {
                if (Math.random() < HUNCH_CHANCE) hunches.add(sys.createToken(near(e.getLocation(), 300f)));
            } else if (!knownIds().contains(e.getId())) {
                known.add(e);
            }
        }
        for (int i = 0; i < OPEN_POINTS; i++) {
            float r = 2000f + (float) Math.random() * (maxR - 1500f);
            float a = (float) (Math.random() * Math.PI * 2);
            open.add(sys.createToken(c.x + (float) Math.cos(a) * r, c.y + (float) Math.sin(a) * r));
        }
        Collections.shuffle(known);
        List<SectorEntityToken> pick = new ArrayList<>();
        for (List<SectorEntityToken> group : List.of(hunches, known, open)) {
            for (SectorEntityToken p : group) {
                if (pick.size() >= MAX_POINTS) break;
                if (!nearHostile(sys, player, scout, p.getLocation())) pick.add(p);
            }
        }
        // Nearest first, from the fleet.
        List<SectorEntityToken> route = new ArrayList<>();
        Vector2f at = new Vector2f(player.getLocation());
        while (!pick.isEmpty()) {
            SectorEntityToken best = null;
            float bestD = Float.MAX_VALUE;
            for (SectorEntityToken p : pick) {
                float d = Misc.getDistance(at, p.getLocation());
                if (d < bestD) {
                    bestD = d;
                    best = p;
                }
            }
            pick.remove(best);
            route.add(best);
            at = best.getLocation();
        }
        return route;
    }

    private static Vector2f near(Vector2f p, float r) {
        return Misc.getPointWithinRadius(p, r);
    }

    // ---- every frame --------------------------------------------------------------------------

    /** Called every frame from ScoutMission.track while a sweep is out. */
    static void track(CitadelOps ops, CampaignFleetAPI scout, float days) {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null || !scout.isAlive()) return;
        if (ops.scoutRunning) {
            scout.getStats().addTemporaryModFlat(0.1f, "tdso_scout_run", "Running for the Citadel", RUN_BURN,
                    scout.getStats().getFleetwideMaxBurnMod());
        }
        LocationAPI loc = scout.getContainingLocation();
        if (!(loc instanceof StarSystemAPI)) return;
        StarSystemAPI sys = (StarSystemAPI) loc;

        // Hostiles: uncover what it can see, steer clear, run if chased. Every frame: chases are fast.
        for (CampaignFleetAPI f : sys.getFleets()) {
            if (!hostile(f, player, scout)) continue;
            float gap = Misc.getDistance(f, scout) - f.getRadius() - scout.getRadius();
            if (gap <= SIGHT) uncoverFleet(f);
            if (!ops.scoutRunning && (f.getInteractionTarget() == scout || gap <= CHASE_RANGE)) {
                runHome(ops, scout, player, f);
                return;
            }
        }
        if (!ops.scoutReturning) skipHostileWaypoint(sys, player, scout);

        ops.sweepScanTimer += days;
        if (ops.sweepScanTimer < SCAN_EVERY_DAYS) return;
        ops.sweepScanTimer = 0f;
        scan(ops, sys, scout, player);
    }

    private static void scan(CitadelOps ops, StarSystemAPI sys, CampaignFleetAPI scout, CampaignFleetAPI player) {
        for (SectorEntityToken e : sys.getAllEntities()) {
            if (e == scout || e == player || e instanceof AsteroidAPI) continue;
            float gap = Misc.getDistance(e, scout) - e.getRadius() - scout.getRadius();
            if (e instanceof CampaignFleetAPI) {
                CampaignFleetAPI f = (CampaignFleetAPI) e;
                if (hostile(f, player, scout) && gap <= SIGHT && rolledIds(ops).add(f.getId())) {
                    String what = f.isStationMode() ? "Hostile station" : "Hostile fleet";
                    found(ops, what + ": " + f.getFullName() + " (uncovered, keeping clear)", null, true);
                }
                continue;
            }
            Kind k = kind(e);
            if (k == null) continue;
            if (hidden(e)) {
                if (gap > HIDDEN_SIGHT || !rolledIds(ops).add(e.getId())) continue;
                if (Math.random() >= (k.rare ? RARE_CHANCE : HIDDEN_CHANCE)) continue;
                discover(e);
                knownIds().add(e.getId());
                found(ops, "Uncovered: " + k.label, k.mark ? e : null, false);
            } else if (gap <= SIGHT && knownIds().add(e.getId())) {
                if (k.mark) keepOnMap(e);
                found(ops, k.label, k.mark ? e : null, false);
            }
        }
    }

    /** Reports a find in the Updates box and the pass summary, and marks it on the map. */
    private static void found(CitadelOps ops, String text, SectorEntityToken mark, boolean hostile) {
        if (ops.sweepFound == null) ops.sweepFound = new ArrayList<>();
        ops.sweepFound.add(text);
        if (mark != null) {
            Misc.makeImportant(mark, MARK_REASON, MARK_DAYS);
            if (ops.scoutMarks == null) ops.scoutMarks = new ArrayList<>();
            if (!ops.scoutMarks.contains(mark.getId())) ops.scoutMarks.add(mark.getId());
        }
        com.tdso.supercapitals.campaign.ui.CitadelLog.post("Scout: " + text + ".",
                hostile ? Misc.getNegativeHighlightColor() : Misc.getHighlightColor());
    }

    /**
     * Not on the player's map: either waiting to be discovered, or a sensor-profile object (derelicts, debris,
     * caches...) that only shows while inside the fleet's sensor range.
     */
    static boolean hidden(SectorEntityToken e) {
        if (e.isDiscoverable()) return true;
        return e.hasSensorProfile() && !e.isVisibleToPlayerFleet();
    }

    /** Once found, an object stays on the map wherever the fleet is (as the game does for discovered objects). */
    private static void keepOnMap(SectorEntityToken e) {
        if (e.hasSensorProfile()) e.setSensorProfile(null);
    }

    /** The game's own discovery when it's waiting to be discovered; otherwise just put it on the map for good. */
    private static void discover(SectorEntityToken e) {
        if (!e.isDiscoverable()) {
            keepOnMap(e);
            return;
        }
        try {
            DiscoverEntityPlugin p = Global.getSector().getGenericPlugins().pickPlugin(DiscoverEntityPlugin.class, e);
            if (p != null) {
                p.discoverEntity(e);
                return;
            }
        } catch (Throwable t) {
            LOG.warn("tdso: discovery plugin failed for " + e.getId(), t);
        }
        e.setDiscoverable(null);
        e.setSensorProfile(null);
    }

    /** Shows a hostile fleet on the map while the scout has eyes on it. */
    private static void uncoverFleet(CampaignFleetAPI f) {
        f.getStats().addTemporaryModFlat(0.25f, "tdso_scout_spotted", "Spotted by the Citadel's scouts", 5000f,
                f.getStats().getDetectedRangeMod());
    }

    private static boolean hostile(CampaignFleetAPI f, CampaignFleetAPI player, CampaignFleetAPI scout) {
        if (f == player || f == scout || !f.isAlive()) return false;
        return f.isHostileTo(player) || f.getFaction().isHostileTo(Factions.PLAYER);
    }

    private static boolean nearHostile(StarSystemAPI sys, CampaignFleetAPI player, CampaignFleetAPI scout, Vector2f p) {
        for (CampaignFleetAPI f : sys.getFleets()) {
            if (hostile(f, player, scout) && Misc.getDistance(f.getLocation(), p) < KEEP_AWAY + f.getRadius()) return true;
        }
        for (MarketAPI m : Misc.getMarketsInLocation(sys)) {
            SectorEntityToken e = m.getPrimaryEntity();
            if (e != null && m.getFaction().isHostileTo(Factions.PLAYER)
                    && Misc.getDistance(e.getLocation(), p) < KEEP_AWAY + e.getRadius()) return true;
        }
        return false;
    }

    /** Drops the current route point if a hostile has moved near it (never the return legs). */
    private static void skipHostileWaypoint(StarSystemAPI sys, CampaignFleetAPI player, CampaignFleetAPI scout) {
        if (scout.getAI() == null) return;
        List<FleetAssignmentDataAPI> left = scout.getAI().getAssignmentsCopy();
        if (left.size() <= 2) return;   // only the pass-done and return legs are left
        FleetAssignmentDataAPI cur = scout.getAI().getCurrentAssignment();
        if (cur == null || cur.getTarget() == null || cur.getTarget() == player) return;
        if (nearHostile(sys, player, scout, cur.getTarget().getLocation())) scout.getAI().removeFirstAssignment();
    }

    /** Chased: drop the sweep and run straight back to the Citadel. */
    private static void runHome(CitadelOps ops, CampaignFleetAPI scout, CampaignFleetAPI player, CampaignFleetAPI chaser) {
        boolean wasSweeping = !ops.scoutReturning;
        ops.scoutRunning = true;
        scout.clearAssignments();
        scout.addAssignment(FleetAssignment.GO_TO_LOCATION, player, 300f, "running back to the Citadel",
                new ScoutMission.Returned());
        com.tdso.supercapitals.campaign.ui.CitadelLog.post("Scout wing chased by " + chaser.getFullName()
                + ": running straight back to the Citadel.", Misc.getNegativeHighlightColor());
        LOG.info("tdso: scout chased by " + chaser.getFullName() + ", running home");
        if (wasSweeping && scout.getContainingLocation() instanceof StarSystemAPI) {
            finishPass(ops, (StarSystemAPI) scout.getContainingLocation(), true);
        }
    }

    /** End of a pass (done or cut short): survey notes, report, summary. */
    static void finishPass(CitadelOps ops, StarSystemAPI sys, boolean cutShort) {
        ops.scoutReturning = true;
        new ScoutMission.SurveyDone(sys.getId()).run();
        List<String> found = ops.sweepFound == null ? new ArrayList<>() : ops.sweepFound;
        int hidden = 0;
        for (SectorEntityToken e : sys.getAllEntities()) {
            if (!(e instanceof CampaignFleetAPI) && kind(e) != null && hidden(e)) hidden++;
        }
        String hazards = hazards(sys);
        StringBuilder sb = new StringBuilder("Scout sweep of ").append(sys.getBaseName())
                .append(cutShort ? " cut short: " : ": ").append(found.size()).append(found.size() == 1 ? " find" : " finds");
        if (!hazards.isEmpty()) sb.append(". Hazards: ").append(hazards);
        sb.append(hidden > 0 ? ". Another pass may turn up more." : ". Nothing hidden left that the wing could find.");
        com.tdso.supercapitals.campaign.ui.CitadelLog.post(sb.toString(), Misc.getHighlightColor());
        LOG.info("tdso: " + sb + " (hidden left " + hidden + ")");
    }

    private static String hazards(StarSystemAPI sys) {
        Set<String> out = new java.util.LinkedHashSet<>();
        for (CampaignTerrainAPI t : sys.getTerrainCopy()) {
            String cls = t.getPlugin() == null ? "" : t.getPlugin().getClass().getSimpleName();
            if (cls.contains("Pulsar")) out.add("pulsar beam");
            else if (cls.contains("EventHorizon")) out.add("black hole event horizon");
            else if (cls.contains("MagneticField")) out.add("magnetic field");
        }
        for (SectorEntityToken e : sys.getAllEntities()) {
            if (e.hasTag(Tags.WARNING_BEACON) && !e.isDiscoverable()) out.add("warning beacon");
        }
        return String.join(", ", out);
    }

    /** Assignment callback: the route is flown. */
    public static class PassDone implements Script {
        private final String systemId;

        public PassDone(String systemId) {
            this.systemId = systemId;
        }

        public void run() {
            CitadelOps ops = CitadelOps.get();
            StarSystemAPI sys = ScoutMission.findSystem(systemId);
            if (ops == null || sys == null || ops.scoutReturning) return;
            finishPass(ops, sys, false);
        }
    }

    // ---- markers ------------------------------------------------------------------------------

    /** Every frame: clears map markers the fleet has reached, or whose object is gone. */
    static void clearMarks(CitadelOps ops, float days) {
        if (ops.scoutMarks == null || ops.scoutMarks.isEmpty()) return;
        ops.markCheckTimer += days;
        if (ops.markCheckTimer < SCAN_EVERY_DAYS) return;
        ops.markCheckTimer = 0f;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null || player.getContainingLocation() == null) return;
        LocationAPI loc = player.getContainingLocation();
        for (int i = ops.scoutMarks.size() - 1; i >= 0; i--) {
            SectorEntityToken e = loc.getEntityById(ops.scoutMarks.get(i));
            if (e == null) continue;   // elsewhere (or gone); the marker expires on its own
            if (!e.isAlive() || Misc.getDistance(e, player) - e.getRadius() - player.getRadius() < MARK_CLEAR_RANGE) {
                Misc.makeUnimportant(e, MARK_REASON);
                ops.scoutMarks.remove(i);
            }
        }
    }

    static void reset(CitadelOps ops) {
        ops.scoutSweep = false;
        ops.scoutRunning = false;
        ops.sweepRolled = null;
        ops.sweepFound = null;
    }

    // ---- what counts --------------------------------------------------------------------------

    /** What an object is worth reporting as, or null. */
    static final class Kind {
        final String label;
        final boolean mark;
        final boolean rare;

        Kind(String label, boolean mark, boolean rare) {
            this.label = label;
            this.mark = mark;
            this.rare = rare;
        }
    }

    static Kind kind(SectorEntityToken e) {
        if (e == null || e instanceof AsteroidAPI || e instanceof CampaignFleetAPI) return null;
        if (e.hasTag(Tags.NON_CLICKABLE) && !e.hasTag(Tags.SALVAGEABLE)) return null;
        String name = e.getName() == null ? "Unknown object" : e.getName();
        if (e instanceof PlanetAPI) return planetKind((PlanetAPI) e);
        if (e instanceof JumpPointAPI) return new Kind("Jump point: " + name, false, false);
        if (e.hasTag(Tags.CORONAL_TAP)) return new Kind("Coronal tap: " + name, true, true);
        if (e.hasTag(Tags.CRYOSLEEPER)) return new Kind("Cryosleeper: " + name, true, true);
        if (e.hasTag(Tags.GATE)) return new Kind("Gate: " + name, true, false);
        if (e.hasTag(Tags.WARNING_BEACON)) return new Kind("Warning beacon: " + name, false, false);
        if (e.hasTag(Tags.OBJECTIVE)) {
            boolean free = e.getFaction() == null || Factions.NEUTRAL.equals(e.getFaction().getId());
            String owner = free ? "unclaimed" : "held by " + e.getFaction().getDisplayName();
            return new Kind(name + " (" + owner + ")", free, false);
        }
        String type = e.getCustomEntityType();
        if (Entities.CARGO_PODS.equals(type)) return new Kind("Cargo pods", true, false);
        if (Entities.DEBRIS_FIELD_SHARED.equals(type) || e.hasTag(Tags.DEBRIS_FIELD)) {
            return new Kind("Debris field", true, false);
        }
        if (e.hasTag(Tags.SALVAGEABLE)) {
            boolean cache = type != null && type.contains("cache");
            return new Kind((Entities.WRECK.equals(type) ? "Derelict ship: " : "Salvage: ") + name, true, cache);
        }
        return null;
    }

    /** What a sweep of a system could still turn up, for the scout picker. */
    public static final class Unknowns {
        /** Hidden objects worth reporting (salvage, derelicts, debris, pods, structures). */
        public int hidden;
        /** Of those, the rare ones (caches, coronal taps, cryosleepers): found less often. */
        public int rare;
        /** Planets without even a preliminary survey. */
        public int unsurveyed;

        public boolean any() {
            return hidden > 0 || unsurveyed > 0;
        }
    }

    /** Counts what is still hidden in a system: the same objects a sweep rolls for, and planets it would survey. */
    public static Unknowns unknowns(StarSystemAPI sys) {
        Unknowns u = new Unknowns();
        if (sys == null) return u;
        for (SectorEntityToken e : sys.getAllEntities()) {
            if (e instanceof CampaignFleetAPI || e instanceof AsteroidAPI) continue;
            if (e instanceof PlanetAPI) {
                PlanetAPI p = (PlanetAPI) e;
                MarketAPI m = p.getMarket();
                if (!p.isStar() && m != null && m.getSurveyLevel() == MarketAPI.SurveyLevel.NONE) u.unsurveyed++;
                continue;
            }
            Kind k = kind(e);
            if (k == null || !hidden(e)) continue;
            u.hidden++;
            if (k.rare) u.rare++;
        }
        return u;
    }

    /** Planets: reported (never marked) when unsurveyed, minable or good for skimming. */
    private static Kind planetKind(PlanetAPI p) {
        if (p.isStar()) return null;
        List<String> notes = new ArrayList<>();
        MarketAPI m = p.getMarket();
        if (m != null && !m.isPlanetConditionMarketOnly() && m.getFaction().isHostileTo(Factions.PLAYER)) {
            return new Kind("Hostile colony: " + p.getName() + " (" + m.getFaction().getDisplayName() + ", keeping clear)",
                    false, false);
        }
        if (m != null && m.getSurveyLevel() != MarketAPI.SurveyLevel.FULL) notes.add("not fully surveyed");
        if (PlanetMining.minable(p)) notes.add("minable");
        if (p.isGasGiant()) notes.add("fuel skimming");
        if (notes.isEmpty()) return null;
        return new Kind(p.getName() + ": " + String.join(", ", notes), false, false);
    }

    // ---- saved sets ---------------------------------------------------------------------------

    private static Set<String> rolledIds(CitadelOps ops) {
        if (ops.sweepRolled == null) ops.sweepRolled = new HashSet<>();
        return ops.sweepRolled;
    }

    /** Objects already reported on an earlier pass (any system): not reported again. */
    @SuppressWarnings("unchecked")
    static Set<String> knownIds() {
        Object o = Global.getSector().getPersistentData().get("tdso_scout_known");
        if (!(o instanceof Set)) {
            o = new HashSet<String>();
            Global.getSector().getPersistentData().put("tdso_scout_known", o);
        }
        return (Set<String>) o;
    }
}
