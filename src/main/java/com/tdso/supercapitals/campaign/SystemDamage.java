package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.ArmorGridAPI;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Stats;
import com.fs.starfarer.api.util.Misc;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Battle damage to the Citadel's Wormhole Tech systems.
 *
 * <p>In campaign combat, {@link #track} (every frame, from the Wormhole Tech hullmod) measures how hard each
 * player Citadel has been hit: severity = hullWeight x worst hull loss + armorWeight x worst armor loss, per
 * engagement, with earlier engagements of the same battle banked, capped at 1, and raised by up to x2 when
 * she deployed below lowCrThreshold CR. Systems fail <b>during the fight</b>: each time the severity crosses
 * the next midCombatStep above threshold, the slice of chance between the last rolled severity and the new
 * step is rolled right then, the hit goes straight into her {@link Restoration} record, and it is announced
 * on the combat UI and over the ship. When the engagement ends the last partial step is settled the same way.
 *
 * <p>Slices are conditional, so a battle's total chance per system is exactly the old after-battle chance at
 * the final severity: p(s) = min(maxChance, (s - threshold) x exposure x acquire), each slice from s_a to s_b
 * rolled at q = (p(s_b) - p(s_a)) / (1 - p(s_a)). A system (or bay) is rolled at most until it is hit once in
 * a battle, and only if it was fully repaired.
 *
 * <p>Vanilla d-mod protection carries over (settings flag useDmodSkills): the ship's
 * {@link Stats#DMOD_ACQUIRE_PROB_MOD} multiplies every chance, and {@link Stats#DMOD_AVOID_PROB_MOD} is the
 * chance a hit is shrugged off, as in FleetEncounterContext's d-mod roll.
 *
 * <p>{@link #afterBattle} rolls nothing new for a battle that was fought out (it only settles a slice the
 * combat never got to settle, e.g. when she retreated or the player ended combat from the menu), posts one
 * campaign message per Citadel summarizing the battle's failures and clears the records. Losing the ship
 * ({@link #applyLoss}) is heavier still.
 *
 * <p>All numbers come from the tdso_wormholeTech block in data/config/settings.json. Rolls are seeded from the
 * member id, the player battle seed and the step, like the game's own d-mods, so the same damage gives the
 * same result and reloading does not reroll them.
 */
public final class SystemDamage {

    private SystemDamage() {
    }

    // ---- settings (tdso_wormholeTech), cached per battle so track() never parses JSON per frame ----

    private static float hullWeight = 0.6f;
    private static float armorWeight = 0.4f;
    private static float threshold = 0.10f;
    private static float lowCrThreshold = 0.40f;
    private static float maxChance = 0.95f;
    private static float midCombatStep = 0.05f;
    private static float lossBayChance = 0.5f;
    private static float lossExposureMult = 2.5f;
    private static float lossMaxChance = 0.85f;
    private static float minWorkShare = 0.25f;
    private static float lossMinWorkShare = 0.6f;
    private static boolean useDmodSkills = true;

    private static void loadSettings() {
        hullWeight = WormholeTechConfig.get("hullWeight", 0.6f);
        armorWeight = WormholeTechConfig.get("armorWeight", 0.4f);
        threshold = clamp(WormholeTechConfig.get("threshold", 0.10f), 0f, 0.99f);
        lowCrThreshold = WormholeTechConfig.get("lowCrThreshold", 0.40f);
        // Below 1 so a slice's conditional chance never divides by zero.
        maxChance = clamp(WormholeTechConfig.get("maxChance", 0.95f), 0f, 0.999f);
        // A floor on the step keeps a bad setting from rolling every frame.
        midCombatStep = Math.max(0.01f, WormholeTechConfig.get("midCombatStep", 0.05f));
        lossBayChance = clamp(WormholeTechConfig.get("lossBayChance", 0.5f), 0f, 1f);
        lossExposureMult = Math.max(0f, WormholeTechConfig.get("lossExposureMult", 2.5f));
        lossMaxChance = clamp(WormholeTechConfig.get("lossMaxChance", 0.85f), 0f, 1f);
        minWorkShare = clamp(WormholeTechConfig.get("minWorkShare", 0.25f), 0f, 1f);
        lossMinWorkShare = clamp(WormholeTechConfig.get("lossMinWorkShare", 0.6f), 0f, 1f);
        useDmodSkills = WormholeTechConfig.flag("useDmodSkills", true);
    }

    // ---- combat tracking (not saved: a battle always finishes before the game can save) ----

    /** What one battle has done to one Citadel so far. Also used, fresh, by applyBattle. */
    private static final class Tally {
        /** Bit i set: SYSTEMS[i] was hit, or shrugged a hit off, this battle and is not rolled again. */
        int resolved;
        /** Bays that shrugged a hit off this battle: still fully repaired, but not rolled again. */
        int baysAvoided;
        final List<String> offline = new ArrayList<>();
        final List<String> damaged = new ArrayList<>();
        int baysOffline;
        int baysDamaged;

        boolean any() {
            return !offline.isEmpty() || !damaged.isEmpty() || baysOffline > 0 || baysDamaged > 0;
        }
    }

    private static final class Record {
        String memberId;
        FleetMemberAPI member;
        String shipId;
        float startHull;
        float minHull;
        float startArmor;
        float minArmor;
        float maxArmor;
        float cr = 1f;
        float armorTimer;
        /** Severity of earlier engagements in the same battle. */
        float banked;
        int engagement;
        /** Chance has been rolled up to this severity. */
        float rolledTo;
        /** The next step boundary that triggers a roll. */
        float nextStep;
        /** This engagement's last partial step has been rolled (combat over). */
        boolean settled;
        /** Allocated on the first slice that rolls. */
        Tally tally;

        float current() {
            float hull = startHull <= 0f ? 0f : Math.max(0f, startHull - minHull);
            float armor = maxArmor <= 0f ? 0f : Math.max(0f, startArmor - minArmor) / maxArmor;
            return hullWeight * hull + armorWeight * armor;
        }

        /** Live battle severity: engagements add up (capped at 1), then the low-CR multiplier. */
        float severity() {
            float s = Math.min(1f, banked + current());
            if (cr < lowCrThreshold && lowCrThreshold > 0f) {
                s *= 1f + (lowCrThreshold - Math.max(0f, cr)) / lowCrThreshold;
            }
            return Math.min(1f, s);
        }

        Tally tally() {
            if (tally == null) tally = new Tally();
            return tally;
        }
    }

    private static final Map<String, Record> RECORDS = new HashMap<>();

    public static void clear() {
        RECORDS.clear();
    }

    /** Called every frame from the Wormhole Tech hullmod for each Citadel in combat. */
    public static void track(ShipAPI ship, float amount) {
        CombatEngineAPI engine = Global.getCombatEngine();
        if (engine == null || !engine.isInCampaign() || engine.isSimulation()) return;
        if (ship == null || ship.getOwner() != 0 || ship.isHulk()) return;
        String memberId = ship.getFleetMemberId();
        if (memberId == null) return;

        Record r = RECORDS.get(memberId);
        if (r == null) {
            // First sight of her this battle: settings are read here, once, not per frame.
            loadSettings();
            r = new Record();
            r.memberId = memberId;
            r.rolledTo = threshold;
            r.nextStep = threshold + midCombatStep;
            RECORDS.put(memberId, r);
        }
        float hull = ship.getHitpoints() / Math.max(1f, ship.getMaxHitpoints());
        if (!ship.getId().equals(r.shipId)) {
            // A new engagement (pursuit, second wave): bank the last one and start over.
            if (r.shipId != null) {
                r.banked += r.current();
                r.engagement++;
            }
            r.shipId = ship.getId();
            r.settled = false;
            r.startHull = hull;
            r.minHull = hull;
            r.cr = ship.getCurrentCR();
            ArmorGridAPI grid = ship.getArmorGrid();
            float[][] cells = grid.getGrid();
            r.maxArmor = grid.getMaxArmorInCell() * cells.length * (cells.length == 0 ? 0 : cells[0].length);
            r.startArmor = armorTotal(grid);
            r.minArmor = r.startArmor;
            r.armorTimer = 0f;
        }
        r.minHull = Math.min(r.minHull, hull);
        r.armorTimer -= amount;
        if (r.armorTimer <= 0f) {
            r.armorTimer = 0.5f;
            r.minArmor = Math.min(r.minArmor, armorTotal(ship.getArmorGrid()));
        }

        if (r.settled) return;
        float s = r.severity();
        if (s >= r.nextStep) {
            // Crossed one or more steps since the last roll: roll up to the highest step crossed, in one slice.
            int k = (int) Math.floor((s - threshold) / midCombatStep + 1e-4f);
            float sb = threshold + k * midCombatStep;
            if (sb > r.rolledTo) rollInCombat(engine, ship, r, sb, s, k + 1L);
            r.rolledTo = Math.max(r.rolledTo, sb);
            r.nextStep = r.rolledTo + midCombatStep;
        } else if (s > r.rolledTo && engine.isCombatOver()) {
            // The fight is over between steps: settle the last partial step so the battle's total chance is
            // exactly p(final severity).
            rollInCombat(engine, ship, r, s, s, 1_000_000L + r.engagement);
            r.rolledTo = s;
            r.nextStep = nextStepAbove(s);
            r.settled = true;
        }
    }

    private static float nextStepAbove(float s) {
        int k = (int) Math.floor((s - threshold) / midCombatStep + 1e-4f);
        return threshold + (k + 1) * midCombatStep;
    }

    private static float armorTotal(ArmorGridAPI grid) {
        float total = 0f;
        for (float[] col : grid.getGrid()) {
            for (float v : col) total += v;
        }
        return total;
    }

    /** Rolls one mid-combat slice for a Citadel, applies the hits to her record and announces them. */
    private static void rollInCombat(CombatEngineAPI engine, ShipAPI ship, Record rec, float sb, float liveSeverity,
                                     long salt) {
        FleetMemberAPI m = rec.member;
        if (m == null) {
            m = ship.getFleetMember();
            if (m == null) m = findMember(Global.getSector().getPlayerFleet(), rec.memberId);
            if (m == null) return;
            rec.member = m;
        }
        Tally t = rec.tally();
        int offBefore = t.offline.size();
        int dmgBefore = t.damaged.size();
        int baysOffBefore = t.baysOffline;
        int baysDmgBefore = t.baysDamaged;

        rollSlice(m, ship.getMutableStats(), rec.rolledTo, sb, liveSeverity, random(rec.memberId, salt), t);

        // line stacks the floating texts of one slice so they don't overlap.
        int line = announce(engine, ship, t.offline, offBefore, true, 0);
        line = announce(engine, ship, t.damaged, dmgBefore, false, line);
        line = announceBays(engine, ship, t.baysOffline - baysOffBefore, true, line);
        announceBays(engine, ship, t.baysDamaged - baysDmgBefore, false, line);
    }

    // ---- the slice roll, shared by combat, after-battle settling and applyBattle ----------

    /** The unconditional chance a battle of this severity hits something of this exposure. */
    private static float chance(float severity, float exposure, float acquire) {
        if (severity <= threshold) return 0f;
        return Math.min(maxChance, (severity - threshold) * exposure * acquire);
    }

    /** Chance of a hit in the slice sa..sb, given no hit so far this battle. */
    private static float sliceChance(float sa, float sb, float exposure, float acquire) {
        float pa = chance(sa, exposure, acquire);
        float pb = chance(sb, exposure, acquire);
        if (pb <= pa || pa >= 1f) return 0f;
        return (pb - pa) / (1f - pa);
    }

    /**
     * Rolls the chance between severities sa and sb for every fully repaired system and bay not yet resolved
     * this battle, applies the hits to the record and adds them to the tally. shareSeverity sets how much
     * repair work each hit adds.
     */
    private static void rollSlice(FleetMemberAPI m, MutableShipStatsAPI stats, float sa, float sb,
                                  float shareSeverity, Random random, Tally t) {
        if (sb <= threshold || sb <= sa) return;
        float acquire = acquireMult(stats);
        float avoid = avoidChance(stats);
        Restoration r = Restoration.getOrCreate(m);
        int totalBays = m.getHullSpec().getFighterBays();

        for (int i = 0; i < Restoration.SYSTEMS.length; i++) {
            Restoration.Sys s = Restoration.SYSTEMS[i];
            if ((t.resolved & (1 << i)) != 0 || !r.isOnline(s.id)) continue;
            if (random.nextFloat() >= sliceChance(sa, sb, s.exposure(), acquire)) continue;
            t.resolved |= 1 << i;
            // Shrugged off, like a vanilla d-mod avoided: resolved for this battle, so the total stays p x (1 - avoid).
            if (avoid > 0f && random.nextFloat() < avoid) continue;
            String name = r.damage(s, 0, workShare(shareSeverity, random));
            (r.isWorking(s.id) ? t.damaged : t.offline).add(name);
        }

        float bayQ = sliceChance(sa, sb, Restoration.SYS_BAY.exposure(), acquire);
        if (bayQ <= 0f) return;
        int eligible = totalBays - r.damagedBays() - t.baysAvoided;
        for (int i = 0; i < eligible; i++) {
            if (random.nextFloat() >= bayQ) continue;
            if (avoid > 0f && random.nextFloat() < avoid) {
                t.baysAvoided++;
                continue;
            }
            int bay = r.onlineBay(totalBays);
            if (bay < 0) break;
            float share = workShare(shareSeverity, random);
            r.damage(Restoration.SYS_BAY, bay, share);
            // The bay was fully repaired, so it is now 1 - share along; relabelling hides which number it got.
            if (1f - share >= WormholeTechConfig.offlineBelow()) t.baysDamaged++;
            else t.baysOffline++;
        }
    }

    // ---- vanilla d-mod skills -------------------------------------------------------------

    /** Vanilla's DMOD_ACQUIRE_PROB_MOD (1 = no change): multiplies every failure chance. */
    private static float acquireMult(MutableShipStatsAPI stats) {
        if (!useDmodSkills || stats == null) return 1f;
        try {
            // Vanilla compares a roll against it, so anything above 1 means nothing more than 1 there.
            return clamp(stats.getDynamic().getMod(Stats.DMOD_ACQUIRE_PROB_MOD).computeEffective(1f), 0f, 1f);
        } catch (Throwable t) {
            return 1f;
        }
    }

    /** Vanilla's DMOD_AVOID_PROB_MOD (0 = no change): the chance a hit is ignored. */
    private static float avoidChance(MutableShipStatsAPI stats) {
        if (!useDmodSkills || stats == null) return 0f;
        try {
            return clamp(stats.getDynamic().getMod(Stats.DMOD_AVOID_PROB_MOD).computeEffective(0f), 0f, 1f);
        } catch (Throwable t) {
            return 0f;
        }
    }

    private static MutableShipStatsAPI memberStats(FleetMemberAPI m) {
        try {
            return m.getStats();
        } catch (Throwable t) {
            return null;
        }
    }

    // ---- after the battle ---------------------------------------------------------------

    /** Called once after each battle the player was in, after the loss check. */
    public static void afterBattle(CampaignFleetAPI fleet) {
        if (fleet == null || RECORDS.isEmpty()) return;
        loadSettings();
        for (Iterator<Map.Entry<String, Record>> it = RECORDS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Record> e = it.next();
            it.remove();
            FleetMemberAPI m = findMember(fleet, e.getKey());
            if (m == null || !CitadelOps.isCitadel(m)) continue; // lost: applyLoss handled her
            Record rec = e.getValue();
            float s = rec.severity();
            if (s > rec.rolledTo) {
                // Combat ended before track() could settle the last partial step (she retreated, or the
                // player ended the fight from the menu). Settle it now so the battle's total chance is right.
                rollSlice(m, memberStats(m), rec.rolledTo, s, s, random(e.getKey(), 2_000_000L), rec.tally());
            }
            if (rec.tally != null) report(m, rec.tally, false);
        }
    }

    /**
     * Rolls battle damage for one Citadel as one slice from threshold to severity, with her own d-mod
     * skills, and posts the campaign message. For an estimate when there was no combat to watch
     * (autoresolve). Returns the names of the systems hit (bays not included).
     */
    public static List<String> applyBattle(FleetMemberAPI m, float severity, Random random) {
        loadSettings();
        Tally t = new Tally();
        rollSlice(m, memberStats(m), threshold, Math.min(1f, severity), severity, random, t);
        report(m, t, false);
        List<String> hit = new ArrayList<>(t.offline);
        hit.addAll(t.damaged);
        return hit;
    }

    /** Losing the ship: heavy damage, and always at least one system besides the bays. */
    public static void applyLoss(FleetMemberAPI m) {
        loadSettings();
        Random random = random(m.getId(), 0L);
        Restoration r = Restoration.getOrCreate(m);
        int totalBays = m.getHullSpec().getFighterBays();
        MutableShipStatsAPI stats = memberStats(m);
        float acquire = acquireMult(stats);
        float avoid = avoidChance(stats);
        Tally t = new Tally();
        List<Restoration.Sys> spared = new ArrayList<>();

        for (Restoration.Sys s : Restoration.SYSTEMS) {
            if (!r.isOnline(s.id)) continue;
            boolean hit = random.nextFloat() < Math.min(lossMaxChance, s.exposure() * lossExposureMult * acquire);
            if (hit && avoid > 0f && random.nextFloat() < avoid) hit = false;
            if (hit) {
                String name = r.damage(s, 0, lossShare(random));
                (r.isWorking(s.id) ? t.damaged : t.offline).add(name);
            } else {
                spared.add(s);
            }
        }
        if (t.offline.isEmpty() && t.damaged.isEmpty() && !spared.isEmpty()) {
            // The guarantee ignores skills: losing the ship always costs something. Weighted by exposure, so
            // the guaranteed hit is still likelier on an exposed system.
            float total = 0f;
            for (Restoration.Sys s : spared) total += s.exposure();
            float pick = random.nextFloat() * total;
            Restoration.Sys chosen = spared.get(spared.size() - 1);
            for (Restoration.Sys s : spared) {
                pick -= s.exposure();
                if (pick <= 0f) {
                    chosen = s;
                    break;
                }
            }
            String name = r.damage(chosen, 0, lossShare(random));
            (r.isWorking(chosen.id) ? t.damaged : t.offline).add(name);
        }
        int online = totalBays - r.damagedBays();
        float bayChance = Math.min(1f, lossBayChance * acquire);
        for (int i = 0; i < online; i++) {
            if (random.nextFloat() >= bayChance) continue;
            if (avoid > 0f && random.nextFloat() < avoid) continue;
            int bay = r.onlineBay(totalBays);
            if (bay < 0) break;
            float share = lossShare(random);
            r.damage(Restoration.SYS_BAY, bay, share);
            if (1f - share >= WormholeTechConfig.offlineBelow()) t.baysDamaged++;
            else t.baysOffline++;
        }
        r.status = "Wrecked: repairs resume once she is back in the fleet.";
        report(m, t, true);
    }

    /** Share of a full repair one battle hit adds: minWorkShare for a graze, up to all of it. */
    private static float workShare(float severity, Random random) {
        return Math.max(minWorkShare, Math.min(1f, minWorkShare + severity * (0.5f + 0.5f * random.nextFloat())));
    }

    /** Losing the ship: lossMinWorkShare up to a full repair. */
    private static float lossShare(Random random) {
        return Math.min(1f, lossMinWorkShare + (1f - lossMinWorkShare) * random.nextFloat());
    }

    /**
     * Seeded like vanilla's d-mod roll (member id hash and the player battle seed). salt 0 is that exact
     * seed; mid-combat slices salt it with their step so each step has its own, repeatable, draws.
     */
    private static Random random(String memberId, long salt) {
        long seed;
        try {
            seed = 1000000L * memberId.hashCode() + Global.getSector().getPlayerBattleSeed();
        } catch (Throwable t) {
            seed = System.nanoTime();
        }
        if (salt != 0L) seed += salt * 0x9E3779B97F4A7C15L;
        return Misc.getRandom(new Random(seed).nextLong(), 5);
    }

    // ---- messages -------------------------------------------------------------------------

    /** Announces names[from..]; returns the next free floating-text line. */
    private static int announce(CombatEngineAPI engine, ShipAPI ship, List<String> names, int from, boolean offline,
                                int line) {
        for (int i = from; i < names.size(); i++) {
            String name = names.get(i);
            floatText(engine, ship, name.toUpperCase(Locale.ROOT) + (offline ? " OFFLINE" : " DAMAGED"), offline, line++);
            combatMessage(engine, ship, name + (offline ? " knocked offline" : " damaged, still working"), offline);
        }
        return line;
    }

    /** Bays are announced as one count per slice. Returns the next free floating-text line. */
    private static int announceBays(CombatEngineAPI engine, ShipAPI ship, int n, boolean offline, int line) {
        if (n <= 0) return line;
        String what = n == 1 ? "FIGHTER BAY" : n + " FIGHTER BAYS";
        floatText(engine, ship, what + (offline ? " OFFLINE" : " DAMAGED"), offline, line);
        String text = (n == 1 ? "1 fighter bay" : n + " fighter bays")
                + (offline ? " knocked offline" : " damaged, still working");
        combatMessage(engine, ship, text, offline);
        return line + 1;
    }

    /** Floating text over the ship, red when offline; line stacks several failures from one slice. */
    private static void floatText(CombatEngineAPI engine, ShipAPI ship, String text, boolean offline, int line) {
        try {
            Vector2f loc = new Vector2f(ship.getLocation().x, ship.getLocation().y - 60f * line);
            engine.addFloatingText(loc, text, 40f, offline ? Misc.getNegativeHighlightColor() : Misc.getHighlightColor(),
                    ship, 1f, 0.5f);
        } catch (Throwable ignored) {
        }
    }

    private static void combatMessage(CombatEngineAPI engine, ShipAPI ship, String text, boolean offline) {
        try {
            Color c = offline ? Misc.getNegativeHighlightColor() : Misc.getHighlightColor();
            engine.getCombatUI().addMessage(1, ship, Misc.getTextColor(), ": Wormhole Tech ", c, text);
        } catch (Throwable ignored) {
        }
    }

    private static void report(FleetMemberAPI m, Tally t, boolean lost) {
        if (!t.any()) return;
        List<String> off = new ArrayList<>(t.offline);
        if (t.baysOffline > 0) off.add(t.baysOffline == 1 ? "1 fighter bay" : t.baysOffline + " fighter bays");
        List<String> dmg = new ArrayList<>(t.damaged);
        if (t.baysDamaged > 0) dmg.add(t.baysDamaged == 1 ? "1 fighter bay" : t.baysDamaged + " fighter bays");

        StringBuilder text = new StringBuilder(lost ? "Wormhole Tech lost with the " : "Battle damage on the ")
                .append(m.getShipName()).append(": ");
        if (!off.isEmpty()) text.append(join(off)).append(" knocked offline");
        if (!dmg.isEmpty()) {
            if (!off.isEmpty()) text.append("; ");
            text.append(join(dmg)).append(" damaged but working");
        }
        text.append(". See Citadel Restoration (Intel, Fleet log).");
        try {
            com.tdso.supercapitals.campaign.ui.CitadelLog.post(text.toString(), Misc.getNegativeHighlightColor());
        } catch (Throwable ignored) {
        }
        RestorationIntel.ensure();
        Global.getLogger(SystemDamage.class).info("tdso: " + text);
    }

    private static String join(List<String> parts) {
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) list.append(i == parts.size() - 1 ? " and " : ", ");
            list.append(parts.get(i));
        }
        return list.toString();
    }

    private static FleetMemberAPI findMember(CampaignFleetAPI fleet, String id) {
        if (fleet == null || id == null) return null;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (id.equals(m.getId())) return m;
        }
        return null;
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : Math.min(hi, v);
    }
}
