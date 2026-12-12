package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.ui.CitadelLog;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Wake Beacons: installing them, their eight lights, and swarm sieges. A beacon stops new infections and
 * in-system spread in its system and cleans any carrier that arrives. Its hull is tracked here (the test
 * build resolves sieges by numbers; a real station fight comes with the swarm combat work).
 */
public final class Beacons {

    private Beacons() {
    }

    public static final String[] DIRECTIONS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    /** A free stable location, or the star of a system with no free stable location; no beacon there yet. */
    public static boolean canInstallAt(SectorEntityToken target) {
        if (target == null || !(target.getContainingLocation() instanceof StarSystemAPI)) return false;
        StarSystemAPI s = (StarSystemAPI) target.getContainingLocation();
        if (WakeState.get().hasBeacon(s)) return false;
        if (target.hasTag(Tags.STABLE_LOCATION)) return true;
        return target instanceof PlanetAPI && ((PlanetAPI) target).isStar() && freeStableLocation(s) == null;
    }

    /** On a beacon that replaced a stable location: the location comes back if the beacon is destroyed. */
    static final String ON_STABLE_TAG = "tdso_beacon_on_stable";

    static SectorEntityToken freeStableLocation(StarSystemAPI s) {
        List<SectorEntityToken> list = s.getEntitiesWithTag(Tags.STABLE_LOCATION);
        return list.isEmpty() ? null : list.get(0);
    }

    /** Installs a beacon at the target (replacing a stable location, or orbiting a star). Null if it can't. */
    public static SectorEntityToken install(SectorEntityToken target) {
        if (!canInstallAt(target)) return null;
        StarSystemAPI s = (StarSystemAPI) target.getContainingLocation();
        SectorEntityToken b = s.addCustomEntity(null, "Wake Beacon", WakeConfig.BEACON_ENTITY, Factions.PLAYER);
        b.addTag(WakeConfig.BEACON_TAG);
        if (target.hasTag(Tags.STABLE_LOCATION)) {
            if (target.getOrbit() != null) {
                b.setOrbit(target.getOrbit().makeCopy());
            } else {
                b.setLocation(target.getLocation().x, target.getLocation().y);
            }
            s.removeEntity(target);
            b.addTag(ON_STABLE_TAG);
        } else {
            float r = target.getRadius() * 2f + 800f;
            b.setCircularOrbitPointingDown(target, (float) (Math.random() * 360.0), r, 120f);
        }
        WakeState st = WakeState.get();
        st.beacons.put(s.getId(), b.getId());
        st.beaconHull.put(b.getId(), WakeConfig.BEACON_HULL);
        updateLights(st);
        Global.getLogger(Beacons.class).info("tdso wake: beacon installed in " + s.getName());
        return b;
    }

    /** Daily: lights, repairs, and swarm sieges. */
    static void daily(WakeState st) {
        updateLights(st);
        for (Map.Entry<String, String> e : new ArrayList<>(st.beacons.entrySet())) {
            SectorEntityToken b = Global.getSector().getEntityById(e.getValue());
            if (b == null || b.getContainingLocation() == null) {
                st.beacons.remove(e.getKey());
                continue;
            }
            float hull = st.beaconHull.getOrDefault(b.getId(), WakeConfig.BEACON_HULL);
            boolean besieged = false;
            for (CampaignFleetAPI f : new ArrayList<>(b.getContainingLocation().getFleets())) {
                if (!WakeScript.isSwarm(f) || Misc.getDistance(f.getLocation(), b.getLocation()) > 600f) continue;
                besieged = true;
                hull -= f.getFleetPoints() * WakeConfig.SWARM_SIEGE_PER_FP;
                Swarms.wear(f, WakeConfig.BEACON_DAMAGE_PER_DAY);
            }
            if (hull <= 0f) {
                destroy(st, b);
                continue;
            }
            if (!besieged) hull = Math.min(WakeConfig.BEACON_HULL, hull + WakeConfig.BEACON_HULL * WakeConfig.BEACON_REPAIR_PER_DAY);
            else if (hull < WakeConfig.BEACON_HULL * 0.5f) {
                WakeScript.alert("The Wake Beacon in " + b.getContainingLocation().getName() + " is under swarm attack: "
                        + Math.round(100f * hull / WakeConfig.BEACON_HULL) + "% hull left.");
            }
            st.beaconHull.put(b.getId(), hull);
        }
    }

    static void destroy(WakeState st, SectorEntityToken b) {
        String sys = ((StarSystemAPI) b.getContainingLocation()).getId();
        String name = b.getContainingLocation().getName();
        st.beacons.remove(sys);
        st.beaconHull.remove(b.getId());
        st.beaconLights.remove(b.getId());
        if (b.hasTag(ON_STABLE_TAG)) restoreStableLocation(b);
        b.getContainingLocation().removeEntity(b);
        WakeScript.alert("The swarms destroyed the Wake Beacon in " + name + ". The system is open to infection again.");
    }

    /** Puts a stable location back where the beacon was, on the same orbit. */
    private static void restoreStableLocation(SectorEntityToken b) {
        try {
            SectorEntityToken loc = b.getContainingLocation().addCustomEntity(null, null,
                    com.fs.starfarer.api.impl.campaign.ids.Entities.STABLE_LOCATION, Factions.NEUTRAL);
            if (b.getOrbit() != null) {
                loc.setOrbit(b.getOrbit().makeCopy());
            } else {
                loc.setLocation(b.getLocation().x, b.getLocation().y);
            }
        } catch (Throwable t) {
            Global.getLogger(Beacons.class).warn("tdso wake: could not restore the stable location", t);
        }
    }

    /** Each beacon's eight lights: brighter for a closer, further-along infected system in that direction. */
    static void updateLights(WakeState st) {
        for (Map.Entry<String, String> e : st.beacons.entrySet()) {
            StarSystemAPI home = WakeState.system(e.getKey());
            if (home == null) continue;
            float[] lights = new float[8];
            for (WakeState.SysInfo info : st.systems.values()) {
                if (info.infected.isEmpty() || info.systemId.equals(home.getId())) continue;
                StarSystemAPI s = WakeState.system(info.systemId);
                if (s == null) continue;
                float d = Misc.getDistanceLY(home.getLocation(), s.getLocation());
                if (d > WakeConfig.LIGHT_RANGE_LY) continue;
                float angle = Misc.getAngleInDegrees(home.getLocation(), s.getLocation());
                int idx = sector(angle);
                float b = (1f - d / WakeConfig.LIGHT_RANGE_LY) * 0.6f + 0.4f * st.stage(s) / 3f;
                lights[idx] = Math.max(lights[idx], Math.min(1f, b));
            }
            st.beaconLights.put(e.getValue(), lights);
        }
    }

    /** Compass sector for a map angle (0 = east, counter-clockwise): 0 = N, then clockwise. */
    public static int sector(float angleDeg) {
        float fromNorth = ((90f - angleDeg) % 360f + 360f) % 360f;
        return Math.round(fromNorth / 45f) % 8;
    }

    /** Map angle (0 = east) of a compass sector's center. */
    public static float angleOf(int sector) {
        return 90f - sector * 45f;
    }

    public static String describeLights(WakeState st, SectorEntityToken beacon) {
        float[] l = st.beaconLights.get(beacon.getId());
        if (l == null) return "all dark";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) {
            if (l[i] <= 0.01f) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(DIRECTIONS[i]).append(l[i] >= 0.66f ? " (bright)" : l[i] >= 0.33f ? " (glowing)" : " (faint)");
        }
        return sb.length() == 0 ? "all dark: no infection within " + (int) WakeConfig.LIGHT_RANGE_LY + " light-years" : sb.toString();
    }

    static List<FleetMemberAPI> smallestFirst(CampaignFleetAPI f) {
        List<FleetMemberAPI> list = new ArrayList<>(f.getFleetData().getMembersListCopy());
        list.sort(Comparator.comparingInt(FleetMemberAPI::getFleetPointCost));
        return list;
    }
}
