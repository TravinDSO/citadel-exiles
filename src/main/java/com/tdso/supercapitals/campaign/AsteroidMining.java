package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.combat.WeaponAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.loading.WeaponSpecAPI;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.WeightedRandomPicker;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * Asteroid mining: on Mining duty in an asteroid belt or field, the crews latch onto the biggest asteroid
 * within reach and cut it up. A rock yields 1.5 times the belt's ore and rare ore (more a day for a bigger
 * rock, less for a smaller one: sizeMult; never below MIN_ORE_MULT of belt work), plus materials that
 * depend on the nearest planet or moon (and how close it is) and on the star. Each day there is a small
 * chance of a find: debris, jettisoned cargo or a lost weapon that came to rest on the rock.
 *
 * A rock is mined once: when it's done it is removed from the map and the crews move to the next biggest
 * rock in reach. With none left in reach, Mining goes back to ordinary belt work.
 *
 * The rock being worked is marked with a faint pulsing glow and drifting sparks.
 */
public final class AsteroidMining {

    private AsteroidMining() {
    }

    /** How far beyond the fleet's and the rock's edges the crews will reach for a rock. */
    public static final float REACH = 500f;
    /** A rock that has drifted further than this is given up (orbits carry rocks away from a fleet holding still). */
    public static final float LOSE_REACH = 1000f;
    /** Ore and rare ore compared with ordinary belt mining. */
    public static final float YIELD_MULT = 1.5f;
    /** However small the rock, its ore and rare ore stay at least this much better than ordinary belt mining. */
    public static final float MIN_ORE_MULT = 1.25f;
    /** Days of work for a rock: 0.75 + radius / 10, kept between these. */
    public static final float MIN_DAYS = 1f;
    public static final float MAX_DAYS = 4f;
    /** A planet or moon this close to the rock (edge to rock) adds its materials, more the closer it is. */
    public static final float PLANET_REACH = 1500f;
    /** A rock this size (radius) yields the base amounts; bigger rocks yield more a day, smaller ones less. */
    public static final float REFERENCE_RADIUS = 12f;
    public static final float MIN_SIZE_MULT = 0.5f;
    public static final float MAX_SIZE_MULT = 2f;
    /** Chance each day of rock mining of finding something that came to rest on the rock. */
    public static final float FIND_CHANCE = 0.01f;

    // ---- target ---------------------------------------------------------------------------------

    /** The rock being mined, or null (also clears a target that is gone or has drifted away). */
    public static SectorEntityToken target(CampaignFleetAPI fleet, CitadelOps ops) {
        if (ops.rockTargetId == null || fleet == null || fleet.getContainingLocation() == null) return null;
        SectorEntityToken t = fleet.getContainingLocation().getEntityById(ops.rockTargetId);
        if (t == null || gap(fleet, t) > LOSE_REACH) {
            ops.rockTargetId = null;
            ops.rockProgress = 0f;
            return null;
        }
        return t;
    }

    private static float gap(CampaignFleetAPI fleet, SectorEntityToken rock) {
        return Misc.getDistance(fleet.getLocation(), rock.getLocation()) - fleet.getRadius() - rock.getRadius();
    }

    /** The biggest asteroid within reach, or null. */
    public static SectorEntityToken biggestInReach(CampaignFleetAPI fleet) {
        LocationAPI loc = fleet.getContainingLocation();
        if (loc == null || fleet.isInHyperspace()) return null;
        SectorEntityToken best = null;
        for (SectorEntityToken a : loc.getAsteroids()) {
            if (gap(fleet, a) > REACH) continue;
            if (best == null || a.getRadius() > best.getRadius()) best = a;
        }
        return best;
    }

    public static float workDays(SectorEntityToken rock) {
        return Math.max(MIN_DAYS, Math.min(MAX_DAYS, 0.75f + rock.getRadius() / 10f));
    }

    // ---- yield ----------------------------------------------------------------------------------

    /** A day's yield from this rock at full crew output: 1.5x ore and rare ore, plus local materials. */
    public static Map<String, Float> rockYield(SectorEntityToken rock) {
        Map<String, Float> out = new LinkedHashMap<>();
        out.put(Commodities.ORE, CitadelOps.MINING_BELT_ORE_PER_DAY * YIELD_MULT);
        out.put(Commodities.RARE_ORE, CitadelOps.MINING_BELT_RARE_ORE_PER_DAY * YIELD_MULT);
        PlanetAPI p = nearestPlanet(rock);
        if (p != null) {
            float near = 1f - Math.max(0f, gapTo(rock, p)) / PLANET_REACH;
            addPlanet(out, p.getTypeId(), near);
        }
        if (rock.getContainingLocation() instanceof StarSystemAPI) {
            PlanetAPI star = ((StarSystemAPI) rock.getContainingLocation()).getStar();
            if (star != null) addStar(out, star.getTypeId());
        }
        float size = sizeMult(rock);
        for (Map.Entry<String, Float> e : out.entrySet()) e.setValue(Math.round(e.getValue() * size * 10f) / 10f);
        // A small rock still beats belt work.
        out.put(Commodities.ORE, Math.max(out.get(Commodities.ORE),
                Math.round(CitadelOps.MINING_BELT_ORE_PER_DAY * MIN_ORE_MULT * 10f) / 10f));
        out.put(Commodities.RARE_ORE, Math.max(out.get(Commodities.RARE_ORE),
                Math.round(CitadelOps.MINING_BELT_RARE_ORE_PER_DAY * MIN_ORE_MULT * 10f) / 10f));
        return out;
    }

    /** Daily yield multiplier for the rock's size: radius / REFERENCE_RADIUS, kept between 0.5 and 2. */
    public static float sizeMult(SectorEntityToken rock) {
        return Math.max(MIN_SIZE_MULT, Math.min(MAX_SIZE_MULT, rock.getRadius() / REFERENCE_RADIUS));
    }

    private static float gapTo(SectorEntityToken rock, PlanetAPI p) {
        return Misc.getDistance(rock.getLocation(), p.getLocation()) - p.getRadius() - rock.getRadius();
    }

    /** The nearest planet or moon (not a star) within PLANET_REACH of the rock, or null. */
    public static PlanetAPI nearestPlanet(SectorEntityToken rock) {
        if (rock.getContainingLocation() == null) return null;
        PlanetAPI best = null;
        float bestGap = PLANET_REACH;
        for (PlanetAPI p : rock.getContainingLocation().getPlanets()) {
            if (p.isStar()) continue;
            float g = gapTo(rock, p);
            if (g <= bestGap) {
                best = p;
                bestGap = g;
            }
        }
        return best;
    }

    private static void addPlanet(Map<String, Float> out, String type, float near) {
        if (type == null || near <= 0f) return;
        String t = type.toLowerCase();
        if (t.contains("ice_giant") || t.contains("frozen") || t.contains("cryo") || t.contains("rocky_ice")) {
            out.merge(Commodities.VOLATILES, 8f * near, Float::sum);
        } else if (t.contains("gas_giant")) {
            out.merge(Commodities.VOLATILES, 5f * near, Float::sum);
        } else if (t.contains("lava") || t.contains("volcanic")) {
            out.merge(Commodities.RARE_ORE, 6f * near, Float::sum);
        } else if (t.contains("toxic") || t.contains("irradiated")) {
            out.merge(Commodities.RARE_ORE, 3f * near, Float::sum);
            out.merge(Commodities.VOLATILES, 3f * near, Float::sum);
        } else if (t.contains("terran") || t.contains("jungle") || t.contains("water") || t.contains("arid")
                || t.contains("desert") || t.contains("tundra") || t.contains("savanna")) {
            out.merge(Commodities.ORGANICS, 6f * near, Float::sum);
        } else if (t.contains("barren") || t.contains("rocky") || t.contains("metal") || t.contains("castiron")) {
            out.merge(Commodities.ORE, 30f * near, Float::sum);
            out.merge(Commodities.RARE_ORE, 2f * near, Float::sum);
        }
    }

    private static void addStar(Map<String, Float> out, String type) {
        if (type == null) return;
        String t = type.toLowerCase();
        if (t.contains("neutron") || t.contains("black_hole")) {
            out.merge(Commodities.RARE_ORE, 8f, Float::sum);
        } else if (t.contains("blue") || t.contains("white")) {
            out.merge(Commodities.RARE_ORE, 4f, Float::sum);
        } else if (t.contains("red_giant")) {
            out.merge(Commodities.ORE, 30f, Float::sum);
        } else if (t.contains("red_dwarf") || t.contains("browndwarf") || t.contains("brown_dwarf")) {
            out.merge(Commodities.VOLATILES, 4f, Float::sum);
        } else if (t.contains("nebula")) {
            out.merge(Commodities.VOLATILES, 3f, Float::sum);
        } else if (t.contains("yellow") || t.contains("orange")) {
            out.merge(Commodities.ORGANICS, 2f, Float::sum);
        }
    }

    /** "near Ilm (frozen), under a red dwarf" style note for the status line. */
    public static String sourceNote(SectorEntityToken rock) {
        StringBuilder sb = new StringBuilder();
        PlanetAPI p = nearestPlanet(rock);
        if (p != null) sb.append(" near ").append(p.getName()).append(" (").append(p.getTypeNameWithWorld()).append(")");
        if (rock.getContainingLocation() instanceof StarSystemAPI) {
            PlanetAPI star = ((StarSystemAPI) rock.getContainingLocation()).getStar();
            if (star != null) sb.append(p != null ? "," : "").append(" under a ").append(star.getTypeNameWithWorld().toLowerCase());
        }
        return sb.toString();
    }

    // ---- daily work -----------------------------------------------------------------------------

    /**
     * One day of rock mining, called from Mining duty in a belt or field once the crews can work. Delivers
     * the day's goods and returns the status line, or null when there is no rock in reach (ordinary mining).
     */
    static String work(CampaignFleetAPI fleet, CitadelOps ops, CargoAPI cargo, float crew) {
        SectorEntityToken rock = target(fleet, ops);
        if (rock == null) {
            rock = biggestInReach(fleet);
            if (rock == null) return null;
            ops.rockTargetId = rock.getId();
            ops.rockProgress = 0f;
        }
        Map<String, Float> goods = PlanetMining.scaled(rockYield(rock), crew);
        boolean full = PlanetMining.deliver(cargo, goods, ops.minedGoods());
        float days = workDays(rock);
        ops.rockProgress += crew;

        StringBuilder note = new StringBuilder();
        if (new Random().nextFloat() < FIND_CHANCE) note.append(' ').append(find(cargo));

        String rockName = String.format("the biggest asteroid in reach (yield x%.1f for its size)", sizeMult(rock));
        String status;
        String where = sourceNote(rock);
        if (ops.rockProgress >= days) {
            finish(fleet, ops, rock);
            SectorEntityToken next = biggestInReach(fleet);
            if (next != null) {
                ops.rockTargetId = next.getId();
                ops.rockProgress = 0f;
            }
            status = String.format("Asteroid mining: cut up %s%s and took %s today. %s",
                    rockName, where, PlanetMining.describe(goods),
                    next != null ? "The crews move to the next rock." : "No more big rocks in reach: back to ordinary belt mining tomorrow.");
        } else {
            status = String.format("Asteroid mining %s%s: %s a day (crew output %d%%), %d%% cut up.",
                    rockName, where, PlanetMining.describe(goods), Math.round(crew * 100f),
                    Math.round(Math.min(1f, ops.rockProgress / days) * 100f));
        }
        if (full) status += " Cargo holds are full.";
        return status + " " + ops.rocksMined + " rocks mined so far." + note;
    }

    /** The rock is used up: a puff of dust, and it is gone from the map for good. */
    private static void finish(CampaignFleetAPI fleet, CitadelOps ops, SectorEntityToken rock) {
        ops.rocksMined++;
        ops.rockTargetId = null;
        ops.rockProgress = 0f;
        LocationAPI loc = rock.getContainingLocation();
        if (loc != null) {
            if (fleet.isInCurrentLocation()) burst(loc, rock);
            loc.removeEntity(rock);
        }
        Global.getLogger(AsteroidMining.class).info("tdso: asteroid " + rock.getId() + " mined out, radius "
                + rock.getRadius());
    }

    /** The 1% find. Puts it in the hold and returns the line for the status (and posts a message). */
    private static String find(CargoAPI cargo) {
        Random r = new Random();
        WeightedRandomPicker<String> kind = new WeightedRandomPicker<>(r);
        kind.add("debris", 40f);
        kind.add("cargo", 40f);
        kind.add("weapon", 20f);
        String k = kind.pick();
        String text;
        if ("weapon".equals(k)) {
            WeaponSpecAPI w = randomWeapon(r);
            if (w != null) {
                int n = 1 + r.nextInt(2);
                cargo.addWeapons(w.getWeaponId(), n);
                text = "Wedged in the rock: " + (n == 1 ? "a " : n + " x ") + w.getWeaponName()
                        + ", lost from some old battle.";
            } else {
                k = "debris";
                text = null;
            }
        } else {
            text = null;
        }
        if ("debris".equals(k)) {
            int metals = 20 + r.nextInt(31);
            int machinery = 3 + r.nextInt(8);
            cargo.addCommodity(Commodities.METALS, metals);
            cargo.addCommodity(Commodities.HEAVY_MACHINERY, machinery);
            text = "Ship debris had come to rest on the rock: " + metals + " metals and " + machinery
                    + " heavy machinery salvaged.";
        } else if ("cargo".equals(k)) {
            WeightedRandomPicker<String> c = new WeightedRandomPicker<>(r);
            c.add(Commodities.SUPPLIES, 3f);
            c.add(Commodities.FUEL, 3f);
            c.add(Commodities.FOOD, 2f);
            c.add(Commodities.DOMESTIC_GOODS, 2f);
            c.add(Commodities.LUXURY_GOODS, 1f);
            c.add(Commodities.HAND_WEAPONS, 1f);
            c.add(Commodities.DRUGS, 0.5f);
            String id = c.pick();
            int n = 10 + r.nextInt(31);
            cargo.addCommodity(id, n);
            text = "Jettisoned cargo pods were caught on the rock: " + n + " "
                    + PlanetMining.commodityName(id).toLowerCase() + ".";
        }
        com.tdso.supercapitals.campaign.ui.CitadelLog.post("Asteroid mining find! " + text, Misc.getPositiveHighlightColor());
        Global.getLogger(AsteroidMining.class).info("tdso: asteroid mining find: " + text);
        return text;
    }

    private static WeaponSpecAPI randomWeapon(Random r) {
        WeightedRandomPicker<WeaponSpecAPI> pick = new WeightedRandomPicker<>(r);
        for (WeaponSpecAPI w : Global.getSettings().getAllWeaponSpecs()) {
            if (w.getTier() > 2 || w.getAIHints().contains(WeaponAPI.AIHints.SYSTEM)) continue;
            if (w.hasTag("restricted") || w.hasTag("no_drop") || w.hasTag("no_sell") || w.hasTag("dweller")
                    || w.hasTag("threat") || w.getWeaponId().startsWith("tdso_")) continue;
            pick.add(w, w.getTier() == 0 ? 3f : w.getTier() == 1 ? 2f : 1f);
        }
        return pick.pick();
    }

    // ---- the marker ---------------------------------------------------------------------------------

    private static final Color GLOW = new Color(255, 190, 110, 255);
    private static final Color SPARK = new Color(255, 215, 160, 255);
    private static final Color DUST = new Color(170, 160, 150, 255);
    private static float glowTimer;
    private static float sparkTimer;

    /** Every frame: a faint pulsing glow on the rock being mined, and the odd spark drifting off it. */
    public static void advance(CampaignFleetAPI fleet, CitadelOps ops, float amount) {
        if (!ops.miningActive || ops.rockTargetId == null || !CitadelOps.DUTY_MINING.equals(ops.duty())) return;
        if (!fleet.isInCurrentLocation() || Global.getSector().isPaused()) return;
        SectorEntityToken rock = fleet.getContainingLocation().getEntityById(ops.rockTargetId);
        if (rock == null) return;
        LocationAPI loc = rock.getContainingLocation();
        float rad = rock.getRadius();
        glowTimer -= amount;
        if (glowTimer <= 0f) {
            glowTimer = 0.6f;
            loc.addHitParticle(rock.getLocation(), new Vector2f(rock.getVelocity()), rad * 4f + 30f, 0.18f, 1.2f, GLOW);
        }
        sparkTimer -= amount;
        if (sparkTimer <= 0f) {
            sparkTimer = 0.2f + (float) Math.random() * 0.3f;
            float angle = (float) Math.random() * 360f;
            Vector2f dir = Misc.getUnitVectorAtDegreeAngle(angle);
            Vector2f at = new Vector2f(rock.getLocation().x + dir.x * rad, rock.getLocation().y + dir.y * rad);
            float speed = 15f + (float) Math.random() * 25f;
            Vector2f vel = new Vector2f(rock.getVelocity().x + dir.x * speed, rock.getVelocity().y + dir.y * speed);
            loc.addParticle(at, vel, 4f + (float) Math.random() * 5f, 0.5f, 0.05f, 0.7f + (float) Math.random() * 0.5f, SPARK);
        }
    }

    /** The rock breaking up: a soft flash and a cloud of dust. */
    private static void burst(LocationAPI loc, SectorEntityToken rock) {
        float rad = rock.getRadius();
        loc.addHitParticle(rock.getLocation(), new Vector2f(), rad * 6f + 40f, 0.35f, 1f, GLOW);
        for (int i = 0; i < 16; i++) {
            Vector2f dir = Misc.getUnitVectorAtDegreeAngle((float) Math.random() * 360f);
            float speed = 10f + (float) Math.random() * 40f;
            loc.addParticle(new Vector2f(rock.getLocation()), new Vector2f(dir.x * speed, dir.y * speed),
                    rad * 0.6f + (float) Math.random() * rad, 0.5f, 0.1f, 1.5f + (float) Math.random(), DUST);
        }
    }
}
