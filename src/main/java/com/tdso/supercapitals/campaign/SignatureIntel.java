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

/** Explains the Pale Wake: why every faction is hostile, and where the Citadel can still dock and trade. */
public class SignatureIntel extends BaseIntelPlugin {

    public static SignatureIntel get() {
        for (IntelInfoPlugin p : Global.getSector().getIntelManager().getIntel(SignatureIntel.class)) {
            return (SignatureIntel) p;
        }
        return null;
    }

    public static void ensure() {
        if (!Signature.active() || get() != null) return;
        Global.getSector().getIntelManager().addIntel(new SignatureIntel(), true);
    }

    public String getName() {
        return "Marked: the Pale Wake";
    }

    public String getIcon() {
        return "graphics/icons/abilities/transponder.png";
    }

    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_FLEET_LOG);
        return tags;
    }

    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        info.addPara(getName(), getTitleColor(mode), 0f);
        info.addPara(Signature.active() ? "Every faction is hostile" : "The signature no longer marks us",
                Signature.active() ? Misc.getNegativeHighlightColor() : Misc.getGrayColor(), 3f);
    }

    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        Color h = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        float pad = 10f;
        info.addPara("Whatever the rift did to her reactor, the Citadel now bleeds a broad electromagnetic wake: a "
                + "slow, rising howl across the low bands that no damper we have can mask.", pad);
        info.addPara("Every navy in the Sector has that pattern on file. Over the last few cycles, colonies on the "
                + "fringe have gone silent one after another, and the only thing their sensor logs ever held was "
                + "that same howl. The navies call it %s. Nobody has seen what makes it. Now they think they have: "
                + "us.", pad, h, "the Pale Wake");
        info.addPara("To every patrol, station and picket, the Citadel is the Pale Wake. %s and will not talk, "
                + "trade or stand down.", pad, bad, "Every faction is hostile");
        info.addPara("Only smugglers deal with us: %s, and %s, where money talks louder than navy "
                + "bulletins. At these shadow ports the Citadel can dock for repairs, the freighter can trade, and "
                + "the open market and hiring halls will deal with us in person. Their patrols may still not like "
                + "what they see.", pad, h, "free ports", "pirate and independent stations");
        info.addPara("This holds until the real source of the Pale Wake is found and destroyed.", pad,
                Misc.getGrayColor());
    }

    public boolean shouldRemoveIntel() {
        return false;
    }
}
