package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.JumpPointAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.util.Misc;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Hyperspace Jump: the charged red-line drive throws the fleet into hyperspace at the course the player set
 * on the map, instead of into a star system.
 *
 * Within the drive's range (the same red line as Red Line Jump) it always works. Beyond it, the chance of
 * success is range / distance. A failed jump drops the fleet out at the edge of the drive's range, on the
 * line to the destination, and the strain wrecks her: with failure share F = 1 - chance, F of her Wormhole
 * Tech systems (each fighter bay counts as one) take F of a full repair's worth of damage, and the jump drive
 * always does. So a 25% jump that fails knocks out 75% of her systems by 75%, the drive included.
 *
 * Costs what a Red Line Jump costs: the full charge, JUMP_CR_COST CR, and fuel for the whole distance.
 */
public final class HyperJump {

    private static final Logger LOG = Global.getLogger(HyperJump.class);
    /** How far from the destination's hyperspace position she comes out, so she isn't on top of it. */
    public static final float ARRIVAL_SCATTER = 400f;

    private HyperJump() {
    }

    /** The course the player set on the map, or null. */
    public static SectorEntityToken target() {
        try {
            return Global.getSector().getUIData().getCourseTarget();
        } catch (Throwable t) {
            return null;
        }
    }

    /** Where in hyperspace the course leads: the target itself, or its star system's place in hyperspace. */
    public static Vector2f destination(SectorEntityToken target) {
        return target == null ? null : target.getLocationInHyperspace();
    }

    /** "Askonia", "a point in hyperspace near Askonia", or the target's own name. */
    public static String describe(SectorEntityToken target) {
        if (target == null) return "nowhere";
        if (target.getContainingLocation() != null && !target.getContainingLocation().isHyperspace()) {
            return "the " + target.getContainingLocation().getNameWithLowercaseType() + " (" + target.getName() + ")";
        }
        return target.getName() == null || target.getName().isEmpty() ? "the marked point" : target.getName();
    }

    public static float distanceLY(CampaignFleetAPI fleet, SectorEntityToken target) {
        Vector2f d = destination(target);
        return d == null ? 0f : Misc.getDistanceLY(fleet.getLocationInHyperspace(), d);
    }

    /** 1 within range; range / distance beyond it; 0 when the drive can't reach at all. */
    public static float successChance(float distanceLY, float rangeLY) {
        if (rangeLY <= 0f) return 0f;
        if (distanceLY <= rangeLY) return 1f;
        return rangeLY / distanceLY;
    }

    public static float fuelCost(CampaignFleetAPI fleet, float distanceLY) {
        return (float) Math.ceil(fleet.getLogistics().getFuelCostPerLightYear() * distanceLY);
    }

    /** Why the jump can't be made now, or null. */
    public static String blocker(CampaignFleetAPI fleet) {
        CitadelOps ops = CitadelOps.get();
        if (fleet == null || CitadelOps.findCitadel(fleet) == null) return "The Citadel is not in your fleet.";
        if (ops.terminal) return "The jump drive is offline until her systems are back online.";
        if (CitadelOps.driveStrength(CitadelOps.findCitadel(fleet)) <= 0f) {
            return "The jump drive is offline: field repairs (Restoration duty) bring it back to 60%, a dock does the rest.";
        }
        if (!ops.isCharged()) return "The jump drive isn't fully charged.";
        SectorEntityToken target = target();
        if (target == null) return "Set a course on the map first: the jump goes to that destination.";
        if (fleet.getCargo().getFuel() < fuelCost(fleet, distanceLY(fleet, target))) return "Not enough fuel.";
        return null;
    }

    /** Makes the jump. Returns the result line for the dialog. */
    public static String execute(CampaignFleetAPI fleet) {
        CitadelOps ops = CitadelOps.get();
        FleetMemberAPI citadel = CitadelOps.findCitadel(fleet);
        SectorEntityToken target = target();
        if (citadel == null || target == null) return "Nothing to jump to.";
        Vector2f b = destination(target);
        Vector2f a = new Vector2f(fleet.getLocationInHyperspace());
        float distance = Misc.getDistanceLY(a, b);
        float range = CitadelOps.fullRangeLY(fleet);
        float chance = successChance(distance, range);
        boolean failed = Math.random() >= chance;

        fleet.getCargo().removeFuel(fuelCost(fleet, distance));
        citadel.getRepairTracker().applyCREvent(-CitadelOps.JUMP_CR_COST, "tdso_hyper_jump", "Hyperspace jump");
        ops.jumpCharge = 0f;
        ops.chargeAnnounced = false;
        ops.chargeQuarterAnnounced = 0;

        Vector2f at;
        String result;
        if (!failed) {
            at = Misc.getPointWithinRadius(b, ARRIVAL_SCATTER);
            result = "The Citadel tears into hyperspace beside " + describe(target) + ".";
        } else {
            // The drive carried her as far as it could, then gave out.
            float t = distance <= 0f ? 0f : Math.max(0f, Math.min(1f, range / distance));
            at = new Vector2f(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t);
            float share = 1f - chance;
            String damage = applyFailure(citadel, share);
            result = String.format("The jump fails %.1f light-years out, short of %s. The overloaded drive tears "
                    + "through her: %s.", range, describe(target), damage);
        }
        LOG.info(String.format("tdso: hyperspace jump to %s, %.1f LY, range %.1f LY, chance %.2f, %s",
                describe(target), distance, range, chance, failed ? "FAILED" : "ok"));

        SectorEntityToken dest = Global.getSector().getHyperspace().createToken(at.x, at.y);
        com.tdso.supercapitals.campaign.arrival.RiftJump.start(fleet, dest, "Hyperspace", result,
                failed ? Misc.getNegativeHighlightColor() : Misc.getPositiveHighlightColor());
        return result;
    }

    /**
     * A failed jump: share F of her systems (each bay counts as one) take F of a full repair, chosen at
     * random, and the jump drive always does. Returns a summary for the message.
     */
    static String applyFailure(FleetMemberAPI citadel, float share) {
        Restoration r = Restoration.getOrCreate(citadel);
        int bays = citadel.getHullSpec().getFighterBays();
        // Every system once, every bay once; a bay entry is its number, a system entry is -1 - its index.
        List<Integer> pool = new ArrayList<>();
        for (int i = 0; i < Restoration.SYSTEMS.length; i++) pool.add(-1 - i);
        for (int n = 1; n <= bays; n++) pool.add(n);
        Collections.shuffle(pool, new Random());
        int hits = Math.max(1, Math.round(share * pool.size()));

        List<String> systems = new ArrayList<>();
        int bayHits = 0;
        for (int i = 0; i < hits && i < pool.size(); i++) {
            int e = pool.get(i);
            if (e > 0) {
                r.damage(Restoration.SYS_BAY, e, share);
                bayHits++;
            } else {
                systems.add(r.damage(Restoration.SYSTEMS[-1 - e], 0, share));
            }
        }
        r.damage(Restoration.SYS_JUMP_DRIVE, 0, share);
        citadel.updateStats();
        RestorationIntel.ensure();

        List<String> parts = new ArrayList<>();
        parts.add("the jump drive");
        parts.addAll(systems);
        if (bayHits > 0) parts.add(bayHits == 1 ? "1 fighter bay" : bayHits + " fighter bays");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append(i == parts.size() - 1 ? " and " : ", ");
            sb.append(parts.get(i));
        }
        return sb + " damaged, each by " + Math.round(share * 100f) + "% of a full repair";
    }
}
