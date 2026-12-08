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
 * Works every Citadel's Wormhole Tech repair queue once per in-game day.
 *
 * Field (anywhere): needs HEAVY_MACHINERY_REQUIRED heavy machinery in cargo as tools,
 * spends SUPPLIES_PER_WORK_DAY supplies per day and wears out a little machinery.
 * Docked (orbiting a market with a spaceport that will have her, see Signature.welcomes): DOCK_RATE times faster, no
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
    /** Pre-v0.16 the script ended when the wormhole damage was repaired. Now it runs for good. */
    private boolean done = false;

    public boolean isDone() {
        return false;
    }

    public boolean runWhilePaused() {
        return false;
    }

    public void advance(float amount) {
        dayAccumulator += Global.getSector().getClock().convertToDays(amount);
        if (dayAccumulator < 1f) return;
        dayAccumulator -= 1f;
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        for (Restoration r : Restoration.registry().values()) {
            if (r.offlineCount() == 0) continue;
            FleetMemberAPI member = findMember(fleet, r.memberId);
            if (member == null) {
                com.tdso.supercapitals.campaign.wreck.CitadelWreck w = com.tdso.supercapitals.campaign.wreck.CitadelWreck.get();
                boolean wrecked = w != null && w.member != null && r.memberId.equals(w.member.getId());
                if (!wrecked) r.status = "Not in your fleet. Repairs are paused.";
                continue;
            }
            r.shipName = member.getShipName();
            tick(fleet, r, member);
        }
    }

    /** One day of work on one Citadel. Each Citadel's own crews work her queue. */
    private void tick(CampaignFleetAPI fleet, Restoration r, FleetMemberAPI member) {
        MarketAPI dock = findDock(fleet);
        boolean docked = dock != null;
        Restoration.Job job = r.pickJob(docked);
        if (job == null) {
            r.status = "Field repairs are finished. The remaining systems need a dock with a spaceport.";
            return;
        }

        CitadelOps ops = CitadelOps.peek();
        if (ops != null && ops.terminal) {
            r.status = "Repairs paused: her systems are offline after the reboot.";
            return;
        }
        if (!docked && member.isMothballed()) {
            r.status = "Mothballed: repairs only continue at a dock.";
            return;
        }
        if (!docked && ops != null && !CitadelOps.DUTY_REPAIRS.equals(ops.duty())) {
            r.status = "Repairs paused: the crews are on " + CitadelOps.dutyName(ops.duty()).toLowerCase()
                    + " duty. Set Crew Duty to Restoration to resume, or dock.";
            return;
        }
        CargoAPI cargo = fleet.getCargo();
        // More hands work faster and use supplies faster; a job costs the same in all.
        float crew = CitadelOps.crewFactor(fleet);
        float rate = (docked ? DOCK_RATE : 1f) * crew;
        if (!docked && cargo.getCommodityQuantity(Commodities.HEAVY_MACHINERY) < HEAVY_MACHINERY_REQUIRED) {
            r.status = "Repairs halted: crews need at least " + (int) HEAVY_MACHINERY_REQUIRED
                    + " heavy machinery as tools.";
            return;
        }
        float supplies = docked ? DOCK_SUPPLIES_PER_WORK_DAY * rate : SUPPLIES_PER_WORK_DAY * crew;
        if (cargo.getSupplies() < supplies) {
            r.status = "Repairs halted: out of supplies.";
            return;
        }
        cargo.removeSupplies(supplies);
        if (!docked) cargo.removeCommodity(Commodities.HEAVY_MACHINERY, HEAVY_MACHINERY_WEAR_PER_DAY);

        boolean capped = !docked && job.needsDock;   // the jump drive, worked up to its field cap
        job.progress += rate;
        if (capped && job.fraction() >= Restoration.jumpDriveFieldCap()) {
            job.progress = job.workDays * Restoration.jumpDriveFieldCap();
            message(job.name + " back online at " + Math.round(Restoration.jumpDriveFieldCap() * 100f) + "% on the "
                    + member.getShipName() + ". A dock can finish the repair.", Misc.getPositiveHighlightColor());
        }
        r.status = (docked ? "Repairs at " + dock.getName() + ": " : "Repairs in the field: ")
                + job.name + ", " + Math.round(job.fraction() * 100f) + "% (crew output " + Math.round(crew * 100f) + "%)";
        if (r.priorityWaitsForDock(docked)) r.status += ". " + r.priorityName() + " (repair first) needs a dock";

        if (job.progress >= job.workDays) {
            job.done = true;
            r.prune();
            message(job.name + " back online on the " + member.getShipName() + ".", Misc.getPositiveHighlightColor());
            if (r.allDone()) {
                r.status = "All Wormhole Tech systems are online.";
                message("Every Wormhole Tech system on the " + member.getShipName() + " is back online.",
                        Misc.getPositiveHighlightColor());
            }
            member.updateStats();
            fleet.getFleetData().setSyncNeeded();
        }
    }

    private static FleetMemberAPI findMember(CampaignFleetAPI fleet, String id) {
        if (fleet == null || id == null) return null;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (id.equals(m.getId())) return m;
        }
        return null;
    }

    /** A market with a spaceport that will have her (Signature.welcomes) whose entity the fleet is orbiting. */
    public static MarketAPI findDock(CampaignFleetAPI fleet) {
        if (fleet == null) return null;
        LocationAPI loc = fleet.getContainingLocation();
        if (loc == null || loc.isHyperspace()) return null;
        for (SectorEntityToken e : loc.getAllEntities()) {
            MarketAPI m = e.getMarket();
            if (m == null || m.isPlanetConditionMarketOnly() || !m.hasSpaceport()) continue;
            if (!Signature.welcomes(m)) continue;
            if (Misc.getDistance(fleet, e) <= e.getRadius() + DOCK_RANGE) return m;
        }
        return null;
    }

    private static void message(String text, Color color) {
        com.tdso.supercapitals.campaign.ui.CitadelLog.post(text, color);
    }
}
