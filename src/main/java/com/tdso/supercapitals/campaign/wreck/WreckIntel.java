package com.tdso.supercapitals.campaign.wreck;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.Set;

/** Fleet log entry pointing at the Citadel's wreck until she is reclaimed. Saved with the game. */
public class WreckIntel extends BaseIntelPlugin {

    public static void add(CitadelWreck w) {
        end();
        WreckIntel i = new WreckIntel();
        i.setImportant(true);
        Global.getSector().getIntelManager().addIntel(i, false);
    }

    public static void end() {
        // getIntel returns the manager's live list; removing while iterating it throws, so copy it first.
        for (IntelInfoPlugin p : new java.util.ArrayList<>(
                Global.getSector().getIntelManager().getIntel(WreckIntel.class))) {
            Global.getSector().getIntelManager().removeIntel(p);
        }
    }

    private static CitadelWreck wreck() {
        return CitadelWreck.get();
    }

    @Override
    public String getName() {
        CitadelWreck w = wreck();
        return "Wreck of the " + (w != null && w.member != null ? w.member.getShipName() : "Citadel");
    }

    @Override
    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        info.addPara(getName(), getTitleColor(mode), 0f);
        SectorEntityToken e = getMapLocation(null);
        if (e != null) {
            info.addPara("In %s", 3f, Misc.getGrayColor(), Misc.getHighlightColor(),
                    e.getContainingLocation().getNameWithLowercaseType());
        }
    }

    @Override
    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        Color h = Misc.getHighlightColor();
        CitadelWreck w = wreck();
        SectorEntityToken e = getMapLocation(null);
        info.addPara("She went down %s. Her wreck drifts where she fell; nothing in this galaxy can claim her.",
                10f, h, e == null ? "far from here" : "in " + e.getContainingLocation().getNameWithLowercaseType());
        info.addPara("Fly to the wreck and open it to reboot her: the same ship, always possible. With %s "
                + "supplies and %s heavy machinery she comes back with %s hull; without, the crews strip the wreck "
                + "and she comes back with %s.", 10f, h, "" + (int) CitadelWreck.RECLAIM_SUPPLIES,
                "" + (int) CitadelWreck.RECLAIM_MACHINERY, Math.round(CitadelWreck.RECLAIM_HULL * 100f) + "%",
                Math.round(Terminal.EMERGENCY_HULL * 100f) + "%");
        info.addPara("Either way she comes back terminal: limping at burn %s and nearly invisible, with no jump "
                + "drive, bays or crew duties until the crews bring her systems online in a star system (%s with "
                + "materials, %s without).", 10f, h, "" + (int) Terminal.LIMP_BURN,
                (int) Terminal.ONLINE_DAYS_SUPPLIED + " days", (int) Terminal.ONLINE_DAYS_EMERGENCY + " days");
        if (w != null) {
            info.addPara("%s crew escaped in the lifeboats.", 10f, h, "" + w.survivors);
        }
    }

    @Override
    public SectorEntityToken getMapLocation(SectorMapAPI map) {
        CitadelWreck w = wreck();
        return w == null ? null : w.wreck;
    }

    @Override
    public String getIcon() {
        return "graphics/icons/intel/damage.png";
    }

    @Override
    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(com.fs.starfarer.api.impl.campaign.ids.Tags.INTEL_FLEET_LOG);
        return tags;
    }

    @Override
    public boolean shouldRemoveIntel() {
        return wreck() == null;
    }
}
