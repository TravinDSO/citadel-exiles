package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.Set;

/** Intel screen entry that shows the Citadel's repair queue. Saved with the game. */
public class RestorationIntel extends BaseIntelPlugin {

    public static RestorationIntel get() {
        for (IntelInfoPlugin p : Global.getSector().getIntelManager().getIntel(RestorationIntel.class)) {
            return (RestorationIntel) p;
        }
        return null;
    }

    public String getName() {
        return "Citadel Restoration";
    }

    public String getIcon() {
        return "graphics/icons/intel/damage.png";
    }

    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_FLEET_LOG);
        return tags;
    }

    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        Color c = getTitleColor(mode);
        info.addPara(getName(), c, 0f);
        Restoration r = Restoration.get();
        if (r == null) return;
        Color h = Misc.getHighlightColor();
        info.addPara("%s subsystems offline", 3f, Misc.getGrayColor(), h, "" + r.offlineCount());
    }

    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        Restoration r = Restoration.get();
        if (r == null) return;
        Color h = Misc.getHighlightColor();
        Color g = Misc.getGrayColor();
        float pad = 10f;

        info.addPara("The wormhole tore through the Citadel. Crews can patch the simpler systems anywhere, "
                + "but the complex ones need a proper dock.", pad);
        info.addPara(r.status == null || r.status.isEmpty() ? "Restoration starts tomorrow." : r.status, pad, h, r.status);

        info.addPara("In the field: anywhere, while Crew Duty is set to Restoration. Need %s heavy machinery as tools and use %s supplies a day.",
                pad, h, "" + (int) RestorationScript.HEAVY_MACHINERY_REQUIRED,
                "" + (int) RestorationScript.SUPPLIES_PER_WORK_DAY);
        info.addPara("Docked: orbit a non-hostile market with a spaceport. Work goes %s faster for %s supplies a "
                + "day, and no machinery is needed. Systems marked [dock] can only be repaired there.",
                3f, h, (int) RestorationScript.DOCK_RATE + "x",
                "" + (int) (RestorationScript.DOCK_SUPPLIES_PER_WORK_DAY * RestorationScript.DOCK_RATE));
        info.addPara("Hull, armor and combat readiness repair the normal way (the game's own repairs), using supplies. Hire crew at any market.", 3f, g);

        info.addSectionHeading("Restoration queue", com.fs.starfarer.api.ui.Alignment.MID, pad);
        for (Restoration.Job j : r.jobs) {
            String state = j.done ? "online" : Math.round(j.fraction() * 100f) + "%";
            String where = j.needsDock ? " [dock]" : "";
            Color sc = j.done ? Misc.getPositiveHighlightColor() : h;
            info.addPara(j.name + where + ": %s", 3f, sc, state);
        }
    }

    public boolean shouldRemoveIntel() {
        return isEnded();
    }
}
