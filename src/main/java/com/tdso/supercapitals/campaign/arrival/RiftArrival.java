package com.tdso.supercapitals.campaign.arrival;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.DerelictShipEntityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial;
import com.fs.starfarer.api.impl.campaign.terrain.DebrisFieldTerrainPlugin;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.BriefingDialog;
import com.tdso.supercapitals.campaign.CitadelOps;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The wormhole start's arrival: a rift tears open, the burning Citadel is thrown out of it with the
 * wrecks of her escorts and a cloud of debris, everything slows to a drift, the rift closes, and the
 * XO's briefing opens. Added by WormholeStart; waits until the campaign screen is live.
 *
 * It runs on campaign time (a paused campaign does not draw new entities or move the camera). The
 * game's own crew and CR warnings are held back until the briefing: see {@link #holdWarnings}.
 * The ship turns slowly, adrift, until the player gives her a move order.
 *
 * Saved with the game: fields must stay serializable.
 */
public class RiftArrival implements EveryFrameScript {

    public static final String RIFT_ENTITY = "tdso_rift_fx";

    /** How far she is thrown, and how quickly the motion dies away (higher = stops sooner). */
    static final float THROW_DISTANCE = 1000f;
    static final float THROW_TIME = 7f;
    static final float THROW_DECAY = 0.75f;
    static final float SHIP_OUT_AT = 0.3f;
    static final float RIFT_OPEN = 0.8f, RIFT_CLOSE_START = 7.5f, RIFT_CLOSED = 9.5f;
    static final float FIRE_FULL_UNTIL = 14f, FIRE_OUT_AT = 32f;
    static final float BRIEFING_AT = 9.5f;
    static final float END_AT = 50f;
    /** Drifting spin, degrees per second, before the player takes the helm. */
    static final float SPIN_MIN = 4f, SPIN_MAX = 8f;

    /** Escort wrecks thrown out with her. Missing variants are skipped. */
    static final String[] WRECK_VARIANTS = {"dominator_Assault", "enforcer_Assault", "condor_Support",
            "hound_Standard", "lasher_CS", "buffalo2_FS", "mule_Standard"};
    static final int WRECKS = 5;

    private float waitSeconds = 0f;
    private float t = -1f;
    private boolean done = false;
    private boolean briefingShown = false;
    private boolean fieldPlaced = false;
    private boolean drifting = true;      // spinning, until the player gives a move order
    private int boomsDone = 0;
    private int burstsDone = 0;
    private boolean flashDone = false;

    private SectorEntityToken rift;
    private LocationAPI where;
    private Vector2f origin;
    private float dirDeg;
    private float facing;
    private float spin;
    private final List<Drifter> drifters = new ArrayList<>();
    private Vector2f lastShip;
    private Vector2f restAt;
    private boolean snapLogged = false;

    private transient long lastNanos;

    /**
     * The game's own help popups (not enough crew, combat readiness below 20%) would open during the
     * show. Until the briefing, the fleet gets the crew it lacks and a little CR on loan, so the game
     * sees nothing wrong. Everything is put back exactly when the briefing opens; the popups follow it.
     */
    private boolean warningsHeld = false;
    private int loanedCrew = 0;
    private final java.util.HashMap<String, Float> heldCR = new java.util.HashMap<>();
    static final float LOAN_CR = 0.25f;

    private void holdWarnings(CampaignFleetAPI fleet) {
        warningsHeld = true;
        try {
            float need = fleet.getFleetData().getMinCrew() - fleet.getCargo().getCrew();
            loanedCrew = Math.max(0, (int) Math.ceil(need));
            if (loanedCrew > 0) fleet.getCargo().addCrew(loanedCrew);
            for (com.fs.starfarer.api.fleet.FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
                float cr = m.getRepairTracker().getCR();
                float lent = Math.min(m.getRepairTracker().getMaxCR(), LOAN_CR);
                if (cr < lent) {
                    heldCR.put(m.getId(), cr);
                    m.getRepairTracker().setCR(lent);
                }
            }
        } catch (Throwable e) {
            Global.getLogger(RiftArrival.class).warn("tdso: could not hold the start warnings", e);
        }
    }

    private void releaseWarnings() {
        if (!warningsHeld) return;
        warningsHeld = false;
        try {
            CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
            if (fleet == null) return;
            if (loanedCrew > 0) fleet.getCargo().removeCrew(Math.min(loanedCrew, fleet.getCargo().getCrew()));
            loanedCrew = 0;
            for (com.fs.starfarer.api.fleet.FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
                Float cr = heldCR.get(m.getId());
                if (cr != null) m.getRepairTracker().setCR(cr);
            }
            heldCR.clear();
        } catch (Throwable e) {
            Global.getLogger(RiftArrival.class).warn("tdso: could not release the start warnings", e);
        }
    }

    private static final class Drifter {
        String variant;
        float startT, dirDeg, dist, facing0, spin;
        SectorEntityToken entity;
    }

    private static final float[] BOOM_TIMES = {1.0f, 1.9f, 3.0f, 4.4f, 6.2f, 9.0f, 12.5f};
    private static final float[] BURST_TIMES = {0.35f, 1.2f, 2.4f, 4.0f};
    private static final int[] BURST_COUNTS = {60, 30, 25, 15};

    public boolean isDone() {
        return done;
    }

    public boolean runWhilePaused() {
        return true;
    }

    /** True while the arrival sequence still has to run or is running (the briefing waits for it). */
    public static boolean pending() {
        for (EveryFrameScript s : Global.getSector().getScripts()) {
            if (s instanceof RiftArrival && !((RiftArrival) s).briefingShown) return true;
        }
        return false;
    }

    /** Real seconds since the last frame, capped so a hitch or a reload does not jump the show. */
    private float realDelta() {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0f : (now - lastNanos) / 1e9f;
        lastNanos = now;
        return Math.max(0f, Math.min(0.1f, dt));
    }

    public void advance(float amount) {
        if (done) return;
        SectorAPI sector = Global.getSector();
        if (!warningsHeld && !briefingShown && sector.getPlayerFleet() != null) holdWarnings(sector.getPlayerFleet());
        if (Global.getCurrentState() != GameState.CAMPAIGN || sector.isInNewGameAdvance()) {
            waitSeconds = 0f;
            lastNanos = 0L;
            return;
        }
        CampaignFleetAPI fleet = sector.getPlayerFleet();
        if (fleet == null) return;
        float real = realDelta();
        try {
            if (!briefingShown) cutscene(true);
            if (t < 0f) {
                waitSeconds += real;
                if (waitSeconds < 0.5f) return;
                begin(fleet);
                sector.setPaused(false);
                t = 0f;
                return;
            }
            // Campaign time: the game must run for new entities, motion and the camera to update.
            // If the player or a game popup pauses it, the show waits.
            if (sector.isPaused()) return;
            if (where != fleet.getContainingLocation()) {
                finishEarly();   // she left before the show was over (should not happen)
                return;
            }
            float dt = Math.min(0.1f, amount);
            float prev = t;
            t += dt;
            run(fleet, prev, dt);
        } catch (Throwable e) {
            Global.getLogger(RiftArrival.class).warn("tdso: rift arrival failed; skipping it", e);
            finishEarly();
        }
    }

    /**
     * Cutscene mode until the briefing: the interface is hidden, so the game's own warnings (crew,
     * supplies) cannot pop up over the arrival, and clicks on the map are ignored.
     */
    private static void cutscene(boolean on) {
        // Hiding the interface hid the game's own popups too: they paused the game unseen and the
        // show froze. Only make sure an interface hidden by an older build comes back.
        if (on) return;
        try {
            if (Global.getSector().getCampaignUI().isHideUI()) Global.getSector().getCampaignUI().setHideUI(false);
        } catch (Throwable ignored) {
        }
    }

    private void begin(CampaignFleetAPI fleet) {
        // A leftover orbit from the new-game spawn would pull her back to where she started (the rift)
        // the moment the scripted throw stops moving her.
        if (fleet.getOrbit() != null) {
            Global.getLogger(RiftArrival.class).info("tdso: rift arrival cleared the fleet's orbit around "
                    + (fleet.getOrbitFocus() == null ? "nothing" : fleet.getOrbitFocus().getName()));
            fleet.setOrbit(null);
        }
        where = fleet.getContainingLocation();
        origin = new Vector2f(fleet.getLocation());
        Random r = new Random();
        float out = r.nextFloat() * 360f;
        if (where instanceof StarSystemAPI && ((StarSystemAPI) where).getStar() != null) {
            Vector2f star = ((StarSystemAPI) where).getStar().getLocation();
            out = Misc.getAngleInDegrees(star, origin) + (r.nextFloat() - 0.5f) * 120f;
        }
        dirDeg = out;
        facing = dirDeg + 120f + r.nextFloat() * 120f;      // thrown out sideways or backwards
        spin = (r.nextBoolean() ? 1f : -1f) * (SPIN_MIN + r.nextFloat() * (SPIN_MAX - SPIN_MIN));

        rift = where.addCustomEntity(null, null, RIFT_ENTITY, Factions.NEUTRAL, null);
        rift.setLocation(origin.x, origin.y);

        List<String> pool = new ArrayList<>();
        for (String v : WRECK_VARIANTS) {
            if (Global.getSettings().doesVariantExist(v)) pool.add(v);
        }
        for (int i = 0; i < WRECKS && !pool.isEmpty(); i++) {
            Drifter d = new Drifter();
            d.variant = pool.remove(r.nextInt(pool.size()));
            d.startT = 0.6f + i * 0.55f + r.nextFloat() * 0.3f;
            float side = (i % 2 == 0 ? 1f : -1f) * (18f + r.nextFloat() * 45f);
            d.dirDeg = dirDeg + side;
            d.dist = 450f + r.nextFloat() * 900f;
            d.facing0 = r.nextFloat() * 360f;
            d.spin = (r.nextBoolean() ? 1f : -1f) * (35f + r.nextFloat() * 70f);
            drifters.add(d);
        }
        lastShip = new Vector2f(origin);
        Global.getLogger(RiftArrival.class).info("tdso: rift arrival started, " + drifters.size() + " wrecks");
    }

    /** Fast at first, then slowing to a stop at exactly 1 after {@code length} seconds. */
    static float ease(float u, float length, float decay) {
        if (u <= 0f) return 0f;
        if (u >= length) return 1f;
        return (float) ((1.0 - Math.exp(-decay * u)) / (1.0 - Math.exp(-decay * length)));
    }

    private Vector2f along(float deg, float dist) {
        double a = Math.toRadians(deg);
        return new Vector2f(origin.x + (float) Math.cos(a) * dist, origin.y + (float) Math.sin(a) * dist);
    }

    private void run(CampaignFleetAPI fleet, float prev, float dt) {
        RiftFxPlugin fx = rift != null ? (RiftFxPlugin) rift.getCustomPlugin() : null;

        // the ship: thrown out of the rift, slowing to a drift
        boolean thrown = t <= SHIP_OUT_AT + THROW_TIME + 0.2f;
        if (thrown) {
            Vector2f p = along(dirDeg, THROW_DISTANCE * ease(t - SHIP_OUT_AT, THROW_TIME, THROW_DECAY));
            fleet.setLocation(p.x, p.y);
            fleet.setMoveDestination(p.x, p.y);
            restAt = new Vector2f(p);
        } else if (drifting && restAt != null && briefingShown
                && !Global.getSector().getCampaignUI().isShowingDialog()) {
            // the player has the helm once they order her somewhere
            if (Misc.getDistance(fleet.getMoveDestination(), restAt) > 25f
                    || fleet.getVelocity().length() > 5f) {
                drifting = false;
            }
        }
        if (drifting) {
            facing += spin * dt;
            fleet.setFacing(facing);
            if (!thrown && restAt != null) {
                fleet.getVelocity().set(0f, 0f);
                // Until the briefing she is the show's to move: hold her where the throw left her. Something
                // in the game (an orbit, a move order) sometimes put her back at the rift once the throw ended.
                if (!briefingShown) {
                    if (Misc.getDistance(fleet.getLocation(), restAt) > 50f && !snapLogged) {
                        snapLogged = true;
                        Global.getLogger(RiftArrival.class).warn("tdso: rift arrival: fleet pulled "
                                + (int) Misc.getDistance(fleet.getLocation(), restAt) + " units from its rest point at t="
                                + t + " (orbit " + (fleet.getOrbit() != null) + ", move dest "
                                + fleet.getMoveDestination() + "); holding it");
                    }
                    if (fleet.getOrbit() != null) fleet.setOrbit(null);
                    fleet.setLocation(restAt.x, restAt.y);
                    fleet.setMoveDestination(restAt.x, restAt.y);
                }
            }
        }

        Vector2f ship = fleet.getLocation();
        Vector2f vel = new Vector2f(0f, 0f);
        if (dt > 0f && lastShip != null) {
            vel.set((ship.x - lastShip.x) / dt, (ship.y - lastShip.y) / dt);
        }
        lastShip = new Vector2f(ship);

        // the escorts' wrecks, tumbling out after her
        for (Drifter d : drifters) {
            if (t < d.startT) continue;
            if (d.entity == null) {
                d.entity = addWreck(d.variant);
                if (d.entity == null) continue;
            }
            float u = t - d.startT;
            if (u > THROW_TIME + 1.5f) continue;
            Vector2f p = along(d.dirDeg, d.dist * ease(u, THROW_TIME + 1f, 0.7f));
            d.entity.setLocation(p.x, p.y);
            d.entity.setFacing(d.facing0 + d.spin * (float) (1.0 - Math.exp(-0.6 * u)) / 0.6f);
        }

        if (fx != null) {
            if (!flashDone && t >= 0.25f) {
                flashDone = true;
                fx.flash(origin, null, 900f, 1.6f, new Color(210, 160, 255));
                fx.flash(origin, null, 400f, 0.8f, new Color(255, 245, 255));
                try {
                    Global.getSoundPlayer().playSound("gate_explosion", 1f, 1f, origin, Misc.ZERO);
                } catch (Throwable ignored) {
                }
            }

            // secondary explosions on the burning ship
            while (boomsDone < BOOM_TIMES.length && t >= BOOM_TIMES[boomsDone]) {
                boomsDone++;
                float rad = Math.max(40f, fleet.getRadius());
                Vector2f at = new Vector2f(ship.x + (float) (Math.random() - 0.5) * rad,
                        ship.y + (float) (Math.random() - 0.5) * rad);
                fx.flash(at, new Vector2f(vel.x * 0.3f, vel.y * 0.3f), rad * 2.2f, 0.9f, new Color(255, 150, 60));
                fx.flash(at, new Vector2f(vel.x * 0.3f, vel.y * 0.3f), rad * 0.9f, 0.5f, new Color(255, 235, 180));
                fx.burst(at, dirDeg + 180f, 180f, 6, 30f, 120f);
            }

            while (burstsDone < BURST_TIMES.length && t >= BURST_TIMES[burstsDone]) {
                fx.burst(origin, dirDeg, 70f, BURST_COUNTS[burstsDone], 120f, 460f);
                burstsDone++;
            }
            if (t < RIFT_OPEN) {
                float u = t / RIFT_OPEN;
                fx.riftScale = 1f - (1f - u) * (1f - u);
            } else if (t < RIFT_CLOSE_START) {
                fx.riftScale = 1f;
            } else {
                fx.riftScale = Math.max(0f, 1f - (t - RIFT_CLOSE_START) / (RIFT_CLOSED - RIFT_CLOSE_START));
            }
            fx.riftAlpha = Math.min(1f, fx.riftScale * 1.5f);
            fx.riftAngle = dirDeg - 90f + 8f * (float) Math.sin(t * 0.7f);
            if (t < FIRE_FULL_UNTIL) fx.fireLevel = t >= SHIP_OUT_AT ? 1f : 0f;
            else fx.fireLevel = Math.max(0f, 1f - (t - FIRE_FULL_UNTIL) / (FIRE_OUT_AT - FIRE_FULL_UNTIL));
            fx.step(dt, ship, vel, fleet.getRadius());
        }

        if (!fieldPlaced && t >= 5f) {
            fieldPlaced = true;
            placeDebrisField();
        }

        if (!briefingShown && t >= BRIEFING_AT && !Global.getSector().getCampaignUI().isShowingDialog()) {
            briefingShown = true;
            cutscene(false);
            releaseWarnings();
            CitadelOps.get().briefingShown = true;
            BriefingDialog.show();
        }

        if (t >= END_AT) {
            removeRift();
            if (!drifting) done = true;   // otherwise keep turning her until the player takes over
        }
    }

    private SectorEntityToken addWreck(String variant) {
        try {
            ShipRecoverySpecial.PerShipData ship = new ShipRecoverySpecial.PerShipData(
                    variant, ShipRecoverySpecial.ShipCondition.WRECKED, 0f);
            DerelictShipEntityPlugin.DerelictShipData params = new DerelictShipEntityPlugin.DerelictShipData(ship, false);
            SectorEntityToken e = where.addCustomEntity(null, null, Entities.WRECK, Factions.NEUTRAL, params);
            e.setLocation(origin.x, origin.y);
            e.setDiscoverable(false);
            return e;
        } catch (Throwable e) {
            Global.getLogger(RiftArrival.class).warn("tdso: could not add wreck " + variant, e);
            return null;
        }
    }

    private void placeDebrisField() {
        try {
            DebrisFieldTerrainPlugin.DebrisFieldParams p = new DebrisFieldTerrainPlugin.DebrisFieldParams(
                    450f, 1.2f, 365f, 0f);
            p.source = DebrisFieldTerrainPlugin.DebrisFieldSource.MIXED;
            SectorEntityToken field = Misc.addDebrisField(where, p, null);
            Vector2f at = along(dirDeg, THROW_DISTANCE * 0.45f);
            field.setLocation(at.x, at.y);
            field.setDiscoverable(false);
        } catch (Throwable e) {
            Global.getLogger(RiftArrival.class).warn("tdso: could not add the debris field", e);
        }
    }

    /** Skip what is left: put everything where it would end up and show the briefing. */
    private void finishEarly() {
        cutscene(false);
        releaseWarnings();
        if (!briefingShown) {
            briefingShown = true;
            try {
                CitadelOps.get().briefingShown = false;   // let the normal briefing popup take over
            } catch (Throwable ignored) {
            }
        }
        removeRift();
        done = true;
    }

    private void removeRift() {
        if (rift != null && rift.getContainingLocation() != null) {
            rift.getContainingLocation().removeEntity(rift);
        }
        rift = null;
    }
}
