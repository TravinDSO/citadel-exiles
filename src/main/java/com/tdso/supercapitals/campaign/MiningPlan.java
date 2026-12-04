package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;

/**
 * What one day of mining would yield and cost right now. Mining covers the fleet's routine upkeep (plus a
 * surplus in an asteroid belt) and nothing else: supplies spent on repairs and combat readiness recovery
 * come out of the hold as usual.
 */
public final class MiningPlan {

    public final float upkeep;
    /** Supplies a day the fleet spends on repairs and CR recovery: not covered by mining. */
    public final float repairs;
    public final float totalWear;
    public final float yield;
    public final float machineryOnHand;
    /** Share mined on top of upkeep: MINING_SURPLUS in an asteroid belt, 0 working a planet. */
    public final float surplus;

    private MiningPlan(CampaignFleetAPI fleet, float surplus) {
        this.surplus = surplus;
        // The picket screen's supplies are spent by this mod, not the game, so add them here.
        upkeep = CitadelOps.fleetUpkeepPerDay(fleet)
                + (CitadelCampaignScript.picketWorking(fleet) ? CitadelOps.PICKET_SUPPLIES_PER_DAY : 0f);
        repairs = CitadelOps.fleetRepairSuppliesPerDay(fleet);
        machineryOnHand = fleet.getCargo().getCommodityQuantity(Commodities.HEAVY_MACHINERY);
        totalWear = CitadelOps.MINING_MACHINERY_WEAR_PER_DAY;
        crew = CitadelOps.crewFactor(fleet);
        yield = upkeep * (1f + surplus) * crew;
    }

    /** CitadelOps.crewFactor: 1 at minimum crew, down to 25% short-handed, up to 200% at full berths. */
    public final float crew;

    /** Mining duty in an asteroid belt: upkeep plus MINING_SURPLUS. */
    public static MiningPlan of(CampaignFleetAPI fleet) {
        return new MiningPlan(fleet, CitadelOps.MINING_SURPLUS);
    }

    /** Restoration duty beside an unclaimed planet: upkeep only, nothing on top. */
    public static MiningPlan planet(CampaignFleetAPI fleet) {
        return new MiningPlan(fleet, 0f);
    }

    /** The plan for whatever duty the crews are on now. */
    public static MiningPlan forDuty(CampaignFleetAPI fleet, String duty) {
        return CitadelOps.DUTY_MINING.equals(duty) ? of(fleet) : planet(fleet);
    }

    public boolean repairsOn() {
        return repairs > 0.05f;
    }

    /** Days of mining left before the heavy machinery falls to the tool minimum. */
    public float daysOfMachinery() {
        float spare = machineryOnHand - CitadelOps.MINING_MACHINERY_REQUIRED;
        return totalWear <= 0f ? Float.MAX_VALUE : Math.max(0f, spare / totalWear);
    }

    /** The mining cost summary, for hover text. Uncovered repairs in red. */
    public void addTo(TooltipMakerAPI t, float pad) {
        Color h = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        if (surplus > 0f) {
            t.addPara("Each day: %s supplies mined (upkeep %s, plus %s, at %s crew output).", pad, h,
                    String.format("%.1f", yield), String.format("%.1f", upkeep), Math.round(surplus * 100f) + "%",
                    Math.round(crew * 100f) + "%");
        } else {
            t.addPara("Each day: %s supplies mined (the fleet's upkeep at %s crew output).", pad, h,
                    String.format("%.1f", yield), Math.round(crew * 100f) + "%");
        }
        if (repairsOn()) {
            t.addPara(String.format("Repairs are on: the fleet is spending %.1f supplies a day on repairs and "
                    + "combat readiness. Mining doesn't cover those.", repairs), bad, 3f);
        }
        t.addPara("Heavy machinery used each day: %s.", 3f, h, String.format("%.2f", totalWear));
        float days = daysOfMachinery();
        if (days < 10000f) {
            t.addPara("Heavy machinery on hand: %s, enough for about %s days before it reaches the %s kept as tools.",
                    3f, h, "" + (int) machineryOnHand, "" + (int) Math.floor(days),
                    "" + (int) CitadelOps.MINING_MACHINERY_REQUIRED);
        }
    }
}
