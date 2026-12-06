package com.tdso.supercapitals.campaign.wreck;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CustomCampaignEntityAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.DerelictShipEntityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Entities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.special.ShipRecoverySpecial;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;

import java.util.List;

/**
 * The Citadel is never simply lost. When it goes down, a wreck stays where it died, holding the very
 * same fleet member (name, Restoration progress, everything), and part of the crew escapes in
 * lifeboats that join the fleet. Only the player can reclaim the wreck: vanilla can't recover or board
 * the hull (UNBOARDABLE hint) and never spawns its own derelict of it (no_derelict tag).
 *
 * State lives here, saved in persistent data (XStream): keep class and field names stable.
 */
public class CitadelWreck {

    public static final String PERSIST_KEY = "tdso_citadel_wreck";
    public static final String WRECK_TAG = "tdso_citadel_wreck";
    public static final String LIFEBOAT_VARIANT = "tdso_lifeboat_Standard";
    /** Only used to draw the wreck; the ship that comes back is the original fleet member.
     *  Fallback when the lost design has no "<hull>_Standard" variant. */
    public static final String VISUAL_VARIANT = "tdso_citadel_Standard";

    /** Share of the Citadel's minimum crew that reaches the lifeboats. */
    public static final float SURVIVOR_FRACTION = 0.25f;
    public static final int LIFEBOAT_CREW = 300;
    public static final int MAX_LIFEBOATS = 8;

    /** What reclaiming takes: supplies and heavy machinery are spent, the machinery minimum is checked. */
    public static final float RECLAIM_SUPPLIES = 100f;
    public static final float RECLAIM_MACHINERY = 40f;
    /** State she comes back in; normal repairs and Restoration take it from there. */
    public static final float RECLAIM_HULL = 0.10f;

    public FleetMemberAPI member;
    public SectorEntityToken wreck;
    public int survivors;
    /** The whole fleet went down with her: the respawn dialog builds a fleet of lifeboats. */
    public boolean respawnPending;

    public static CitadelWreck get() {
        try {
            Object o = Global.getSector().getPersistentData().get(PERSIST_KEY);
            return o instanceof CitadelWreck ? (CitadelWreck) o : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void clear() {
        Global.getSector().getPersistentData().remove(PERSIST_KEY);
    }

    /** Called after any battle the player was in. */
    public static void checkAfterBattle() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return;
        FleetMemberAPI lost = null;
        for (FleetMemberAPI m : Misc.getSnapshotMembersLost(fleet)) {
            if (CitadelOps.isCitadel(m)) {
                lost = m;
                break;
            }
        }
        if (lost == null) return;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (m == lost || m.getId().equals(lost.getId())) return; // still with us after all
        }
        if (get() != null) {
            Global.getLogger(CitadelWreck.class).warn("tdso: a second Citadel was lost while one wreck is waiting; "
                    + "only the first is kept");
            return;
        }
        create(fleet, lost);
    }

    /** The wreck looks like the design that was lost. */
    private static String visualVariant(FleetMemberAPI lost) {
        try {
            String id = lost.getHullSpec().getBaseHullId() + "_Standard";
            if (Global.getSettings().doesVariantExist(id)) return id;
        } catch (Throwable ignored) {
        }
        return VISUAL_VARIANT;
    }

    private static void create(CampaignFleetAPI fleet, FleetMemberAPI lost) {
        CitadelWreck w = new CitadelWreck();
        w.member = lost;
        w.survivors = Math.round(lost.getMinCrew() * SURVIVOR_FRACTION);
        w.respawnPending = !fleet.isValidPlayerFleet();
        try {
            lost.setCaptain(null);
        } catch (Throwable ignored) {
        }

        LocationAPI loc = fleet.getContainingLocation();
        ShipRecoverySpecial.PerShipData ship = new ShipRecoverySpecial.PerShipData(
                visualVariant(lost), ShipRecoverySpecial.ShipCondition.WRECKED, 0f);
        ship.shipName = lost.getShipName();
        DerelictShipEntityPlugin.DerelictShipData params = new DerelictShipEntityPlugin.DerelictShipData(ship, false);
        CustomCampaignEntityAPI e = loc.addCustomEntity(null, "Wreck of the " + lost.getShipName(), Entities.WRECK,
                Factions.NEUTRAL, params);
        e.setLocation(fleet.getLocation().x, fleet.getLocation().y);
        e.addTag(WRECK_TAG);
        e.setDiscoverable(false);
        e.getMemoryWithoutUpdate().set("$tdso_citadelWreck", true);
        w.wreck = e;
        Global.getSector().getPersistentData().put(PERSIST_KEY, w);
        WreckIntel.add(w);
        try {
            com.tdso.supercapitals.campaign.SystemDamage.applyLoss(lost);
        } catch (Throwable t) {
            Global.getLogger(CitadelWreck.class).error("tdso: Wormhole Tech loss damage failed", t);
        }

        Global.getLogger(CitadelWreck.class).info("tdso: Citadel lost in " + loc.getName() + "; wreck placed, "
                + w.survivors + " survivors, whole fleet lost: " + w.respawnPending);

        if (!w.respawnPending) {
            int boats = addLifeboats(fleet, w.survivors);
            com.tdso.supercapitals.campaign.ui.CitadelLog.post("The " + lost.getShipName() + " is lost. " + boats
                    + " lifeboats carrying " + w.survivors + " crew escaped and joined the fleet. Her wreck remains "
                    + "where she fell: return with supplies and heavy machinery to reclaim her.",
                    Misc.getNegativeHighlightColor());
        }
    }

    /** Adds enough lifeboats for the survivors, and the survivors themselves. Returns the boat count. */
    public static int addLifeboats(CampaignFleetAPI fleet, int survivors) {
        int boats = Math.max(1, Math.min(MAX_LIFEBOATS, (int) Math.ceil(survivors / (float) LIFEBOAT_CREW)));
        List<FleetMemberAPI> before = fleet.getFleetData().getMembersListCopy();
        for (int i = 0; i < boats; i++) {
            FleetMemberAPI boat = Global.getFactory().createFleetMember(FleetMemberType.SHIP, LIFEBOAT_VARIANT);
            boat.setShipName("Lifeboat " + (i + 1));
            fleet.getFleetData().addFleetMember(boat);
            boat.getRepairTracker().setCR(boat.getRepairTracker().getMaxCR());
        }
        fleet.getCargo().addCrew(survivors);
        fleet.getFleetData().setSyncNeeded();
        fleet.getFleetData().syncIfNeeded();
        if (before.isEmpty()) {
            fleet.getFleetData().setFlagship(fleet.getFleetData().getMembersListCopy().get(0));
        }
        return boats;
    }

    /** Why the fleet can't reclaim the wreck right now, or null if it can. */
    public static String reclaimBlocker(CampaignFleetAPI fleet) {
        CargoAPI cargo = fleet.getCargo();
        if (cargo.getSupplies() < RECLAIM_SUPPLIES) {
            return "Reclaiming her needs " + (int) RECLAIM_SUPPLIES + " supplies; the fleet has "
                    + (int) cargo.getSupplies() + ".";
        }
        if (cargo.getCommodityQuantity(Commodities.HEAVY_MACHINERY) < RECLAIM_MACHINERY) {
            return "Reclaiming her needs " + (int) RECLAIM_MACHINERY + " heavy machinery; the fleet has "
                    + (int) cargo.getCommodityQuantity(Commodities.HEAVY_MACHINERY) + ".";
        }
        return null;
    }

    /**
     * Brings the very same ship back into the fleet and removes the wreck. With materials the fleet pays
     * the reclaim cost; without, the crews reboot her with what they strip from the wreck itself, which is
     * always possible but leaves her weaker and longer in the terminal state. Either way she comes back
     * terminal: see {@link Terminal}.
     */
    public static void reclaim(CampaignFleetAPI fleet, boolean withMaterials) {
        CitadelWreck w = get();
        if (w == null || w.member == null) return;
        if (withMaterials) {
            CargoAPI cargo = fleet.getCargo();
            cargo.removeSupplies(RECLAIM_SUPPLIES);
            cargo.removeCommodity(Commodities.HEAVY_MACHINERY, RECLAIM_MACHINERY);
        }

        FleetMemberAPI m = w.member;
        m.setCaptain(null);
        m.getRepairTracker().setMothballed(false);
        m.getStatus().repairFully();
        m.getStatus().setHullFraction(withMaterials ? RECLAIM_HULL : Terminal.EMERGENCY_HULL);
        fleet.getFleetData().addFleetMember(m);
        m.getRepairTracker().setCR(0f);
        m.getRepairTracker().setSuspendRepairs(false);
        m.updateStats();
        fleet.getFleetData().setSyncNeeded();
        fleet.getFleetData().syncIfNeeded();

        if (w.wreck != null && w.wreck.getContainingLocation() != null) {
            w.wreck.getContainingLocation().removeEntity(w.wreck);
        }
        WreckIntel.end();
        clear();
        Terminal.start(withMaterials ? Terminal.ONLINE_DAYS_SUPPLIED : Terminal.ONLINE_DAYS_EMERGENCY);
        com.tdso.supercapitals.campaign.Restoration.breakForTerminal(m);
        com.tdso.supercapitals.campaign.CitadelCampaignScript.grantAbilities(true);
        Global.getLogger(CitadelWreck.class).info("tdso: Citadel reclaimed ("
                + (withMaterials ? "with materials" : "emergency reboot") + ")");
    }
}
