package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.ArmorGridAPI;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.util.Misc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Battle damage to the Citadel's Wormhole Tech systems.
 *
 * In combat, {@link #track} records how hard each player Citadel was hit: the most hull and armor she
 * lost from the start of each engagement. After the battle, {@link #afterBattle} turns that into a
 * severity and rolls each online system against it, scaled by the system's exposure: fighter bays are
 * open to space and fail first, the Siege Drive deep in the hull rarely. Deploying below
 * LOW_CR_THRESHOLD combat readiness makes it worse. Losing the ship ({@link #applyLoss}) is heavier still.
 *
 * Rolls are seeded from the battle, like the game's own d-mods, so reloading does not reroll them.
 */
public final class SystemDamage {

    /** Severity: weight of the worst hull loss and the worst armor loss (fractions of max). */
    public static final float HULL_WEIGHT = 0.6f;
    public static final float ARMOR_WEIGHT = 0.4f;
    /** No system breaks below this severity: light fights are free. */
    public static final float THRESHOLD = 0.10f;
    /** Below this CR at deployment, severity rises, up to double at 0 CR. */
    public static final float LOW_CR_THRESHOLD = 0.40f;
    public static final float MAX_CHANCE = 0.95f;

    /** Losing the ship: each bay's chance, the multiplier on other systems' exposure, and their cap. */
    public static final float LOSS_BAY_CHANCE = 0.5f;
    public static final float LOSS_EXPOSURE_MULT = 2.5f;
    public static final float LOSS_MAX_CHANCE = 0.85f;

    private SystemDamage() {
    }

    // ---- combat tracking (not saved: a battle always finishes before the game can save) ----

    private static final class Record {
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

        float current() {
            float hull = startHull <= 0f ? 0f : Math.max(0f, startHull - minHull);
            float armor = maxArmor <= 0f ? 0f : Math.max(0f, startArmor - minArmor) / maxArmor;
            return HULL_WEIGHT * hull + ARMOR_WEIGHT * armor;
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
            r = new Record();
            RECORDS.put(memberId, r);
        }
        float hull = ship.getHitpoints() / Math.max(1f, ship.getMaxHitpoints());
        if (!ship.getId().equals(r.shipId)) {
            // A new engagement (pursuit, second wave): bank the last one and start over.
            if (r.shipId != null) r.banked += r.current();
            r.shipId = ship.getId();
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
    }

    private static float armorTotal(ArmorGridAPI grid) {
        float total = 0f;
        for (float[] col : grid.getGrid()) {
            for (float v : col) total += v;
        }
        return total;
    }

    // ---- after the battle ---------------------------------------------------------------

    /** Called once after each battle the player was in, after the loss check. */
    public static void afterBattle(CampaignFleetAPI fleet) {
        if (fleet == null || RECORDS.isEmpty()) return;
        for (Iterator<Map.Entry<String, Record>> it = RECORDS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Record> e = it.next();
            it.remove();
            FleetMemberAPI m = findMember(fleet, e.getKey());
            if (m == null || !CitadelOps.isCitadel(m)) continue; // lost: applyLoss handled her
            Record rec = e.getValue();
            float severity = Math.min(1f, rec.banked + rec.current());
            if (rec.cr < LOW_CR_THRESHOLD) {
                severity *= 1f + (LOW_CR_THRESHOLD - Math.max(0f, rec.cr)) / LOW_CR_THRESHOLD;
            }
            applyBattle(m, Math.min(1f, severity), random(m));
        }
    }

    /** Rolls battle damage for one Citadel. Returns the names of what was knocked out. */
    public static List<String> applyBattle(FleetMemberAPI m, float severity, Random random) {
        List<String> hit = new ArrayList<>();
        if (severity < THRESHOLD) return hit;
        float over = severity - THRESHOLD;
        Restoration r = Restoration.getOrCreate(m);
        int totalBays = m.getHullSpec().getFighterBays();

        for (Restoration.Sys s : Restoration.SYSTEMS) {
            if (!r.isOnline(s.id)) continue;
            if (random.nextFloat() < Math.min(MAX_CHANCE, over * s.exposure)) {
                hit.add(r.damage(s, 0, workShare(severity, random)));
            }
        }
        int bays = 0;
        int online = totalBays - r.offlineBays();
        float bayChance = Math.min(MAX_CHANCE, over * Restoration.SYS_BAY.exposure);
        for (int i = 0; i < online; i++) {
            if (random.nextFloat() >= bayChance) continue;
            int bay = r.onlineBay(totalBays);
            if (bay < 0) break;
            r.damage(Restoration.SYS_BAY, bay, workShare(severity, random));
            bays++;
        }
        report(m, hit, bays, false);
        return hit;
    }

    /** Losing the ship: heavy damage, and always at least one system besides the bays. */
    public static void applyLoss(FleetMemberAPI m) {
        Random random = random(m);
        Restoration r = Restoration.getOrCreate(m);
        int totalBays = m.getHullSpec().getFighterBays();
        List<String> hit = new ArrayList<>();
        List<Restoration.Sys> spared = new ArrayList<>();

        for (Restoration.Sys s : Restoration.SYSTEMS) {
            if (!r.isOnline(s.id)) continue;
            if (random.nextFloat() < Math.min(LOSS_MAX_CHANCE, s.exposure * LOSS_EXPOSURE_MULT)) {
                hit.add(r.damage(s, 0, lossShare(random)));
            } else {
                spared.add(s);
            }
        }
        if (hit.isEmpty() && !spared.isEmpty()) {
            // Weighted by exposure: the guaranteed hit is still likelier on an exposed system.
            float total = 0f;
            for (Restoration.Sys s : spared) total += s.exposure;
            float pick = random.nextFloat() * total;
            Restoration.Sys chosen = spared.get(spared.size() - 1);
            for (Restoration.Sys s : spared) {
                pick -= s.exposure;
                if (pick <= 0f) {
                    chosen = s;
                    break;
                }
            }
            hit.add(r.damage(chosen, 0, lossShare(random)));
        }
        int bays = 0;
        int online = totalBays - r.offlineBays();
        for (int i = 0; i < online; i++) {
            if (random.nextFloat() >= LOSS_BAY_CHANCE) continue;
            int bay = r.onlineBay(totalBays);
            if (bay < 0) break;
            r.damage(Restoration.SYS_BAY, bay, lossShare(random));
            bays++;
        }
        r.status = "Wrecked: repairs resume once she is back in the fleet.";
        report(m, hit, bays, true);
    }

    /** Share of a full repair one battle hit adds: 25% for a graze, up to all of it. */
    private static float workShare(float severity, Random random) {
        return Math.max(0.25f, Math.min(1f, 0.25f + severity * (0.5f + 0.5f * random.nextFloat())));
    }

    private static float lossShare(Random random) {
        return 0.6f + 0.4f * random.nextFloat();
    }

    private static Random random(FleetMemberAPI m) {
        long seed;
        try {
            seed = 1000000L * m.getId().hashCode() + Global.getSector().getPlayerBattleSeed();
        } catch (Throwable t) {
            seed = System.nanoTime();
        }
        return Misc.getRandom(new Random(seed).nextLong(), 5);
    }

    private static void report(FleetMemberAPI m, List<String> hit, int bays, boolean lost) {
        if (hit.isEmpty() && bays == 0) return;
        List<String> parts = new ArrayList<>(hit);
        if (bays > 0) parts.add(bays == 1 ? "1 fighter bay" : bays + " fighter bays");
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) list.append(i == parts.size() - 1 ? " and " : ", ");
            list.append(parts.get(i));
        }
        String text = (lost ? "Wormhole Tech lost with the " : "Battle damage on the ") + m.getShipName() + ": "
                + list + " knocked offline. See Citadel Restoration (Intel, Fleet log).";
        try {
            Global.getSector().getCampaignUI().addMessage(text, Misc.getNegativeHighlightColor());
        } catch (Throwable ignored) {
        }
        RestorationIntel.ensure();
        Global.getLogger(SystemDamage.class).info("tdso: " + text);
    }

    private static FleetMemberAPI findMember(CampaignFleetAPI fleet, String id) {
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (id.equals(m.getId())) return m;
        }
        return null;
    }
}
