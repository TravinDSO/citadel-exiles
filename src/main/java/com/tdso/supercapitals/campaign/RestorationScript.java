package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;

/**
 * Works the Citadel's repair queue once per in-game day.
 *
 * Field (anywhere): needs HEAVY_MACHINERY_REQUIRED heavy machinery in cargo as tools,
 * spends SUPPLIES_PER_WORK_DAY supplies per day and wears out a little machinery.
 * Docked (orbiting a non-hostile market with a spaceport): DOCK_RATE times faster, no
 * machinery needed, DOCK_SUPPLIES_PER_WORK_DAY per day of work done, and only there can
 * dock-only jobs be worked.
 *
 * Saved with the game (XStream): keep the class name and fields stable.
 */
public class RestorationScript implements EveryFrameScript {

    public static final float HEAVY_MACHINERY_REQUIRED = 20f;
    public static final float HEAVY_MACHINERY_WEAR_PER_DAY = 0.25f;
    public static final float SUPPLIES_PER_WORK_DAY = 5f;
    /** Docked, the yard's own stores and tools make each day of work cheaper. */
    public static final float DOCK_SUPPLIES_PER_WORK_DAY = 3f;
    public static final float DOCK_RATE = 3f;
    public static final float DOCK_RANGE = 400f; // beyond the entity's radius

    private float dayAccumulator = 0f;
    private boolean done = false;

    public boolean isDone() {
        return done;
    }

    public boolean runWhilePaused() {
        return false;
    }

    public void advance(float amount) {
        if (done) return;
        dayAccumulator += Global.getSector().getClock().convertToDays(amount);
        if (dayAccumulator < 1f) return;
        dayAccumulator -= 1f;
        tick();
    }

    private void tick() {
        Restoration r = Restoration.get();
        if (r == null || r.complete) {
            done = true;
            return;
        }
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        FleetMemberAPI member = findMember(fleet, r.memberId);
        if (member == null) {
            r.status = "The Citadel is not in your fleet. Restoration is paused.";
            return;
        }

        MarketAPI dock = findDock(fleet);
        boolean docked = dock != null;
        Restoration.Job job = r.pickJob(docked);
        if (job == null) {
            r.status = r.hasDockOnlyLeft()
                    ? "Restoration in the field is finished. The remaining systems need a dock with a spaceport."
                    : "All repairs are finished.";
            return;
        }

        CitadelOps ops = CitadelOps.peek();
        if (ops != null && ops.terminal) {
            r.status = "Restoration paused: her systems are offline after the reboot.";
            return;
        }
        if (!docked && ops != null && !CitadelOps.DUTY_REPAIRS.equals(ops.duty())) {
            r.status = "Restoration paused: the crews are on " + CitadelOps.dutyName(ops.duty()).toLowerCase()
                    + " duty. Set Crew Duty to Restoration to resume, or dock.";
            return;
        }
        CargoAPI cargo = fleet.getCargo();
        // More hands work faster and use supplies faster; a job costs the same in all.
        float crew = CitadelOps.crewFactor(fleet);
        float rate = (docked ? DOCK_RATE : 1f) * crew;
        if (!docked && cargo.getCommodityQuantity(Commodities.HEAVY_MACHINERY) < HEAVY_MACHINERY_REQUIRED) {
            r.status = "Restoration halted: crews need at least " + (int) HEAVY_MACHINERY_REQUIRED
                    + " heavy machinery as tools.";
            return;
        }
        float supplies = docked ? DOCK_SUPPLIES_PER_WORK_DAY * rate : SUPPLIES_PER_WORK_DAY * crew;
        if (cargo.getSupplies() < supplies) {
            r.status = "Restoration halted: out of supplies.";
            return;
        }
        cargo.removeSupplies(supplies);
        if (!docked) cargo.removeCommodity(Commodities.HEAVY_MACHINERY, HEAVY_MACHINERY_WEAR_PER_DAY);

        job.progress += rate;
        r.status = (docked ? "Restoration at " + dock.getName() + ": " : "Restoration in the field: ")
                + job.name + ", " + Math.round(job.fraction() * 100f) + "% (crew output " + Math.round(crew * 100f) + "%)";

        if (job.progress >= job.workDays) {
            job.done = true;
            message(job.name + " restored on the Citadel.", Misc.getPositiveHighlightColor());
            if (r.allDone()) finish(r, member);
            member.updateStats();
            fleet.getFleetData().setSyncNeeded();
        }
    }

    private void finish(Restoration r, FleetMemberAPI member) {
        r.complete = true;
        r.status = "All repairs are finished. The Citadel is whole again.";
        member.getVariant().removePermaMod(Restoration.HULLMOD);
        message("The Citadel is fully restored. Wormhole damage repaired.", Misc.getPositiveHighlightColor());
        RestorationIntel intel = RestorationIntel.get();
        if (intel != null) intel.endAfterDelay(7f);
        done = true;
    }

    private static FleetMemberAPI findMember(CampaignFleetAPI fleet, String id) {
        if (fleet == null || id == null) return null;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (id.equals(m.getId())) return m;
        }
        return null;
    }

    /** A non-hostile market with a spaceport whose entity the fleet is orbiting. */
    public static MarketAPI findDock(CampaignFleetAPI fleet) {
        if (fleet == null) return null;
        LocationAPI loc = fleet.getContainingLocation();
        if (loc == null || loc.isHyperspace()) return null;
        for (SectorEntityToken e : loc.getAllEntities()) {
            MarketAPI m = e.getMarket();
            if (m == null || m.isPlanetConditionMarketOnly() || !m.hasSpaceport()) continue;
            if (m.getFaction() != null && m.getFaction().isHostileTo(Factions.PLAYER)) continue;
            if (Misc.getDistance(fleet, e) <= e.getRadius() + DOCK_RANGE) return m;
        }
        return null;
    }

    private static void message(String text, Color color) {
        Global.getSector().getCampaignUI().addMessage(text, color);
    }
}
