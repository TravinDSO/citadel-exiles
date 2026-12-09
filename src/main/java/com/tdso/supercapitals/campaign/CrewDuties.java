package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.SurveyPluginImpl;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.util.Misc;

import java.util.Map;

/**
 * The Citadel's crews work one duty a day. Restoration is handled by RestorationScript (which only
 * does field work while the duty is Restoration); everything else is worked here, once per day.
 */
public final class CrewDuties {

    private CrewDuties() {
    }

    public static void daily(CampaignFleetAPI fleet, CitadelOps ops) {
        FleetMemberAPI citadel = CitadelOps.findCitadel(fleet);
        if (citadel == null) return;
        CargoAPI cargo = fleet.getCargo();
        String duty = ops.duty();
        ops.surveyMiningActive = false;
        ops.refineDigging = false;
        if (ops.terminal) {
            ops.miningActive = false;
            ops.planetMiningActive = false;
            ops.dutyStatus = com.tdso.supercapitals.campaign.wreck.Terminal.status(fleet, ops)
                    + " Crew duties resume once she is back online.";
            return;
        }

        if (CitadelOps.DUTY_REPAIRS.equals(duty)) {
            String st = Restoration.fleetStatus(fleet);
            ops.dutyStatus = st.isEmpty() ? "All Wormhole Tech systems are online. The crews stand by." : st;
            ops.dutyStatus += PlanetMining.daily(fleet, ops);
        } else {
            ops.planetMiningActive = false;
        }
        if (CitadelOps.DUTY_REPAIRS.equals(duty)) {
            // handled above
        } else if (CitadelOps.DUTY_MINING.equals(duty)) {
            mine(fleet, ops, cargo);
        } else if (CitadelOps.DUTY_SKIMMING.equals(duty)) {
            skim(fleet, ops, cargo);
        } else if (CitadelOps.DUTY_DRILLS.equals(duty)) {
            if (CitadelOps.sysStrength(fleet, Restoration.DRILL_HALL) <= 0f) {
                ops.dutyStatus = "Drills halted: the drill hall is offline. Repair it under Restoration.";
            } else {
                drill(ops, cargo, citadel, CitadelOps.crewFactor(fleet));
            }
        } else if (CitadelOps.DUTY_FABRICATION.equals(duty)) {
            fabricate(ops, cargo, CitadelOps.crewFactor(fleet));
        } else if (CitadelOps.DUTY_SURVEY.equals(duty)) {
            surveyPrep(fleet, ops);
        } else if (CitadelOps.DUTY_REFINE_SUPPLIES.equals(duty)) {
            Refinery.daily(fleet, ops, cargo, false);
        } else if (CitadelOps.DUTY_REFINE_MACHINERY.equals(duty)) {
            Refinery.daily(fleet, ops, cargo, true);
        } else if (CitadelOps.DUTY_BEACON.equals(duty)) {
            buildBeacon(ops, cargo, CitadelOps.crewFactor(fleet));
        }
        updateSurveyReduction(fleet, ops, citadel);
    }

    /** What a survey of the planet would cost right now: supplies, heavy machinery, crew. */
    public static int[] surveyCostNow(CampaignFleetAPI fleet, PlanetAPI p) {
        try {
            SurveyPluginImpl s = new SurveyPluginImpl();
            s.init(fleet, p);
            // Crew and machinery are "required"; supplies are "consumed", a separate list.
            Map<String, Integer> r = s.getRequired();
            Map<String, Integer> c = s.getConsumed();
            return new int[]{c.getOrDefault(Commodities.SUPPLIES, 0), r.getOrDefault(Commodities.HEAVY_MACHINERY, 0),
                    r.getOrDefault(Commodities.CREW, 0)};
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * What the survey would cost with none of the Citadel's prep: the game's own formulas, with our machinery
     * and supplies reductions and our crew multiplier taken back out. Same order as surveyCostNow.
     */
    public static int[] surveyCostBase(CampaignFleetAPI fleet, CitadelOps ops, PlanetAPI p) {
        try {
            SurveyPluginImpl s = new SurveyPluginImpl();
            s.init(fleet, p);
            s.getCostMult().unmodify(CREW_MULT_ID);
            float mult = s.getCostMult().getModifiedValue();
            boolean ext = Misc.isExtended();
            float hmExt = ext ? Global.getSettings().getFloat("ext_surveyMachineryMult") : 1f;
            float supExt = ext ? Global.getSettings().getFloat("ext_surveySuppliesMult") : 1f;
            float crewExt = ext ? Global.getSettings().getFloat("ext_surveyCrewMult") : 1f;
            int min = (int) SurveyPluginImpl.MIN_SUPPLIES_OR_MACHINERY;
            int otherHm = (int) (Misc.getFleetwideTotalMod(fleet, com.fs.starfarer.api.impl.campaign.ids.Stats
                    .getSurveyCostReductionId(Commodities.HEAVY_MACHINERY), 0) - ops.surveyMachineryReduction);
            int otherSup = (int) (Misc.getFleetwideTotalMod(fleet, com.fs.starfarer.api.impl.campaign.ids.Stats
                    .getSurveyCostReductionId(Commodities.SUPPLIES), 0) - ops.surveySuppliesReduction);
            int hm = Math.round(SurveyPluginImpl.BASE_MACHINERY * mult * hmExt) - otherHm;
            hm = Math.max(min, Math.round(hm / 10f) * 10);
            int sup = Math.round(SurveyPluginImpl.BASE_SUPPLIES * mult * supExt) + (int) SurveyPluginImpl.FLAT_SUPPLIES;
            sup = Math.max(min, Math.round(sup / 10f) * 10 - otherSup);
            int crew = Math.round((int) (SurveyPluginImpl.BASE_CREW * mult * crewExt) / 10f) * 10;
            return new int[]{sup, hm, crew};
        } catch (Throwable t) {
            return null;
        }
    }

    /** "Survey cost now: 40 supplies (from 60), 30 heavy machinery (from 45), 120 crew (from 200)." */
    public static String surveyCostText(CampaignFleetAPI fleet, CitadelOps ops, PlanetAPI p) {
        int[] now = surveyCostNow(fleet, p);
        if (now == null) return "";
        int[] from = ops.surveyCostStart == null ? null : ops.surveyCostStart.get(p.getId());
        String[] names = {"supplies", "heavy machinery", "crew"};
        StringBuilder sb = new StringBuilder("Survey cost now: ");
        for (int i = 0; i < 3; i++) {
            if (i > 0) sb.append(", ");
            sb.append(now[i]).append(' ').append(names[i]);
            if (from != null && from[i] != now[i]) sb.append(" (from ").append(from[i]).append(')');
        }
        return sb.append('.').toString();
    }

    /**
     * Daily: checks whether the crews can mine here and sets the status. The supplies themselves are
     * delivered every frame by {@link #mineContinuously}, at the live rate the fleet is using them, so the
     * supply counter holds steady instead of draining all day and jumping once a day.
     */
    private static void mine(CampaignFleetAPI fleet, CitadelOps ops, CargoAPI cargo) {
        ops.miningActive = false;
        String rocks = CitadelOps.asteroidsHere(fleet);
        PlanetAPI planet = rocks == null ? PlanetMining.miningPlanetHere(fleet) : null;
        if (rocks == null && planet == null) {
            ops.dutyStatus = "Nothing to mine here. Hold position inside an asteroid belt, field or ring, or "
                    + "beside an unclaimed terran or rocky planet.";
            return;
        }
        if (planet != null) rocks = planet.getName();
        if (CitadelOps.sysStrength(fleet, Restoration.MINING_RIG) <= 0f) {
            ops.dutyStatus = "Mining halted: the mining rig is offline. Repair it under Restoration.";
            return;
        }
        if (!CitadelOps.holdingStill(fleet)) {
            ops.dutyStatus = "Hold position to mine.";
            return;
        }
        if (cargo.getCommodityQuantity(Commodities.HEAVY_MACHINERY) < CitadelOps.MINING_MACHINERY_REQUIRED) {
            ops.dutyStatus = "Mining halted: crews need at least " + (int) CitadelOps.MINING_MACHINERY_REQUIRED
                    + " heavy machinery.";
            return;
        }
        ops.miningActive = true;
        MiningPlan plan = MiningPlan.of(fleet);
        if (ops.miningDaysThisWeek == 0) {
            Global.getLogger(CrewDuties.class).info(String.format("tdso: mining yield %.2f/day (upkeep %.2f, "
                    + "repairs %.2f not covered; game total %.2f/day)", plan.yield, plan.upkeep, plan.repairs,
                    fleet.getLogistics().getTotalSuppliesPerDay()));
        }
        String repairNote = plan.repairsOn()
                ? String.format(" Repairs are using %.1f supplies a day on top, from the hold.", plan.repairs) : "";
        // In a belt or field, the crews go for the biggest rock in reach first.
        String rockStatus = planet == null ? AsteroidMining.work(fleet, ops, cargo, plan.crew) : null;
        if (rockStatus != null) {
            ops.dutyStatus = String.format("%s Supplies: %.1f a day, enough for the fleet's upkeep with %d%% to spare. "
                    + "%d supplies mined so far.%s", rockStatus, plan.yield, Math.round(CitadelOps.MINING_SURPLUS * 100f),
                    (int) ops.minedTotal, repairNote);
            weekly(ops);
            return;
        }
        java.util.Map<String, Float> goods = PlanetMining.scaled(PlanetMining.miningYield(planet), plan.crew);
        boolean full = PlanetMining.deliver(cargo, goods, ops.minedGoods());
        String planetNote = "";
        if (planet != null) {
            float hazard = PlanetMining.hazard(planet);
            PlanetMining.accidents(fleet, ops, planet, hazard);
            planetNote = String.format(" Accident risk %d%% a day; %d crew lost on planetside work so far.",
                    Math.round(PlanetMining.accidentChance(hazard) * 100f), ops.planetCrewLost);
        }
        ops.dutyStatus = String.format("Mining %s: %.1f supplies a day, enough for the fleet's upkeep with %d%% to "
                + "spare, and %s a day (crew output %d%%).%s %d supplies mined so far.%s%s", rocks, plan.yield,
                Math.round(CitadelOps.MINING_SURPLUS * 100f), PlanetMining.describe(goods), Math.round(plan.crew * 100f),
                full ? " Cargo holds are full." : "", (int) ops.minedTotal, repairNote, planetNote);
        weekly(ops);
    }

    private static void weekly(CitadelOps ops) {
        if (++ops.miningDaysThisWeek >= 7) {
            String got = ops.minedGoods().isEmpty() ? "" : ", plus " + PlanetMining.describe(ops.minedGoods());
            message("Mining: " + (int) ops.minedThisWeek + " supplies this week" + got + " (" + (int) ops.minedTotal
                    + " supplies in total).");
            ops.miningDaysThisWeek = 0;
            ops.minedThisWeek = 0f;
            ops.minedGoods().clear();
        }
    }

    /** Every frame while mining: deliver supplies and wear heavy machinery at the live daily rates. */
    public static void mineContinuously(CampaignFleetAPI fleet, CitadelOps ops, float days) {
        if (days <= 0f) return;
        boolean belt = ops.miningActive && CitadelOps.DUTY_MINING.equals(ops.duty());
        boolean planet = ops.planetMiningActive && CitadelOps.DUTY_REPAIRS.equals(ops.duty());
        if (!belt && !planet) return;
        CargoAPI cargo = fleet.getCargo();
        if (!CitadelOps.holdingStill(fleet)
                || cargo.getCommodityQuantity(Commodities.HEAVY_MACHINERY) < CitadelOps.MINING_MACHINERY_REQUIRED) {
            ops.miningActive = false; // the daily check turns these back on
            ops.planetMiningActive = false;
            ops.surveyMiningActive = false;
            return;
        }
        MiningPlan plan = MiningPlan.forDuty(fleet, ops.duty());
        float got = plan.yield * days;
        cargo.addSupplies(got);
        cargo.removeCommodity(Commodities.HEAVY_MACHINERY, plan.totalWear * days);
        ops.minedTotal += got;
        ops.minedThisWeek += got;
    }

    private static void skim(CampaignFleetAPI fleet, CitadelOps ops, CargoAPI cargo) {
        CitadelOps.SkimSource src = CitadelOps.skimSourceHere(fleet);
        if (src == null) {
            ops.dutyStatus = "Nothing to skim. Hold position near a gas or ice giant, or just outside a star's corona"
                    + (CitadelOps.inStarBand(fleet) ? " (a black hole has nothing to skim)." : ".");
            return;
        }
        float sys = CitadelOps.sysStrength(fleet, Restoration.FUEL_SKIMMER);
        if (sys <= 0f) {
            ops.dutyStatus = "Skimming halted: the fuel skimmer is offline. Repair it under Restoration.";
            return;
        }
        float rate = src.rate * sys;
        String source = src.name;
        if (!CitadelOps.holdingStill(fleet)) {
            ops.dutyStatus = "Hold position to skim fuel.";
            return;
        }
        float room = cargo.getMaxFuel() - cargo.getFuel();
        if (room <= 0f) {
            ops.dutyStatus = "Fuel tanks are full.";
            return;
        }
        float crew = CitadelOps.crewFactor(fleet);
        rate *= crew;
        float got = Math.min(rate, room);
        cargo.addFuel(got);
        ops.skimmedTotal += got;
        ops.skimmedThisWeek += got;
        ops.dutyStatus = "Skimming fuel from " + source + ": " + Math.round(rate) + " a day (crew output "
                + Math.round(crew * 100f) + "%" + (sys < 1f ? ", skimmer at " + Math.round(sys * 100f) + "%" : "")
                + "). " + (int) ops.skimmedTotal + " fuel so far.";
        if (++ops.skimDaysThisWeek >= 7) {
            message("Fuel skimming: " + (int) ops.skimmedThisWeek + " fuel this week (" + (int) ops.skimmedTotal
                    + " in total).");
            ops.skimDaysThisWeek = 0;
            ops.skimmedThisWeek = 0f;
        }
    }

    private static void drill(CitadelOps ops, CargoAPI cargo, FleetMemberAPI citadel, float crew) {
        float cr = citadel.getRepairTracker().getCR();
        float max = citadel.getRepairTracker().getMaxCR();
        if (cr >= max - 0.001f) {
            ops.dutyStatus = "Combat readiness is at its maximum. Drills have nothing to add.";
            return;
        }
        if (cargo.getSupplies() < CitadelOps.DRILL_SUPPLIES_PER_DAY) {
            ops.dutyStatus = "Drills halted: not enough supplies.";
            return;
        }
        cargo.removeSupplies(CitadelOps.DRILL_SUPPLIES_PER_DAY);
        float gain = Math.min(CitadelOps.DRILL_CR_PER_DAY * crew, max - cr);
        citadel.getRepairTracker().applyCREvent(gain, "tdso_drills", "Readiness drills");
        ops.dutyStatus = "Readiness drills: +" + String.format("%.1f", gain * 100f) + "% CR today (crew output "
                + Math.round(crew * 100f) + "%), now "
                + Math.round(citadel.getRepairTracker().getCR() * 100f) + "% of " + Math.round(max * 100f) + "%.";
    }

    /** Beacon assembly: builds one Wake Beacon over BEACON_DAYS days of work, paying for it as it goes. */
    private static void buildBeacon(CitadelOps ops, CargoAPI cargo, float crew) {
        float days = com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_DAYS;
        float hm = com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_MACHINERY / days * crew;
        float rare = com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_RARE_METALS / days * crew;
        float sup = com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_SUPPLIES / days * crew;
        if (cargo.getCommodityQuantity(Commodities.HEAVY_MACHINERY) < CitadelOps.MINING_MACHINERY_REQUIRED + hm
                || cargo.getCommodityQuantity(Commodities.RARE_METALS) < rare || cargo.getSupplies() < sup) {
            ops.dutyStatus = String.format("Beacon assembly halted: each day needs %.1f heavy machinery (keeping %d as "
                    + "tools), %.1f rare metals and %.1f supplies.", hm, (int) CitadelOps.MINING_MACHINERY_REQUIRED, rare, sup);
            return;
        }
        cargo.removeCommodity(Commodities.HEAVY_MACHINERY, hm);
        cargo.removeCommodity(Commodities.RARE_METALS, rare);
        cargo.removeSupplies(sup);
        ops.beaconProgress += crew;
        if (ops.beaconProgress >= days) {
            ops.beaconProgress -= days;
            cargo.addCommodity(com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_ITEM, 1f);
            message("Beacon assembly: a Wake Beacon is ready in the hold.");
        }
        ops.dutyStatus = "Assembling a Wake Beacon: " + Math.round(100f * ops.beaconProgress / days) + "% done, about "
                + (int) Math.ceil((days - ops.beaconProgress) / crew) + " days left (crew output "
                + Math.round(crew * 100f) + "%). "
                + (int) cargo.getCommodityQuantity(com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_ITEM)
                + " in the hold.";
    }

    private static void fabricate(CitadelOps ops, CargoAPI cargo, float crew) {
        if (ops.airframes >= CitadelOps.AIRFRAMES_MAX) {
            ops.dutyStatus = "Spare airframe racks are full (" + CitadelOps.AIRFRAMES_MAX + ").";
            return;
        }
        // More hands build faster and use the materials faster; a pack costs the same.
        float supPerDay = CitadelOps.FAB_SUPPLIES_PER_PACK / CitadelOps.FAB_DAYS_PER_PACK * crew;
        float hmPerDay = CitadelOps.FAB_MACHINERY_PER_PACK / CitadelOps.FAB_DAYS_PER_PACK * crew;
        if (cargo.getSupplies() < supPerDay || cargo.getCommodityQuantity(Commodities.HEAVY_MACHINERY) < hmPerDay) {
            ops.dutyStatus = "Fabrication halted: needs supplies and heavy machinery.";
            return;
        }
        cargo.removeSupplies(supPerDay);
        cargo.removeCommodity(Commodities.HEAVY_MACHINERY, hmPerDay);
        ops.fabProgress += crew;
        if (ops.fabProgress >= CitadelOps.FAB_DAYS_PER_PACK) {
            ops.fabProgress -= CitadelOps.FAB_DAYS_PER_PACK;
            ops.airframes++;
            message("Fabrication: spare airframes " + ops.airframes + " / " + CitadelOps.AIRFRAMES_MAX + ".");
        }
        ops.dutyStatus = "Fabricating spare airframes: " + ops.airframes + " / " + CitadelOps.AIRFRAMES_MAX
                + ", next in " + (int) Math.ceil((CitadelOps.FAB_DAYS_PER_PACK - ops.fabProgress) / crew)
                + " days (crew output " + Math.round(crew * 100f) + "%).";
    }

    private static void surveyPrep(CampaignFleetAPI fleet, CitadelOps ops) {
        if (CitadelOps.sysStrength(fleet, Restoration.SURVEY_SUITE) <= 0f) {
            ops.dutyStatus = "Survey prep halted: the survey suite is offline. Repair it under Restoration.";
            return;
        }
        PlanetAPI p = CitadelOps.surveyTargetHere(fleet);
        if (p == null) {
            ops.dutyStatus = "No survey target here. Hold position beside a planet that still needs a full survey.";
            return;
        }
        if (!CitadelOps.holdingStill(fleet)) {
            ops.dutyStatus = "Hold position beside " + p.getName() + " to prepare its survey.";
            return;
        }
        surveyPrepWork(fleet, ops, p);
    }

    private static void surveyPrepWork(CampaignFleetAPI fleet, CitadelOps ops, PlanetAPI p) {
        float days = ops.surveyPrepDays.getOrDefault(p.getId(), 0f);
        if (days >= CitadelOps.SURVEY_DAYS_TO_MIN) {
            ops.dutyStatus = "Survey of " + p.getName() + " is fully prepared: every cost is cut by half.";
            return;
        }
        if (days <= 0f) {
            // Remember the full cost, so the status can show it coming down.
            int[] cost = surveyCostNow(fleet, p);
            if (cost != null) {
                if (ops.surveyCostStart == null) ops.surveyCostStart = new java.util.HashMap<>();
                ops.surveyCostStart.put(p.getId(), cost);
            }
        }
        float speed = CitadelOps.surveyPrepSpeed(fleet);
        String stageBefore = CitadelOps.surveyStage(days);
        days = Math.min(CitadelOps.SURVEY_DAYS_TO_MIN, days + speed);
        ops.surveyPrepDays.put(p.getId(), days);
        String stage = CitadelOps.surveyStage(days);
        if (!stage.equals(stageBefore)) {
            if ("done".equals(stage)) {
                message("Survey prep of " + p.getName() + " complete: every cost is cut by half.");
            } else {
                message("Survey prep of " + p.getName() + ": " + stageBefore + " cost cut by half. Now working on "
                        + stage + ".");
            }
        }
        if ("done".equals(stage)) {
            ops.dutyStatus = "Survey of " + p.getName() + " is fully prepared: every cost is cut by half.";
            return;
        }
        float left = (CitadelOps.SURVEY_DAYS_TO_MIN - days) / speed;
        ops.dutyStatus = "Preparing the survey of " + p.getName() + ": cutting the " + stage + " needed by half. "
                + Math.round(100f * days / CitadelOps.SURVEY_DAYS_TO_MIN) + "% done, about "
                + (int) Math.ceil(left) + " days left at " + Math.round(speed * 100f) + "% fleet readiness.";
    }

    /**
     * Survey prep lowers what a survey of the planet the fleet is beside will cost, in three stages:
     * supplies first, then heavy machinery, then crew, each by up to SURVEY_PREP_CUT. Machinery and
     * supplies go through the game's own survey-cost reduction (applied by the Citadel Command hullmod;
     * the game never goes below 5). Crew has no such reduction, so it goes through the fleet's survey-cost
     * multiplier, which the campaign script applies each frame.
     */
    static void updateSurveyReduction(CampaignFleetAPI fleet, CitadelOps ops, FleetMemberAPI citadel) {
        PlanetAPI p = CitadelOps.surveyTargetHere(fleet);
        float days = p == null ? 0f : ops.surveyPrepDays.getOrDefault(p.getId(), 0f);
        float sup = 0f;
        float hm = 0f;
        float crewMult = 1f;
        if (p != null && days > 0f) {
            float fSup = CitadelOps.stageFraction(days, 0f, CitadelOps.SURVEY_SUPPLIES_DAYS);
            float fHm = CitadelOps.stageFraction(days, CitadelOps.SURVEY_SUPPLIES_DAYS, CitadelOps.SURVEY_MACHINERY_DAYS);
            float fCrew = CitadelOps.stageFraction(days, CitadelOps.SURVEY_MACHINERY_DAYS + CitadelOps.SURVEY_SUPPLIES_DAYS,
                    CitadelOps.SURVEY_CREW_DAYS);
            try {
                SurveyPluginImpl plugin = new SurveyPluginImpl();
                plugin.init(fleet, p);
                // The cost multiplier without our own crew cut.
                plugin.getCostMult().unmodify(CREW_MULT_ID);
                float mult = plugin.getCostMult().getModifiedValue();
                boolean ext = Misc.isExtended();
                float hmMult = ext ? Global.getSettings().getFloat("ext_surveyMachineryMult") : 1f;
                float supMult = ext ? Global.getSettings().getFloat("ext_surveySuppliesMult") : 1f;
                float crewExt = ext ? Global.getSettings().getFloat("ext_surveyCrewMult") : 1f;

                float otherHm = Misc.getFleetwideTotalMod(fleet,
                        com.fs.starfarer.api.impl.campaign.ids.Stats.getSurveyCostReductionId(Commodities.HEAVY_MACHINERY), 0)
                        - ops.surveyMachineryReduction;
                float otherSup = Misc.getFleetwideTotalMod(fleet,
                        com.fs.starfarer.api.impl.campaign.ids.Stats.getSurveyCostReductionId(Commodities.SUPPLIES), 0)
                        - ops.surveySuppliesReduction;
                float baseHm = Math.round(SurveyPluginImpl.BASE_MACHINERY * mult * hmMult) - otherHm;
                float baseSup = Math.round(SurveyPluginImpl.BASE_SUPPLIES * mult * supMult)
                        + SurveyPluginImpl.FLAT_SUPPLIES - otherSup;
                float min = SurveyPluginImpl.MIN_SUPPLIES_OR_MACHINERY;
                float cut = CitadelOps.SURVEY_PREP_CUT;
                hm = fHm * Math.min(Math.max(0f, baseHm - min), baseHm * cut);
                sup = fSup * Math.min(Math.max(0f, baseSup - min), baseSup * cut);

                float baseCrew = SurveyPluginImpl.BASE_CREW * mult * crewExt;
                if (fCrew > 0f && baseCrew > CitadelOps.SURVEY_CREW_MIN) {
                    // Half off, but never below the crew minimum.
                    float floor = CitadelOps.SURVEY_CREW_MIN / baseCrew;
                    crewMult = 1f - fCrew * Math.min(cut, 1f - floor);
                }
            } catch (Throwable t) {
                Global.getLogger(CrewDuties.class).warn("tdso: survey cost check failed", t);
            }
        }
        ops.surveyCrewMult = crewMult;
        String id = p == null ? null : p.getId();
        boolean changed = Math.abs(sup - ops.surveySuppliesReduction) > 0.5f
                || Math.abs(hm - ops.surveyMachineryReduction) > 0.5f
                || (id == null ? ops.surveyPlanetId != null : !id.equals(ops.surveyPlanetId));
        if (!changed) return;
        ops.surveyPlanetId = id;
        ops.surveySuppliesReduction = sup;
        ops.surveyMachineryReduction = hm;
        citadel.updateStats();
    }

    /** Source id of the crew cut on the fleet's survey-cost multiplier. */
    public static final String CREW_MULT_ID = "tdso_survey_prep_crew";

    /**
     * Applies the crew cut each frame while the fleet is still beside the prepared planet. A temporary
     * mod, so it lapses on its own as soon as the fleet leaves or the script stops.
     */
    public static void applyCrewCut(CampaignFleetAPI fleet, CitadelOps ops) {
        float m = ops.surveyCrewMult;
        if (m <= 0f || m >= 0.999f || ops.surveyPlanetId == null) return;
        PlanetAPI p = CitadelOps.surveyTargetHere(fleet);
        if (p == null || !ops.surveyPlanetId.equals(p.getId())) return;
        fleet.getStats().addTemporaryModMult(0.1f, CREW_MULT_ID, "Citadel survey prep", m,
                fleet.getStats().getDynamic().getStat(com.fs.starfarer.api.impl.campaign.ids.Stats.SURVEY_COST_MULT));
    }

    private static float value(Map<String, Integer> m, String key) {
        if (m == null) return 0f;
        Integer v = m.get(key);
        return v == null ? 0f : v;
    }

    private static void message(String text) {
        com.tdso.supercapitals.campaign.ui.CitadelLog.post(text, Misc.getHighlightColor());
    }
}
