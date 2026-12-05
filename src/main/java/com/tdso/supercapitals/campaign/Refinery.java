package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.util.Misc;

import java.util.Map;

/**
 * Refining duty: the Citadel's onboard foundry and fabricators follow the vanilla industry chain.
 * Ore is smelted into metals and rare ore into rare metals (as a Refining industry does), then metals,
 * with a little rare metal for machinery, are made into supplies or heavy machinery (as Heavy Industry
 * does). It uses whatever of those is in the holds, bought or dug up. The crews' labor is what adds value:
 * 4 ore (about 40 credits) becomes 1 supply (about 100). Works anywhere, once a day.
 */
public final class Refinery {

    private Refinery() {
    }

    /** Ore smelted per day, at ORE_PER_METAL ore for each metal. */
    // Sized so one day of refining keeps up with about two days of belt mining (120 ore).
    public static final int SMELT_ORE_PER_DAY = 120;
    public static final int ORE_PER_METAL = 2;
    /** Rare ore smelted per day, at RARE_ORE_PER_RARE_METAL for each rare metal. */
    public static final int SMELT_RARE_ORE_PER_DAY = 20;
    public static final int RARE_ORE_PER_RARE_METAL = 2;
    /** Supplies made per day at most, each from METALS_PER_SUPPLY metals. */
    public static final int SUPPLIES_PER_DAY = 30;
    public static final int METALS_PER_SUPPLY = 2;
    /** Heavy machinery made per day at most; each takes METALS_PER_MACHINERY metals and a quarter rare metal. */
    public static final int MACHINERY_PER_DAY = 12;
    public static final int METALS_PER_MACHINERY = 2;
    public static final float RARE_METALS_PER_MACHINERY = 0.25f;
    /** Heavy machinery worn out per day running the plant; the tool minimum is the same as Mining's. */
    public static final float WEAR_PER_DAY = 0.25f;

    /** Today's work. makeMachinery: heavy machinery, else supplies. Sets ops.dutyStatus. */
    static void daily(CampaignFleetAPI fleet, CitadelOps ops, CargoAPI cargo, boolean makeMachinery) {
        if (cargo.getCommodityQuantity(Commodities.HEAVY_MACHINERY) < CitadelOps.MINING_MACHINERY_REQUIRED) {
            ops.dutyStatus = "Refining halted: the plant needs at least " + (int) CitadelOps.MINING_MACHINERY_REQUIRED
                    + " heavy machinery as tools.";
            return;
        }
        // The day's limits follow the crew factor (1 at minimum crew).
        float crew = CitadelOps.crewFactor(fleet);
        String dug = dig(fleet, ops, cargo, crew);
        int smeltOre = Math.round(SMELT_ORE_PER_DAY * crew);
        int smeltRare = Math.round(SMELT_RARE_ORE_PER_DAY * crew);
        int supplyCap = Math.max(1, Math.round(SUPPLIES_PER_DAY * crew));
        int machineryCap = Math.max(1, Math.round(MACHINERY_PER_DAY * crew));
        // Smelting, in whole units.
        int ore = (int) Math.min(smeltOre, cargo.getCommodityQuantity(Commodities.ORE));
        int metals = ore / ORE_PER_METAL;
        if (metals > 0) {
            cargo.removeCommodity(Commodities.ORE, metals * ORE_PER_METAL);
            cargo.addCommodity(Commodities.METALS, metals);
        }
        int rareOre = (int) Math.min(smeltRare, cargo.getCommodityQuantity(Commodities.RARE_ORE));
        int rareMetals = rareOre / RARE_ORE_PER_RARE_METAL;
        if (rareMetals > 0) {
            cargo.removeCommodity(Commodities.RARE_ORE, rareMetals * RARE_ORE_PER_RARE_METAL);
            cargo.addCommodity(Commodities.RARE_METALS, rareMetals);
        }

        // Fabrication.
        float haveMetals = cargo.getCommodityQuantity(Commodities.METALS);
        float haveRare = cargo.getCommodityQuantity(Commodities.RARE_METALS);
        int made;
        String product;
        String shortage = "";
        if (makeMachinery) {
            int byMetal = (int) (haveMetals / METALS_PER_MACHINERY);
            int byRare = (int) (haveRare / RARE_METALS_PER_MACHINERY + 0.001f);
            made = Math.min(machineryCap, Math.min(byMetal, byRare));
            if (made > 0) {
                cargo.removeCommodity(Commodities.METALS, made * METALS_PER_MACHINERY);
                cargo.removeCommodity(Commodities.RARE_METALS, made * RARE_METALS_PER_MACHINERY);
                cargo.addCommodity(Commodities.HEAVY_MACHINERY, made);
                ops.refinedMachinery += made;
                ops.refinedMachineryThisWeek += made;
            }
            product = "heavy machinery";
            if (made < machineryCap) {
                shortage = byRare < byMetal ? " Short of rare metals (or rare ore)." : " Short of metals (or ore).";
            }
        } else {
            made = Math.min(supplyCap, (int) (haveMetals / METALS_PER_SUPPLY));
            if (made > 0) {
                cargo.removeCommodity(Commodities.METALS, made * METALS_PER_SUPPLY);
                cargo.addSupplies(made);
                ops.refinedSupplies += made;
                ops.refinedSuppliesThisWeek += made;
            }
            product = "supplies";
            if (made < supplyCap) shortage = " Short of metals (or ore).";
        }
        if (metals > 0 || rareMetals > 0 || made > 0) {
            cargo.removeCommodity(Commodities.HEAVY_MACHINERY, WEAR_PER_DAY);
        }

        StringBuilder sb = new StringBuilder("Refining: ").append(dug);
        if (metals > 0 || rareMetals > 0) {
            sb.append("smelted ");
            if (metals > 0) sb.append(metals).append(" metals");
            if (metals > 0 && rareMetals > 0) sb.append(" and ");
            if (rareMetals > 0) sb.append(rareMetals).append(" rare metals");
            sb.append(", ");
        }
        sb.append("made ").append(made).append(' ').append(product).append(" today (crew output ")
                .append(Math.round(crew * 100f)).append("%).");
        if (made == 0 && metals == 0 && rareMetals == 0) {
            sb = new StringBuilder("Refining: nothing to work. Bring ore or metals"
                    + (makeMachinery ? ", and rare ore or rare metals," : "") + " into the holds, or hold position "
                    + "where there is ore to dig (an asteroid belt, field or ring, or an unclaimed rocky planet).");
        } else {
            sb.append(shortage);
        }
        sb.append(" ").append(ops.refinedSupplies).append(" supplies and ").append(ops.refinedMachinery)
                .append(" heavy machinery made so far.");
        ops.dutyStatus = sb.toString();

        if (++ops.refineDaysThisWeek >= 7) {
            if (ops.refinedSuppliesThisWeek > 0 || ops.refinedMachineryThisWeek > 0) {
                com.tdso.supercapitals.campaign.ui.CitadelLog.post("Refining this week: " + ops.refinedSuppliesThisWeek
                        + " supplies, " + ops.refinedMachineryThisWeek + " heavy machinery.", Misc.getHighlightColor());
            }
            ops.refineDaysThisWeek = 0;
            ops.refinedSuppliesThisWeek = 0;
            ops.refinedMachineryThisWeek = 0;
        }
    }

    /**
     * At an ore site (belt, field, ring or minable planet), holding still, the refining crews dig the site's
     * ore and rare ore themselves, the same daily amounts as Mining, and feed it straight to the foundry. They
     * don't mine supplies or other goods, and they never go after the big asteroids: that's Mining's job.
     * Returns a lead-in for the status, or "".
     */
    static String dig(CampaignFleetAPI fleet, CitadelOps ops, CargoAPI cargo, float crew) {
        if (fleet == null || !CitadelOps.holdingStill(fleet)) return "";
        String rocks = CitadelOps.asteroidsHere(fleet);
        PlanetAPI planet = rocks == null ? PlanetMining.miningPlanetHere(fleet) : null;
        if (rocks == null && planet == null) return "";
        Map<String, Float> yield = PlanetMining.scaled(PlanetMining.miningYield(planet), crew);
        float ore = yield.getOrDefault(Commodities.ORE, 0f);
        float rare = yield.getOrDefault(Commodities.RARE_ORE, 0f);
        if (ore <= 0f && rare <= 0f) return "";
        if (ore > 0f) cargo.addCommodity(Commodities.ORE, ore);
        if (rare > 0f) cargo.addCommodity(Commodities.RARE_ORE, rare);
        ops.refineDigging = true;
        String where = planet != null ? planet.getName() : rocks;
        String risk = "";
        if (planet != null) {
            float hazard = PlanetMining.hazard(planet);
            PlanetMining.accidents(fleet, ops, planet, hazard);
            risk = String.format(" (accident risk %d%% a day)", Math.round(PlanetMining.accidentChance(hazard) * 100f));
        }
        return String.format("dug %.0f ore%s from %s%s, ", ore, rare > 0f ? String.format(" and %.0f rare ore", rare) : "",
                where, risk);
    }

    /** One line for the duty menu: what the holds would let the plant make. */
    static String summary(CargoAPI cargo, boolean makeMachinery) {
        float metals = cargo.getCommodityQuantity(Commodities.METALS)
                + (int) cargo.getCommodityQuantity(Commodities.ORE) / ORE_PER_METAL;
        float rare = cargo.getCommodityQuantity(Commodities.RARE_METALS)
                + (int) cargo.getCommodityQuantity(Commodities.RARE_ORE) / RARE_ORE_PER_RARE_METAL;
        int possible = makeMachinery
                ? (int) Math.min(metals / METALS_PER_MACHINERY, rare / RARE_METALS_PER_MACHINERY)
                : (int) (metals / METALS_PER_SUPPLY);
        if (possible <= 0) return makeMachinery ? "needs metals and rare metals, or ore and rare ore"
                : "needs metals or ore";
        float crew = CitadelOps.crewFactor(Global.getSector().getPlayerFleet());
        return "enough in the holds for about " + possible + (makeMachinery ? " heavy machinery" : " supplies")
                + ", up to " + Math.max(1, Math.round((makeMachinery ? MACHINERY_PER_DAY : SUPPLIES_PER_DAY) * crew))
                + " a day at " + Math.round(crew * 100f) + "% crew output";
    }

    static String details(boolean makeMachinery) {
        String recipe = makeMachinery
                ? METALS_PER_MACHINERY + " metals and a quarter of a rare metal make 1 heavy machinery, up to "
                + MACHINERY_PER_DAY + " a day."
                : METALS_PER_SUPPLY + " metals make 1 supply, up to " + SUPPLIES_PER_DAY + " a day.";
        return "Anywhere. Holding position at an ore site (asteroid belt, field or ring, or an unclaimed rocky "
                + "planet), the crews dig its ore and rare ore themselves, as much a day as Mining would, and refine "
                + "it straight away; they leave the big asteroids to Mining. The foundry smelts up to " + SMELT_ORE_PER_DAY + " ore a day into metals (" + ORE_PER_METAL
                + " ore each) and up to " + SMELT_RARE_ORE_PER_DAY + " rare ore into rare metals ("
                + RARE_ORE_PER_RARE_METAL + " each); then " + recipe + " It uses whatever ore, rare ore, metals and "
                + "rare metals are in the holds, dug from a planet or bought cheap at a market. Needs "
                + (int) CitadelOps.MINING_MACHINERY_REQUIRED + " heavy machinery as tools and wears out " + WEAR_PER_DAY
                + " a day while working.";
    }
}
