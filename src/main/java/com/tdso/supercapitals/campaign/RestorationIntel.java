package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.comm.IntelInfoPlugin;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.SectorMapAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.List;
import java.util.Set;

/** Intel screen entry for every Citadel's Wormhole Tech repairs. Saved with the game; it stays for good. */
public class RestorationIntel extends BaseIntelPlugin {

    public static RestorationIntel get() {
        for (IntelInfoPlugin p : Global.getSector().getIntelManager().getIntel(RestorationIntel.class)) {
            return (RestorationIntel) p;
        }
        return null;
    }

    /** Adds the entry if it is missing (older saves ended it once the wormhole damage was repaired). */
    public static void ensure() {
        try {
            RestorationIntel intel = get();
            if (intel != null && (intel.isEnding() || intel.isEnded())) {
                Global.getSector().getIntelManager().removeIntel(intel);
                intel = null;
            }
            if (intel == null) Global.getSector().getIntelManager().addIntel(new RestorationIntel(), true);
        } catch (Throwable t) {
            Global.getLogger(RestorationIntel.class).warn("tdso: could not add the restoration intel", t);
        }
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

    private static int offlineInFleet() {
        int n = 0;
        for (Restoration r : Restoration.inFleet(Global.getSector().getPlayerFleet())) n += r.offlineCount();
        return n;
    }

    public void createIntelInfo(TooltipMakerAPI info, ListInfoMode mode) {
        Color c = getTitleColor(mode);
        info.addPara(getName(), c, 0f);
        int n = offlineInFleet();
        if (n == 0) {
            info.addPara("All Wormhole Tech systems online", Misc.getGrayColor(), 3f);
        } else {
            info.addPara("%s systems damaged", 3f, Misc.getGrayColor(), Misc.getHighlightColor(), "" + n);
        }
    }

    public void createSmallDescription(TooltipMakerAPI info, float width, float height) {
        Color h = Misc.getHighlightColor();
        Color g = Misc.getGrayColor();
        float pad = 10f;
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();

        info.addPara("Each Citadel's Wormhole Tech (fighter bays, Damage Control Parties, Magazine Resupply, "
                + "expanded missile racks, nuclear torpedo tubes and the Siege Drive) can be knocked offline by "
                + "heavy battle damage, and much of it by losing the ship. Exposed systems like the fighter bays "
                + "fail first; armored ones like the Siege Drive rarely, and systems can fail mid-battle. Deploying "
                + "her at low combat readiness makes it worse.", pad);
        info.addPara("A damaged system keeps working, weaker, once its repair is %s done; below that it is offline. "
                + "Only her own crews can repair Wormhole Tech: no yard, credits or hull restoration fixes it.", 3f, h,
                Math.round(WormholeTechConfig.offlineBelow() * 100f) + "%");
        info.addPara("In the field: anywhere, while Crew Duty is set to Restoration. Need %s heavy machinery as tools and use %s supplies a day.",
                pad, h, "" + (int) RestorationScript.HEAVY_MACHINERY_REQUIRED,
                "" + (int) RestorationScript.SUPPLIES_PER_WORK_DAY);
        info.addPara("Docked: orbit a market with a spaceport that will have us (not hostile, or a shadow port while marked). Work goes %s faster for %s supplies a "
                + "day, and no machinery is needed. Systems marked [dock] can only be repaired there.",
                3f, h, (int) RestorationScript.DOCK_RATE + "x",
                "" + (int) (RestorationScript.DOCK_SUPPLIES_PER_WORK_DAY * RestorationScript.DOCK_RATE));
        info.addPara("Hull, armor and combat readiness repair the normal way (the game's own repairs), using supplies. Hire crew at any market.", 3f, g);

        boolean any = false;
        if (fleet != null) {
            for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
                if (!CitadelOps.isCitadel(m)) continue;
                any = true;
                info.addSectionHeading(m.getShipName(), Alignment.MID, pad);
                Restoration r = Restoration.forMember(m.getId());
                if (r == null) {
                    info.addPara("All Wormhole Tech systems online.", Misc.getPositiveHighlightColor(), 3f);
                    continue;
                }
                info.addPara("%s", 3f, h, r.status == null || r.status.isEmpty() ? "Repairs start tomorrow." : r.status);
                String first = r.priorityName();
                info.addPara("Repair order: %s. Change it with Crew Duty, Repair first.", 3f, g, h,
                        first == null ? "standard" : first + " first");
                List<Restoration.Job> jobs = r.jobs;
                for (Restoration.Job j : jobs) {
                    if (j.done) continue;
                    String where = (j.needsDock ? " [dock]" : "") + (Restoration.matches(j, r.priority) ? " [first]" : "");
                    info.addPara(j.name + where + ": %s, %s repaired", 3f, h, r.stateOf(j),
                            Math.round(j.fraction() * 100f) + "%");
                }
            }
        }
        if (!any) info.addPara("No Citadel in the fleet.", g, pad);
    }

    public boolean shouldRemoveIntel() {
        return false;
    }
}
