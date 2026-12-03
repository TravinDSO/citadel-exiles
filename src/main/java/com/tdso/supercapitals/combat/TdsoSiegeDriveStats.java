package com.tdso.supercapitals.combat;

import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.impl.combat.BaseShipSystemScript;
import com.fs.starfarer.api.plugins.ShipSystemStatsScript;

/**
 * Siege Drive: a one-direction burn for a superlarge hull.
 *
 * IN (line-up)  : turning and strafing are locked by the .csv flags; no extra thrust yet.
 * ACTIVE (burn) : big top-speed bonus, but only a small acceleration bonus, so the
 *                 ship takes many seconds to build up to burn speed.
 * OUT (brake)   : speed bonus removed and deceleration boosted, so it sheds speed fast.
 *
 * Held unusable by TdsoWormholeDamage while the wormhole start's repair job is unfinished.
 */
public class TdsoSiegeDriveStats extends BaseShipSystemScript {

    public static final float BURN_SPEED_BONUS = 140f;  // base 20 -> 160
    public static final float BURN_ACCEL_BONUS = 12f;   // base 6 -> 18: ~9 s to full burn speed
    public static final float BRAKE_DECEL_BONUS = 60f;  // base 6 -> 66: ~2 s back to cruise

    public void apply(MutableShipStatsAPI stats, String id, State state, float effectLevel) {
        if (state == ShipSystemStatsScript.State.IN) {
            // Lining up: committed to the heading, engines spooling, no thrust bonus.
            stats.getMaxSpeed().unmodify(id);
            stats.getAcceleration().unmodify(id);
            stats.getDeceleration().unmodify(id);
        } else if (state == ShipSystemStatsScript.State.ACTIVE) {
            stats.getMaxSpeed().modifyFlat(id, BURN_SPEED_BONUS);
            stats.getAcceleration().modifyFlat(id, BURN_ACCEL_BONUS);
            stats.getDeceleration().unmodify(id);
        } else if (state == ShipSystemStatsScript.State.OUT) {
            // Disengaged: drop the speed bonus and brake hard.
            stats.getMaxSpeed().unmodify(id);
            stats.getAcceleration().unmodify(id);
            stats.getDeceleration().modifyFlat(id, BRAKE_DECEL_BONUS);
        }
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
