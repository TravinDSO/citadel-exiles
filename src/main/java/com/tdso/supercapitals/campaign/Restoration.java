package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.SectorAPI;

import java.util.ArrayList;
import java.util.List;

/**
 * Restoration state of the stranded Citadel: which subsystems are still offline and how far
 * along each repair job is. Saved in the sector's persistent data.
 *
 * Saved with XStream: renaming this class or its fields breaks existing saves.
 */
public class Restoration {

    public static final String PERSIST_KEY = "tdso_restoration";
    public static final String HULLMOD = "tdso_wormhole_damage";

    // Subsystem ids. Bays use BAY_PREFIX + number.
    public static final String DAMAGE_CONTROL = "damage_control";
    public static final String MAGAZINE = "magazine";
    public static final String SIEGE_DRIVE = "siege_drive";
    public static final String NUKES = "nukes";
    public static final String MISSILE_RACKS = "missile_racks";
    public static final String BAY_PREFIX = "bay_";

    /** One repair job. workDays at field rate; docked work goes faster. */
    public static class Job {
        public String id;
        public String name;
        public boolean needsDock;
        public float workDays;
        public float progress;
        public boolean done;

        public Job(String id, String name, boolean needsDock, float workDays) {
            this.id = id;
            this.name = name;
            this.needsDock = needsDock;
            this.workDays = workDays;
        }

        public float fraction() {
            return workDays <= 0f ? 1f : Math.min(1f, progress / workDays);
        }
    }

    public String memberId;
    public List<Job> jobs = new ArrayList<>();
    public String status = "";
    public boolean complete;

    /** The standard job list for the wormhole start. Order is the repair priority. */
    public static Restoration createForWormholeStart(String memberId, int offlineBays) {
        Restoration r = new Restoration();
        r.memberId = memberId;
        r.jobs.add(new Job(DAMAGE_CONTROL, "Damage Control Parties", false, 20f));
        for (int i = 1; i <= offlineBays; i++) {
            r.jobs.add(new Job(BAY_PREFIX + i, "Fighter bay " + i, false, 6f));
        }
        r.jobs.add(new Job(MAGAZINE, "Magazine Resupply", false, 15f));
        r.jobs.add(new Job(MISSILE_RACKS, "Expanded missile racks", true, 20f));
        r.jobs.add(new Job(NUKES, "Nuclear torpedo tubes", true, 25f));
        r.jobs.add(new Job(SIEGE_DRIVE, "Siege Drive", true, 30f));
        return r;
    }

    // ---- lookup --------------------------------------------------------------------------

    public static Restoration get() {
        try {
            SectorAPI sector = Global.getSector();
            if (sector == null) return null;
            Object o = sector.getPersistentData().get(PERSIST_KEY);
            return o instanceof Restoration ? (Restoration) o : null;
        } catch (Throwable t) {
            return null; // missions and the title screen have no real sector
        }
    }

    /** The state for this fleet member, or null if it is not the stranded ship (or repairs are done). */
    public static Restoration forMember(String memberId) {
        if (memberId == null) return null;
        Restoration r = get();
        if (r == null || r.complete || !memberId.equals(r.memberId)) return null;
        return r;
    }

    /** True when the subsystem is offline on this member. Unknown members are fully online. */
    public static boolean isOffline(String memberId, String subsystem) {
        Restoration r = forMember(memberId);
        return r != null && !r.isOnline(subsystem);
    }

    // ---- queries -------------------------------------------------------------------------

    public boolean isOnline(String subsystem) {
        for (Job j : jobs) {
            if (j.id.equals(subsystem)) return j.done;
        }
        return true;
    }

    public int offlineBays() {
        int n = 0;
        for (Job j : jobs) {
            if (j.id.startsWith(BAY_PREFIX) && !j.done) n++;
        }
        return n;
    }

    public int offlineCount() {
        int n = 0;
        for (Job j : jobs) if (!j.done) n++;
        return n;
    }

    public boolean allDone() {
        return offlineCount() == 0;
    }

    /** Docked: dock-only jobs first, then field jobs. In the field: field jobs only. */
    public Job pickJob(boolean docked) {
        if (docked) {
            for (Job j : jobs) if (!j.done && j.needsDock) return j;
        }
        for (Job j : jobs) if (!j.done && !j.needsDock) return j;
        return null;
    }

    public boolean hasDockOnlyLeft() {
        for (Job j : jobs) if (!j.done && j.needsDock) return true;
        return false;
    }
}
