package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.Misc;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Stand-in swarm fleets for the test build: vanilla hulls flying the Pale Wake's colors. They spawn in
 * stage 3 systems, guard them, raid neighbors now and then, hunt nearby beacons, and wither away once
 * their home system is no longer draining its star.
 */
public final class Swarms {

    private Swarms() {
    }

    static void advance(WakeState st, float days) {
        // nothing per frame yet
    }

    /** Hostile to every faction, the player included. */
    static void ensureFaction() {
        FactionAPI wake = Global.getSector().getFaction(WakeConfig.FACTION);
        if (wake == null) return;
        for (FactionAPI f : Global.getSector().getAllFactions()) {
            if (f == wake) continue;
            if (wake.getRelationship(f.getId()) > -0.99f) wake.setRelationship(f.getId(), -1f);
        }
    }

    static void daily(WakeState st) {
        ensureFaction();
        // spawn
        for (WakeState.SysInfo info : st.systems.values()) {
            StarSystemAPI s = WakeState.system(info.systemId);
            if (s == null || st.stage(s) < 3) continue;
            info.swarmTimer -= 1f;
            int max = Math.min(WakeConfig.SWARM_MAX_PER_SYSTEM,
                    1 + (int) (info.drainDays / WakeConfig.SWARM_EXTRA_EVERY_DRAIN_DAYS));
            if (info.swarmTimer <= 0f && count(s.getId()) < max) {
                spawn(s, st.rng());
                info.swarmTimer = WakeConfig.SWARM_SPAWN_EVERY_DAYS;
            }
        }
        // behave or wither
        for (CampaignFleetAPI f : allSwarms()) {
            // a ground zero swarm turns aggressive once its grace runs out (see GroundZero)
            MemoryAPI fm = f.getMemoryWithoutUpdate();
            if (!fm.contains(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE) && !fm.contains(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE)) {
                fm.set(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, true);
            }
            String home = f.getMemoryWithoutUpdate().getString(WakeConfig.MEM_SWARM);
            StarSystemAPI hs = WakeState.system(home);
            if (hs == null || st.stage(hs) < 3) {
                wither(f);
                continue;
            }
            if (f.getMemoryWithoutUpdate().contains(WakeConfig.MEM_SWARM_BUSY)) continue;
            if (f.getContainingLocation() != hs) {
                goHome(f, hs);
                continue;
            }
            SectorEntityToken target = beaconToHunt(st, hs);
            if (target != null && st.rng().nextFloat() < 0.05f) {
                hunt(f, target);
            } else if (st.rng().nextFloat() < WakeConfig.SWARM_RAID_CHANCE_PER_DAY) {
                raid(f, hs, st.rng());
            }
        }
    }

    public static List<CampaignFleetAPI> allSwarms() {
        List<CampaignFleetAPI> out = new ArrayList<>();
        for (LocationAPI loc : WakeScript.allLocations()) {
            for (CampaignFleetAPI f : loc.getFleets()) {
                if (f.getMemoryWithoutUpdate().contains(WakeConfig.MEM_SWARM)) out.add(f);
            }
        }
        return out;
    }

    static int count(String home) {
        int n = 0;
        for (CampaignFleetAPI f : allSwarms()) {
            if (home.equals(f.getMemoryWithoutUpdate().getString(WakeConfig.MEM_SWARM))) n++;
        }
        return n;
    }

    public static CampaignFleetAPI spawn(StarSystemAPI s, Random r) {
        return spawn(s, r, WakeConfig.SWARM_SHIPS_MIN + r.nextInt(WakeConfig.SWARM_SHIPS_MAX - WakeConfig.SWARM_SHIPS_MIN + 1),
                WakeConfig.SWARM_VARIANTS);
    }

    /** A swarm of this many ships, drawn from these variants (frigates only). */
    public static CampaignFleetAPI spawn(StarSystemAPI s, Random r, int ships, String[] variants) {
        CampaignFleetAPI f = Global.getFactory().createEmptyFleet(WakeConfig.FACTION, "Spore Swarm", true);
        List<String> pool = new ArrayList<>();
        for (String v : variants) {
            if (Global.getSettings().doesVariantExist(v)) pool.add(v);
        }
        if (pool.isEmpty()) pool.add("wolf_Assault");
        for (int i = 0; i < ships; i++) {
            FleetMemberAPI m = Global.getFactory().createFleetMember(FleetMemberType.SHIP, pool.get(r.nextInt(pool.size())));
            if (!m.isFrigate()) continue;   // small ships only
            m.getRepairTracker().setCR(WakeConfig.SWARM_CR);
            f.getFleetData().addFleetMember(m);
        }
        f.getFleetData().sort();
        f.getFleetData().setSyncNeeded();
        f.getFleetData().syncIfNeeded();
        f.getMemoryWithoutUpdate().set(WakeConfig.MEM_SWARM, s.getId());
        f.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, true);
        f.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_MAKE_HOSTILE, true);
        f.setNoAutoDespawn(true);
        f.setTransponderOn(false);
        s.addEntity(f);
        SectorEntityToken star = s.getStar();
        float a = r.nextFloat() * 360f;
        float d = (star == null ? 0f : star.getRadius()) + 1500f;
        f.setLocation((star == null ? 0f : star.getLocation().x) + (float) Math.cos(Math.toRadians(a)) * d,
                (star == null ? 0f : star.getLocation().y) + (float) Math.sin(Math.toRadians(a)) * d);
        patrol(f, s);
        Global.getLogger(Swarms.class).info("tdso wake: swarm spawned in " + s.getName() + ", " + ships + " ships, "
                + f.getFleetPoints() + " FP");
        return f;
    }

    static void patrol(CampaignFleetAPI f, StarSystemAPI s) {
        f.clearAssignments();
        SectorEntityToken anchor = s.getStar() != null ? s.getStar() : s.getCenter();
        f.addAssignment(FleetAssignment.PATROL_SYSTEM, anchor, 100000f, "spreading through " + s.getName());
    }

    static void goHome(CampaignFleetAPI f, StarSystemAPI home) {
        f.clearAssignments();
        SectorEntityToken anchor = home.getStar() != null ? home.getStar() : home.getCenter();
        f.addAssignment(FleetAssignment.GO_TO_LOCATION, anchor, 120f, "drifting home");
        f.addAssignment(FleetAssignment.PATROL_SYSTEM, anchor, 100000f, "spreading through " + home.getName());
    }

    static void raid(CampaignFleetAPI f, StarSystemAPI home, Random r) {
        List<StarSystemAPI> near = new ArrayList<>();
        for (StarSystemAPI s : Global.getSector().getStarSystems()) {
            if (s == home || s.getStar() == null) continue;
            if (Misc.getDistanceLY(home.getLocation(), s.getLocation()) <= WakeConfig.SWARM_RAID_RANGE_LY) near.add(s);
        }
        if (near.isEmpty()) return;
        StarSystemAPI t = near.get(r.nextInt(near.size()));
        f.clearAssignments();
        f.addAssignment(FleetAssignment.GO_TO_LOCATION, t.getStar(), 120f, "swarming toward " + t.getName());
        f.addAssignment(FleetAssignment.RAID_SYSTEM, t.getStar(), 20f, "swarming " + t.getName());
        f.addAssignment(FleetAssignment.GO_TO_LOCATION, home.getStar(), 120f, "drifting home");
        f.addAssignment(FleetAssignment.PATROL_SYSTEM, home.getStar(), 100000f, "spreading through " + home.getName());
        f.getMemoryWithoutUpdate().set(WakeConfig.MEM_SWARM_BUSY, true, 90f);
        Global.getLogger(Swarms.class).info("tdso wake: swarm from " + home.getName() + " raids " + t.getName());
    }

    static SectorEntityToken beaconToHunt(WakeState st, StarSystemAPI home) {
        SectorEntityToken best = null;
        float bestD = Float.MAX_VALUE;
        for (String id : st.beacons.values()) {
            SectorEntityToken b = Global.getSector().getEntityById(id);
            if (b == null || !(b.getContainingLocation() instanceof StarSystemAPI)) continue;
            float d = Misc.getDistanceLY(home.getLocation(), ((StarSystemAPI) b.getContainingLocation()).getLocation());
            if (d <= WakeConfig.SWARM_HUNT_RANGE_LY && d < bestD) {
                bestD = d;
                best = b;
            }
        }
        return best;
    }

    static void hunt(CampaignFleetAPI f, SectorEntityToken beacon) {
        f.clearAssignments();
        f.addAssignment(FleetAssignment.GO_TO_LOCATION, beacon, 120f, "hunting the Wake Beacon");
        f.addAssignment(FleetAssignment.ORBIT_AGGRESSIVE, beacon, 30f, "besieging the Wake Beacon");
        f.getMemoryWithoutUpdate().set(WakeConfig.MEM_SWARM_BUSY, true, 150f);
        Global.getLogger(Swarms.class).info("tdso wake: swarm hunts the beacon in " + beacon.getContainingLocation().getName());
    }

    /** Removes ships worth about this many fleet points, smallest first. Despawns an emptied swarm. */
    static void wear(CampaignFleetAPI f, float fp) {
        float removed = 0f;
        for (FleetMemberAPI m : Beacons.smallestFirst(f)) {
            if (removed >= fp) break;
            removed += m.getFleetPointCost();
            f.getFleetData().removeFleetMember(m);
        }
        if (f.getFleetData().getNumMembers() == 0) f.despawn();
    }

    /** Cut off from its star: loses a ship every few days, then dies out. */
    static void wither(CampaignFleetAPI f) {
        float t = f.getMemoryWithoutUpdate().contains("$tdso_witherAcc")
                ? f.getMemoryWithoutUpdate().getFloat("$tdso_witherAcc") : 0f;
        t += 1f;
        if (t >= WakeConfig.SWARM_WITHER_EVERY_DAYS) {
            t = 0f;
            List<FleetMemberAPI> ms = Beacons.smallestFirst(f);
            if (!ms.isEmpty()) f.getFleetData().removeFleetMember(ms.get(0));
            if (f.getFleetData().getNumMembers() == 0) {
                f.despawn();
                return;
            }
        }
        f.getMemoryWithoutUpdate().set("$tdso_witherAcc", t);
    }
}
