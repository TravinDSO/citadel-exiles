package com.tdso.supercapitals.campaign.wake;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * Intel > Major events: one card per darkstar collapse, with the date, where it happened and which systems
 * the collapse seeded. Posted by Darkstar.collapse, with a notification. The card shows the system on the
 * map, and notes when a cured darkstar has relit.
 *
 * Saved with the game: fields must stay serializable.
 */
public class DarkstarCollapseIntel extends BaseIntelPlugin {

    private final String systemId;
    private final String systemName;
    private final List<String> seeded;
    private final boolean groundZero;
    private final long when;

    private DarkstarCollapseIntel(StarSystemAPI s, List<String> seeded, boolean groundZero) {
        this.systemId = s.getId();
        this.systemName = s.getName();
        this.seeded = new ArrayList<>(seeded);
        this.groundZero = groundZero;
        this.when = Global.getSector().getClock().getTimestamp();
    }

    /** Posts a card for a collapse that just happened. Never throws: a missing card must not stop the collapse. */
    static void report(StarSystemAPI s, List<String> seeded, boolean groundZero) {
        try {
            DarkstarCollapseIntel i = new DarkstarCollapseIntel(s, seeded, groundZero);
            i.setImportant(groundZero);
            Global.getSector().getIntelManager().addIntel(i);
        } catch (Throwable e) {
            Global.getLogger(DarkstarCollapseIntel.class).warn("tdso wake: could not post the collapse card", e);
        }
    }

    private boolean relit() {
        StarSystemAPI s = WakeState.system(systemId);
        return s != null && !Darkstar.isDark(s);
    }

    public String getName() {
        return (groundZero ? "Ground Zero: " : "Darkstar: ") + systemName;
    }

    public String getIcon() {
        return "graphics/icons/markets/xenoplague.png";
    }

    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_MAJOR_EVENT);
        return tags;
    }

    public SectorEntityToken getMapLocation(SectorMapAPI map) {
        StarSystemAPI s = WakeState.system(systemId);
        if (s == null) return null;
        return s.getStar() != null ? s.getStar() : s.getCenter();
    }

    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        Color gray = Misc.getGrayColor();
        info.addPara(getName(), getTitleColor(mode), 0f);
        if (relit()) {
            info.addPara("The star has relit", Misc.getPositiveHighlightColor(), 3f);
        } else if (!seeded.isEmpty()) {
            info.addPara("Star collapsed; spores swept into %s", 3f, gray, Misc.getNegativeHighlightColor(),
                    seeded.size() + " system" + (seeded.size() == 1 ? "" : "s"));
        } else {
            info.addPara("Star collapsed into a darkstar", gray, 3f);
        }
    }

    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        Color h = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        float pad = 10f;
        String date = Global.getSector().getClock().createClock(when).getDateString();

        info.addPara("On %s, the star of %s collapsed into a darkstar. The Pale Wake had taken every planet in "
                + "the system and drained the star until it gave out. The system has gone dark.", pad, h, date, systemName);
        if (groundZero) {
            info.addPara("This is ground zero: where the Wake came through the rift with the Citadel. Every navy saw "
                    + "the star die with her at its heart, and %s.", pad, bad,
                    "every faction now takes her for the source of the Pale Wake");
        }
        if (!seeded.isEmpty()) {
            info.addPara("The collapse swept spores into %s nearby: %s.", pad, bad,
                    seeded.size() + " system" + (seeded.size() == 1 ? "" : "s"), String.join(", ", seeded));
        }
        if (relit()) {
            info.addPara("The infestation here has since been cleared, and the star has relit.", pad,
                    Misc.getPositiveHighlightColor());
        } else {
            info.addPara("A darkstar relights slowly once every infected planet in the system is cleared and a "
                    + "beacon is in place. Intel > Fleet log > The Pale Wake has the details.", pad, Misc.getGrayColor());
        }
    }

    public boolean shouldRemoveIntel() {
        return false;
    }
}
