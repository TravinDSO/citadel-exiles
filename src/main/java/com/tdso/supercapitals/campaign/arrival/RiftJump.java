package com.tdso.supercapitals.campaign.arrival;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;

/**
 * A Citadel jump, played like the rift she arrived through at the start.
 *
 * Departure: she turns to face her destination, a rift tears open ahead of her, and she accelerates hard into
 * it; then the game's own transition carries her across. Arrival (not in hyperspace): a rift opens where she
 * comes out, she is thrown clear and brakes hard, and the rift closes behind her. The jump's result message
 * is posted on arrival.
 *
 * Runs on campaign time and waits while the game is paused. Saved with the game: fields must stay
 * serializable. If anything goes wrong, it falls back to a plain transition.
 */
public class RiftJump implements EveryFrameScript {

    private static final Logger LOG = Global.getLogger(RiftJump.class);

    // departure
    static final float TURN_TIME = 2.0f;
    static final float RIFT_OPEN_AT = 1.2f, RIFT_OPEN_TIME = 1.0f;
    static final float RIFT_AHEAD = 700f;
    static final float RUN_AT = 2.2f, RUN_TIME = 1.6f;
    // arrival
    static final float ARRIVE_OPEN_TIME = 0.35f;
    static final float THROW_AT = 0.2f, THROW_TIME = 2.5f, THROW_DECAY = 2.6f, THROW_DISTANCE = 600f;
    static final float ARRIVE_CLOSE_AT = 2.0f, ARRIVE_CLOSE_TIME = 2.0f;

    static final Color RIFT_FLASH = new Color(210, 160, 255);
    static final Color WHITE_FLASH = new Color(255, 245, 255);
    static final Color SPARK = new Color(140, 230, 255);

    private enum Phase { DEPART, TRANSIT, ARRIVE, DONE }

    private Phase phase = Phase.DEPART;
    private final SectorEntityToken dest;
    private final String destName;
    private final String message;
    private final Color messageColor;
    private final float dirDeg;

    private float t = 0f;
    private LocationAPI from;
    private Vector2f origin;
    private float facing0;
    private SectorEntityToken departRift;
    private boolean departFlash, sparked1, sparked2;
    private boolean transitioned;

    private SectorEntityToken arriveRift;
    private Vector2f arriveAt;
    private boolean arriveFlash;
    private float waitTransit;

    private RiftJump(CampaignFleetAPI fleet, SectorEntityToken dest, String destName, String message, Color color) {
        this.dest = dest;
        this.destName = destName;
        this.message = message;
        this.messageColor = color;
        Vector2f a = fleet.getLocationInHyperspace();
        Vector2f b = dest.getLocationInHyperspace();
        this.dirDeg = (a == null || b == null || Misc.getDistance(a, b) < 1f) ? fleet.getFacing() : Misc.getAngleInDegrees(a, b);
        this.from = fleet.getContainingLocation();
        this.origin = new Vector2f(fleet.getLocation());
        this.facing0 = fleet.getFacing();
    }

    /** Plays the jump to dest; the result message is posted when she arrives. */
    public static void start(CampaignFleetAPI fleet, SectorEntityToken dest, String destName, String resultMessage,
                             Color messageColor) {
        try {
            Global.getSector().addScript(new RiftJump(fleet, dest, destName, resultMessage, messageColor));
        } catch (Throwable e) {
            LOG.warn("tdso: rift jump could not start; plain transition", e);
            Global.getSector().doHyperspaceTransition(fleet, fleet, new JumpPointAPI.JumpDestination(dest, destName));
            post(resultMessage, messageColor);
        }
    }

    public boolean isDone() {
        return phase == Phase.DONE;
    }

    public boolean runWhilePaused() {
        return false;
    }

    public void advance(float amount) {
        if (phase == Phase.DONE) return;
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return;
        float dt = Math.min(0.1f, amount);
        try {
            switch (phase) {
                case DEPART:
                    depart(fleet, dt);
                    break;
                case TRANSIT:
                    transit(fleet, dt);
                    break;
                case ARRIVE:
                    arrive(fleet, dt);
                    break;
                default:
                    break;
            }
        } catch (Throwable e) {
            LOG.warn("tdso: rift jump failed; finishing plainly", e);
            fallback(fleet);
        }
    }

    private Vector2f ahead(Vector2f from, float dist) {
        Vector2f u = Misc.getUnitVectorAtDegreeAngle(dirDeg);
        return new Vector2f(from.x + u.x * dist, from.y + u.y * dist);
    }

    private static RiftFxPlugin fx(SectorEntityToken rift) {
        return rift == null ? null : (RiftFxPlugin) rift.getCustomPlugin();
    }

    // ---- departure -------------------------------------------------------------------------

    private void depart(CampaignFleetAPI fleet, float dt) {
        if (fleet.getContainingLocation() != from || fleet.isInHyperspaceTransition()) {
            fallback(fleet);
            return;
        }
        t += dt;

        // turn to face the destination, shortest way round
        float turn = shortest(facing0, dirDeg);
        float u = Math.min(1f, t / TURN_TIME);
        float eased = u * u * (3f - 2f * u);
        fleet.setFacing(facing0 + turn * eased);

        Vector2f riftAt = ahead(origin, RIFT_AHEAD);
        if (departRift == null && t >= RIFT_OPEN_AT) {
            departRift = from.addCustomEntity(null, null, RiftArrival.RIFT_ENTITY, Factions.NEUTRAL, null);
            departRift.setLocation(riftAt.x, riftAt.y);
        }
        RiftFxPlugin fx = fx(departRift);
        if (fx != null) {
            float o = Math.min(1f, (t - RIFT_OPEN_AT) / RIFT_OPEN_TIME);
            fx.riftScale = 1f - (1f - o) * (1f - o);
            fx.riftAlpha = Math.min(1f, fx.riftScale * 1.5f);
            fx.riftAngle = dirDeg - 90f + 6f * (float) Math.sin(t * 0.8f);
            fx.fireLevel = 0f;
            if (!departFlash && t >= RIFT_OPEN_AT + 0.1f) {
                departFlash = true;
                fx.flash(riftAt, null, 700f, 1.4f, RIFT_FLASH);
                fx.flash(riftAt, null, 300f, 0.7f, WHITE_FLASH);
            }
        }

        // hold position, then run hard into the rift
        float run = Math.max(0f, Math.min(1f, (t - RUN_AT) / RUN_TIME));
        float dist = RIFT_AHEAD * run * run * run;
        Vector2f p = ahead(origin, dist);
        fleet.setLocation(p.x, p.y);
        fleet.setMoveDestination(p.x, p.y);
        fleet.getVelocity().set(0f, 0f);
        if (fx != null) {
            Vector2f back = ahead(p, -Math.max(30f, fleet.getRadius()) * 0.8f);
            if (!sparked1 && run > 0.35f) {
                sparked1 = true;
                fx.flash(back, null, fleet.getRadius() * 1.6f, 0.6f, SPARK);
            }
            if (!sparked2 && run > 0.7f) {
                sparked2 = true;
                fx.flash(back, null, fleet.getRadius() * 2.2f, 0.6f, SPARK);
            }
            fx.step(dt, p, new Vector2f(), fleet.getRadius());
        }

        if (run >= 1f) {
            if (fx != null) {
                fx.flash(riftAt, null, 1100f, 1.6f, RIFT_FLASH);
                fx.flash(riftAt, null, 450f, 0.8f, WHITE_FLASH);
            }
            transition(fleet);
            phase = Phase.TRANSIT;
            t = 0f;
        }
    }

    /** Signed shortest turn from a to b, degrees. */
    private static float shortest(float a, float b) {
        float d = (b - a) % 360f;
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    private void transition(CampaignFleetAPI fleet) {
        if (transitioned) return;
        transitioned = true;
        if (dest.getContainingLocation() == fleet.getContainingLocation()) {
            // hyperspace to hyperspace (a jump from a storm that falls short): just come out at the drop point
            fleet.setLocation(dest.getLocation().x, dest.getLocation().y);
            fleet.setMoveDestination(dest.getLocation().x, dest.getLocation().y);
            fleet.getVelocity().set(0f, 0f);
            return;
        }
        Global.getSector().doHyperspaceTransition(fleet, fleet, new JumpPointAPI.JumpDestination(dest, destName));
    }

    // ---- crossing ---------------------------------------------------------------------------

    private void transit(CampaignFleetAPI fleet, float dt) {
        waitTransit += dt;
        boolean there = fleet.getContainingLocation() == dest.getContainingLocation() && !fleet.isInHyperspaceTransition();
        if (!there) {
            if (waitTransit > 30f) fallback(fleet);   // never arrived as expected: stop waiting
            return;
        }
        removeRift(departRift);
        departRift = null;
        if (fleet.isInHyperspace()) {
            finish();
            return;
        }
        arriveAt = new Vector2f(fleet.getLocation());
        arriveRift = fleet.getContainingLocation().addCustomEntity(null, null, RiftArrival.RIFT_ENTITY, Factions.NEUTRAL, null);
        arriveRift.setLocation(arriveAt.x, arriveAt.y);
        phase = Phase.ARRIVE;
        t = 0f;
    }

    // ---- arrival -----------------------------------------------------------------------------

    private void arrive(CampaignFleetAPI fleet, float dt) {
        if (fleet.getContainingLocation() != arriveRift.getContainingLocation()) {
            finish();
            return;
        }
        t += dt;
        RiftFxPlugin fx = fx(arriveRift);

        // thrown out, braking hard
        float u = t - THROW_AT;
        Vector2f p = ahead(arriveAt, THROW_DISTANCE * RiftArrival.ease(u, THROW_TIME, THROW_DECAY));
        if (t <= THROW_AT + THROW_TIME + 0.1f) {
            fleet.setLocation(p.x, p.y);
            fleet.setMoveDestination(p.x, p.y);
            fleet.setFacing(dirDeg);
            fleet.getVelocity().set(0f, 0f);
        }

        if (fx != null) {
            if (t < ARRIVE_CLOSE_AT) {
                float o = Math.min(1f, t / ARRIVE_OPEN_TIME);
                fx.riftScale = 1f - (1f - o) * (1f - o);
            } else {
                fx.riftScale = Math.max(0f, 1f - (t - ARRIVE_CLOSE_AT) / ARRIVE_CLOSE_TIME);
            }
            fx.riftAlpha = Math.min(1f, fx.riftScale * 1.5f);
            fx.riftAngle = dirDeg - 90f + 6f * (float) Math.sin(t * 0.8f);
            fx.fireLevel = 0f;
            if (!arriveFlash) {
                arriveFlash = true;
                fx.flash(arriveAt, null, 900f, 1.5f, RIFT_FLASH);
                fx.flash(arriveAt, null, 380f, 0.8f, WHITE_FLASH);
            }
            fx.step(dt, fleet.getLocation(), new Vector2f(), fleet.getRadius());
        }

        if (t >= Math.max(THROW_AT + THROW_TIME, ARRIVE_CLOSE_AT + ARRIVE_CLOSE_TIME) + 0.5f) {
            fleet.setMoveDestination(fleet.getLocation().x, fleet.getLocation().y);
            finish();
        }
    }

    // ---- ending ------------------------------------------------------------------------------

    private void finish() {
        removeRift(departRift);
        removeRift(arriveRift);
        departRift = null;
        arriveRift = null;
        if (phase != Phase.DONE) post(message, messageColor);
        phase = Phase.DONE;
    }

    private void fallback(CampaignFleetAPI fleet) {
        try {
            if (!transitioned && fleet != null) transition(fleet);
        } catch (Throwable e) {
            LOG.warn("tdso: plain transition failed too", e);
        }
        finish();
    }

    private static void removeRift(SectorEntityToken rift) {
        if (rift != null && rift.getContainingLocation() != null) rift.getContainingLocation().removeEntity(rift);
    }

    private static void post(String text, Color color) {
        if (text == null || text.isEmpty()) return;
        com.tdso.supercapitals.campaign.ui.CitadelLog.post(text, color == null ? Misc.getHighlightColor() : color);
    }
}
