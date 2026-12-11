package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Everything the infestation remembers, saved with the game in the sector's persistent data.
 * Systems and planets are kept by id, never by reference, so a removed system can't break a save.
 */
public class WakeState {

    public static final String KEY = "tdso_wake_state";

    /** One infected (or once infected) system. */
    public static class SysInfo {
        public String systemId;
        public final LinkedHashSet<String> infected = new LinkedHashSet<>();
        public float nextSpreadDays;
        /** Days of star drain so far. Pauses (doesn't reset) when the system drops out of stage 3. */
        public float drainDays;
        public boolean alert1, alert2;
        public float swarmTimer;
    }

    public final Map<String, SysInfo> systems = new LinkedHashMap<>();
    /** System id to the beacon entity's id. */
    public final Map<String, String> beacons = new LinkedHashMap<>();
    /** Beacon entity id to hull left. */
    public final Map<String, Float> beaconHull = new HashMap<>();
    /** Beacon entity id to its eight light levels (N, NE, E, SE, S, SW, W, NW), 0..1. */
    public final Map<String, float[]> beaconLights = new HashMap<>();
    /** Planet id to purge days done. */
    public final Map<String, Float> purgeProgress = new HashMap<>();
    public String purgePlanetId;
    public boolean seeded;
    public boolean won;
    public int supernovas;
    public final List<String> destroyedSystems = new ArrayList<>();

    /** Ground zero countdown (see GroundZero): the arrival system, null when none runs. Missing in older saves. */
    public String gzSystemId;
    /** Ground zero days already played (0..5) and days counted since the briefing. */
    public int gzStage;
    public float gzDays;
    /** The arrival system's light before the star began to dim (ARGB), 0 if not dimmed yet. */
    public int gzLight;
    /** The fallen arrival system, while its darkstar summary is still to show (a day after the collapse). */
    public String gzSummarySystemId;
    /** Game clock timestamp of the arrival system's collapse. */
    public long gzCollapsedAt;

    /** A system whose star collapsed. Saved; created lazily so older saves load. */
    public static class DarkInfo {
        public String systemId;
        /** Star entity id to the star type it had before the collapse. */
        public final Map<String, String> originalTypes = new LinkedHashMap<>();
        public int originalLight;
        /** 0 dark .. 1 fully relit. */
        public float relight;
        /** Spore asteroid belt terrain and ring ids, removed when the star relights. */
        public final List<String> rockIds = new ArrayList<>();
        /** Seconds since the collapse blast; -1 once it has played (or for the start system). */
        public float blastAge = -1f;
        /** Star entity id to its look before the collapse. Lazy: test-build saves have none. */
        private Map<String, Darkstar.StarLook> looks;

        public Map<String, Darkstar.StarLook> looks() {
            if (looks == null) looks = new LinkedHashMap<>();
            return looks;
        }
    }

    private Map<String, DarkInfo> darkstars;

    public Map<String, DarkInfo> darkstars() {
        if (darkstars == null) darkstars = new LinkedHashMap<>();
        return darkstars;
    }

    public DarkInfo dark(LocationAPI loc) {
        return loc instanceof StarSystemAPI ? darkstars().get(((StarSystemAPI) loc).getId()) : null;
    }

    /** How dark a location is: 0 normal, 1 a full darkstar. */
    public float darkness(LocationAPI loc) {
        DarkInfo d = dark(loc);
        return d == null ? 0f : 1f - d.relight;
    }

    private transient Random rng;

    public Random rng() {
        if (rng == null) rng = new Random();
        return rng;
    }

    public static WakeState get() {
        Map<String, Object> data = Global.getSector().getPersistentData();
        Object o = data.get(KEY);
        if (o instanceof WakeState) return (WakeState) o;
        WakeState s = new WakeState();
        data.put(KEY, s);
        return s;
    }

    public static WakeState peek() {
        try {
            Object o = Global.getSector().getPersistentData().get(KEY);
            return o instanceof WakeState ? (WakeState) o : null;
        } catch (Throwable t) {
            return null;
        }
    }

    // ---- lookups ----

    public static StarSystemAPI system(String id) {
        if (id == null) return null;
        for (StarSystemAPI s : Global.getSector().getStarSystems()) {
            if (id.equals(s.getId())) return s;
        }
        return null;
    }

    /** Every planet in the system that can carry spores: everything but stars. */
    public static List<PlanetAPI> planets(LocationAPI loc) {
        List<PlanetAPI> out = new ArrayList<>();
        if (loc == null) return out;
        for (PlanetAPI p : loc.getPlanets()) {
            if (!p.isStar()) out.add(p);
        }
        return out;
    }

    public SysInfo info(LocationAPI loc) {
        return loc instanceof StarSystemAPI ? systems.get(((StarSystemAPI) loc).getId()) : null;
    }

    public boolean isInfected(PlanetAPI p) {
        if (p == null || p.getContainingLocation() == null) return false;
        SysInfo i = info(p.getContainingLocation());
        return i != null && i.infected.contains(p.getId());
    }

    public boolean hasBeacon(LocationAPI loc) {
        return loc instanceof StarSystemAPI && beacon((StarSystemAPI) loc) != null;
    }

    public SectorEntityToken beacon(StarSystemAPI s) {
        String id = beacons.get(s.getId());
        if (id == null) return null;
        SectorEntityToken e = Global.getSector().getEntityById(id);
        if (e == null || e.getContainingLocation() == null) {
            beacons.remove(s.getId());
            return null;
        }
        return e;
    }

    /** 1 seeded, 2 spreading, 3 draining (every planet infected); 0 when nothing is infected. */
    public int stage(StarSystemAPI s) {
        SysInfo i = systems.get(s.getId());
        if (i == null || i.infected.isEmpty()) return 0;
        int total = planets(s).size();
        if (i.infected.size() >= total) return 3;
        return i.infected.size() == 1 ? 1 : 2;
    }

    public int infectedSystemCount() {
        int n = 0;
        for (SysInfo i : systems.values()) {
            if (!i.infected.isEmpty()) n++;
        }
        return n;
    }

    // ---- changes ----

    /** Infects one planet. Returns false if it already was, or the system is protected. */
    public boolean infect(PlanetAPI p, String why) {
        if (p == null || p.isStar() || !(p.getContainingLocation() instanceof StarSystemAPI)) return false;
        StarSystemAPI s = (StarSystemAPI) p.getContainingLocation();
        if (hasBeacon(s)) return false;
        SysInfo i = systems.get(s.getId());
        if (i == null) {
            i = new SysInfo();
            i.systemId = s.getId();
            systems.put(s.getId(), i);
        }
        if (!i.infected.add(p.getId())) return false;
        resetSpreadTimer(i, s);
        MarketAPI m = p.getMarket();
        if (m != null && !m.hasCondition(WakeConfig.BLIGHT)) m.addCondition(WakeConfig.BLIGHT);
        Global.getLogger(WakeState.class).info("tdso wake: " + p.getName() + " in " + s.getName() + " infected ("
                + why + "), stage " + stage(s));
        return true;
    }

    /** Clears one planet. Removes its Spore Blight. */
    public boolean purge(PlanetAPI p) {
        if (p == null || p.getContainingLocation() == null) return false;
        SysInfo i = info(p.getContainingLocation());
        if (i == null || !i.infected.remove(p.getId())) return false;
        purgeProgress.remove(p.getId());
        MarketAPI m = p.getMarket();
        if (m != null && m.hasCondition(WakeConfig.BLIGHT)) m.removeCondition(WakeConfig.BLIGHT);
        if (m != null && m.hasIndustry(WakeConfig.SPORE_COLONY)) m.removeIndustry(WakeConfig.SPORE_COLONY, null, false);
        if (i.infected.isEmpty()) {
            i.drainDays = 0f;
            i.alert1 = false;
            i.alert2 = false;
        }
        return true;
    }

    void resetSpreadTimer(SysInfo i, StarSystemAPI s) {
        int total = Math.max(2, planets(s).size());
        float whole = WakeConfig.SPREAD_TOTAL_MIN
                + rng().nextFloat() * (WakeConfig.SPREAD_TOTAL_MAX - WakeConfig.SPREAD_TOTAL_MIN);
        i.nextSpreadDays = whole / (total - 1);
    }

    /** Days left before the star goes supernova, or -1 if the drain isn't running. */
    public float daysToSupernova(StarSystemAPI s) {
        SysInfo i = systems.get(s.getId());
        if (i == null || stage(s) < 3 || darkstars().containsKey(s.getId())) return -1f;
        return Math.max(0f, WakeConfig.DRAIN_DAYS - i.drainDays);
    }

    public static String stageName(int stage) {
        switch (stage) {
            case 1: return "seeded";
            case 2: return "spreading";
            case 3: return "draining the star";
            default: return "clean";
        }
    }
}
