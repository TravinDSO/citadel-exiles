package com.tdso.supercapitals.campaign;

import java.awt.Color;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * Fleet log entry: how the Citadel skims fuel, and how much each kind of star and giant gives. The rates
 * come from CitadelOps (STAR_SKIM_RATES and the giant constants), so this page always matches the duty.
 */
public class FuelSkimmingIntel extends BaseIntelPlugin {

    public static FuelSkimmingIntel get() {
        for (IntelInfoPlugin p : Global.getSector().getIntelManager().getIntel(FuelSkimmingIntel.class)) {
            return (FuelSkimmingIntel) p;
        }
        return null;
    }

    /** Added once, quietly, while the Citadel is in the fleet. */
    public static void ensure() {
        if (get() != null) return;
        if (CitadelOps.findCitadel(Global.getSector().getPlayerFleet()) == null) return;
        Global.getSector().getIntelManager().addIntel(new FuelSkimmingIntel(), true);
    }

    public String getName() {
        return "Citadel: Fuel Skimming";
    }

    public String getIcon() {
        return "graphics/icons/cargo/fuel.png";
    }

    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_FLEET_LOG);
        return tags;
    }

    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        info.addPara(getName(), getTitleColor(mode), 0f);
        info.addPara("Where to skim, and how much each source gives", Misc.getGrayColor(), 3f);
    }

    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        Color h = Misc.getHighlightColor();
        Color gray = Misc.getGrayColor();
        float pad = 10f;

        info.addSectionHeading("How to skim", Alignment.MID, pad);
        info.addPara("1. Set the crew duty to %s (Crew Duty button on the Citadel panel).", pad, h, "Fuel skimming");
        info.addPara("2. Bring her within %s of a gas or ice giant's surface, or just outside a star's corona "
                        + "(within %s of its edge, not inside it).", 3f, h,
                (int) CitadelOps.SKIM_GAS_GIANT_RANGE + "", (int) CitadelOps.CHARGE_BAND + "");
        info.addPara("3. Hold position (burn %s or less). Moving stops the skimming.", 3f, h,
                "" + CitadelOps.HOLD_MAX_BURN);
        info.addPara("The crews skim once a day from the richest source in reach, until the tanks are full. The "
                + "amount scales with crew output (%s short-handed, up to %s with every berth filled) and with the "
                + "fuel skimmer's condition. An offline skimmer gives nothing: repair it under Restoration.", pad, h,
                "25%", "200%");
        info.addPara("Beside a star, the jump drive charges while you skim.", 3f, gray);

        info.addSectionHeading("Fuel a day, at full crew output", Alignment.MID, pad);
        info.addPara("Gas giant: %s", pad, h, (int) CitadelOps.SKIM_GAS_GIANT_PER_DAY + "");
        info.addPara("Ice giant: %s", 3f, h, (int) CitadelOps.SKIM_ICE_GIANT_PER_DAY + "");
        boolean first = true;
        for (Object[] row : CitadelOps.STAR_SKIM_RATES) {
            float rate = (Float) row[2];
            String value = rate > 0f ? (int) rate + "" : "none";
            info.addPara(row[1] + ": %s", first ? pad : 3f, rate > 0f ? h : Misc.getNegativeHighlightColor(), value);
            first = false;
        }
        info.addPara("Any other star type gives %s, like a yellow star.", pad, gray, h,
                (int) CitadelOps.SKIM_STAR_PER_DAY + "");
    }

    public boolean shouldRemoveIntel() {
        return false;
    }
}
