package com.tdso.supercapitals.combat;

import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.impl.combat.BaseShipSystemScript;
import com.fs.starfarer.api.plugins.ShipSystemStatsScript;
import com.tdso.supercapitals.campaign.Restoration;

/**
 * Siege Drive: a one-direction burn for a superlarge hull.
 *
 * IN (line-up)  : turning and strafing are locked by the .csv flags; no extra thrust yet.
 * ACTIVE (burn) : big top-speed bonus, but only a small acceleration bonus, so the
 *                 ship takes many seconds to build up to burn speed.
 * OUT (brake)   : speed bonus removed and deceleration boosted, so it sheds speed fast.
 *
 * Damaged (Wormhole Tech): every bonus is scaled by the drive's strength, read live each frame so
 * a drive that fails mid-burn weakens at once. At strength 0 TdsoWormholeDamage holds the system
 * on cooldown; the scaling here then also leaves an already running burn with no bonus.
 */
public class TdsoSiegeDriveStats extends BaseShipSystemScript {

    public static final float BURN_SPEED_BONUS = 140f;  // base 20 -> 160
    public static final float BURN_ACCEL_BONUS = 12f;   // base 6 -> 18: ~9 s to full burn speed
    public static final float BRAKE_DECEL_BONUS = 60f;  // base 6 -> 66: ~2 s back to cruise

    public void apply(MutableShipStatsAPI stats, String id, State state, float effectLevel) {
        float s = strength(stats);
        if (state == ShipSystemStatsScript.State.IN) {
            // Lining up: committed to the heading, engines spooling, no thrust bonus.
            stats.getMaxSpeed().unmodify(id);
            stats.getAcceleration().unmodify(id);
            stats.getDeceleration().unmodify(id);
        } else if (state == ShipSystemStatsScript.State.ACTIVE) {
            stats.getMaxSpeed().modifyFlat(id, BURN_SPEED_BONUS * s);
            stats.getAcceleration().modifyFlat(id, BURN_ACCEL_BONUS * s);
            stats.getDeceleration().unmodify(id);
        } else if (state == ShipSystemStatsScript.State.OUT) {
            // Disengaged: drop the speed bonus and brake hard. The brakes are left at full even when
            // damaged, so a weak drive never strands the ship at burn speed.
            stats.getMaxSpeed().unmodify(id);
            stats.getAcceleration().unmodify(id);
            stats.getDeceleration().modifyFlat(id, BRAKE_DECEL_BONUS);
        }
    }

    /** The drive's Wormhole Tech strength on this ship: 1 when undamaged or unknown. */
    private static float strength(MutableShipStatsAPI stats) {
        if (!(stats.getEntity() instanceof ShipAPI)) return 1f;
        return Restoration.strength(((ShipAPI) stats.getEntity()).getFleetMemberId(), Restoration.SIEGE_DRIVE);
    }

    public void unapply(MutableShipStatsAPI stats, String id) {
        stats.getMaxSpeed().unmodify(id);
        stats.getAcceleration().unmodify(id);
        stats.getDeceleration().unmodify(id);
        stats.getMaxTurnRate().unmodify(id);
        stats.getTurnAcceleration().unmodify(id);
    }

    public StatusData getStatusData(int index, State state, float effectLevel) {
        if (index == 0) {
            if (state == ShipSystemStatsScript.State.IN) return new StatusData("siege drive spooling - heading locked", false);
            if (state == ShipSystemStatsScript.State.ACTIVE) return new StatusData("siege drive burning - heading locked", false);
            if (state == ShipSystemStatsScript.State.OUT) return new StatusData("siege drive braking", false);
        }
        return null;
    }
}
