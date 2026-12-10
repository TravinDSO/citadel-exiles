package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;

/**
 * The Pale Wake mark. A spore came through the rift with the Citadel and collapsed her arrival system's star
 * (wake.GroundZero); every faction takes her for the source. From that collapse ({@link #arm}) every faction is
 * locked at Vengeful toward the player until {@link #clear} is called (the win: the Wake wiped out).
 *
 * Only shadow ports deal with her: every free port, and every pirate or independent market. There she can dock
 * for repairs, trade and hire, and the freighter can trade.
 */
public final class Signature {

    private Signature() {
    }

    public static final String THREAT = "the Pale Wake";
    public static final String CLEARED_KEY = "tdso_signature_cleared";
    /**
     * Set by a new wormhole start: nobody blames her yet. The arrival system's darkstar collapse (GroundZero) arms
     * the mark. Older saves don't have the key, so they stay marked.
     */
    public static final String PENDING_KEY = "tdso_signature_pending";

    /** True while every faction treats her as the Pale Wake: wormhole start, armed, not cleared yet. */
    public static boolean active() {
        return Restoration.isWormholeStart() && !cleared() && !pending();
    }

    public static boolean pending() {
        try {
            return Boolean.TRUE.equals(Global.getSector().getPersistentData().get(PENDING_KEY));
        } catch (Throwable t) {
            return false;
        }
    }

    /** Arms the mark: from now on every faction is hostile. */
    public static void arm() {
        Global.getSector().getPersistentData().remove(PENDING_KEY);
        enforce();
        SignatureIntel.ensure();
    }

    public static boolean cleared() {
        try {
            return Boolean.TRUE.equals(Global.getSector().getPersistentData().get(CLEARED_KEY));
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Ends the lock. Relations stay where they are; whatever calls this (the event that ends the threat) decides
     * how far they recover.
     */
    public static void clear(String why) {
        Global.getSector().getPersistentData().put(CLEARED_KEY, Boolean.TRUE);
        com.tdso.supercapitals.campaign.ui.CitadelLog.post(why, Misc.getPositiveHighlightColor());
    }

    /** Whether the lock covers this faction: the real powers of the Sector (those listed on the Intel screen). */
    public static boolean counts(FactionAPI f) {
        if (f == null || f.isPlayerFaction()) return false;
        String id = f.getId();
        if (Factions.NEUTRAL.equals(id) || Factions.DERELICT.equals(id)) return false;
        return f.isShowInIntelTab();
    }

    /** Puts every faction back at Vengeful toward the player. Run at the start and every day. */
    public static int enforce() {
        if (!active()) return 0;
        FactionAPI player = Global.getSector().getPlayerFaction();
        int n = 0;
        for (FactionAPI f : Global.getSector().getAllFactions()) {
            if (!counts(f)) continue;
            if (player.getRelationship(f.getId()) > -0.999f) {
                player.setRelationship(f.getId(), -1f);
                n++;
            }
        }
        return n;
    }

    /** Free ports, and pirate or independent markets with little law. */
    public static boolean isShadowPort(MarketAPI m) {
        if (m == null || m.getFaction() == null) return false;
        if (m.isFreePort()) return true;
        String id = m.getFactionId();
        return Factions.PIRATES.equals(id) || Factions.INDEPENDENT.equals(id);
    }

    /** Whether the Citadel can dock at or trade with this market: not hostile, hers, or a shadow port while marked. */
    public static boolean welcomes(MarketAPI m) {
        if (m == null) return false;
        if (m.isPlayerOwned()) return true;
        if (m.getFaction() == null || !m.getFaction().isHostileTo(Factions.PLAYER)) return true;
        return active() && isShadowPort(m);
    }
}
