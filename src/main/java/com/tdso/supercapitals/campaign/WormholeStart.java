package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.Script;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberStatusAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.WeightedRandomPicker;
import org.apache.log4j.Logger;
import org.lwjgl.util.vector.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * New-game setup for the "stranded by a wormhole" start. Runs after vanilla's standard
 * starting script (which adds crew, supplies and fuel), then overrides the fleet state.
 */
public class WormholeStart implements Script {

    private static final Logger LOG = Global.getLogger(WormholeStart.class);

    public static final String PLAYER_FACTION_NAME = "Citadel Exiles";
    public static final int WINGS_KEPT = 2;
    public static final float CREW_FRACTION_OF_MIN = 0.85f;   // just under minimum crew
    // Critical, one step above terminal: everything still works, but she is barely holding together.
    // Red alarm lights flash until repairs bring the hull up to CriticalAlarm.CLEAR_AT_HULL.
    public static final float ARMOR_FRACTION = 0.20f;
    public static final float HULL_FRACTION = 0.10f;
    public static final float START_CR = 0.15f;
    public static final float START_SUPPLIES = 100f;
    public static final float START_HEAVY_MACHINERY = 40f;
    public static final float START_CREDITS = 20000f;

    public void run() {
        SectorAPI sector = Global.getSector();
        CampaignFleetAPI fleet = sector.getPlayerFleet();
        FleetMemberAPI citadel = null;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (CitadelOps.isCitadel(m)) citadel = m;
        }
        if (citadel == null) {
            LOG.error("TDSO wormhole start: no Citadel in the player fleet; setup skipped");
            return;
        }

        FactionAPI player = sector.getPlayerFaction();
        player.setDisplayNameOverride(PLAYER_FACTION_NAME);
        player.setDisplayNameWithArticleOverride("the " + PLAYER_FACTION_NAME);

        List<String> spareWings = damageVariant(citadel);
        setUpCargo(fleet.getCargo(), citadel, spareWings);
        damageShip(citadel);

        int offlineBays = Math.max(0, citadel.getHullSpec().getFighterBays() - WINGS_KEPT);
        Restoration r = Restoration.createForWormholeStart(citadel, offlineBays);
        r.status = "Damage assessed. Restoration starts tomorrow.";
        sector.getPersistentData().put(Restoration.WORMHOLE_START_KEY, true);
        // The Pale Wake mark waits for the arrival system's darkstar collapse (wake.GroundZero), then every faction turns hostile.
        sector.getPersistentData().put(Signature.PENDING_KEY, true);
        if (!sector.hasScript(RestorationScript.class)) sector.addScript(new RestorationScript());
        RestorationIntel.ensure();
        RestorationIntel intel = RestorationIntel.get();
        if (intel != null) intel.setImportant(true);

        citadel.updateStats();
        fleet.getFleetData().setSyncNeeded();
        moveToFringe(fleet);
        // Played once the campaign screen is live: the rift, then the XO's briefing.
        sector.addScript(new com.tdso.supercapitals.campaign.arrival.RiftArrival());
        sector.addScript(new com.tdso.supercapitals.campaign.arrival.CriticalAlarm());
        LOG.info("TDSO wormhole start: set up " + citadel.getId() + ", " + r.offlineCount() + " jobs, "
                + fleet.getCargo().getCrew() + " crew");
    }

    /** Keep the first wings, strip the rest. Returns stripped wing ids. (Wormhole Tech is built into the hull.) */
    private List<String> damageVariant(FleetMemberAPI citadel) {
        ShipVariantAPI v = citadel.getVariant().clone();
        v.setSource(VariantSource.REFIT);
        List<String> spare = new ArrayList<>();
        int bays = citadel.getHullSpec().getFighterBays();
        for (int i = 0; i < bays; i++) {
            String wing = v.getWingId(i);
            if (i >= WINGS_KEPT && wing != null && !wing.isEmpty()) {
                spare.add(wing);
                v.setWingId(i, null);
            }
        }
        citadel.setVariant(v, false, true);
        return spare;
    }

    private void setUpCargo(CargoAPI cargo, FleetMemberAPI citadel, List<String> spareWings) {
        int crew = (int) Math.floor(citadel.getMinCrew() * CREW_FRACTION_OF_MIN);
        cargo.removeCrew(cargo.getCrew());
        cargo.addCrew(crew);

        cargo.removeSupplies(cargo.getSupplies());
        cargo.addSupplies(START_SUPPLIES);
        cargo.removeFuel(cargo.getFuel()); // dry tanks: skim, once the skimmer is fixed
        float hm = cargo.getCommodityQuantity(Commodities.HEAVY_MACHINERY);
        if (hm < START_HEAVY_MACHINERY) cargo.addCommodity(Commodities.HEAVY_MACHINERY, START_HEAVY_MACHINERY - hm);
        cargo.getCredits().set(START_CREDITS);

        // The air group's frames and pilots survived in storage; the bays did not.
        for (String wing : spareWings) cargo.addFighters(wing, 1);
    }

    private void damageShip(FleetMemberAPI citadel) {
        FleetMemberStatusAPI status = citadel.getStatus();
        status.setHullFraction(HULL_FRACTION);
        float[][] cells = status.getArmorCellFractions(0);
        // The armor grid is only created the first time the ship takes damage. A zero-damage hit
        // creates it at full strength; the hit lands on a random cell and bails out near the edges,
        // so try a few times.
        for (int i = 0; cells == null && i < 50; i++) {
            status.applyDamage(0f, 0f);
            cells = status.getArmorCellFractions(0);
        }
        if (cells != null) {
            for (int x = 0; x < cells.length; x++) {
                for (int y = 0; y < cells[x].length; y++) cells[x][y] = ARMOR_FRACTION;
            }
        }
        float[][] check = status.getArmorCellFractions(0);
        float avg = 0f;
        int n = 0;
        if (check != null) {
            for (float[] col : check) for (float c : col) { avg += c; n++; }
        }
        LOG.info("TDSO wormhole start: armor cell average now " + (n == 0 ? -1f : avg / n)
                + " (target " + ARMOR_FRACTION + "), hull " + status.getHullFraction());
        citadel.getRepairTracker().setCR(START_CR);
    }

    /** An uninhabited, unremarkable system a few jumps from civilization. */
    private void moveToFringe(CampaignFleetAPI fleet) {
        SectorAPI sector = Global.getSector();
        List<Vector2f> inhabited = new ArrayList<>();
        for (MarketAPI m : sector.getEconomy().getMarketsCopy()) {
            if (m.isHidden() || m.getPrimaryEntity() == null) continue;
            inhabited.add(m.getPrimaryEntity().getLocationInHyperspace());
        }

        WeightedRandomPicker<StarSystemAPI> picker = new WeightedRandomPicker<>();
        for (StarSystemAPI s : sector.getStarSystems()) {
            if (s.getStar() == null || s.isProcgen() == false && s.hasTag(Tags.THEME_CORE)) continue;
            if (s.hasTag(Tags.THEME_HIDDEN) || s.hasTag(Tags.THEME_SPECIAL) || s.hasTag(Tags.THEME_UNSAFE)
                    || s.hasTag(Tags.SYSTEM_CUT_OFF_FROM_HYPER) || s.hasTag(Tags.SYSTEM_ABYSSAL)
                    || s.hasTag(Tags.PK_SYSTEM) || s.hasTag(Tags.THEME_CORE)) continue;
            boolean populated = false;
            for (MarketAPI m : Misc.getMarketsInLocation(s)) {
                if (!m.isPlanetConditionMarketOnly()) { populated = true; break; }
            }
            if (populated) continue;
            float nearest = Float.MAX_VALUE;
            Vector2f here = s.getLocation();
            for (Vector2f p : inhabited) nearest = Math.min(nearest, Misc.getDistanceLY(here, p));
            if (nearest >= 4f && nearest <= 10f) picker.add(s);
        }

        StarSystemAPI target = picker.pick();
        if (target == null) {
            LOG.warn("TDSO wormhole start: no fringe system found; keeping the default start location");
            return;
        }
        SectorEntityToken star = target.getStar();
        fleet.getContainingLocation().removeEntity(fleet);
        target.addEntity(fleet);
        sector.setCurrentLocation(target);
        fleet.setLocation(star.getLocation().x + star.getRadius() + 2500f, star.getLocation().y);
        LOG.info("TDSO wormhole start: arrived in " + target.getName());
    }
}
