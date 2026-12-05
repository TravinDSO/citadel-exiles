package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.Set;

/** Fleet log entry for the trade run: where the freighter is, and the thief holding stolen cargo. */
public class TradeRunIntel extends BaseIntelPlugin {

    public static void ensure() {
        for (IntelInfoPlugin p : Global.getSector().getIntelManager().getIntel(TradeRunIntel.class)) {
            if (!((TradeRunIntel) p).isEnded()) return;
        }
        Global.getSector().getIntelManager().addIntel(new TradeRunIntel(), false);
    }

    private TradeRun run() {
        return TradeRun.get();
    }

    public String getName() {
        TradeRun r = run();
        if (r.thief != null) return "Trade run: cargo stolen";
        return "Trade run" + (r.isOut() ? ": " + r.phase.name().toLowerCase() : "");
    }

    public String getIcon() {
        return "graphics/icons/intel/tradefleet_other.png";
    }

    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_FLEET_LOG);
        return tags;
    }

    public SectorEntityToken getMapLocation(SectorMapAPI map) {
        TradeRun r = run();
        if (r.thief != null && r.thief.isAlive()) return r.thief;
        if (r.freighter != null && r.freighter.isAlive()) return r.freighter;
        return null;
    }

    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        TradeRun r = run();
        info.addPara(getName(), r.thief != null ? Misc.getNegativeHighlightColor() : getTitleColor(mode), 0f);
        Color g = Misc.getGrayColor();
        if (r.thief != null) {
            info.addPara("%s holds cargo worth %s", 3f, g, Misc.getHighlightColor(), r.thiefName,
                    Misc.getDGSCredits(r.stolenValue));
        } else if (r.isOut()) {
            info.addPara("To %s, cargo worth %s", 3f, g, Misc.getHighlightColor(), r.marketName, Misc.getDGSCredits(r.value));
        }
    }

    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        TradeRun r = run();
        Color h = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        float pad = 10f;
        info.addPara("The Citadel's freighter carries cargo to a friendly market and sells it at base prices. It "
                + "flies alone: hostile fleets that catch it and beat it take the cargo. Beating the thief in battle "
                + "gets the cargo back.", pad);
        if (r.isOut()) {
            String what = r.phase == TradeRun.Phase.OUTBOUND ? "on its way to" : r.phase == TradeRun.Phase.SELLING
                    ? "selling at" : "returning from";
            info.addPara("The freighter is %s %s.", pad, h, what, r.marketName);
            if (r.cargo != null && !r.cargo.isEmpty()) {
                info.addPara("Cargo worth %s.", 3f, h, Misc.getDGSCredits(r.value));
            }
        } else if (r.cooldown > 0f) {
            info.addPara("The freighter is being readied: %s days.", pad, h, "" + (int) Math.ceil(r.cooldown));
        } else {
            info.addPara("The freighter is aboard and ready.", pad);
        }
        if (r.thief != null) {
            info.addPara("Stolen: %s took cargo worth %s. They keep it for %s more days; beat them in battle to get "
                    + "it back.", pad, bad, r.thiefName, Misc.getDGSCredits(r.stolenValue),
                    "" + (int) Math.max(0f, TradeRun.THIEF_DAYS - r.thiefDays));
        }
        info.addPara("Runs: %s. Earned: %s. Robbed: %s. Freighters lost: %s.", pad, Misc.getGrayColor(), h,
                "" + r.runs, Misc.getDGSCredits(r.earned), "" + r.stolenCount, "" + r.lost);
    }

    public boolean shouldRemoveIntel() {
        return isEnded();
    }

    @Override
    public void advance(float amount) {
        super.advance(amount);
        TradeRun r = run();
        if (!r.isOut() && r.thief == null && !isEnding() && !isEnded()) endAfterDelay(7f);
    }
}
