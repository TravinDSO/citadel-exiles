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

    public static final String POPUP =
            "XO's briefing\n\n"
            + "We're alone, Commander, and badly hurt. Armor is under half, most of the bays are wrecked, and the "
            + "Siege Drive, the nuclear tubes and the extended racks are dead.\n\n"
            + "Crews are already at work restoring her with supplies and heavy machinery. The complex systems need "
            + "a dock with a spaceport. Watch supplies: we are a long way from anywhere.\n\n"
            + "The jump drive works. Hold still just outside a star's corona for a week to charge it, then jump to "
            + "any system inside the red line. Send the scout wing ahead first.\n\n"
            + "While we wait, Crew Duty sets what the crews work on: Restoration, mining, fuel skimming, drills, "
            + "spare airframes or survey prep. Restoration away from a dock only happens on Restoration duty. Picket Screen puts "
            + "fighters out around us for longer sensor range while we hold position.\n\n"
            + "Everything is on the ability bar. The full briefing, the Restoration queue and the jump range map are on "
            + "the Intel screen under Fleet log. The ship's Citadel Command Systems hullmod sums up what she can do.";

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
        info.addPara("We're alone and badly hurt. Here is how we get through it.", pad);

        info.addSectionHeading("Restoration", Alignment.MID, pad);
        info.addPara("Restoration of the wormhole damage runs every day anywhere on Restoration duty, using supplies and needing at least %s heavy "
                + "machinery as tools. Docked at a friendly or neutral market with a spaceport, work goes %s "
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
        info.addPara("Red Line: jump range (Intel, Fleet log) draws the reachable systems on the map.", sm,
                Misc.getGrayColor());

        info.addSectionHeading("Looking ahead", Alignment.MID, pad);
        info.addPara("Launch Scout sends the scout wing up to %s to survey a system: settlements, hostiles, "
                + "salvage, asteroids. Losing it costs supplies and time.", sm, h,
                (int) CitadelOps.SCOUT_RANGE_LY + " light-years");

        info.addSectionHeading("Supplies", Alignment.MID, pad);
        info.addPara("Upkeep is heavy and we have no support fleet. Salvage everything. On Mining duty in an "
                + "asteroid belt the crews mine enough to cover the fleet's upkeep with %s to spare (repairs still cost supplies); on Fuel skimming "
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
        info.addPara("Hire crew at any market: we are below minimum.", sm, Misc.getNegativeHighlightColor());
    }

    public boolean shouldRemoveIntel() {
        return false;
    }
}
