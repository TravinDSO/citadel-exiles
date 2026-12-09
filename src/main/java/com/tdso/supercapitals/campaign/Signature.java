package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;

/**
 * The Pale Wake. Since the rift, the Citadel bleeds an electromagnetic wake that matches the one signature found in
 * the logs of fringe colonies that went silent. Every faction takes her for whatever did that, so in the wormhole
 * start every faction is locked at Vengeful toward the player until {@link #clear} is called (meant for a later
 * event: finding and destroying the real source).
 *
 * Only shadow ports deal with her: every free port, and every pirate or independent market. There she can dock
 * for repairs, trade and hire, and the freighter can trade.
 */
public final class Signature {

    private Signature() {
    }

    public static final String THREAT = "the Pale Wake";
    public static final String CLEARED_KEY = "tdso_signature_cleared";

    /** True while every faction treats her as the Pale Wake: wormhole start, not cleared yet. */
    public static boolean active() {
        return Restoration.isWormholeStart() && !cleared();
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
