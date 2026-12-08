package com.tdso.supercapitals.combat;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.BaseHullMod;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipAPI.HullSize;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Stats;
import com.fs.starfarer.api.ui.Alignment;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;
import com.tdso.supercapitals.campaign.Restoration;

import java.awt.Color;

/**
 * Citadel Command Systems: a visible built-in hullmod. It is the one place that explains everything
 * unusual about the Citadel, in the refit screen and the ship tooltip. It also carries two campaign
 * effects: survey prep (lower survey costs) and spare airframes (faster fighter refits in battle).
 */
public class TdsoCitadelCommand extends BaseHullMod {

    private static final String AIRFRAMES_USED_KEY = "tdso_airframes_used";

    /** CitadelOps, but only for the player's own Citadel in a live campaign; null otherwise. */
    private static CitadelOps opsFor(String memberId) {
        try {
            if (memberId == null || Global.getSector() == null) return null;
            CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
            if (fleet == null) return null;
            FleetMemberAPI c = CitadelOps.findCitadel(fleet);
            if (c == null || !memberId.equals(c.getId())) return null;
            return CitadelOps.peek();
        } catch (Throwable t) {
            return null;
        }
    }

    @Override
    public void applyEffectsBeforeShipCreation(HullSize hullSize, MutableShipStatsAPI stats, String id) {
        FleetMemberAPI member = stats.getFleetMember();
        CitadelOps ops = opsFor(member == null ? null : member.getId());
        if (ops == null) return;
        if (ops.surveySuppliesReduction > 0f) {
            stats.getDynamic().getMod(Stats.getSurveyCostReductionId(Commodities.SUPPLIES))
                    .modifyFlat(id, ops.surveySuppliesReduction);
        }
        if (ops.surveyMachineryReduction > 0f) {
            stats.getDynamic().getMod(Stats.getSurveyCostReductionId(Commodities.HEAVY_MACHINERY))
                    .modifyFlat(id, ops.surveyMachineryReduction);
        }
        if (ops.airframes > 0) {
            stats.getFighterRefitTimeMult().modifyMult(id, CitadelOps.AIRFRAME_REFIT_TIME_MULT);
            stats.getDynamic().getStat(Stats.REPLACEMENT_RATE_DECREASE_MULT)
                    .modifyMult(id, CitadelOps.AIRFRAME_REPLACEMENT_DECREASE_MULT);
        }
    }

    /** Each campaign battle the Citadel fights in uses up some spare airframes, once. */
    @Override
    public void advanceInCombat(ShipAPI ship, float amount) {
        CombatEngineAPI engine = Global.getCombatEngine();
        if (engine == null || !engine.isInCampaign() || ship.getOwner() != 0) return;
        if (engine.getCustomData().containsKey(AIRFRAMES_USED_KEY)) return;
        engine.getCustomData().put(AIRFRAMES_USED_KEY, Boolean.TRUE);
        CitadelOps ops = opsFor(ship.getFleetMemberId());
        if (ops == null || ops.airframes <= 0) return;
        int used = Math.min(ops.airframes, CitadelOps.AIRFRAMES_PER_BATTLE);
        ops.airframes -= used;
        Global.getLogger(TdsoCitadelCommand.class).info("tdso: battle used " + used + " spare airframes, "
                + ops.airframes + " left");
    }

    @Override
    public boolean shouldAddDescriptionToTooltip(HullSize hullSize, ShipAPI ship, boolean isForModSpec) {
        return true;
    }

    @Override
    public void addPostDescriptionSection(TooltipMakerAPI t, HullSize hullSize, ShipAPI ship, float width,
                                          boolean isForModSpec) {
        Color h = Misc.getHighlightColor();
        Color g = Misc.getGrayColor();
        float pad = 10f;
        float sm = 3f;

        t.addSectionHeading("In battle", Alignment.MID, pad);
        t.addPara("No shield. A massively reinforced hull and armor take the hits instead.", pad);
        t.addPara("- Damage Control Parties patch armor back up to %s and hull up to %s during the fight, "
                + "more slowly while under fire.", sm, h,
                Math.round(TdsoDamageControl.ARMOR_CAP * 100f) + "%", Math.round(TdsoDamageControl.HULL_CAP * 100f) + "%");
        t.addPara("- Magazine Resupply restocks the missile launchers with %s of their ammunition every %s.",
                sm, h, Math.round(TdsoMagazineResupply.FRACTION * 100f) + "%",
                (int) TdsoMagazineResupply.INTERVAL + " seconds");
        t.addPara("- Two nuclear torpedo tubes, fired by hand. Each reloads one torpedo every %s.", sm, h,
                "90 seconds");
        t.addPara("- Flak batteries shoot down missiles and fighters on their own. Hold right-click for a "
                + "Flak Barrage: a sustained stream of flak toward the cursor, from a magazine that refills "
                + "while it rests.", sm);
        t.addPara("- Siege Drive (ship system): after a %s wind-up, a straight-line surge forward for %s. No "
                + "turning while it runs; brakes hard afterwards; %s to recover.", sm, h,
                "5 second", "20 seconds", "40 seconds");
        t.addPara("- Sixteen launch bays.", sm);

        t.addSectionHeading("In the campaign", Alignment.MID, pad);
        t.addPara("- Red Line Jump: charge for %s just outside a star's corona, then jump straight to a "
                + "system up to %s away (%s at half combat readiness or less). Each jump costs %s CR. "
                + "Emergency jumps from %s charge can fall short.", sm, h,
                (int) CitadelOps.CHARGE_DAYS + " days", (int) CitadelOps.RANGE_MAX_LY + " light-years",
                (int) CitadelOps.RANGE_MIN_LY + "", Math.round(CitadelOps.JUMP_CR_COST * 100f) + "%",
                Math.round(CitadelOps.EMERGENCY_MIN_CHARGE * 100f) + "%");
        t.addPara("- Built for its own drive, the Citadel crawls in hyperspace: burn %s at most.", sm, h,
                "" + Math.round(5 * CitadelOps.HYPER_BURN_MULT));
        t.addPara("- Launch Scout: a scout wing surveys a system up to %s away and files a report.", sm, h,
                (int) CitadelOps.SCOUT_RANGE_LY + " light-years");
        t.addPara("- Crew Duty: the crews work one job a day. Restoration (repairs damaged Wormhole Tech; away from a dock only on this "
                + "duty; beside an unclaimed planet the crews also work it for upkeep and raw materials, at a risk of fatal accidents), Mining (in asteroids or beside an unclaimed terran or rocky planet: covers upkeep plus %s, not repairs, and cuts ore; a planet also yields its other resources), Fuel skimming, Readiness drills, Fabrication of spare "
                + "airframes, Refining (ore and metals into supplies or heavy machinery), or Survey prep (heavy machinery, then supplies, then crew are cut by half: "
                + "%s at full fleet readiness, longer below it).", sm, h,
                Math.round(CitadelOps.MINING_SURPLUS * 100f) + "%", (int) CitadelOps.SURVEY_DAYS_TO_MIN + " days");
        t.addPara("- Spare airframes: while any are racked, the bays refit fighters %s faster in battle. Each "
                + "battle uses %s.", sm, h, Math.round((1f - CitadelOps.AIRFRAME_REFIT_TIME_MULT) * 100f) + "%",
                "" + CitadelOps.AIRFRAMES_PER_BATTLE);
        t.addPara("- Picket Screen: while holding position in a system, fighters patrol around the fleet: up "
                + "to %s sensor range for %s supply a day.", sm, h, "+" + (int) CitadelOps.PICKET_SENSOR_PERCENT + "%",
                "" + (int) CitadelOps.PICKET_SUPPLIES_PER_DAY);
        t.addPara("- Scuttle (in battle): press %s twice to set her reactors and nuclear magazines to go up "
                + "together in %s; press it again to abort. The blast covers about a quarter of the battlefield and "
                + "destroys nearly everything near her, friend or foe. She is lost, and her wreck stays behind.",
                sm, h, "K", (int) TdsoScuttlePlugin.BUILD_SECONDS + " seconds");
        t.addSectionHeading("If she falls", Alignment.MID, pad);
        t.addPara("The Citadel is never simply lost. Her wreck stays where she fell, and nothing in this galaxy "
                + "can recover, board or salvage her. About %s of her crew escape in lifeboats that join the fleet "
                + "(if the whole fleet is lost, you start again in those lifeboats, near the wreck). Return to the "
                + "wreck to reboot the same ship: always possible, better with %s supplies and %s heavy machinery. She "
                + "comes back terminal, limping and nearly invisible, until her systems are back online in a star "
                + "system.", sm, h,
                Math.round(com.tdso.supercapitals.campaign.wreck.CitadelWreck.SURVIVOR_FRACTION * 100f) + "%",
                "" + (int) com.tdso.supercapitals.campaign.wreck.CitadelWreck.RECLAIM_SUPPLIES,
                "" + (int) com.tdso.supercapitals.campaign.wreck.CitadelWreck.RECLAIM_MACHINERY);
        t.addPara("These are on the ability bar. The Intel screen (Fleet log) shows the jump range on the map "
                + "and each scout report.", g, sm);

        CampaignFleetAPI fleet = null;
        try {
            if (Global.getSector() != null) fleet = Global.getSector().getPlayerFleet();
        } catch (Throwable ignored) {
        }
        CitadelOps ops = fleet == null ? null : (CitadelOps) Global.getSector().getPersistentData().get(CitadelOps.PERSIST_KEY);
        if (fleet != null && ops != null && CitadelOps.findCitadel(fleet) != null) {
            t.addSectionHeading("Status", Alignment.MID, pad);
            t.addPara("Jump drive charge: %s. Range at current readiness: %s.", sm, h,
                    Math.round(ops.chargeFraction() * 100f) + "%",
                    String.format("%.1f light-years", CitadelOps.fullRangeLY(fleet)));
            String scout = ops.isScoutOut() ? "out" : ops.scoutCooldown > 0f
                    ? "ready in " + (int) Math.ceil(ops.scoutCooldown) + " days" : "ready";
            t.addPara("Scout wing: %s.", sm, h, scout);
            t.addPara("Crew duty: %s. Spare airframes: %s / %s.", sm, h, CitadelOps.dutyName(ops.duty()),
                    "" + ops.airframes, "" + CitadelOps.AIRFRAMES_MAX);
        }
        Restoration r = ship == null ? null : Restoration.forMember(ship.getFleetMemberId());
        if (r != null) {
            t.addPara("Wormhole Tech: %s systems damaged, %s of them offline. See Citadel Restoration on the Intel "
                    + "screen.", pad, Misc.getNegativeHighlightColor(), "" + r.offlineCount(), "" + r.offlineSystems());
        }
    }
}
