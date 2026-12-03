package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The jump-range "map tab": select it on the Intel screen and the map draws an arrow from the fleet
 * to every system within the red line. Green: reachable with a full charge. Orange: within emergency
 * range. Kept for as long as the Citadel is in the fleet.
 */
public class RedLineIntel extends BaseIntelPlugin {

    public static final Color FULL = new Color(90, 220, 120);
    public static final Color EMERGENCY = new Color(255, 160, 40);

    public static RedLineIntel get() {
        for (IntelInfoPlugin p : Global.getSector().getIntelManager().getIntel(RedLineIntel.class)) {
            return (RedLineIntel) p;
        }
        return null;
    }

    public static void ensure() {
        if (get() != null) return;
        RedLineIntel i = new RedLineIntel();
        Global.getSector().getIntelManager().addIntel(i, true);
    }

    public String getName() {
        return "Red Line: jump range";
    }

    public String getIcon() {
        return "graphics/icons/abilities/slipsurge.png";
    }

    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_FLEET_LOG);
        return tags;
    }

    private SectorEntityToken fleetMarker() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return null;
        return Global.getSector().getHyperspace().createToken(fleet.getLocationInHyperspace());
    }

    public SectorEntityToken getMapLocation(SectorMapAPI map) {
        return fleetMarker();
    }

    public List<ArrowData> getArrowData(SectorMapAPI map) {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        SectorEntityToken from = fleetMarker();
        if (fleet == null || from == null) return null;
        List<ArrowData> out = new ArrayList<>();
        float full = CitadelOps.fullRangeLY(fleet);
        float emergency = Math.min(CitadelOps.EMERGENCY_RANGE_LY, full);
        for (StarSystemAPI s : CitadelOps.systemsInRange(fleet, full)) {
            boolean inEmergency = CitadelOps.distanceLY(fleet, s) <= emergency;
            ArrowData a = new ArrowData(from, s.getHyperspaceAnchor());
            a.color = inEmergency ? EMERGENCY : FULL;
            a.width = inEmergency ? 14f : 10f;
            out.add(a);
        }
        return out;
    }

    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        info.addPara(getName(), getTitleColor(mode), 0f);
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        CitadelOps ops = CitadelOps.get();
        if (fleet == null || ops == null) return;
        info.addPara("%s range, drive %s charged", 3f, Misc.getGrayColor(), Misc.getHighlightColor(),
                String.format("%.1f LY", CitadelOps.fullRangeLY(fleet)), Math.round(ops.chargeFraction() * 100f) + "%");
    }

    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        CitadelOps ops = CitadelOps.get();
        if (fleet == null || ops == null) return;
        Color h = Misc.getHighlightColor();
        float pad = 10f;
        float full = CitadelOps.fullRangeLY(fleet);
        info.addPara("The arrows on the map show every system the Citadel's jump drive can reach from here.", pad);
        info.addPara("Green and orange: reachable with a full charge (%s at current combat readiness).", pad,
                FULL, String.format("%.1f light-years", full));
        info.addPara("Orange: also within emergency range (%s), the only jumps possible before the drive "
                + "is fully charged.", 3f, EMERGENCY,
                String.format("%.1f light-years", Math.min(CitadelOps.EMERGENCY_RANGE_LY, full)));
        info.addPara("Drive charge: %s.", pad, h, Math.round(ops.chargeFraction() * 100f) + "%");
        if (ops.canEmergencyJump()) {
            info.addPara("An emergency jump now has a %s chance to fall short.", 3f, Misc.getNegativeHighlightColor(),
                    Math.round(ops.emergencyFailChance() * 100f) + "%");
        }
        String blocker = CitadelOps.chargeBlocker(fleet);
        if (!ops.isCharged()) {
            info.addPara(blocker == null ? "Charging." : blocker, 3f,
                    blocker == null ? Misc.getPositiveHighlightColor() : Misc.getGrayColor());
        }
        info.addPara("Range is %s at full combat readiness and %s at half or below. Each jump costs CR, so "
                + "the first jump out of a dock goes furthest.", pad, Misc.getGrayColor(), h,
                (int) CitadelOps.RANGE_MAX_LY + " LY", (int) CitadelOps.RANGE_MIN_LY + " LY");
    }

    public boolean shouldRemoveIntel() {
        return isEnded();
    }
}
