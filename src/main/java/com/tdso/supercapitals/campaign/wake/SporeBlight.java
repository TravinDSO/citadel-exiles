package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.Industry;
import com.fs.starfarer.api.campaign.econ.MutableCommodityQuantity;
import com.fs.starfarer.api.impl.campaign.econ.BaseMarketConditionPlugin;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * Market condition on every infected planet. On a colony: lower stability and lower production, worse with
 * each stage of the system's infection. On an empty world it just marks the planet.
 */
public class SporeBlight extends BaseMarketConditionPlugin {

    private int stage() {
        if (market == null || !(market.getContainingLocation() instanceof StarSystemAPI)) return 1;
        WakeState st = WakeState.peek();
        if (st == null) return 1;
        return Math.max(1, st.stage((StarSystemAPI) market.getContainingLocation()));
    }

    @Override
    public void apply(String id) {
        int stage = stage();
        market.getStability().modifyFlat(id, -stage, "Spore Blight");
        for (Industry ind : market.getIndustries()) {
            for (MutableCommodityQuantity q : ind.getAllSupply()) {
                q.getQuantity().modifyFlat(id, -stage, "Spore Blight");
            }
        }
    }

    @Override
    public void unapply(String id) {
        market.getStability().unmodify(id);
        for (Industry ind : market.getIndustries()) {
            for (MutableCommodityQuantity q : ind.getAllSupply()) {
                q.getQuantity().unmodify(id);
            }
        }
    }

    @Override
    protected void createTooltipAfterDescription(TooltipMakerAPI tooltip, boolean expanded) {
        super.createTooltipAfterDescription(tooltip, expanded);
        int stage = stage();
        tooltip.addPara("Infection stage %s (%s): %s stability, and %s to every commodity this colony produces.",
                10f, Misc.getNegativeHighlightColor(), "" + stage, WakeState.stageName(stage), "-" + stage,
                "-" + stage);
        tooltip.addPara("Purge it from orbit to clear it. A Wake Beacon in the system stops it from coming back.",
                Misc.getGrayColor(), 10f);
    }
}
