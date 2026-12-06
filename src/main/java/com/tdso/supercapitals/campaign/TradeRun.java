package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.Script;
import com.fs.starfarer.api.campaign.BaseCampaignEventListener;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.SubmarketAPI;
import com.fs.starfarer.api.campaign.listeners.FleetEventListener;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Submarkets;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.ui.CitadelLog;
import org.apache.log4j.Logger;

import java.util.ArrayList;
import java.util.List;

/**
 * Trade run: the Citadel sends a freighter with cargo to a market, where it is sold at its base price (no
 * tariffs, no haggling), then the freighter comes home. One run at a time.
 *
 * The freighter flies alone and can be caught. Hostile fleets that beat it in battle take the cargo: the
 * thief is marked on the map (Intel, "Trade run"), and beating it in battle gets the cargo back. A
 * destroyed freighter costs supplies and time to replace. The freighter burns hard (+FREIGHTER_BURN) to
 * outrun trouble.
 *
 * State lives here, in sector persistent data, saved with the game.
 */
public class TradeRun {

    private static final Logger LOG = Global.getLogger(TradeRun.class);
    private static final String KEY = "tdso_trade_run";

    public static final String[] FREIGHTER_VARIANTS = {"buffalo_Standard", "tarsus_Standard"};
    public static final float CAPACITY = 1000f;
    public static final float RANGE_LY = 15f;
    public static final float SELL_DAYS = 1f;
    public static final float TURNAROUND_DAYS = 2f;
    public static final float REBUILD_DAYS = 20f;
    public static final float LOSS_SUPPLIES = 40f;
    public static final float FREIGHTER_BURN = 2f;
    /** Days the thief keeps the cargo before it is gone for good (sold off, scattered). */
    public static final float THIEF_DAYS = 60f;

    public enum Phase { NONE, OUTBOUND, SELLING, RETURNING }

    public Phase phase = Phase.NONE;
    public CampaignFleetAPI freighter;
    public CargoAPI cargo;
    public String marketId;
    public String marketName;
    public int value;
    public float cooldown;
    public float goneDays;
    public int runs, lost, stolenCount, earned;

    /** Cargo taken by a thief, the thief, and how long it has had it. */
    public CampaignFleetAPI thief;
    public CargoAPI stolen;
    public int stolenValue;
    public float thiefDays;
    public String thiefName;

    public static TradeRun get() {
        Object o = Global.getSector().getPersistentData().get(KEY);
        if (!(o instanceof TradeRun)) {
            o = new TradeRun();
            Global.getSector().getPersistentData().put(KEY, o);
        }
        return (TradeRun) o;
    }

    public boolean isOut() {
        return freighter != null && phase != Phase.NONE;
    }

    /** Why a run can't be sent now, or null. */
    public String blocker(CampaignFleetAPI player) {
        CitadelOps ops = CitadelOps.get();
        if (player == null || CitadelOps.findCitadel(player) == null) return "The Citadel is not in your fleet.";
        if (ops.terminal) return "Her systems are offline: no freighter can launch.";
        if (isOut()) return "The freighter is already out.";
        if (CitadelOps.sysStrength(player, Restoration.FREIGHTER_BAY) <= 0f) {
            return "The freighter bay is offline: repair it under Restoration.";
        }
        if (cooldown > 0f) return "The freighter is not ready: " + (int) Math.ceil(cooldown) + " days.";
        if (markets(player).isEmpty()) return "No friendly market within " + (int) RANGE_LY + " light-years.";
        return null;
    }

    /** Markets the freighter can trade at: not hostile, not hidden, within range; nearest first. */
    public static List<MarketAPI> markets(CampaignFleetAPI player) {
        List<MarketAPI> out = new ArrayList<>();
        for (MarketAPI m : Global.getSector().getEconomy().getMarketsCopy()) {
            if (m.isHidden() || m.getPrimaryEntity() == null || m.getFaction() == null) continue;
            if (m.getFaction().isHostileTo(Factions.PLAYER) && !m.isPlayerOwned()) continue;
            if (m.getSize() < 3 && !m.isPlayerOwned()) continue;
            if (distanceLY(player, m) > RANGE_LY) continue;
            out.add(m);
        }
        out.sort((a, b) -> Float.compare(distanceLY(player, a), distanceLY(player, b)));
        return out;
    }

    public static float distanceLY(CampaignFleetAPI player, MarketAPI m) {
        return Misc.getDistanceLY(player.getLocationInHyperspace(), m.getPrimaryEntity().getLocationInHyperspace());
    }

    /** Hostile fleets now in the market's star system: a rough read on the danger at the far end. */
    public static int hostilesNear(MarketAPI m) {
        if (m.getContainingLocation() == null) return 0;
        int n = 0;
        for (CampaignFleetAPI f : m.getContainingLocation().getFleets()) {
            if (f.isPlayerFleet() || f.getFaction() == null) continue;
            if (f.getFaction().isHostileTo(Factions.PLAYER) && f.getFleetData().getNumMembers() > 0) n++;
        }
        return n;
    }

    /** The cargo's worth at base prices. */
    public static int valueOf(CargoAPI c) {
        float v = 0f;
        for (CargoStackAPI s : c.getStacksCopy()) v += s.getSize() * s.getBaseValuePerUnit();
        return Math.round(v);
    }

    /** What the player may send: everything but crew, marines and fuel. */
    public static CargoAPI sendable(CampaignFleetAPI player) {
        CargoAPI c = Global.getFactory().createCargo(true);
        for (CargoStackAPI s : player.getCargo().getStacksCopy()) {
            if (s.isPersonnelStack() || s.isFuelStack() || s.getSize() <= 0f) continue;
            c.addItems(s.getType(), s.getData(), s.getSize());
        }
        return c;
    }

    // ---- launch ----------------------------------------------------------------------------------------

    /** Sends the freighter with the picked cargo (taken from the player's holds). Returns the result line. */
    public String launch(CampaignFleetAPI player, CargoAPI picked, MarketAPI market) {
        String b = blocker(player);
        if (b != null) return b;
        CargoAPI load = Global.getFactory().createCargo(true);
        for (CargoStackAPI s : picked.getStacksCopy()) {
            float have = player.getCargo().getQuantity(s.getType(), s.getData());
            float q = Math.min(have, s.getSize());
            if (q <= 0f) continue;
            player.getCargo().removeItems(s.getType(), s.getData(), q);
            load.addItems(s.getType(), s.getData(), q);
        }
        if (load.isEmpty()) return "Nothing to send.";

        CampaignFleetAPI f = Global.getFactory().createEmptyFleet(Factions.PLAYER, "Citadel Freighter", true);
        for (String v : FREIGHTER_VARIANTS) {
            if (!Global.getSettings().doesVariantExist(v)) continue;
            FleetMemberAPI m = Global.getFactory().createFleetMember(FleetMemberType.SHIP, v);
            f.getFleetData().addFleetMember(m);
            m.getRepairTracker().setCR(m.getRepairTracker().getMaxCR());
            break;
        }
        f.setNoFactionInName(true);
        f.setName("Citadel Freighter");
        f.setNoAutoDespawn(true);
        f.setTransponderOn(true);
        player.getContainingLocation().addEntity(f);
        f.setLocation(player.getLocation().x, player.getLocation().y);
        f.getCargo().addAll(load);

        SectorEntityToken at = market.getPrimaryEntity();
        f.addAssignment(FleetAssignment.GO_TO_LOCATION, at, 1000f, "carrying cargo to " + market.getName(), new Arrived());
        f.addAssignment(FleetAssignment.ORBIT_PASSIVE, at, SELL_DAYS, "selling cargo at " + market.getName(), new Sold());
        f.addAssignment(FleetAssignment.GO_TO_LOCATION, player, 1000f, "returning to the Citadel", new Home());
        f.addEventListener(new FreighterListener());

        freighter = f;
        cargo = load;
        marketId = market.getId();
        marketName = market.getName();
        value = valueOf(load);
        phase = Phase.OUTBOUND;
        goneDays = 0f;
        runs++;
        TradeRunIntel.ensure();
        LOG.info("tdso: freighter launched to " + market.getName() + " with cargo worth " + value);
        return "The freighter launches for " + market.getName() + " with cargo worth " + Misc.getDGSCredits(value)
                + ". It flies alone: if hostiles catch it and it can't get away, they take the cargo.";
    }

    // ---- every frame -----------------------------------------------------------------------------------

    /** From the campaign script: cooldown, the freighter's hard burn, a vanished freighter, the thief's clock. */
    public void advance(float days) {
        if (cooldown > 0f) cooldown = Math.max(0f, cooldown - days);
        if (freighter != null) {
            if (!freighter.isAlive() && !freighter.isInHyperspaceTransition()) {
                goneDays += days;
                if (goneDays >= 1f) lose("contact lost");
            } else {
                goneDays = 0f;
                freighter.getStats().addTemporaryModFlat(0.1f, "tdso_freighter_burn", "Citadel freighter: running hard",
                        FREIGHTER_BURN, freighter.getStats().getFleetwideMaxBurnMod());
                CampaignFleetAPI player = Global.getSector().getPlayerFleet();
                if (phase == Phase.RETURNING && player != null
                        && freighter.getContainingLocation() == player.getContainingLocation()
                        && Misc.getDistance(freighter, player) < player.getRadius() + 200f) {
                    home();
                }
            }
        }
        if (thief != null) {
            thiefDays += days;
            if (!thief.isAlive() && !thief.isInHyperspaceTransition()) {
                thiefGone("The fleet holding the freighter's stolen cargo is gone. The cargo is lost.");
            } else if (thiefDays >= THIEF_DAYS) {
                thiefGone("The stolen cargo has been sold off or scattered. It is lost.");
            }
        }
    }

    // ---- outcomes ----------------------------------------------------------------------------------------

    void arrived() {
        phase = Phase.SELLING;
    }

    /** At the market: paid at base prices; the goods go to its open market. */
    void sell() {
        if (cargo == null || cargo.isEmpty()) {
            phase = Phase.RETURNING;
            return;
        }
        int pay = valueOf(cargo);
        Global.getSector().getPlayerFleet().getCargo().getCredits().add(pay);
        earned += pay;
        MarketAPI m = Global.getSector().getEconomy().getMarket(marketId);
        if (m != null) {
            SubmarketAPI open = m.getSubmarket(Submarkets.SUBMARKET_OPEN);
            if (open != null) open.getCargo().addAll(cargo);
        }
        if (freighter != null) freighter.getCargo().clear();
        cargo = null;
        phase = Phase.RETURNING;
        LOG.info("tdso: freighter sold cargo at " + marketName + " for " + pay);
        CitadelLog.post("The freighter sold its cargo at " + marketName + " for " + Misc.getDGSCredits(pay)
                + ". It is on its way back.", Misc.getPositiveHighlightColor());
    }

    void home() {
        CampaignFleetAPI f = freighter;
        freighter = null;
        phase = Phase.NONE;
        cooldown = TURNAROUND_DAYS;
        if (f != null && f.isAlive()) f.despawn(FleetDespawnReason.REACHED_DESTINATION, null);
        CitadelLog.post("The freighter is back aboard the Citadel.", Misc.getPositiveHighlightColor());
    }

    void lose(String how) {
        String where = marketName == null ? "" : " on the run to " + marketName;
        boolean hadCargo = cargo != null && !cargo.isEmpty();
        freighter = null;
        phase = Phase.NONE;
        cargo = null;
        lost++;
        cooldown = REBUILD_DAYS;
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player != null) player.getCargo().removeSupplies(Math.min(LOSS_SUPPLIES, player.getCargo().getSupplies()));
        CitadelLog.post("The freighter was " + how + where + (hadCargo ? ", and its cargo with it" : "")
                + ". A new one takes " + (int) REBUILD_DAYS + " days and " + (int) LOSS_SUPPLIES + " supplies.",
                Misc.getNegativeHighlightColor());
        LOG.info("tdso: freighter lost (" + how + ")" + where);
    }

    /** The freighter lost a battle: the winner takes the cargo. */
    void robbed(CampaignFleetAPI winner) {
        if (cargo == null || cargo.isEmpty() || winner == null) return;
        if (thief != null && stolen != null) {
            // An earlier thief still holds cargo: this one takes only the new load.
            thiefGone(null);
        }
        thief = winner;
        stolen = cargo;
        stolenValue = valueOf(cargo);
        thiefDays = 0f;
        thiefName = winner.getNameWithFactionKeepCase();
        cargo = null;
        if (freighter != null) freighter.getCargo().clear();
        stolenCount++;
        Misc.makeImportant(winner, "tdso_stolen_cargo", THIEF_DAYS);
        winner.getMemoryWithoutUpdate().set("$tdso_stolenCargo", true, THIEF_DAYS);
        TradeRunIntel.ensure();
        LOG.info("tdso: freighter robbed by " + thiefName + ", cargo worth " + stolenValue);
        CitadelLog.post("The freighter couldn't get away: " + thiefName + " took its cargo (worth "
                + Misc.getDGSCredits(stolenValue) + "). Beat them in battle within " + (int) THIEF_DAYS
                + " days to get it back: they're marked on the map (Intel, Trade run).", Misc.getNegativeHighlightColor());
        // An empty freighter that survived heads home.
        if (freighter != null && freighter.isAlive() && freighter.getFleetData().getNumMembers() > 0) {
            freighter.clearAssignments();
            freighter.addAssignment(FleetAssignment.GO_TO_LOCATION, Global.getSector().getPlayerFleet(), 1000f,
                    "returning to the Citadel", new Home());
            phase = Phase.RETURNING;
        }
    }

    /** The player beat the thief: the cargo comes back. */
    void recovered() {
        if (stolen == null) return;
        Global.getSector().getPlayerFleet().getCargo().addAll(stolen);
        CitadelLog.post("Recovered the freighter's stolen cargo from " + thiefName + " (worth "
                + Misc.getDGSCredits(stolenValue) + "). It's back in the Citadel's holds.", Misc.getPositiveHighlightColor());
        LOG.info("tdso: stolen cargo recovered from " + thiefName);
        clearThief();
    }

    private void thiefGone(String message) {
        if (message != null) CitadelLog.post(message, Misc.getNegativeHighlightColor());
        clearThief();
    }

    private void clearThief() {
        if (thief != null) {
            try {
                Misc.makeUnimportant(thief, "tdso_stolen_cargo");
                thief.getMemoryWithoutUpdate().unset("$tdso_stolenCargo");
            } catch (Throwable ignored) {
            }
        }
        thief = null;
        stolen = null;
        stolenValue = 0;
        thiefDays = 0f;
    }

    // ---- listeners and callbacks (saved with the fleet: keep them simple) ---------------------------------

    public static class FreighterListener implements FleetEventListener {
        public void reportFleetDespawnedToListener(CampaignFleetAPI fleet, FleetDespawnReason reason, Object param) {
            TradeRun run = get();
            if (run.freighter != fleet) return; // our own despawn on arrival home
            if (reason == FleetDespawnReason.DESTROYED_BY_BATTLE || reason == FleetDespawnReason.NO_MEMBERS) {
                run.lose("destroyed");
            } else {
                run.freighter = null;
                run.phase = Phase.NONE;
                run.cooldown = TURNAROUND_DAYS;
            }
        }

        public void reportBattleOccurred(CampaignFleetAPI fleet, CampaignFleetAPI primaryWinner, BattleAPI battle) {
            TradeRun run = get();
            if (run.freighter != fleet) return;
            boolean won = primaryWinner != null && battle.onSameSide(fleet, primaryWinner);
            if (won) {
                CitadelLog.post("The freighter was attacked and came through with its cargo.", Misc.getHighlightColor());
            } else {
                run.robbed(primaryWinner);
            }
        }
    }

    /** Hears every battle: beating the thief gets the cargo back. Transient, added on game load. */
    public static class RecoveryListener extends BaseCampaignEventListener {
        public RecoveryListener() {
            super(false);
        }

        @Override
        public void reportBattleOccurred(CampaignFleetAPI primaryWinner, BattleAPI battle) {
            TradeRun run = get();
            if (run.thief == null || battle == null || !battle.isPlayerInvolved()) return;
            CampaignFleetAPI player = Global.getSector().getPlayerFleet();
            if (player == null || primaryWinner == null || !battle.onSameSide(player, primaryWinner)) return;
            if (!involved(battle, run.thief)) return;
            run.recovered();
        }

        private static boolean involved(BattleAPI battle, CampaignFleetAPI f) {
            for (CampaignFleetAPI x : battle.getSnapshotBothSides()) if (x == f) return true;
            for (CampaignFleetAPI x : battle.getBothSides()) if (x == f) return true;
            return false;
        }
    }

    public static class Arrived implements Script {
        public void run() {
            get().arrived();
        }
    }

    public static class Sold implements Script {
        public void run() {
            get().sell();
        }
    }

    public static class Home implements Script {
        public void run() {
            TradeRun run = get();
            if (run.freighter != null) run.home();
        }
    }
}
