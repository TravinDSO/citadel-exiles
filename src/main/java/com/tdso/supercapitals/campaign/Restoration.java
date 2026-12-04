package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Wormhole Tech repair state of one Citadel: which of her special systems are offline and how far
 * along each repair job is. Every Citadel the player owns can have one; they live in a map in the
 * sector's persistent data (REGISTRY_KEY), keyed by fleet member id. A Citadel with no record, or
 * with no unfinished job, is fully online.
 *
 * Systems go offline from battle damage and from losing the ship ({@link SystemDamage}), and at the
 * wormhole start. Crews repair them ({@link RestorationScript}).
 *
 * Saved with XStream: renaming this class or its fields breaks existing saves.
 */
public class Restoration {

    /** Before v0.16 there was one record, for the wormhole start's Citadel, under this key. */
    public static final String PERSIST_KEY = "tdso_restoration";
    public static final String REGISTRY_KEY = "tdso_restorations";
    /** Set by the wormhole start; the XO's briefing only plays in that start. */
    public static final String WORMHOLE_START_KEY = "tdso_wormhole_start";
    public static final String HULLMOD = "tdso_wormhole_damage";

    // Subsystem ids. Bays use BAY_PREFIX + number.
    public static final String DAMAGE_CONTROL = "damage_control";
    public static final String MAGAZINE = "magazine";
    public static final String SIEGE_DRIVE = "siege_drive";
    public static final String NUKES = "nukes";
    public static final String MISSILE_RACKS = "missile_racks";
    public static final String BAY_PREFIX = "bay_";

    /**
     * One Wormhole Tech system. exposure is how easily battle damage reaches it: fighter bays open to
     * space are the most exposed, the Siege Drive deep in the hull the least. List order is the repair
     * priority.
     */
    public static final class Sys {
        public final String id;
        public final String name;
        public final boolean needsDock;
        public final float workDays;
        public final float exposure;

        Sys(String id, String name, boolean needsDock, float workDays, float exposure) {
            this.id = id;
            this.name = name;
            this.needsDock = needsDock;
            this.workDays = workDays;
            this.exposure = exposure;
        }
    }

    public static final Sys SYS_DAMAGE_CONTROL = new Sys(DAMAGE_CONTROL, "Damage Control Parties", false, 20f, 0.12f);
    /** One per bay; the name gets the bay number. */
    public static final Sys SYS_BAY = new Sys(BAY_PREFIX, "Fighter bay", false, 6f, 0.30f);
    public static final Sys SYS_MAGAZINE = new Sys(MAGAZINE, "Magazine Resupply", false, 15f, 0.25f);
    public static final Sys SYS_MISSILE_RACKS = new Sys(MISSILE_RACKS, "Expanded missile racks", true, 20f, 0.20f);
    public static final Sys SYS_NUKES = new Sys(NUKES, "Nuclear torpedo tubes", true, 25f, 0.10f);
    public static final Sys SYS_SIEGE_DRIVE = new Sys(SIEGE_DRIVE, "Siege Drive", true, 30f, 0.06f);

    /** Every system but the bays, in repair order (bays go right after Damage Control). */
    public static final Sys[] SYSTEMS = {SYS_DAMAGE_CONTROL, SYS_MAGAZINE, SYS_MISSILE_RACKS, SYS_NUKES, SYS_SIEGE_DRIVE};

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
    /** For the intel screen; refreshed whenever the ship is seen. */
    public String shipName;
    public List<Job> jobs = new ArrayList<>();
    public String status = "";
    /** Only meaningful on pre-v0.16 records; nothing reads it now. */
    public boolean complete;

    /** The wormhole start's damage. Order is the repair priority. */
    public static Restoration createForWormholeStart(FleetMemberAPI member, int offlineBays) {
        Restoration r = getOrCreate(member);
        r.jobs.clear();
        r.jobs.add(newJob(SYS_DAMAGE_CONTROL, 0));
        for (int i = 1; i <= offlineBays; i++) r.jobs.add(newJob(SYS_BAY, i));
        r.jobs.add(newJob(SYS_MAGAZINE, 0));
        r.jobs.add(newJob(SYS_MISSILE_RACKS, 0));
        r.jobs.add(newJob(SYS_NUKES, 0));
        r.jobs.add(newJob(SYS_SIEGE_DRIVE, 0));
        return r;
    }

    private static Job newJob(Sys s, int bay) {
        if (s == SYS_BAY) return new Job(BAY_PREFIX + bay, "Fighter bay " + bay, s.needsDock, s.workDays);
        return new Job(s.id, s.name, s.needsDock, s.workDays);
    }

    // ---- registry ------------------------------------------------------------------------

    /** Every record, keyed by fleet member id. Empty (and not saved) outside a real campaign. */
    @SuppressWarnings("unchecked")
    public static Map<String, Restoration> registry() {
        try {
            SectorAPI sector = Global.getSector();
            if (sector == null) return new LinkedHashMap<>();
            Map<String, Object> data = sector.getPersistentData();
            Object o = data.get(REGISTRY_KEY);
            if (o instanceof Map) return (Map<String, Restoration>) o;
            Map<String, Restoration> map = new LinkedHashMap<>();
            data.put(REGISTRY_KEY, map);
            return map;
        } catch (Throwable t) {
            return new LinkedHashMap<>(); // missions and the title screen have no real sector
        }
    }

    public static Restoration getOrCreate(FleetMemberAPI member) {
        Map<String, Restoration> map = registry();
        Restoration r = map.get(member.getId());
        if (r == null) {
            r = new Restoration();
            r.memberId = member.getId();
            map.put(member.getId(), r);
        }
        r.shipName = member.getShipName();
        return r;
    }

    /** The record for this fleet member, or null if every one of her systems is online. */
    public static Restoration forMember(String memberId) {
        if (memberId == null) return null;
        Restoration r = registry().get(memberId);
        return r == null || r.offlineCount() == 0 ? null : r;
    }

    /** True when the subsystem is offline on this member. Unknown members are fully online. */
    public static boolean isOffline(String memberId, String subsystem) {
        Restoration r = forMember(memberId);
        return r != null && !r.isOnline(subsystem);
    }

    /** Records with work left for Citadels in this fleet, in fleet order. */
    public static List<Restoration> inFleet(CampaignFleetAPI fleet) {
        List<Restoration> out = new ArrayList<>();
        if (fleet == null) return out;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            Restoration r = forMember(m.getId());
            if (r != null) {
                r.shipName = m.getShipName();
                out.add(r);
            }
        }
        return out;
    }

    public static boolean anyOfflineInFleet(CampaignFleetAPI fleet) {
        return !inFleet(fleet).isEmpty();
    }

    /** One line per damaged Citadel in the fleet, for duty readouts. Empty if all are online. */
    public static String fleetStatus(CampaignFleetAPI fleet) {
        List<Restoration> list = inFleet(fleet);
        StringBuilder sb = new StringBuilder();
        for (Restoration r : list) {
            if (sb.length() > 0) sb.append(' ');
            String st = r.status == null || r.status.isEmpty() ? "Repairs start tomorrow." : r.status;
            sb.append(list.size() > 1 ? r.shipName + ": " + st : st);
        }
        return sb.toString();
    }

    public static boolean isWormholeStart() {
        try {
            Map<String, Object> data = Global.getSector().getPersistentData();
            return data.containsKey(WORMHOLE_START_KEY) || data.get(PERSIST_KEY) instanceof Restoration;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Pre-v0.16 saves: move the single wormhole-start record into the registry. Its old
     * "Wormhole Damage" perma-mod is stripped by the mod plugin (the hullmod is now built in).
     */
    public static void migrate() {
        try {
            Map<String, Object> data = Global.getSector().getPersistentData();
            Object o = data.get(PERSIST_KEY);
            if (!(o instanceof Restoration)) return;
            Restoration old = (Restoration) o;
            data.put(WORMHOLE_START_KEY, true);
            if (old.memberId != null && !old.complete && old.offlineCount() > 0 && !registry().containsKey(old.memberId)) {
                old.prune();
                registry().put(old.memberId, old);
            }
            data.remove(PERSIST_KEY);
            Global.getLogger(Restoration.class).info("tdso: moved the wormhole-start repair record to the registry");
        } catch (Throwable t) {
            Global.getLogger(Restoration.class).error("tdso: repair record migration failed", t);
        }
    }

    // ---- damage --------------------------------------------------------------------------

    /**
     * Knocks a system offline, or sets back its repair if it already is. severity is the share of a full
     * repair the damage adds (0..1). Keeps the jobs in repair order. Returns the job's name.
     */
    public String damage(Sys s, int bay, float severity) {
        String id = s == SYS_BAY ? BAY_PREFIX + bay : s.id;
        Job job = null;
        for (Job j : jobs) {
            if (j.id.equals(id) && !j.done) job = j;
        }
        if (job == null) {
            job = newJob(s, bay);
            job.progress = job.workDays;
            jobs.add(job);
        }
        job.progress = Math.max(0f, job.progress - job.workDays * Math.min(1f, Math.max(0f, severity)));
        sortJobs();
        return job.name;
    }

    /** A bay number that is currently online, or -1. */
    public int onlineBay(int totalBays) {
        for (int i = 1; i <= totalBays; i++) {
            if (isOnline(BAY_PREFIX + i)) return i;
        }
        return -1;
    }

    private static int order(String id) {
        if (id.startsWith(BAY_PREFIX)) {
            try {
                return 100 + Integer.parseInt(id.substring(BAY_PREFIX.length()));
            } catch (NumberFormatException e) {
                return 199;
            }
        }
        if (DAMAGE_CONTROL.equals(id)) return 0;
        if (MAGAZINE.equals(id)) return 200;
        if (MISSILE_RACKS.equals(id)) return 300;
        if (NUKES.equals(id)) return 400;
        if (SIEGE_DRIVE.equals(id)) return 500;
        return 600;
    }

    private void sortJobs() {
        jobs.sort((a, b) -> Integer.compare(order(a.id), order(b.id)));
    }

    /** Drops finished jobs. */
    public void prune() {
        for (Iterator<Job> it = jobs.iterator(); it.hasNext(); ) {
            if (it.next().done) it.remove();
        }
    }

    // ---- queries -------------------------------------------------------------------------

    public boolean isOnline(String subsystem) {
        for (Job j : jobs) {
            if (j.id.equals(subsystem) && !j.done) return false;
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
