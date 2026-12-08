package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.loading.FighterWingSpecAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.ui.CitadelLog;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

/**
 * Forward Engagement: the Citadel launches one of her own fighter wings at the hostile fleet the player is heading
 * for (the player fleet's interaction target, set by clicking a fleet on the map). The wing races out, catches the
 * target and pins it in place, cutting its burn, so the slow Citadel can catch up. It can hold for
 * {@link #HOLD_DAYS} days. When the Citadel engages, the wing rejoins her air group for the fight. If she does not
 * engage in time, the target overwhelms the wing and it is lost (supplies and days to rebuild).
 *
 * Fighters have no burn of their own, so the wing is not a fleet: it is a drawn map entity
 * ({@link StrikeWingPlugin}) this class steers. No fleet AI, so it never starts or joins a fight by itself.
 * State lives in CitadelOps (strike*).
 */
public final class ForwardEngagement {

    private ForwardEngagement() {
    }

    private static final Logger LOG = Global.getLogger(ForwardEngagement.class);

    public static final String ENTITY = "tdso_strike_wing";
    /** Farthest a target can be when the wing launches (same location only, beyond both radii). */
    public static final float LAUNCH_RANGE = 4000f;
    /** Days the wing can pin the target before it is overwhelmed. */
    public static final float HOLD_DAYS = 3f;
    /** Target's max burn while pinned. */
    public static final float PIN_BURN_MULT = 0.15f;
    /** The wing's speed, as a burn level: well past anything it chases. */
    public static final float WING_BURN = 20f;
    public static final float TURNAROUND_DAYS = 3f;
    public static final float REBUILD_DAYS = 25f;
    public static final float LOSS_SUPPLIES = 40f;

    private static final String PIN_ID = "tdso_strike_pin";

    public static boolean isOut(CitadelOps ops) {
        return ops != null && ops.strikeWing != null;
    }

    public static boolean canRecall(CitadelOps ops) {
        return isOut(ops) && !ops.strikeReturning;
    }

    /** The fleet the player is heading for, if it is one. */
    public static CampaignFleetAPI target(CampaignFleetAPI player) {
        if (player == null) return null;
        SectorEntityToken t = player.getInteractionTarget();
        return t instanceof CampaignFleetAPI ? (CampaignFleetAPI) t : null;
    }

    /** A wing fitted in a working bay, or null. */
    public static String readyWing(CampaignFleetAPI player) {
        FleetMemberAPI c = CitadelOps.findCitadel(player);
        if (c == null) return null;
        ShipVariantAPI v = c.getVariant();
        Restoration r = Restoration.forMember(c.getId());
        int bays = c.getHullSpec().getFighterBays();
        for (int i = 0; i < bays; i++) {
            String w = v.getWingId(i);
            if (w == null || w.isEmpty()) continue;
            if (r == null || r.isOnline(Restoration.BAY_PREFIX + (i + 1))) return w;
        }
        return null;
    }

    public static String wingName(String wingId) {
        try {
            FighterWingSpecAPI spec = Global.getSettings().getFighterWingSpec(wingId);
            return spec.getWingName();
        } catch (Throwable t) {
            return "fighter";
        }
    }

    /** Why the wing can't launch now, or null. */
    public static String blocker(CampaignFleetAPI player) {
        CitadelOps ops = CitadelOps.get();
        if (player == null || CitadelOps.findCitadel(player) == null) return "The Citadel is not in your fleet.";
        if (ops.terminal) return "Her systems are offline: nothing can launch.";
        if (CitadelOps.sysStrength(player, Restoration.FORWARD_DECK) <= 0f) {
            return "The forward engagement deck is offline: repair it under Restoration.";
        }
        if (isOut(ops)) return "The strike wing is already out.";
        if (ops.strikeCooldown > 0f) {
            return "The strike wing is not ready: " + (int) Math.ceil(ops.strikeCooldown) + " days.";
        }
        if (readyWing(player) == null) return "No fighter wing ready: fit a wing in a working bay.";
        CampaignFleetAPI t = target(player);
        if (t == null || !t.isAlive()) return "No target: click a fleet on the map to set course for it first.";
        if (t.getContainingLocation() != player.getContainingLocation()) return "The target is not here.";
        if (!t.isHostileTo(player)) return t.getName() + " is not hostile.";
        float d = Misc.getDistance(player, t) - player.getRadius() - t.getRadius();
        if (d > LAUNCH_RANGE) return t.getName() + " is too far: the wing launches at fleets within "
                + (int) LAUNCH_RANGE + " units.";
        return null;
    }

    /** Days for the Citadel to reach the entity at her current top speed (rough: the target moves). */
    public static float citadelEta(CampaignFleetAPI player, SectorEntityToken t) {
        float perDay = Math.max(1f, player.getTravelSpeed()) * Global.getSector().getClock().getSecondsPerDay();
        float d = Math.max(0f, Misc.getDistance(player, t) - player.getRadius() - t.getRadius());
        return d / perDay;
    }

    public static String launch(CampaignFleetAPI player) {
        String b = blocker(player);
        if (b != null) return b;
        CitadelOps ops = CitadelOps.get();
        CampaignFleetAPI t = target(player);
        String wing = readyWing(player);

        LocationAPI here = player.getContainingLocation();
        SectorEntityToken e = here.addCustomEntity(null, null, ENTITY, Factions.PLAYER, wing);
        e.setLocation(player.getLocation().x, player.getLocation().y);
        StrikeWingPlugin p = plugin(e);
        if (p != null) {
            p.wingId = wing;
            p.facing = Misc.getAngleInDegrees(player.getLocation(), t.getLocation());
        }

        ops.strikeWing = e;
        ops.strikeWingId = wing;
        ops.strikeTarget = t;
        ops.strikeTargetName = t.getName();
        ops.strikePinned = false;
        ops.strikeReturning = false;
        ops.strikeHoldLeft = HOLD_DAYS;
        LOG.info("tdso: strike wing (" + wing + ") launched at " + t.getName());
        String msg = "A " + wingName(wing) + " wing launches at " + t.getName() + ". Once it catches them it can hold "
                + "them for " + (int) HOLD_DAYS + " days: engage before then, or the wing is lost.";
        CitadelLog.post(msg, Misc.getHighlightColor());
        return msg;
    }

    public static String recall(CitadelOps ops) {
        if (!canRecall(ops)) return "The strike wing is not out, or already on its way back.";
        returnHome(ops, "Strike wing recalled: breaking off and flying back to the Citadel.");
        return "Strike wing recalled.";
    }

    /** Every frame, from the campaign script. */
    public static void track(CitadelOps ops, float days) {
        if (ops.strikeCooldown > 0f) ops.strikeCooldown = Math.max(0f, ops.strikeCooldown - days);
        SectorEntityToken w = ops.strikeWing;
        if (w == null) return;
        if (w.getContainingLocation() == null) {   // removed under us
            ops.strikeWing = null;
            return;
        }
        float step = Misc.getSpeedForBurnLevel(WING_BURN) * days * Global.getSector().getClock().getSecondsPerDay();
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();

        if (ops.strikeReturning) {
            if (player == null || player.getContainingLocation() != w.getContainingLocation()) {
                home(ops, false);
                return;
            }
            if (moveToward(w, player.getLocation(), step, player.getRadius() * 0.5f)) home(ops, false);
            return;
        }

        CampaignFleetAPI t = ops.strikeTarget;
        if (t == null || !t.isAlive() || t.getContainingLocation() != w.getContainingLocation()) {
            returnHome(ops, "The strike wing lost its target and is flying back to the Citadel.");
            return;
        }

        BattleAPI battle = t.getBattle();
        if (battle != null && battle.isPlayerInvolved()) {
            home(ops, true);   // it lands and fights from her bays
            return;
        }

        if (!ops.strikePinned) {
            if (moveToward(w, t.getLocation(), step, t.getRadius() + 30f)) {
                ops.strikePinned = true;
                ops.strikeHoldLeft = HOLD_DAYS;
                CitadelLog.post("The strike wing has caught " + t.getName() + " and is pinning them down. "
                        + "Engage within " + (int) HOLD_DAYS + " days.", Misc.getHighlightColor());
                LOG.info("tdso: strike wing pinned " + t.getName());
            }
            return;
        }

        // Pinned: the target barely moves; the wing circles it.
        t.getStats().addTemporaryModMult(0.1f, PIN_ID, "Pinned by a strike wing", PIN_BURN_MULT,
                t.getStats().getFleetwideMaxBurnMod());
        StrikeWingPlugin p = plugin(w);
        float r = t.getRadius() + 40f;
        float ang = (p == null ? 0f : p.orbitAngle) + days * 360f;   // about a lap a day
        if (p != null) {
            p.orbitAngle = ang % 360f;
            p.facing = ang + 90f;
        }
        Vector2f at = Misc.getUnitVectorAtDegreeAngle(ang);
        w.setLocation(t.getLocation().x + at.x * r, t.getLocation().y + at.y * r);

        ops.strikeHoldLeft -= days;
        if (ops.strikeHoldLeft <= 0f) lost(ops, "overwhelmed by " + ops.strikeTargetName + " before the Citadel engaged");
    }

    /** Moves the entity toward a point; true when within {@code arrive} of it. Turns it to face the way it flies. */
    private static boolean moveToward(SectorEntityToken e, Vector2f to, float step, float arrive) {
        Vector2f from = e.getLocation();
        float d = Misc.getDistance(from, to);
        StrikeWingPlugin p = plugin(e);
        if (p != null && d > 1f) p.facing = Misc.getAngleInDegrees(from, to);
        if (d <= arrive + step) {
            if (d > arrive) {
                float f = (d - arrive) / d;
                e.setLocation(from.x + (to.x - from.x) * f, from.y + (to.y - from.y) * f);
            }
            return true;
        }
        float f = step / d;
        e.setLocation(from.x + (to.x - from.x) * f, from.y + (to.y - from.y) * f);
        return false;
    }

    private static StrikeWingPlugin plugin(SectorEntityToken e) {
        return e != null && e.getCustomPlugin() instanceof StrikeWingPlugin ? (StrikeWingPlugin) e.getCustomPlugin() : null;
    }

    private static void returnHome(CitadelOps ops, String msg) {
        ops.strikeReturning = true;
        ops.strikePinned = false;
        ops.strikeTarget = null;
        CitadelLog.post(msg, Misc.getHighlightColor());
    }

    private static void remove(CitadelOps ops) {
        SectorEntityToken w = ops.strikeWing;
        ops.strikeWing = null;
        ops.strikeTarget = null;
        ops.strikeReturning = false;
        ops.strikePinned = false;
        if (w != null && w.getContainingLocation() != null) w.getContainingLocation().removeEntity(w);
    }

    private static void home(CitadelOps ops, boolean intoBattle) {
        String name = wingName(ops.strikeWingId);
        remove(ops);
        ops.strikeCooldown = TURNAROUND_DAYS;
        CitadelLog.post(intoBattle ? "The " + name + " wing rejoins the Citadel's air group for the fight."
                : "The strike wing is back aboard the Citadel.", Misc.getPositiveHighlightColor());
    }

    static void lost(CitadelOps ops, String how) {
        remove(ops);
        ops.strikesLost++;
        ops.strikeCooldown = REBUILD_DAYS;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player != null) player.getCargo().removeSupplies(Math.min(LOSS_SUPPLIES, player.getCargo().getSupplies()));
        CitadelLog.post("Strike wing lost: " + how + ". Replacing its craft and pilots takes " + (int) REBUILD_DAYS
                + " days and " + (int) LOSS_SUPPLIES + " supplies.", Misc.getNegativeHighlightColor());
        LOG.info("tdso: strike wing lost (" + how + ")");
    }

    /** One line for the status panel, or "". */
    public static String statusLine(CitadelOps ops) {
        if (isOut(ops)) {
            if (ops.strikeReturning) return "Strike wing: returning";
            if (ops.strikePinned) return "Strike wing: pinning " + ops.strikeTargetName + ", "
                    + String.format("%.1f", Math.max(0f, ops.strikeHoldLeft)) + " days left";
            return "Strike wing: running down " + ops.strikeTargetName;
        }
        if (ops.strikeCooldown > 0f) return "Strike wing: ready in " + (int) Math.ceil(ops.strikeCooldown) + " days";
        return "";
    }
}
