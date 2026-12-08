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
    /** The red-line jump drive. Only a failed Hyperspace Jump damages it, never battle. */
    public static final String JUMP_DRIVE = "jump_drive";
    public static final String FUEL_SKIMMER = "fuel_skimmer";
    public static final String MINING_RIG = "mining_rig";
    public static final String SCOUT_HANGAR = "scout_hangar";
    public static final String FREIGHTER_BAY = "freighter_bay";
    public static final String SURVEY_SUITE = "survey_suite";
    public static final String DRILL_HALL = "drill_hall";
    public static final String PICKET_CONTROL = "picket_control";
    public static final String FORWARD_DECK = "forward_engagement";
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
        /** Defaults; the live values come from settings.json through {@link #workDays()} and {@link #exposure()}. */
        public final float defaultWorkDays;
        public final float defaultExposure;

        Sys(String id, String name, boolean needsDock, float workDays, float exposure) {
            this.id = id;
            this.name = name;
            this.needsDock = needsDock;
            this.defaultWorkDays = workDays;
            this.defaultExposure = exposure;
        }

        /** Key in the settings.json groups: "bay" for the bays, else the system id. */
        public String key() {
            return BAY_PREFIX.equals(id) ? "bay" : id;
        }

        /** Days of field work for a full repair (tdso_wormholeTech.workDays). */
        public float workDays() {
            return WormholeTechConfig.get("workDays", key(), defaultWorkDays);
        }

        /** How easily battle damage reaches it (tdso_wormholeTech.exposure). */
        public float exposure() {
            return WormholeTechConfig.get("exposure", key(), defaultExposure);
        }
    }

    public static final Sys SYS_DAMAGE_CONTROL = new Sys(DAMAGE_CONTROL, "Damage Control Parties", false, 20f, 0.12f);
    /** One per bay; the name gets the bay number. */
    public static final Sys SYS_BAY = new Sys(BAY_PREFIX, "Fighter bay", false, 6f, 0.30f);
    public static final Sys SYS_MAGAZINE = new Sys(MAGAZINE, "Magazine Resupply", false, 15f, 0.25f);
    public static final Sys SYS_MISSILE_RACKS = new Sys(MISSILE_RACKS, "Expanded missile racks", true, 20f, 0.20f);
    public static final Sys SYS_NUKES = new Sys(NUKES, "Nuclear torpedo tubes", true, 25f, 0.10f);
    public static final Sys SYS_SIEGE_DRIVE = new Sys(SIEGE_DRIVE, "Siege Drive", true, 30f, 0.06f);

    /**
     * Not in SYSTEMS: battle never reaches it (no exposure). A failed Hyperspace Jump damages it; a damaged
     * drive's range is cut in proportion, and an offline one can't charge or jump.
     */
    public static final Sys SYS_JUMP_DRIVE = new Sys(JUMP_DRIVE, "Red-line jump drive", true, 30f, 0f);

    /** Utility systems, also outside SYSTEMS (battle never reaches them). Broken at the wormhole start. */
    public static final Sys SYS_FUEL_SKIMMER = new Sys(FUEL_SKIMMER, "Fuel skimmer", false, 8f, 0f);
    public static final Sys SYS_MINING_RIG = new Sys(MINING_RIG, "Mining rig", false, 10f, 0f);
    public static final Sys SYS_SCOUT_HANGAR = new Sys(SCOUT_HANGAR, "Scout hangar", false, 8f, 0f);
    public static final Sys SYS_FREIGHTER_BAY = new Sys(FREIGHTER_BAY, "Freighter bay", false, 12f, 0f);
    public static final Sys SYS_SURVEY_SUITE = new Sys(SURVEY_SUITE, "Survey suite", false, 8f, 0f);
    public static final Sys SYS_DRILL_HALL = new Sys(DRILL_HALL, "Drill hall", false, 6f, 0f);
    public static final Sys SYS_PICKET_CONTROL = new Sys(PICKET_CONTROL, "Picket control", false, 6f, 0f);
    public static final Sys SYS_FORWARD_DECK = new Sys(FORWARD_DECK, "Forward engagement deck", false, 10f, 0f);

    /** Field crews can bring the dock-only jump drive this far (a fraction); a dock does the rest. */
    public static float jumpDriveFieldCap() {
        return WormholeTechConfig.get("jumpDriveFieldCap", 0.6f);
    }

    /** Whether field crews (not docked) can work this job now. */
    public static boolean fieldWorkable(Job j) {
        if (!j.needsDock) return true;
        return JUMP_DRIVE.equals(j.id) && j.fraction() < jumpDriveFieldCap() - 0.0001f;
    }

    /** Every system but the bays and the jump drive, in repair order (bays go right after Damage Control). */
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
    /** Her hull's fighter bays, for bay labels; refreshed whenever the ship is seen (0 in pre-v0.16 records). */
    public int totalBays;
    public List<Job> jobs = new ArrayList<>();
    public String status = "";
    /**
     * What the player told the crews to repair first: a system id, BAY_PREFIX for the fighter bays, or null
     * for the standard order. Kept until changed; ignored once that system is repaired.
     */
    public String priority;
    /** Only meaningful on pre-v0.16 records; nothing reads it now. */
    public boolean complete;

    /** The wormhole start's damage. Order is the repair priority. */
    public static Restoration createForWormholeStart(FleetMemberAPI member, int offlineBays) {
        Restoration r = getOrCreate(member);
        r.jobs.clear();
        r.jobs.add(newJob(SYS_JUMP_DRIVE, 0));
        r.jobs.add(newJob(SYS_FUEL_SKIMMER, 0));
        r.jobs.add(newJob(SYS_SCOUT_HANGAR, 0));
        r.jobs.add(newJob(SYS_MINING_RIG, 0));
        r.jobs.add(newJob(SYS_DAMAGE_CONTROL, 0));
        r.jobs.add(newJob(SYS_FREIGHTER_BAY, 0));
        r.jobs.add(newJob(SYS_SURVEY_SUITE, 0));
        r.jobs.add(newJob(SYS_DRILL_HALL, 0));
        r.jobs.add(newJob(SYS_PICKET_CONTROL, 0));
        r.jobs.add(newJob(SYS_FORWARD_DECK, 0));
        for (int i = 1; i <= offlineBays; i++) r.jobs.add(newJob(SYS_BAY, i));
        r.jobs.add(newJob(SYS_MAGAZINE, 0));
        r.jobs.add(newJob(SYS_MISSILE_RACKS, 0));
        r.jobs.add(newJob(SYS_NUKES, 0));
        r.jobs.add(newJob(SYS_SIEGE_DRIVE, 0));
        r.sortJobs();
        r.relabelBays();
        return r;
    }

    /** The utility systems (outside battle damage), in the standard repair order. */
    public static final Sys[] UTILITIES = {SYS_MINING_RIG, SYS_FUEL_SKIMMER, SYS_SCOUT_HANGAR, SYS_FREIGHTER_BAY,
            SYS_SURVEY_SUITE, SYS_DRILL_HALL, SYS_PICKET_CONTROL, SYS_FORWARD_DECK};

    /** A terminal reboot: the jump drive and every utility system knocked fully offline. */
    public static Restoration breakForTerminal(FleetMemberAPI member) {
        Restoration r = getOrCreate(member);
        r.damage(SYS_JUMP_DRIVE, 0, 1f);
        for (Sys s : UTILITIES) r.damage(s, 0, 1f);
        return r;
    }

    private static Job newJob(Sys s, int bay) {
        if (s == SYS_BAY) return new Job(BAY_PREFIX + bay, "Fighter bay " + bay, s.needsDock, s.workDays());
        return new Job(s.id, s.name, s.needsDock, s.workDays());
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
        try {
            r.totalBays = member.getHullSpec().getFighterBays();
        } catch (Throwable ignored) {
        }
        return r;
    }

    /** The record for this fleet member, or null if every one of her systems is online. */
    public static Restoration forMember(String memberId) {
        if (memberId == null) return null;
        Restoration r = registry().get(memberId);
        return r == null || r.offlineCount() == 0 ? null : r;
    }

    /** True when the subsystem doesn't work at all on this member (strength 0). Unknown members are fully online. */
    public static boolean isOffline(String memberId, String subsystem) {
        return strength(memberId, subsystem) <= 0f;
    }

    /** How well the subsystem works on this member: 1 undamaged, 0 offline, in between when damaged but working. */
    public static float strength(String memberId, String subsystem) {
        Restoration r = forMember(memberId);
        return r == null ? 1f : r.strength(subsystem);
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
        if (s == SYS_BAY) relabelBays();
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
        if (s == SYS_BAY) relabelBays();
        sortJobs();
        return s == SYS_BAY ? SYS_BAY.name : job.name;
    }

    /**
     * Bays are interchangeable, and the game can only cut fighter bays from the end of the list. So the bay
     * labels follow the damage: the least repaired bay is always the highest number. Offline bays then
     * always form the tail of the list, and "Fighter bay 16" really is the bay whose wing is grounded.
     * Called after any bay damage, at the wormhole start, and on load.
     */
    public void relabelBays() {
        List<Job> bays = new ArrayList<>();
        for (Iterator<Job> it = jobs.iterator(); it.hasNext(); ) {
            Job j = it.next();
            if (!j.id.startsWith(BAY_PREFIX)) continue;
            it.remove();
            if (!j.done) bays.add(j);
        }
        if (bays.isEmpty()) return;
        // Most repaired first, so it gets the lowest number.
        bays.sort((a, b) -> Float.compare(b.fraction(), a.fraction()));
        int top = Math.max(totalBays, bays.size());
        for (int i = 0; i < bays.size(); i++) {
            int n = top - bays.size() + 1 + i;
            bays.get(i).id = BAY_PREFIX + n;
            bays.get(i).name = "Fighter bay " + n;
        }
        jobs.addAll(bays);
        sortJobs();
    }

    /** Relabels every record's bays (pre-v0.16 records numbered them from bay 1). */
    public static void normalizeAll() {
        for (Restoration r : registry().values()) {
            if (r != null) r.relabelBays();
        }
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
        if (MINING_RIG.equals(id)) return -50;
        if (JUMP_DRIVE.equals(id)) return -40;
        if (FUEL_SKIMMER.equals(id)) return -30;
        if (SCOUT_HANGAR.equals(id)) return -20;
        if (DAMAGE_CONTROL.equals(id)) return 0;
        if (FREIGHTER_BAY.equals(id)) return 10;
        if (SURVEY_SUITE.equals(id)) return 20;
        if (DRILL_HALL.equals(id)) return 30;
        if (PICKET_CONTROL.equals(id)) return 40;
        if (FORWARD_DECK.equals(id)) return 45;
        if (MAGAZINE.equals(id)) return 200;
        if (MISSILE_RACKS.equals(id)) return 300;
        if (NUKES.equals(id)) return 400;
        if (SIEGE_DRIVE.equals(id)) return 500;
        return 600;
    }

    void sortJobs() {
        jobs.sort((a, b) -> Integer.compare(order(a.id), order(b.id)));
    }

    /** Drops finished jobs. */
    public void prune() {
        for (Iterator<Job> it = jobs.iterator(); it.hasNext(); ) {
            if (it.next().done) it.remove();
        }
    }

    // ---- queries -------------------------------------------------------------------------

    /** Fully repaired: no unfinished repair job. A damaged system can still be working; see {@link #strength}. */
    public boolean isOnline(String subsystem) {
        for (Job j : jobs) {
            if (j.id.equals(subsystem) && !j.done) return false;
        }
        return true;
    }

    /**
     * 1 when the subsystem has no unfinished repair. A damaged one still works, at a strength equal to how
     * far along its repair is, once that is at least WormholeTechConfig.offlineBelow(); below that it is 0.
     */
    public float strength(String subsystem) {
        for (Job j : jobs) {
            if (j.id.equals(subsystem) && !j.done) {
                float f = j.fraction();
                return f >= WormholeTechConfig.offlineBelow() ? f : 0f;
            }
        }
        return 1f;
    }

    /** Works at all (strength above 0), even if damaged. */
    public boolean isWorking(String subsystem) {
        return strength(subsystem) > 0f;
    }

    /** Strength of fighter bay n (1-based). */
    public float bayStrength(int n) {
        return strength(BAY_PREFIX + n);
    }

    /** Bays that don't work at all: the game cuts this many from the end of the bay list. */
    public int offlineBays() {
        int n = 0;
        for (Job j : jobs) {
            if (j.id.startsWith(BAY_PREFIX) && !j.done && strength(j.id) <= 0f) n++;
        }
        return n;
    }

    /** Systems with an unfinished repair that don't work at all (strength 0). */
    public int offlineSystems() {
        int n = 0;
        for (Job j : jobs) if (!j.done && strength(j.id) <= 0f) n++;
        return n;
    }

    /** Bays' combined output: each damaged bay counts for its strength. totalBays when nothing is damaged. */
    public float effectiveBays(int hullBays) {
        float out = hullBays;
        for (Job j : jobs) {
            if (j.id.startsWith(BAY_PREFIX) && !j.done) out -= 1f - strength(j.id);
        }
        return Math.max(0f, out);
    }

    /** "offline" or "working at 70%", for readouts. */
    public String stateOf(Job j) {
        float s = j.done ? 1f : strength(j.id);
        return s <= 0f ? "offline" : "working at " + Math.round(s * 100f) + "%";
    }

    /** Bays with an unfinished repair, working or not. */
    public int damagedBays() {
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

    /**
     * The player's priority first, if it can be worked here. Then the standard order: docked, dock-only
     * jobs first, then field jobs; in the field, field jobs only.
     */
    public Job pickJob(boolean docked) {
        if (priority != null) {
            for (Job j : jobs) if (!j.done && matches(j, priority) && (docked || fieldWorkable(j))) return j;
        }
        if (docked) {
            for (Job j : jobs) if (!j.done && j.needsDock) return j;
        }
        for (Job j : jobs) if (!j.done && fieldWorkable(j)) return j;
        return null;
    }

    /** Whether a job belongs to a priority choice (BAY_PREFIX stands for every fighter bay). */
    public static boolean matches(Job j, String choice) {
        return choice != null && (BAY_PREFIX.equals(choice) ? j.id.startsWith(BAY_PREFIX) : j.id.equals(choice));
    }

    /** The unfinished priority choices, in the standard order: {choice, label}. Bays are one choice. */
    public List<String[]> priorityChoices() {
        List<String[]> out = new ArrayList<>();
        int bays = 0;
        boolean baysDock = false;
        for (Job j : jobs) {
            if (j.done) continue;
            if (j.id.startsWith(BAY_PREFIX)) {
                if (bays++ == 0) out.add(new String[]{BAY_PREFIX, null});
                baysDock |= j.needsDock;
                continue;
            }
            out.add(new String[]{j.id, j.name + (j.needsDock ? " [dock]" : "") + ", " + stateOf(j) + ", "
                    + Math.round(j.fraction() * 100f) + "% repaired"});
        }
        for (String[] c : out) {
            if (c[1] == null) c[1] = (bays == 1 ? "1 fighter bay" : bays + " fighter bays") + (baysDock ? " [dock]" : "");
        }
        return out;
    }

    /** "Siege Drive", "the fighter bays", or null when the standard order applies (or the choice is finished). */
    public String priorityName() {
        if (priority == null) return null;
        for (Job j : jobs) {
            if (j.done || !matches(j, priority)) continue;
            return BAY_PREFIX.equals(priority) ? "the fighter bays" : j.name;
        }
        return null;
    }

    /** True when a priority is set but it needs a dock and she isn't docked. */
    public boolean priorityWaitsForDock(boolean docked) {
        if (docked || priorityName() == null) return false;
        for (Job j : jobs) if (!j.done && matches(j, priority) && fieldWorkable(j)) return false;
        return true;
    }

    public boolean hasDockOnlyLeft() {
        for (Job j : jobs) if (!j.done && j.needsDock) return true;
        return false;
    }
}
