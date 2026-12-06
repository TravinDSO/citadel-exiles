package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.MarketConditionAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Conditions;
import com.fs.starfarer.api.util.Misc;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * On Restoration duty, holding position beside a planet nobody has settled or claimed, the crews also
 * work the planet: enough supplies to cover the fleet's upkeep (nothing more, and not repairs), and raw
 * materials from whatever resources the planet has. Crews working planetside have accidents, more often
 * and worse the more hostile the planet is.
 */
public final class PlanetMining {

    private PlanetMining() {
    }

    /** Daily accident chance on a planet with no hazard conditions. */
    public static final float ACCIDENT_BASE_CHANCE = 0.01f;
    /** Added to the daily chance per 100% of hazard from the planet's conditions. */
    public static final float ACCIDENT_CHANCE_PER_HAZARD = 0.05f;
    public static final float ACCIDENT_MAX_CHANCE = 0.30f;
    /** Deaths per accident on a planet with no hazard conditions; scaled by (1 + hazard). */
    public static final int ACCIDENT_DEATHS_MIN = 10;
    public static final int ACCIDENT_DEATHS_MAX = 30;

    private static final Random RNG = new Random();

    /** Planet range: same as survey prep, the planet's radius plus this. */
    public static final float RANGE = CitadelOps.SURVEY_RANGE;

    /** Per-day raw material yield by resource condition (each tier step adds the same amount). */
    private static final Object[][] TABLE = {
            {Commodities.ORE, 1.0f, new String[]{Conditions.ORE_SPARSE, Conditions.ORE_MODERATE,
                    Conditions.ORE_ABUNDANT, Conditions.ORE_RICH, Conditions.ORE_ULTRARICH}},
            {Commodities.RARE_ORE, 0.4f, new String[]{Conditions.RARE_ORE_SPARSE, Conditions.RARE_ORE_MODERATE,
                    Conditions.RARE_ORE_ABUNDANT, Conditions.RARE_ORE_RICH, Conditions.RARE_ORE_ULTRARICH}},
            {Commodities.VOLATILES, 0.5f, new String[]{Conditions.VOLATILES_TRACE, Conditions.VOLATILES_DIFFUSE,
                    Conditions.VOLATILES_ABUNDANT, Conditions.VOLATILES_PLENTIFUL}},
            {Commodities.ORGANICS, 0.5f, new String[]{Conditions.ORGANICS_TRACE, Conditions.ORGANICS_COMMON,
                    Conditions.ORGANICS_ABUNDANT, Conditions.ORGANICS_PLENTIFUL}},
            {Commodities.FOOD, 0.5f, new String[]{Conditions.FARMLAND_POOR, Conditions.FARMLAND_ADEQUATE,
                    Conditions.FARMLAND_RICH, Conditions.FARMLAND_BOUNTIFUL}},
    };

    /** A planet beside the fleet with no colony and no owner, or null. */
    public static PlanetAPI planetHere(CampaignFleetAPI fleet) {
        if (fleet.isInHyperspace() || fleet.getContainingLocation() == null) return null;
        for (PlanetAPI p : fleet.getContainingLocation().getPlanets()) {
            if (p.isStar()) continue;
            MarketAPI m = p.getMarket();
            if (m == null || !m.isPlanetConditionMarketOnly()) continue;
            if (Misc.getDistance(fleet, p) <= p.getRadius() + RANGE) return p;
        }
        return null;
    }

    /** Terran and rocky worlds (terran, barren and rocky planet types): solid ground Mining duty can work. */
    public static boolean minable(PlanetAPI p) {
        if (p == null || p.isStar() || p.isGasGiant() || p.getTypeId() == null) return false;
        String t = p.getTypeId().toLowerCase();
        return t.startsWith("terran") || t.startsWith("rocky") || t.startsWith("barren");
    }

    /** An unclaimed terran or rocky planet beside the fleet, for Mining duty, or null. */
    public static PlanetAPI miningPlanetHere(CampaignFleetAPI fleet) {
        if (fleet.isInHyperspace() || fleet.getContainingLocation() == null) return null;
        for (PlanetAPI p : fleet.getContainingLocation().getPlanets()) {
            if (!minable(p)) continue;
            MarketAPI m = p.getMarket();
            if (m == null || !m.isPlanetConditionMarketOnly()) continue;
            if (Misc.getDistance(fleet, p) <= p.getRadius() + RANGE) return p;
        }
        return null;
    }

    /** A day of Mining duty: ore from belts; from a planet, base ore plus whatever resources it has. */
    public static Map<String, Float> miningYield(PlanetAPI planet) {
        Map<String, Float> out = new LinkedHashMap<>();
        if (planet == null) {
            out.put(Commodities.ORE, CitadelOps.MINING_BELT_ORE_PER_DAY);
            out.put(Commodities.RARE_ORE, CitadelOps.MINING_BELT_RARE_ORE_PER_DAY);
            return out;
        }
        out.put(Commodities.ORE, CitadelOps.MINING_PLANET_ORE_PER_DAY);
        if (planet.getMarket() == null) return out;
        // Each resource tier is worth the same credits, whatever the commodity.
        for (MarketConditionAPI c : planet.getMarket().getConditions()) {
            for (Object[] row : TABLE) {
                String[] tiers = (String[]) row[2];
                for (int i = 0; i < tiers.length; i++) {
                    if (!tiers[i].equals(c.getId())) continue;
                    String id = (String) row[0];
                    float price = Math.max(1f, Global.getSettings().getCommoditySpec(id).getBasePrice());
                    float units = Math.round((i + 1) * CitadelOps.MINING_PLANET_CREDITS_PER_TIER / price * 10f) / 10f;
                    out.merge(id, units, Float::sum);
                }
            }
        }
        return out;
    }

    /** The same goods times the crew factor, to one decimal. */
    public static Map<String, Float> scaled(Map<String, Float> goods, float factor) {
        Map<String, Float> out = new LinkedHashMap<>();
        for (Map.Entry<String, Float> e : goods.entrySet()) {
            out.put(e.getKey(), Math.round(e.getValue() * factor * 10f) / 10f);
        }
        return out;
    }

    /** Puts the goods in the hold as space allows and tallies them. True if the hold ran out of room. */
    static boolean deliver(CargoAPI cargo, Map<String, Float> goods, Map<String, Float> tally) {
        boolean full = false;
        for (Map.Entry<String, Float> e : goods.entrySet()) {
            float amount = Math.min(e.getValue(), Math.max(0f, cargo.getSpaceLeft()));
            if (amount < e.getValue()) full = true;
            if (amount <= 0f) continue;
            cargo.addCommodity(e.getKey(), amount);
            tally.merge(e.getKey(), amount, Float::sum);
        }
        return full;
    }

    /** Raw materials a day of work yields here, by commodity id. Empty if the planet has none. */
    public static Map<String, Float> materials(PlanetAPI p) {
        Map<String, Float> out = new LinkedHashMap<>();
        if (p == null || p.getMarket() == null) return out;
        for (MarketConditionAPI c : p.getMarket().getConditions()) {
            for (Object[] row : TABLE) {
                String[] tiers = (String[]) row[2];
                for (int i = 0; i < tiers.length; i++) {
                    if (tiers[i].equals(c.getId())) {
                        out.merge((String) row[0], (Float) row[1] * (i + 1), Float::sum);
                    }
                }
            }
        }
        return out;
    }

    public static String commodityName(String id) {
        try {
            return Global.getSettings().getCommoditySpec(id).getName();
        } catch (Throwable t) {
            return id;
        }
    }

    /** "2 ore, 0.4 rare ore" style list. */
    public static String describe(Map<String, Float> mats) {
        if (mats.isEmpty()) return "no raw materials";
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Float> e : mats.entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            float v = e.getValue();
            sb.append(v == Math.round(v) ? String.valueOf((int) v) : String.format("%.1f", v)).append(' ')
                    .append(commodityName(e.getKey()).toLowerCase());
        }
        return sb.toString();
    }

    /**
     * Daily check on Restoration duty. Turns planet work on or off (supplies then flow every frame through
     * CrewDuties.mineContinuously), and hands over the day's raw materials, as cargo space allows.
     * Returns a status note to add after the Restoration status, or "" when there's no planet work.
     */
    static String daily(CampaignFleetAPI fleet, CitadelOps ops) {
        ops.planetMiningActive = false;
        PlanetAPI p = planetHere(fleet);
        if (p == null) return "";
        if (CitadelOps.sysStrength(fleet, Restoration.MINING_RIG) <= 0f) {
            return " " + p.getName() + " could be worked too, once the mining rig is repaired.";
        }
        if (!CitadelOps.holdingStill(fleet)) return " Hold position to work " + p.getName() + " as well.";
        CargoAPI cargo = fleet.getCargo();
        if (cargo.getCommodityQuantity(Commodities.HEAVY_MACHINERY) < CitadelOps.MINING_MACHINERY_REQUIRED) {
            return " Working " + p.getName() + " needs at least " + (int) CitadelOps.MINING_MACHINERY_REQUIRED
                    + " heavy machinery.";
        }
        ops.planetMiningActive = true;
        Map<String, Float> mats = scaled(materials(p), CitadelOps.crewFactor(fleet));
        boolean full = deliver(cargo, mats, ops.planetExtractedThisWeek);
        if (++ops.planetDaysThisWeek >= 7) {
            String got = describe(ops.planetExtractedThisWeek);
            com.tdso.supercapitals.campaign.ui.CitadelLog.post("Working " + p.getName() + " this week: "
                    + (ops.planetExtractedThisWeek.isEmpty() ? "supplies only" : got + ", plus supplies") + ".",
                    Misc.getHighlightColor());
            ops.planetDaysThisWeek = 0;
            ops.planetExtractedThisWeek.clear();
        }
        float hazard = hazard(p);
        accidents(fleet, ops, p, hazard);
        MiningPlan plan = MiningPlan.planet(fleet);
        return String.format(" Also working %s: %.1f supplies a day (upkeep only)%s.%s Accident risk %d%% a day; "
                        + "%d crew lost on planetside work so far.", p.getName(), plan.yield,
                mats.isEmpty() ? "" : " and " + describe(mats), full ? " Cargo holds are full." : "",
                Math.round(accidentChance(hazard) * 100f), ops.planetCrewLost);
    }

    /** Extra hazard from the planet's conditions, as the game rates it for colonies (0.25 = +25%). */
    public static float hazard(PlanetAPI p) {
        float total = 0f;
        if (p == null || p.getMarket() == null) return total;
        for (MarketConditionAPI c : p.getMarket().getConditions()) {
            try {
                Object spec = Global.getSettings().getSpec(
                        com.fs.starfarer.api.impl.campaign.procgen.ConditionGenDataSpec.class, c.getId(), true);
                if (spec instanceof com.fs.starfarer.api.impl.campaign.procgen.ConditionGenDataSpec) {
                    total += ((com.fs.starfarer.api.impl.campaign.procgen.ConditionGenDataSpec) spec).getHazard();
                }
            } catch (Throwable ignored) {
            }
        }
        return Math.max(0f, total);
    }

    public static float accidentChance(float hazard) {
        return Math.min(ACCIDENT_MAX_CHANCE, ACCIDENT_BASE_CHANCE + ACCIDENT_CHANCE_PER_HAZARD * hazard);
    }

    /** Rolls the day's accident. Deaths scale with the hazard; the cause comes from the planet's worst trait. */
    static void accidents(CampaignFleetAPI fleet, CitadelOps ops, PlanetAPI p, float hazard) {
        if (RNG.nextFloat() >= accidentChance(hazard)) return;
        int base = ACCIDENT_DEATHS_MIN + RNG.nextInt(ACCIDENT_DEATHS_MAX - ACCIDENT_DEATHS_MIN + 1);
        CargoAPI cargo = fleet.getCargo();
        int deaths = Math.min(cargo.getCrew(), Math.round(base * (1f + hazard)));
        if (deaths <= 0) return;
        cargo.removeCrew(deaths);
        ops.planetCrewLost += deaths;
        String text = cause(p) + " on " + p.getName() + ": " + deaths + " crew dead.";
        com.tdso.supercapitals.campaign.ui.CitadelLog.post(text, Misc.getNegativeHighlightColor());
        Global.getLogger(PlanetMining.class).info(String.format("tdso: planetside accident on %s, hazard %.2f, "
                + "%d dead", p.getName(), hazard, deaths));
    }

    private static String cause(PlanetAPI p) {
        MarketAPI m = p.getMarket();
        String[][] causes = {
                {Conditions.EXTREME_TECTONIC_ACTIVITY, "A quake collapsed a mine shaft"},
                {Conditions.IRRADIATED, "A radiation spike caught a work crew in the open"},
                {Conditions.TOXIC_ATMOSPHERE, "A suit breach in the toxic air killed a work crew"},
                {Conditions.INIMICAL_BIOSPHERE, "Native life overran a surface camp"},
                {Conditions.EXTREME_WEATHER, "A superstorm buried a surface camp"},
                {Conditions.VERY_HOT, "A cooling failure killed a crew in the heat"},
                {Conditions.VERY_COLD, "A heating failure froze a work crew"},
                {Conditions.METEOR_IMPACTS, "A meteor strike hit a dig site"},
                {Conditions.TECTONIC_ACTIVITY, "A tremor brought down a tunnel"},
                {Conditions.HIGH_GRAVITY, "A lander crashed under the heavy gravity"},
                {Conditions.NO_ATMOSPHERE, "A habitat dome decompressed"},
        };
        if (m != null) {
            for (String[] c : causes) {
                if (m.hasCondition(c[0])) return c[1];
            }
        }
        return "An industrial accident at the dig site";
    }
}
