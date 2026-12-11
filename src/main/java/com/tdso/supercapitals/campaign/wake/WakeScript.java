package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.Restoration;
import com.tdso.supercapitals.campaign.Signature;
import com.tdso.supercapitals.campaign.ui.CitadelLog;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Runs the Pale Wake infestation: seeding, carriers, the spread inside systems, the star drain and
 * supernovas, the player's purge job, swarms, beacons and the win. Wormhole start only.
 */
public class WakeScript implements EveryFrameScript {

    private float dayAcc = 0f;
    private float scanAcc = 0f;
    private transient boolean looksRefreshed;

    public boolean isDone() {
        return false;
    }

    public boolean runWhilePaused() {
        return false;
    }

    /** True while the infestation runs: wormhole start, not won yet. */
    public static boolean running() {
        WakeState s = WakeState.peek();
        if (s != null && s.won) return false;
        return Restoration.isWormholeStart() && !Signature.cleared();
    }

    public void advance(float amount) {
        if (Global.getCurrentState() != GameState.CAMPAIGN) return;
        SectorAPI sector = Global.getSector();
        if (sector.isInNewGameAdvance() || !running()) return;
        WakeState st = WakeState.get();
        try {
            if (!st.seeded) seed(st, true);
            if (!looksRefreshed) {
                looksRefreshed = true;   // star looks are not reliably kept in the save: re-apply once per load
                Darkstar.refreshAll();
            }
            WakeOverlayPlugin.keepWithPlayer();
            float days = sector.getClock().convertToDays(amount);
            scanAcc += days;
            if (scanAcc >= 0.1f) {
                scanAcc = 0f;
                carriers(st);
                darkSensors(st);
            }
            Swarms.advance(st, days);
            GroundZero.advance(st, days);
            dayAcc += days;
            if (dayAcc < 1f) return;
            dayAcc -= 1f;
            daily(st);
        } catch (Throwable t) {
            Global.getLogger(WakeScript.class).warn("tdso wake: tick failed", t);
        }
    }

    // ---- seeding ----

    /** Seeds 2-3 far systems. With groundZero, also starts the ten-day fall of the system the player is in. */
    static void seed(WakeState st, boolean groundZero) {
        st.seeded = true;
        java.util.Random r = st.rng();
        List<StarSystemAPI> pool = new ArrayList<>();
        LocationAPI here = Global.getSector().getPlayerFleet() == null ? null
                : Global.getSector().getPlayerFleet().getContainingLocation();
        for (StarSystemAPI s : Global.getSector().getStarSystems()) {
            if (s == here || s.getStar() == null) continue;
            if (s.hasTag(Tags.THEME_CORE) || s.hasTag(Tags.THEME_CORE_POPULATED) || s.hasTag(Tags.THEME_CORE_UNPOPULATED)
                    || s.hasTag(Tags.THEME_HIDDEN) || s.hasTag(Tags.SYSTEM_CUT_OFF_FROM_HYPER)) continue;
            if (Misc.getDistanceLY(s.getLocation(), new Vector2f(0f, 0f)) < WakeConfig.SEED_MIN_CORE_LY) continue;
            if (WakeState.planets(s).size() < 2) continue;
            boolean settled = false;
            for (MarketAPI m : Global.getSector().getEconomy().getMarkets(s)) {
                if (!m.isPlanetConditionMarketOnly()) settled = true;
            }
            if (!settled) pool.add(s);
        }
        Collections.shuffle(pool, r);
        int want = WakeConfig.SEED_MIN + r.nextInt(WakeConfig.SEED_MAX - WakeConfig.SEED_MIN + 1);
        List<StarSystemAPI> picked = new ArrayList<>();
        for (StarSystemAPI s : pool) {
            if (picked.size() >= want) break;
            boolean far = true;
            for (StarSystemAPI o : picked) {
                if (Misc.getDistanceLY(s.getLocation(), o.getLocation()) < WakeConfig.SEED_MIN_APART_LY) far = false;
            }
            if (!far) continue;
            picked.add(s);
            List<PlanetAPI> ps = WakeState.planets(s);
            Collections.shuffle(ps, r);
            int n = r.nextBoolean() ? 1 : Math.max(2, ps.size() / 2);
            for (int i = 0; i < n && i < ps.size(); i++) st.infect(ps.get(i), "seeded at start");
        }
        // Ground zero: the system the Citadel arrived in, where the Wake came through with her.
        // It falls over ten days (GroundZero), then every faction blames the Citadel.
        if (groundZero && here instanceof StarSystemAPI && ((StarSystemAPI) here).getStar() != null) {
            GroundZero.start(st, (StarSystemAPI) here);
        } else if (groundZero) {
            Signature.arm();   // no star to collapse: mark her at once
        }
        Global.getLogger(WakeScript.class).info("tdso wake: seeded " + picked.size() + " systems");
        WakeIntel.ensure();
    }

    // ---- darkstar sensors ----

    private static final String DARK_MOD = "tdso_darkstar";

    /**
     * A few times a day: every fleet in a darkstar system sees less far and is seen from less far, like in a nebula.
     * The mods are temporary, so they lapse on their own once a fleet leaves (or the star relights).
     */
    static void darkSensors(WakeState st) {
        for (WakeState.DarkInfo d : st.darkstars().values()) {
            StarSystemAPI s = WakeState.system(d.systemId);
            if (s == null) continue;
            float dark = st.darkness(s);
            if (dark <= 0.01f) continue;
            float sensor = 1f - (1f - WakeConfig.DARK_SENSOR_MULT) * dark;
            float detected = 1f - (1f - WakeConfig.DARK_DETECTED_MULT) * dark;
            for (CampaignFleetAPI f : s.getFleets()) {
                f.getStats().addTemporaryModMult(0.2f, DARK_MOD + "_sensor", "Darkstar", sensor, f.getStats().getSensorRangeMod());
                f.getStats().addTemporaryModMult(0.2f, DARK_MOD + "_detected", "Darkstar", detected,
                        f.getStats().getDetectedRangeMod());
            }
        }
    }

    // ---- carriers ----

    static boolean isSwarm(CampaignFleetAPI f) {
        return WakeConfig.FACTION.equals(f.getFaction().getId()) || f.getMemoryWithoutUpdate().contains(WakeConfig.MEM_SWARM);
    }

    static boolean canCarry(CampaignFleetAPI f) {
        return !f.isPlayerFleet() && !f.isStationMode() && !isSwarm(f) && f.getFleetData().getNumMembers() > 0;
    }

    public static boolean isCarrier(CampaignFleetAPI f) {
        return f != null && f.getMemoryWithoutUpdate().contains(WakeConfig.MEM_CARRIER);
    }

    public static void makeCarrier(CampaignFleetAPI f, String fromSystemId) {
        f.getMemoryWithoutUpdate().set(WakeConfig.MEM_CARRIER, fromSystemId, WakeConfig.CARRIER_DAYS);
    }

    public static void clean(CampaignFleetAPI f) {
        if (f != null) f.getMemoryWithoutUpdate().unset(WakeConfig.MEM_CARRIER);
    }

    /** A few times a day: fleets pick up spores at infected planets and drop them in new systems. */
    static void carriers(WakeState st) {
        java.util.Random r = st.rng();
        for (StarSystemAPI s : Global.getSector().getStarSystems()) {
            WakeState.SysInfo info = st.systems.get(s.getId());
            boolean infected = info != null && !info.infected.isEmpty();
            boolean beacon = st.hasBeacon(s);
            for (CampaignFleetAPI f : s.getFleets()) {
                if (!canCarry(f)) continue;
                MemoryAPI mem = f.getMemoryWithoutUpdate();
                if (isCarrier(f)) {
                    String from = mem.getString(WakeConfig.MEM_CARRIER);
                    if (s.getId().equals(from)) continue;
                    if (beacon) {
                        clean(f);
                        continue;
                    }
                    if (infected) continue;   // only new, uninfected systems
                    PlanetAPI p = nearPlanet(f, s);
                    if (p == null) continue;
                    if (r.nextFloat() < WakeConfig.INFECT_CHANCE) st.infect(p, "carried by " + f.getName());
                    clean(f);   // one try, success or not
                    continue;
                }
                if (!infected) continue;
                PlanetAPI p = nearPlanet(f, s);
                if (p == null || !info.infected.contains(p.getId())) continue;
                String key = WakeConfig.MEM_PASSED + p.getId();
                if (mem.contains(key)) continue;
                mem.set(key, true, WakeConfig.PASS_MEMORY_DAYS);
                if (r.nextFloat() < WakeConfig.PICKUP_CHANCE) makeCarrier(f, s.getId());
            }
        }
    }

    static PlanetAPI nearPlanet(CampaignFleetAPI f, StarSystemAPI s) {
        for (PlanetAPI p : WakeState.planets(s)) {
            if (Misc.getDistance(f.getLocation(), p.getLocation()) <= p.getRadius() + WakeConfig.PASS_RANGE) return p;
        }
        return null;
    }

    // ---- daily ----

    void daily(WakeState st) {
        List<StarSystemAPI> blow = new ArrayList<>();
        for (WakeState.SysInfo info : new ArrayList<>(st.systems.values())) {
            StarSystemAPI s = WakeState.system(info.systemId);
            if (s == null) {
                st.systems.remove(info.systemId);
                continue;
            }
            if (info.infected.isEmpty()) continue;
            // spread inside the system (a beacon stops it)
            if (!st.hasBeacon(s)) {
                info.nextSpreadDays -= 1f;
                if (info.nextSpreadDays <= 0f) {
                    List<PlanetAPI> clean = new ArrayList<>();
                    for (PlanetAPI p : WakeState.planets(s)) {
                        if (!info.infected.contains(p.getId())) clean.add(p);
                    }
                    if (!clean.isEmpty()) {
                        st.infect(clean.get(st.rng().nextInt(clean.size())), "spread inside " + s.getName());
                    } else {
                        st.resetSpreadTimer(info, s);
                    }
                }
            }
            // the star drain (a darkstar has nothing left to drain)
            if (st.stage(s) >= 3 && !Darkstar.isDark(s)) {
                info.drainDays += 1f;
                float left = WakeConfig.DRAIN_DAYS - info.drainDays;
                if (!info.alert1 && left <= WakeConfig.ALERT_1_DAYS_LEFT) {
                    info.alert1 = true;
                    alert(s.getName() + "'s star is failing: about " + Math.round(left) + " days until it collapses.");
                }
                if (!info.alert2 && left <= WakeConfig.ALERT_2_DAYS_LEFT) {
                    info.alert2 = true;
                    alert(s.getName() + "'s star will collapse into a darkstar in about " + Math.round(left)
                            + " days! Every clean system within " + (int) WakeConfig.SUPERNOVA_RANGE_LY
                            + " light-years will be seeded.");
                }
                if (left <= 0f) blow.add(s);
            }
        }
        for (StarSystemAPI s : blow) Darkstar.collapse(st, s, true, true);
        sporeColonies(st);
        Darkstar.daily(st);
        purgeJob(st);
        Beacons.daily(st);
        Swarms.daily(st);
        checkWin(st);
    }

    static void alert(String text) {
        CitadelLog.post(text, Misc.getNegativeHighlightColor());
        Global.getSector().getCampaignUI().addMessage(text, Misc.getNegativeHighlightColor());
    }

    // ---- purge ----

    public static int purgeFuel(PlanetAPI p) {
        return Math.max(20, Math.round(p.getRadius() * WakeConfig.PURGE_FUEL_PER_RADIUS));
    }

    public static float purgeDays(PlanetAPI p) {
        return WakeConfig.PURGE_DAYS_BASE + p.getRadius() / WakeConfig.PURGE_RADIUS_PER_DAY;
    }

    /** Daily: progress the player's purge while the fleet holds orbit near the planet. */
    static void purgeJob(WakeState st) {
        if (st.purgePlanetId == null) return;
        com.fs.starfarer.api.campaign.SectorEntityToken e = Global.getSector().getEntityById(st.purgePlanetId);
        if (!(e instanceof PlanetAPI) || !st.isInfected((PlanetAPI) e)) {
            st.purgePlanetId = null;
            return;
        }
        PlanetAPI p = (PlanetAPI) e;
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet.getContainingLocation() != p.getContainingLocation()
                || Misc.getDistance(fleet.getLocation(), p.getLocation()) > p.getRadius() + WakeConfig.PURGE_RANGE) {
            return;   // paused: progress is kept
        }
        float done = st.purgeProgress.getOrDefault(p.getId(), 0f) + 1f;
        st.purgeProgress.put(p.getId(), done);
        if (done < purgeDays(p)) return;
        finishPurge(st, p);
    }

    public static void finishPurge(WakeState st, PlanetAPI p) {
        st.purge(p);
        if (p.getId().equals(st.purgePlanetId)) st.purgePlanetId = null;
        StarSystemAPI s = (StarSystemAPI) p.getContainingLocation();
        int left = 0;
        WakeState.SysInfo info = st.systems.get(s.getId());
        if (info != null) left = info.infected.size();
        String text = p.getName() + " purged of spores." + (left > 0 ? " " + left + " infected planet"
                + (left == 1 ? "" : "s") + " left in " + s.getName() + "."
                : st.hasBeacon(s) ? " " + s.getName() + " is cured." : " " + s.getName()
                + " is clean, but needs a Wake Beacon to stay that way.");
        CitadelLog.post(text, Misc.getPositiveHighlightColor());
        Global.getSector().getCampaignUI().addMessage(text, Misc.getPositiveHighlightColor());
    }

    // ---- colonies: vanilla tactical bombardment ----

    /** The colony purge works through vanilla tactical bombardment (other factions' colonies only). */
    public static boolean usesTacticalBombard(PlanetAPI p) {
        MarketAPI m = p.getMarket();
        return m != null && !m.isPlanetConditionMarketOnly() && !m.isPlayerOwned();
    }

    /**
     * Daily: every infected colony (not the player's) carries a Spore Colony structure that vanilla tactical
     * bombardment can target. Once it is disrupted the spores are gone and the people live.
     */
    static void sporeColonies(WakeState st) {
        for (WakeState.SysInfo info : st.systems.values()) {
            StarSystemAPI s = WakeState.system(info.systemId);
            if (s == null) continue;
            for (PlanetAPI p : WakeState.planets(s)) {
                if (!info.infected.contains(p.getId()) || !usesTacticalBombard(p)) continue;
                MarketAPI m = p.getMarket();
                com.fs.starfarer.api.campaign.econ.Industry ind = m.getIndustry(WakeConfig.SPORE_COLONY);
                if (ind == null) {
                    m.addIndustry(WakeConfig.SPORE_COLONY);
                    continue;
                }
                if (ind.isDisrupted()) {
                    finishPurge(st, p);
                }
            }
        }
    }

    // ---- win ----

    static void checkWin(WakeState st) {
        if (st.won || !st.seeded) return;
        if (st.infectedSystemCount() > 0) return;
        for (LocationAPI loc : allLocations()) {
            for (CampaignFleetAPI f : loc.getFleets()) {
                if (isCarrier(f) || isSwarm(f)) return;
            }
        }
        win(st);
    }

    public static void win(WakeState st) {
        st.won = true;
        com.fs.starfarer.api.campaign.FactionAPI player = Global.getSector().getPlayerFaction();
        for (com.fs.starfarer.api.campaign.FactionAPI f : Global.getSector().getAllFactions()) {
            if (Signature.counts(f) && !WakeConfig.FACTION.equals(f.getId())) player.setRelationship(f.getId(), 0f);
        }
        Signature.clear("The last trace of the Pale Wake is gone. The navies have compared the logs: the Citadel's "
                + "signature was never the killer. Every faction now treats you as Neutral.");
        Global.getSector().getCampaignUI().addMessage("The Pale Wake is destroyed. Every faction is now Neutral.",
                Misc.getPositiveHighlightColor());
    }

    static List<LocationAPI> allLocations() {
        List<LocationAPI> out = new ArrayList<>(Global.getSector().getStarSystems());
        out.add(Global.getSector().getHyperspace());
        return out;
    }

    static Color sporeColor() {
        return new Color(150, 230, 120);
    }
}
