package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainPlugin;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.impl.campaign.terrain.AsteroidBeltTerrainPlugin;
import com.fs.starfarer.api.impl.campaign.terrain.AsteroidFieldTerrainPlugin;
import com.fs.starfarer.api.impl.campaign.terrain.RingSystemTerrainPlugin;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** What the scout wing found in one system. A snapshot: fleets move on. */
public class ScoutReportIntel extends BaseIntelPlugin {

    public static final float KEEP_DAYS = 120f;

    private String systemId;
    private String systemName;
    private List<String> planets = new ArrayList<>();
    private List<String> settlements = new ArrayList<>();
    private int asteroidSites;
    private int salvage;
    private int hostileFleets;
    private int otherFleets;

    public static ScoutReportIntel forSystem(StarSystemAPI sys) {
        for (IntelInfoPlugin p : Global.getSector().getIntelManager().getIntel(ScoutReportIntel.class)) {
            ScoutReportIntel r = (ScoutReportIntel) p;
            if (sys.getId().equals(r.systemId) && !r.isEnding() && !r.isEnded()) return r;
        }
        return null;
    }

    public static void file(StarSystemAPI sys, CampaignFleetAPI scout) {
        ScoutReportIntel old = forSystem(sys);
        if (old != null) old.endImmediately();
        ScoutReportIntel r = new ScoutReportIntel();
        r.systemId = sys.getId();
        r.systemName = sys.getBaseName();
        for (PlanetAPI p : sys.getPlanets()) {
            if (p.isStar()) {
                r.planets.add(p.getName() + ": " + p.getTypeNameWithWorldLowerCase() + " (star)");
                continue;
            }
            MarketAPI m = p.getMarket();
            String hazard = m == null ? "" : ", hazard " + Math.round(m.getHazardValue() * 100f) + "%";
            r.planets.add(p.getName() + ": " + p.getTypeNameWithWorldLowerCase() + hazard);
        }
        for (MarketAPI m : Misc.getMarketsInLocation(sys)) {
            if (m.isPlanetConditionMarketOnly()) continue;
            String rel = m.getFaction().isHostileTo(Factions.PLAYER) ? "hostile" : "not hostile";
            r.settlements.add(m.getName() + " (" + m.getFaction().getDisplayName() + ", size " + m.getSize()
                    + ", " + rel + (m.hasSpaceport() ? ", spaceport" : "") + ")");
        }
        for (CampaignTerrainAPI t : sys.getTerrainCopy()) {
            CampaignTerrainPlugin p = t.getPlugin();
            if (p instanceof AsteroidBeltTerrainPlugin || p instanceof AsteroidFieldTerrainPlugin
                    || p instanceof RingSystemTerrainPlugin) r.asteroidSites++;
        }
        for (SectorEntityToken e : sys.getAllEntities()) {
            if (e.hasTag(Tags.SALVAGEABLE)) r.salvage++;
        }
        for (CampaignFleetAPI f : sys.getFleets()) {
            if (f == scout || f.isPlayerFleet()) continue;
            if (f.getFaction().isHostileTo(Factions.PLAYER)) r.hostileFleets++;
            else r.otherFleets++;
        }
        Global.getSector().getIntelManager().addIntel(r, false);
        r.endAfterDelay(KEEP_DAYS);
    }

    public String getName() {
        return "Scout report: " + systemName;
    }

    public String getIcon() {
        return "graphics/icons/abilities/remote_survey.png";
    }

    public Set<String> getIntelTags(SectorMapAPI map) {
        Set<String> tags = super.getIntelTags(map);
        tags.add(Tags.INTEL_EXPLORATION);
        tags.add(Tags.INTEL_FLEET_LOG);
        return tags;
    }

    public SectorEntityToken getMapLocation(SectorMapAPI map) {
        StarSystemAPI sys = ScoutMission.findSystem(systemId);
        return sys == null ? null : sys.getHyperspaceAnchor();
    }

    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        info.addPara(getName(), getTitleColor(mode), 0f);
        Color g = Misc.getGrayColor();
        Color h = Misc.getHighlightColor();
        info.addPara("%s hostile fleets, %s salvage targets", 3f, g, h, "" + hostileFleets, "" + salvage);
    }

    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        Color h = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        float pad = 10f;
        info.addPara("Filed %s days ago. Fleets move on; treat the fleet count as a snapshot.", pad,
                Misc.getGrayColor(), h, "" + (int) getDaysSincePlayerVisible());
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        StarSystemAPI sys = ScoutMission.findSystem(systemId);
        if (fleet != null && sys != null) {
            info.addPara("Distance from the fleet: %s.", pad, h,
                    String.format("%.1f light-years", CitadelOps.distanceLY(fleet, sys)));
        }
        info.addPara("Hostile fleets seen: %s. Other fleets: %s.", 3f, hostileFleets > 0 ? bad : h,
                "" + hostileFleets, "" + otherFleets);
        info.addPara("Salvage targets: %s. Asteroid belts, fields and rings (mining): %s.", 3f, h,
                "" + salvage, "" + asteroidSites);
        info.addSectionHeading("Settlements", com.fs.starfarer.api.ui.Alignment.MID, pad);
        if (settlements.isEmpty()) info.addPara("None.", 3f);
        for (String s : settlements) info.addPara(s, 3f);
        info.addSectionHeading("Bodies (preliminary survey)", com.fs.starfarer.api.ui.Alignment.MID, pad);
        for (String p : planets) info.addPara(p, 3f);
    }

    public boolean shouldRemoveIntel() {
        return isEnded();
    }
}
