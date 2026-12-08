package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.Set;

/** The executive officer's briefing for the wormhole start: what's broken and what the ship can do. */
public class BriefingIntel extends BaseIntelPlugin {

    public static void add() {
        for (IntelInfoPlugin p : Global.getSector().getIntelManager().getIntel(BriefingIntel.class)) return;
        BriefingIntel i = new BriefingIntel();
        i.setImportant(true);
        Global.getSector().getIntelManager().addIntel(i, true);
    }

    public String getName() {
        return "XO's briefing";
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
        info.addPara(getName(), getTitleColor(mode), 0f);
        info.addPara("How to keep the Citadel alive", Misc.getGrayColor(), 3f);
    }

    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        Color h = Misc.getHighlightColor();
        float pad = 10f;
        float sm = 3f;
        info.addPara("We're alone and barely holding together. Here is how we get through it.", pad);
        info.addPara("Until repairs bring the hull back above %s, red alarm lights flash on her: avoid every fight "
                + "you can.", sm, Misc.getNegativeHighlightColor(),
                Math.round(com.tdso.supercapitals.campaign.arrival.CriticalAlarm.CLEAR_AT_HULL * 100f) + "%");

        info.addSectionHeading("Restoration", Alignment.MID, pad);
        info.addPara("Restoration of the wormhole damage runs every day anywhere on Restoration duty, using supplies and needing at least %s heavy "
                + "machinery as tools. Docked at a market with a spaceport that will have us (while marked by the Pale Wake, a shadow port), work goes %s "
                + "faster and the complex systems can be fixed. Beside a planet nobody has claimed, the crews also work "
                + "the planet for supplies and raw materials. Progress: Citadel Restoration.", sm, h,
                "" + (int) RestorationScript.HEAVY_MACHINERY_REQUIRED, (int) RestorationScript.DOCK_RATE + "x");

        info.addSectionHeading("If we lose her", Alignment.MID, pad);
        info.addPara("She can't be destroyed outright. If she falls, her wreck stays where she went down and no one "
                + "else can claim it. Part of the crew gets out in lifeboats. At the wreck the crews can always reboot "
                + "her; %s supplies and %s heavy machinery make it quicker. She comes back limping and running dark, "
                + "nearly invisible, until her systems are back online in a star system. The Intel screen marks "
                + "the wreck on the map.", sm, h,
                "" + (int) com.tdso.supercapitals.campaign.wreck.CitadelWreck.RECLAIM_SUPPLIES,
                "" + (int) com.tdso.supercapitals.campaign.wreck.CitadelWreck.RECLAIM_MACHINERY);

        info.addSectionHeading("Moving", Alignment.MID, pad);
        info.addPara("Red Line Jump: hold still just outside a star's corona for %s, then jump to a system "
                + "up to %s away (shorter at low combat readiness). In an emergency, jump early: the less charge, "
                + "the more likely you drop short into hyperspace, where the Citadel only makes burn %s.", sm, h,
                (int) CitadelOps.CHARGE_DAYS + " days", (int) CitadelOps.RANGE_MAX_LY + " light-years",
                "" + Math.round(5 * CitadelOps.HYPER_BURN_MULT));
        info.addPara("Stranded in hyperspace? The drive also charges inside hyperspace storms, and either jump "
                + "can be made from there. Storms can't push her off course. Flying through hyperspace tops "
                + "the drive up too: %s for every light-year.", sm, h,
                Math.round(CitadelOps.PASSIVE_CHARGE_PER_LY * 100f) + "%");
        info.addPara("Hyperspace Jump: set a course on the map, then jump the charged drive into hyperspace at that "
                + "destination. Safe within range; beyond it the odds are range / distance, and a failure falls "
                + "short and damages her systems and the drive itself.", sm);
        info.addPara("Red Line: jump range (Intel, Fleet log) draws the reachable systems on the map.", sm,
                Misc.getGrayColor());

        info.addSectionHeading("Looking ahead", Alignment.MID, pad);
        info.addPara("Launch Scout sends the scout wing up to %s to survey a system: settlements, hostiles, "
                + "salvage, asteroids. Losing it costs supplies and time.", sm, h,
                (int) CitadelOps.SCOUT_RANGE_LY + " light-years");

        info.addSectionHeading("Supplies", Alignment.MID, pad);
        info.addPara("Upkeep is heavy and we have no support fleet. Salvage everything. On Mining duty in an "
                + "asteroid belt, or beside an unclaimed terran or rocky planet, the crews mine enough to cover the "
                + "fleet's upkeep with %s to spare (repairs still cost supplies), and cut ore; a planet also gives "
                + "up its other resources. On Fuel skimming "
                + "duty they draw fuel from a gas giant or a star. Either way, Restoration away from a dock stops meanwhile.",
                sm, h, Math.round(CitadelOps.MINING_SURPLUS * 100f) + "%");

        info.addSectionHeading("While we wait", Alignment.MID, pad);
        info.addPara("Crew Duty picks one job a day: Restoration, Mining, Fuel skimming, Readiness drills (+%s CR a "
                + "day), Fabrication (spare airframes for faster fighter refits), Refining (ore and metals into supplies or heavy machinery) or Survey prep (beside a planet, "
                + "heavy machinery, then supplies, then crew are cut by half over %s at full readiness).", sm, h,
                Math.round(CitadelOps.DRILL_CR_PER_DAY * 100f) + "%", (int) CitadelOps.SURVEY_DAYS_TO_MIN + " days");
        info.addPara("Picket Screen: fighters patrol around the fleet while it holds position, up to %s sensor "
                + "range for %s supply a day. It works alongside any duty.", sm, h,
                "+" + (int) CitadelOps.PICKET_SENSOR_PERCENT + "%", "" + (int) CitadelOps.PICKET_SUPPLIES_PER_DAY);
        info.addPara("Every duty, Restoration included, works faster with more hands: full rate at minimum crew, "
                + "down to %s short-handed, up to %s with every berth filled.", sm, h,
                Math.round(CitadelOps.CREW_FACTOR_FLOOR * 100f) + "%", Math.round(CitadelOps.CREW_FACTOR_MAX * 100f) + "%");
        info.addPara("We are below minimum crew: hire more wherever anyone will deal with us.", sm, Misc.getNegativeHighlightColor());
    }

    public boolean shouldRemoveIntel() {
        return false;
    }
}
