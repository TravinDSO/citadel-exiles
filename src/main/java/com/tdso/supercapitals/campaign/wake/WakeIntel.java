package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.Map;
import java.util.Set;

/** Intel > Fleet log > "The Pale Wake": what is known of the infestation, and the beacons' lights. */
public class WakeIntel extends BaseIntelPlugin {

    public static void ensure() {
        for (IntelInfoPlugin p : Global.getSector().getIntelManager().getIntel(WakeIntel.class)) return;
        WakeIntel i = new WakeIntel();
        i.setImportant(true);
        Global.getSector().getIntelManager().addIntel(i, true);
    }

    public String getName() {
        WakeState st = WakeState.peek();
        return st != null && st.won ? "The Pale Wake: destroyed" : "The Pale Wake: infestation";
    }

    public String getIcon() {
        return "graphics/icons/markets/xenoplague.png";
    }

    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_FLEET_LOG);
        return tags;
    }

    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        info.addPara(getName(), getTitleColor(mode), 0f);
        WakeState st = WakeState.peek();
        if (st == null) return;
        info.addPara(st.infectedSystemCount() + " infected systems known, " + st.beacons.size() + " beacons",
                Misc.getGrayColor(), 3f);
    }

    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        WakeState st = WakeState.peek();
        Color h = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        float pad = 10f, sm = 3f;
        info.addPara("The real Pale Wake: a spore organism that came through the rift with us. It rides passing "
                + "ships to new systems, seeds their planets, and once every planet in a system is taken it drains the "
                + "star until it collapses into a darkstar. The system goes dark, and the collapse seeds every clean "
                + "system within " + (int) WakeConfig.SUPERNOVA_RANGE_LY + " light-years. A cured darkstar system "
                + "(no spores, a beacon in place) slowly relights.", 0f);
        info.addPara("To cure a system: purge every infected planet from orbit, and install a Wake Beacon (Crew Duty: "
                + "Beacon assembly). When no trace is left, the navies will see the Citadel was never the killer.", pad);
        if (st == null) return;
        if (st.won) {
            info.addPara("The Pale Wake is gone. Every faction now treats you as Neutral.", Misc.getPositiveHighlightColor(), pad);
            return;
        }

        info.addSectionHeading("Infected systems", Alignment.MID, pad);
        boolean any = false;
        for (WakeState.SysInfo i : st.systems.values()) {
            if (i.infected.isEmpty()) continue;
            StarSystemAPI s = WakeState.system(i.systemId);
            if (s == null) continue;
            if (!known(st, s)) continue;
            any = true;
            int stage = st.stage(s);
            int total = WakeState.planets(s).size();
            float left = st.daysToSupernova(s);
            WakeState.DarkInfo dk = st.dark(s);
            String time = dk != null ? (dk.relight > 0f ? ", darkstar relighting (" + Math.round(dk.relight * 100f) + "%)"
                    : ", darkstar") : left >= 0f ? ", collapses in " + Math.round(left) + " days" : "";
            info.addPara("%s: stage %s (%s), %s of %s planets%s%s.", sm, stage >= 3 ? bad : h, s.getName(), "" + stage,
                    WakeState.stageName(stage), "" + i.infected.size(), "" + total, time,
                    st.hasBeacon(s) ? ", beacon installed" : "");
        }
        if (!any) info.addPara("None found yet. Follow the beacons' lights, or look for planets covered in pale haze.",
                Misc.getGrayColor(), sm);

        info.addSectionHeading("Wake Beacons", Alignment.MID, pad);
        if (st.beacons.isEmpty()) {
            info.addPara("None installed.", Misc.getGrayColor(), sm);
        }
        for (Map.Entry<String, String> e : st.beacons.entrySet()) {
            StarSystemAPI s = WakeState.system(e.getKey());
            SectorEntityToken b = Global.getSector().getEntityById(e.getValue());
            if (s == null || b == null) continue;
            float hull = st.beaconHull.getOrDefault(b.getId(), WakeConfig.BEACON_HULL);
            info.addPara("%s (%s hull): lights %s.", sm, h, s.getName(),
                    Math.round(100f * hull / WakeConfig.BEACON_HULL) + "%", Beacons.describeLights(st, b));
        }

        if (st.purgePlanetId != null) {
            SectorEntityToken p = Global.getSector().getEntityById(st.purgePlanetId);
            if (p instanceof PlanetAPI) {
                float done = st.purgeProgress.getOrDefault(p.getId(), 0f);
                info.addSectionHeading("Purge under way", Alignment.MID, pad);
                info.addPara("%s: %s of %s days. Hold orbit within %s of the planet.", sm, h, p.getName(),
                        "" + (int) done, "" + Math.round(WakeScript.purgeDays((PlanetAPI) p)), "" + (int) WakeConfig.PURGE_RANGE);
            }
        }
        if (!st.destroyedSystems.isEmpty()) {
            info.addPara("Lost to supernovas: " + String.join(", ", st.destroyedSystems) + ".", bad, pad);
        }
    }

    /**
     * Listed once the player has been there, or it is draining its star (the alerts name it). Systems only a
     * beacon's light points at stay unnamed: the lights give the direction, not the place. Debug shows all.
     */
    static boolean known(WakeState st, StarSystemAPI s) {
        return s.isEnteredByPlayer() || st.stage(s) >= 3 || WakeDebug.enabled();
    }

    public boolean shouldRemoveIntel() {
        return false;
    }

    /** Count of spore carriers the player can see right now (for the debug readout). */
    static int visibleCarriers() {
        int n = 0;
        for (CampaignFleetAPI f : Global.getSector().getPlayerFleet().getContainingLocation().getFleets()) {
            if (WakeScript.isCarrier(f) && f.getVisibilityLevelToPlayerFleet() != SectorEntityToken.VisibilityLevel.NONE) n++;
        }
        return n;
    }
}
