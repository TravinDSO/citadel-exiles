package com.tdso.supercapitals.campaign.wreck;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;

/**
 * A reclaimed Citadel comes back in a terminal state: reactors on minimum, jump drive, bays and work
 * crews offline. She can limp at burn {@link #LIMP_BURN} anywhere, and with almost nothing powered she
 * is close to invisible. Once she reaches a star system the crews bring her systems back online over a
 * number of days (counted only while in a star system, moving or not); then she is a working ship again.
 *
 * State lives in CitadelOps (terminal, systemsOnlineDays, systemsOnlineNeeded).
 */
public final class Terminal {

    private Terminal() {
    }

    /** Fleet burn while terminal, in normal space and hyperspace alike. */
    public static final float LIMP_BURN = 2f;
    /** Multiplier on the range at which others detect the fleet (Go Dark is 0.5). */
    public static final float SIGNATURE_MULT = 0.1f;
    /** Days in a star system to bring her systems online after a reboot with materials. */
    public static final float ONLINE_DAYS_SUPPLIED = 7f;
    /** ...and after an emergency reboot with only what the crews strip from the wreck. */
    public static final float ONLINE_DAYS_EMERGENCY = 21f;
    /** Hull she comes back with after an emergency reboot. */
    public static final float EMERGENCY_HULL = 0.03f;

    public static boolean active() {
        CitadelOps ops = CitadelOps.peek();
        return ops != null && ops.terminal;
    }

    public static void start(float daysNeeded) {
        CitadelOps ops = CitadelOps.get();
        ops.terminal = true;
        ops.systemsOnlineDays = 0f;
        ops.systemsOnlineNeeded = daysNeeded;
        ops.jumpCharge = 0f;
        ops.chargeAnnounced = false;
        ops.chargeQuarterAnnounced = 0;
        Global.getLogger(Terminal.class).info("tdso: Citadel rebooted in a terminal state; " + daysNeeded
                + " days in a star system to bring systems online");
    }

    /** True if the crews can work on her systems here. */
    public static boolean canWorkHere(CampaignFleetAPI fleet) {
        return !fleet.isInHyperspace() && fleet.getStarSystem() != null;
    }

    /** Every frame while she is terminal and in the fleet. */
    public static void advance(CampaignFleetAPI fleet, CitadelOps ops, float days) {
        FleetMemberAPI c = CitadelOps.findCitadel(fleet);
        if (c == null) return;
        float burn = Math.max(1f, c.getStats().getMaxBurnLevel().getModifiedValue());
        fleet.getStats().addTemporaryModMult(0.1f, "tdso_limp", "Citadel: limping, systems offline",
                Math.min(1f, LIMP_BURN / burn), fleet.getStats().getFleetwideMaxBurnMod());
        fleet.getStats().addTemporaryModMult(0.1f, "tdso_terminal_dark", "Citadel: dark and cold",
                SIGNATURE_MULT, fleet.getStats().getDetectedRangeMod());

        if (!canWorkHere(fleet)) return;
        ops.systemsOnlineDays += days;
        if (ops.systemsOnlineDays < ops.systemsOnlineNeeded) return;
        ops.terminal = false;
        ops.systemsOnlineDays = 0f;
        ops.dutyStatus = "";
        com.tdso.supercapitals.campaign.ui.CitadelLog.post("The " + c.getShipName() + "'s systems are back online. "
                + "Jump drive, bays and work crews are available again; she is no longer running dark.",
                Misc.getPositiveHighlightColor());
        Global.getLogger(Terminal.class).info("tdso: Citadel systems back online");
    }

    /** One line on where the reboot stands. */
    public static String status(CampaignFleetAPI fleet, CitadelOps ops) {
        int left = (int) Math.ceil(Math.max(0f, ops.systemsOnlineNeeded - ops.systemsOnlineDays));
        if (fleet != null && !canWorkHere(fleet)) {
            return "Terminal: systems offline. Limp to a star system to start bringing them back ("
                    + left + " days of work).";
        }
        return "Terminal: bringing systems online, " + left + " days left.";
    }
}
