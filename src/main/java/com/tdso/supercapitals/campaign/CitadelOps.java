package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainAPI;
import com.fs.starfarer.api.campaign.CampaignTerrainPlugin;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.terrain.AsteroidBeltTerrainPlugin;
import com.fs.starfarer.api.impl.campaign.terrain.AsteroidFieldTerrainPlugin;
import com.fs.starfarer.api.impl.campaign.terrain.BaseRingTerrain;
import com.fs.starfarer.api.impl.campaign.terrain.RingSystemTerrainPlugin;
import com.fs.starfarer.api.impl.campaign.terrain.StarCoronaTerrainPlugin;
import com.fs.starfarer.api.util.Misc;

import java.util.ArrayList;
import java.util.List;

/**
 * Campaign state and rules for the Citadel's own systems: the red-line jump drive, scouts and
 * mining runs. Saved in persistent data (XStream): keep class and field names stable.
 */
public class CitadelOps {

    public static final String PERSIST_KEY = "tdso_citadel_ops";
    /** The base design (the Keep). Saves from before the designs existed hold this hull. */
    public static final String HULL_ID = "tdso_citadel";
    /** Every Citadel design. Same stats and slot IDs; only the look differs. See tools/build_hull.py. */
    public static final String[] DESIGN_HULL_IDS = {
            HULL_ID, "tdso_citadel_spearhead", "tdso_citadel_monolith", "tdso_citadel_asteroid"};

    /** True for any Citadel design. Pass a base hull ID: d-mods give ships a "_default_D" hull ID. */
    public static boolean isCitadelHull(String baseHullId) {
        if (baseHullId == null) return false;
        for (String id : DESIGN_HULL_IDS) {
            if (id.equals(baseHullId)) return true;
        }
        return false;
    }

    public static boolean isCitadel(FleetMemberAPI m) {
        return m != null && m.getHullSpec() != null && isCitadelHull(m.getHullSpec().getBaseHullId());
    }

    public static final String ABILITY_JUMP = "tdso_red_line_jump";
    public static final String ABILITY_SCOUT = "tdso_launch_scout";
    /** Replaced by Crew Duty in v0.9; the spec stays so older saves load. */
    public static final String ABILITY_MINING = "tdso_mining_run";
    public static final String ABILITY_DUTY = "tdso_crew_duty";
    public static final String ABILITY_PICKET = "tdso_picket_screen";
    public static final String ABILITY_HYPER_JUMP = "tdso_hyper_jump";
    public static final String ABILITY_TRADE = "tdso_trade_run";
    public static final String ABILITY_STRIKE = "tdso_forward_engagement";

    // Crew duties: the crews do one of these each day.
    public static final String DUTY_REPAIRS = "repairs";
    public static final String DUTY_MINING = "mining";
    public static final String DUTY_SKIMMING = "skimming";
    public static final String DUTY_DRILLS = "drills";
    public static final String DUTY_FABRICATION = "fabrication";
    public static final String DUTY_SURVEY = "survey";
    public static final String DUTY_REFINE_SUPPLIES = "refine_supplies";
    public static final String DUTY_REFINE_MACHINERY = "refine_machinery";
    /** Builds Wake Beacons against the Pale Wake (campaign/wake). */
    public static final String DUTY_BEACON = "beacon";
    public static final String[] DUTIES = {DUTY_REPAIRS, DUTY_MINING, DUTY_SKIMMING, DUTY_DRILLS,
            DUTY_FABRICATION, DUTY_SURVEY, DUTY_REFINE_SUPPLIES, DUTY_REFINE_MACHINERY, DUTY_BEACON};
    /** Days of work done on the next Wake Beacon. */
    public float beaconProgress = 0f;

    /** Holding position: about burn 1. Used by duties that need the fleet to stay put. */
    public static final float HOLD_MAX_BURN = 1.5f;

    // Fuel skimming
    /** Fuel a day from a gas giant, and from an ice giant (thinner on hydrogen). */
    public static final float SKIM_GAS_GIANT_PER_DAY = 30f;
    public static final float SKIM_ICE_GIANT_PER_DAY = 20f;
    /** A yellow star's rate; other star types: skimRate(star). */
    public static final float SKIM_STAR_PER_DAY = 16f;
    /** How close to a gas or ice giant's surface the fleet must be to skim it. */
    public static final float SKIM_GAS_GIANT_RANGE = 800f;

    // Readiness drills
    public static final float DRILL_CR_PER_DAY = 0.02f;
    public static final float DRILL_SUPPLIES_PER_DAY = 4f;

    // Fabrication: spare airframes used up in battle for faster fighter refits
    public static final float FAB_DAYS_PER_PACK = 3f;
    public static final float FAB_SUPPLIES_PER_PACK = 3f;
    public static final float FAB_MACHINERY_PER_PACK = 1f;
    public static final int AIRFRAMES_MAX = 10;
    public static final int AIRFRAMES_PER_BATTLE = 2;
    public static final float AIRFRAME_REFIT_TIME_MULT = 0.65f;
    public static final float AIRFRAME_REPLACEMENT_DECREASE_MULT = 0.5f;

    // Survey prep: three stages in order, each longer than the last. Days are at full fleet readiness;
    // a fleet below its maximum CR works slower (see fleetReadiness), never slower than SURVEY_MIN_SPEED.
    public static final float SURVEY_MACHINERY_DAYS = 5f;
    public static final float SURVEY_SUPPLIES_DAYS = 7f;
    public static final float SURVEY_CREW_DAYS = 9f;
    /** Share of each survey cost that full survey prep takes off (never below the game's minimums). */
    public static final float SURVEY_PREP_CUT = 0.5f;
    public static final float SURVEY_DAYS_TO_MIN = SURVEY_MACHINERY_DAYS + SURVEY_SUPPLIES_DAYS + SURVEY_CREW_DAYS;
    public static final float SURVEY_MIN_SPEED = 0.2f;
    /** Fewest crew a fully prepared survey still needs (the game rounds crew to tens). */
    public static final int SURVEY_CREW_MIN = 10;
    public static final float SURVEY_RANGE = 400f;

    // Picket screen
    public static final float PICKET_SENSOR_PERCENT = 50f;
    public static final float PICKET_SUPPLIES_PER_DAY = 1f;

    // Jump drive
    /** Range at or below half of max CR. */
    public static final float RANGE_MIN_LY = 6f;
    /** Range at full CR: fresh out of dock, the first jump is the long one. */
    public static final float RANGE_MAX_LY = 10f;
    /** A jump costs this much CR on the Citadel. */
    public static final float JUMP_CR_COST = 0.15f;
    /** Emergency jump: charge not full. */
    public static final float EMERGENCY_RANGE_LY = 6f;
    public static final float EMERGENCY_MIN_CHARGE = 0.25f;
    public static final float EMERGENCY_CR_COST = 0.25f;
    /** A failed emergency jump drops out between these fractions of the way. */
    public static final float DROP_MIN = 0.25f;
    public static final float DROP_MAX = 0.85f;
    public static final float CHARGE_DAYS = 7f;
    /** Passive charge: fraction of a full charge gained per light-year flown in hyperspace (drive online). */
    public static final float PASSIVE_CHARGE_PER_LY = 0.05f;
    /** A move longer than this in one frame is a jump (teleport), not flight, and earns no passive charge. */
    public static final float PASSIVE_MAX_STEP_LY = 0.5f;
    /** How far beyond the corona's outer edge (or the star's surface) the charging band reaches. */
    public static final float CHARGE_BAND = 1500f;
    /** Max speed while charging: about burn 1. */
    public static final float CHARGE_MAX_BURN = 1.5f;
    /** Max burn multiplier in hyperspace (5 -> 2). */
    public static final float HYPER_BURN_MULT = 0.4f;
    /** Storm strikes on her fleet do this share of their usual CR and hull damage (vanilla storm resistance stat). */
    public static final float STORM_DAMAGE_MULT = 0.4f;

    // Scouts
    public static final float SCOUT_RANGE_LY = 10f;
    public static final float SCOUT_SURVEY_DAYS = 2f;
    public static final float SCOUT_TURNAROUND_DAYS = 3f;
    public static final float SCOUT_REBUILD_DAYS = 20f;
    public static final float SCOUT_LOSS_SUPPLIES = 25f;

    // Mining
    /** Legacy flat yield, still read by the retired Mining Run tooltip. */
    public static final float MINING_SUPPLIES_PER_DAY = 1f;
    /** Mining covers the fleet's basic daily upkeep, plus this share on top. */
    public static final float MINING_SURPLUS = 0.10f;
    public static final float MINING_MACHINERY_WEAR_PER_DAY = 0.25f;
    public static final float MINING_MACHINERY_REQUIRED = 20f;
    /*
     * Mining yields, priced against the vanilla economy (ore 10, rare ore 75, metals 30, supplies 100,
     * heavy machinery 150 credits). The Citadel's upkeep is about 3.3 supplies a day; a day in a belt
     * (60 ore, 3 rare ore: about 825 credits raw) refines into 15 supplies, about four days of upkeep.
     * Selling it is no faster than a mid-game bounty, and floods a market's price as any sale does.
     */
    /** Ore a day of Mining duty cuts in an asteroid belt, field or ring, on top of the supplies. */
    public static final float MINING_BELT_ORE_PER_DAY = 60f;
    /** Rare ore a day from an asteroid belt, field or ring. Rare ore is what limits heavy machinery. */
    public static final float MINING_BELT_RARE_ORE_PER_DAY = 3f;
    /** Ore a day of Mining duty beside a terran or rocky planet, before the planet's own resources. */
    public static final float MINING_PLANET_ORE_PER_DAY = 30f;
    /**
     * Credits of goods a day per tier of a planet's resource condition (sparse = 1 ... ultrarich = 5),
     * turned into units by the commodity's base price: rich ore (tier 4) adds 48 ore, plentiful
     * volatiles (tier 4) about 2 volatiles.
     */
    public static final float MINING_PLANET_CREDITS_PER_TIER = 120f;

    public float jumpCharge = 0f;
    /** Where the fleet was in hyperspace last frame, for passive charge by distance flown. */
    public org.lwjgl.util.vector.Vector2f lastHyperLoc;
    public boolean chargeAnnounced = false;
    /** Highest quarter of charge already announced (1-3). */
    public int chargeQuarterAnnounced = 0;

    /** Forward Engagement strike wing (ForwardEngagement): a drawn map entity, and the wing it carries. */
    public com.fs.starfarer.api.campaign.SectorEntityToken strikeWing;
    public String strikeWingId;
    /** Unused since the wing replaced the frigate squadron; kept so saves made in between still load. */
    public CampaignFleetAPI strikeFleet;
    public CampaignFleetAPI strikeTarget;
    public String strikeTargetName;
    public boolean strikePinned = false;
    public boolean strikeJoined = false;
    public boolean strikeBattleSeen = false;
    public boolean strikeReturning = false;
    public float strikeHoldLeft = 0f;
    public float strikeCooldown = 0f;
    public int strikesLost = 0;

    public CampaignFleetAPI scoutFleet;
    public String scoutTargetId;
    public String scoutTargetName;
    public boolean scoutReturning = false;
    public float scoutCooldown = 0f;
    public int scoutsLost = 0;
    public float scoutGoneDays = 0f;
    /** In-system sweep state (ScoutSweep): out sweeping, running home from a chase, per-pass rolls and finds. */
    public boolean scoutSweep = false;
    public boolean scoutRunning = false;
    public java.util.Set<String> sweepRolled;
    public java.util.List<String> sweepFound;
    public java.util.List<String> scoutMarks;
    public int sweepPasses = 0;
    public float sweepScanTimer = 0f;
    public float markCheckTimer = 0f;

    public boolean briefingShown = false;

    /** v0.11: rebooted from her wreck, systems offline; see wreck.Terminal. */
    public boolean terminal = false;
    public float systemsOnlineDays = 0f;
    public float systemsOnlineNeeded = 0f;

    public String duty = DUTY_REPAIRS;
    public String dutyStatus = "";
    /** True while a refining duty is digging its own ore on site (lights the panel's mine light). */
    public boolean refineDigging = false;
    /** Survey cost (supplies, heavy machinery, crew) of each planet when its prep began, to show the drop. */
    public java.util.Map<String, int[]> surveyCostStart;
    public float skimmedTotal = 0f;
    public int skimDaysThisWeek = 0;
    public float skimmedThisWeek = 0f;
    public int airframes = 0;
    public float fabProgress = 0f;
    public java.util.Map<String, Float> surveyPrepDays = new java.util.HashMap<>();
    public String surveyPlanetId;
    public float surveySuppliesReduction = 0f;
    public float surveyMachineryReduction = 0f;
    /** Survey-cost multiplier used to cut the crew a survey needs; 0 (old saves) or 1 means none. */
    public float surveyCrewMult = 0f;

    public float minedTotal = 0f;
    public int miningDaysThisWeek = 0;
    public float minedThisWeek = 0f;
    public String miningStatus = "";
    /** Asteroid mining: the rock being cut up (entity id), days of work on it, and rocks mined in total. */
    public String rockTargetId;
    public float rockProgress = 0f;
    public int rocksMined = 0;
    /** True while the daily check says the crews can mine here; supplies then flow every frame. */
    public boolean miningActive = false;
    /** Restoration duty beside an unclaimed planet: the crews work the planet too. */
    public boolean planetMiningActive = false;
    /** No longer used (survey prep stopped mining in v0.13); kept so old saves load. */
    public boolean surveyMiningActive = false;
    public int planetDaysThisWeek = 0;
    /** Crew killed in planetside accidents while working planets, in total. */
    public int planetCrewLost = 0;
    /** Refining totals and the running week, for the weekly message. */
    public int refinedSupplies = 0;
    public int refinedMachinery = 0;
    public int refinedSuppliesThisWeek = 0;
    public int refinedMachineryThisWeek = 0;
    public int refineDaysThisWeek = 0;
    public java.util.Map<String, Float> planetExtractedThisWeek = new java.util.LinkedHashMap<>();
    /** Raw materials Mining duty cut this week (ore, and a planet's resources). Null in older saves. */
    private java.util.Map<String, Float> minedGoodsThisWeek;

    public java.util.Map<String, Float> minedGoods() {
        if (minedGoodsThisWeek == null) minedGoodsThisWeek = new java.util.LinkedHashMap<>();
        return minedGoodsThisWeek;
    }

    /** Existing state or null; never creates it. Safe in missions and on the title screen. */
    public static CitadelOps peek() {
        try {
            SectorAPI sector = Global.getSector();
            if (sector == null) return null;
            Object o = sector.getPersistentData().get(PERSIST_KEY);
            return o instanceof CitadelOps ? (CitadelOps) o : null;
        } catch (Throwable t) {
            return null;
        }
    }

    public String duty() {
        return duty == null ? DUTY_REPAIRS : duty;
    }

    public static String dutyName(String d) {
        if (DUTY_MINING.equals(d)) return "Mining";
        if (DUTY_BEACON.equals(d)) return "Beacon assembly";
        if (DUTY_SKIMMING.equals(d)) return "Fuel skimming";
        if (DUTY_DRILLS.equals(d)) return "Readiness drills";
        if (DUTY_FABRICATION.equals(d)) return "Fabrication";
        if (DUTY_SURVEY.equals(d)) return "Survey prep";
        if (DUTY_REFINE_SUPPLIES.equals(d)) return "Refining (supplies)";
        if (DUTY_REFINE_MACHINERY.equals(d)) return "Refining (heavy machinery)";
        return "Restoration";
    }

    public static boolean holdingStill(CampaignFleetAPI fleet) {
        return fleet.getVelocity().length() <= Misc.getSpeedForBurnLevel(HOLD_MAX_BURN);
    }

    /** A gas giant the fleet is close enough to skim, or null. */
    public static PlanetAPI gasGiantHere(CampaignFleetAPI fleet) {
        if (fleet.isInHyperspace() || fleet.getContainingLocation() == null) return null;
        for (PlanetAPI p : fleet.getContainingLocation().getPlanets()) {
            if (!p.isGasGiant()) continue;
            if (Misc.getDistance(fleet, p) <= p.getRadius() + SKIM_GAS_GIANT_RANGE) return p;
        }
        return null;
    }

    /** Somewhere to skim fuel: the best gas/ice giant in range or star whose charge band the fleet is in. */
    public static final class SkimSource {
        public final com.fs.starfarer.api.campaign.SectorEntityToken body;
        public final String name;
        /** Fuel a day at crew output 100%. */
        public final float rate;

        SkimSource(com.fs.starfarer.api.campaign.SectorEntityToken body, String name, float rate) {
            this.body = body;
            this.name = name;
            this.rate = rate;
        }
    }

    /**
     * Fuel a day a star yields to skimming, by type: hotter, more energetic stars give more. Rows are
     * {type-id fragment, display name, fuel a day}, checked in order (so "blue_supergiant" is matched before
     * "blue_giant"). One table for skimming, the duty text and the Fuel Skimming intel.
     */
    public static final Object[][] STAR_SKIM_RATES = {
            {"black_hole", "Black hole", 0f},
            {"neutron", "Neutron star", 32f},
            {"blue_supergiant", "Blue supergiant", 28f},
            {"blue_giant", "Blue giant", 24f},
            {"red_supergiant", "Red supergiant", 20f},
            {"red_giant", "Red giant", 20f},
            {"white", "White dwarf", 20f},
            {"yellow", "Yellow star", SKIM_STAR_PER_DAY},
            {"orange", "Orange star", 14f},
            {"red_dwarf", "Red dwarf", 10f},
            {"brown", "Brown dwarf", 8f},
            {"nebula", "Nebula (no star)", 6f},
    };

    public static float skimRate(PlanetAPI star) {
        String t = star == null || star.getTypeId() == null ? "" : star.getTypeId().toLowerCase();
        for (Object[] row : STAR_SKIM_RATES) {
            if (t.contains((String) row[0])) return (Float) row[2];
        }
        return SKIM_STAR_PER_DAY;
    }

    /** Fuel a day from a gas or ice giant. */
    public static float skimRateGiant(PlanetAPI p) {
        String t = p.getTypeId() == null ? "" : p.getTypeId().toLowerCase();
        return t.contains("ice") ? SKIM_ICE_GIANT_PER_DAY : SKIM_GAS_GIANT_PER_DAY;
    }

    /** The richest place to skim fuel from here, or null. A black hole's band offers nothing. */
    public static SkimSource skimSourceHere(CampaignFleetAPI fleet) {
        if (fleet == null || fleet.isInHyperspace() || fleet.getContainingLocation() == null) return null;
        SkimSource best = null;
        for (PlanetAPI p : fleet.getContainingLocation().getPlanets()) {
            if (!p.isGasGiant()) continue;
            if (Misc.getDistance(fleet, p) > p.getRadius() + SKIM_GAS_GIANT_RANGE) continue;
            float r = skimRateGiant(p);
            if (best == null || r > best.rate) best = new SkimSource(p, p.getName(), r);
        }
        StarSystemAPI sys = fleet.getStarSystem();
        if (sys != null && !inStarHazard(fleet, sys)) {
            for (PlanetAPI star : stars(sys)) {
                if (Misc.getDistance(fleet.getLocation(), star.getLocation()) > hazardRadius(sys, star) + CHARGE_BAND) continue;
                float r = skimRate(star);
                if (r > 0f && (best == null || r > best.rate)) {
                    best = new SkimSource(star, star.getName() + " (" + star.getTypeNameWithWorldLowerCase() + ")", r);
                }
            }
        }
        return best;
    }

    /** True in a star's jump-charging band (outside the corona, close in). */
    public static boolean inStarBand(CampaignFleetAPI fleet) {
        StarSystemAPI sys = fleet.getStarSystem();
        if (sys == null || fleet.isInHyperspace() || inStarHazard(fleet, sys)) return false;
        for (PlanetAPI star : stars(sys)) {
            if (Misc.getDistance(fleet.getLocation(), star.getLocation()) <= hazardRadius(sys, star) + CHARGE_BAND) {
                return true;
            }
        }
        return false;
    }

    /**
     * How ready the fleet is to work, 0..1: the average of each ship's combat readiness against its own
     * maximum (mothballed ships don't count). A fleet at full readiness works survey prep at full speed.
     */
    public static float fleetReadiness(CampaignFleetAPI fleet) {
        float sum = 0f;
        int n = 0;
        for (com.fs.starfarer.api.fleet.FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (m.isMothballed()) continue;
            float max = m.getRepairTracker().getMaxCR();
            if (max <= 0f) continue;
            sum += Math.min(1f, m.getRepairTracker().getCR() / max);
            n++;
        }
        return n == 0 ? 0f : sum / n;
    }

    /**
     * The fleet's basic supply upkeep per day: each ship's monthly maintenance / 30, plus crew and
     * marines and any over-capacity costs. Leaves out repairs and CR recovery, which come and go.
     */
    public static float fleetUpkeepPerDay(CampaignFleetAPI fleet) {
        float perDay = 0f;
        for (com.fs.starfarer.api.fleet.FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            perDay += m.getStats().getSuppliesPerMonth().getModifiedValue() / 30f;
        }
        com.fs.starfarer.api.fleet.FleetLogisticsAPI log = fleet.getLogistics();
        perDay += log.getPersonnelSuppliesPerDay() + log.getExcessCargoCapacitySupplyCost()
                + log.getExcessFuelCapacitySupplyCost() + log.getExcessPersonnelCapacitySupplyCost()
                + log.getExcessShipsSupplyCost();
        return Math.max(0f, perDay);
    }

    /** Heavy machinery worth one supply, by base price (vanilla: 100 / 150). */
    public static float supplyToMachineryRatio() {
        try {
            float sup = com.fs.starfarer.api.Global.getSettings().getCommoditySpec(
                    com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES).getBasePrice();
            float hm = com.fs.starfarer.api.Global.getSettings().getCommoditySpec(
                    com.fs.starfarer.api.impl.campaign.ids.Commodities.HEAVY_MACHINERY).getBasePrice();
            if (sup > 0f && hm > 0f) return sup / hm;
        } catch (Throwable ignored) {
        }
        return 100f / 150f;
    }

    /** Repair and CR-recovery supplies the fleet is spending per day on top of upkeep. */
    public static float fleetRepairSuppliesPerDay(CampaignFleetAPI fleet) {
        return Math.max(0f, fleet.getLogistics().getTotalSuppliesPerDay() - fleetUpkeepPerDay(fleet));
    }

    /** Crew duty output with almost no crew aboard. */
    public static final float CREW_FACTOR_FLOOR = 0.25f;
    /** Crew duty output with every berth in the fleet filled. */
    public static final float CREW_FACTOR_MAX = 2f;

    /**
     * How hard the crews can work every duty: 1 at the fleet's minimum crew; below it, the share of the
     * minimum aboard, never under CREW_FACTOR_FLOOR; above it, rising in a straight line to
     * CREW_FACTOR_MAX at the fleet's maximum crew.
     */
    public static float crewFactor(CampaignFleetAPI fleet) {
        if (fleet == null) return 1f;
        float crew = fleet.getCargo().getCrew();
        float min = fleet.getFleetData().getMinCrew();
        float max = 0f;
        for (com.fs.starfarer.api.fleet.FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (!m.isMothballed()) max += m.getMaxCrew();
        }
        if (min <= 0f) return 1f;
        if (crew < min) return Math.max(CREW_FACTOR_FLOOR, crew / min);
        if (max <= min) return 1f;
        return 1f + (CREW_FACTOR_MAX - 1f) * Math.min(1f, (crew - min) / (max - min));
    }

    /** "85%" style label of {@link #crewFactor}. */
    public static String crewFactorLabel(CampaignFleetAPI fleet) {
        return Math.round(crewFactor(fleet) * 100f) + "%";
    }

    /** What a day of Mining duty yields in an asteroid belt: upkeep plus MINING_SURPLUS. */
    public static float miningYieldPerDay(CampaignFleetAPI fleet) {
        return MiningPlan.of(fleet).yield;
    }

    /** Survey prep progress per day: fleet readiness (never below SURVEY_MIN_SPEED), times the crew factor. */
    public static float surveyPrepSpeed(CampaignFleetAPI fleet) {
        return Math.max(SURVEY_MIN_SPEED, fleetReadiness(fleet)) * crewFactor(fleet);
    }

    /** Which stage survey prep is on after this many days of progress. */
    public static String surveyStage(float days) {
        if (days < SURVEY_SUPPLIES_DAYS) return "supplies";
        if (days < SURVEY_SUPPLIES_DAYS + SURVEY_MACHINERY_DAYS) return "heavy machinery";
        if (days < SURVEY_DAYS_TO_MIN) return "crew";
        return "done";
    }

    /** 0..1 progress of a stage that starts after {@code before} days and lasts {@code length}. */
    public static float stageFraction(float days, float before, float length) {
        return Math.max(0f, Math.min(1f, (days - before) / length));
    }

    /** A planet the fleet is holding beside that still needs a full survey, or null. */
    public static PlanetAPI surveyTargetHere(CampaignFleetAPI fleet) {
        if (fleet.isInHyperspace() || fleet.getContainingLocation() == null) return null;
        for (PlanetAPI p : fleet.getContainingLocation().getPlanets()) {
            if (p.isStar() || p.getMarket() == null) continue;
            if (p.getMarket().getSurveyLevel() == com.fs.starfarer.api.campaign.econ.MarketAPI.SurveyLevel.FULL) continue;
            if (!p.getMarket().isPlanetConditionMarketOnly()) continue;
            if (Misc.getDistance(fleet, p) <= p.getRadius() + SURVEY_RANGE) return p;
        }
        return null;
    }

    public static CitadelOps get() {
        SectorAPI sector = Global.getSector();
        if (sector == null) return null;
        Object o = sector.getPersistentData().get(PERSIST_KEY);
        if (o instanceof CitadelOps) return (CitadelOps) o;
        CitadelOps ops = new CitadelOps();
        sector.getPersistentData().put(PERSIST_KEY, ops);
        return ops;
    }

    public boolean isScoutOut() {
        return scoutFleet != null;
    }

    public boolean isCharged() {
        return jumpCharge >= CHARGE_DAYS;
    }

    public float chargeFraction() {
        return Math.min(1f, jumpCharge / CHARGE_DAYS);
    }

    /** True when an emergency jump is possible (some charge, but not full). */
    public boolean canEmergencyJump() {
        return !isCharged() && chargeFraction() >= EMERGENCY_MIN_CHARGE;
    }

    /** Chance an emergency jump fails and drops the fleet into hyperspace part way. */
    public float emergencyFailChance() {
        return isCharged() ? 0f : 1f - chargeFraction();
    }

    /**
     * Full-charge jump range: 6 LY at or below half of max CR, rising to 10 LY at max CR, times the jump
     * drive's strength (a drive damaged by a failed Hyperspace Jump reaches less far; 0 when offline).
     */
    public static float fullRangeLY(CampaignFleetAPI fleet) {
        FleetMemberAPI c = findCitadel(fleet);
        if (c == null) return RANGE_MIN_LY;
        float max = Math.max(0.01f, c.getRepairTracker().getMaxCR());
        float f = c.getRepairTracker().getCR() / max;
        float t = Math.max(0f, Math.min(1f, (f - 0.5f) / 0.5f));
        return (RANGE_MIN_LY + (RANGE_MAX_LY - RANGE_MIN_LY) * t) * driveStrength(c);
    }

    /** A Wormhole Tech system's strength on the fleet's Citadel: 1 undamaged, 0 offline or no Citadel. */
    public static float sysStrength(CampaignFleetAPI fleet, String id) {
        FleetMemberAPI c = findCitadel(fleet);
        return c == null ? 0f : Restoration.strength(c.getId(), id);
    }

    /** The jump drive's strength: 1 undamaged, 0 offline (see Restoration.strength). */
    public static float driveStrength(FleetMemberAPI citadel) {
        return citadel == null ? 0f : Restoration.strength(citadel.getId(), Restoration.JUMP_DRIVE);
    }

    /** Range of the jump the drive can make right now (0 when it can't jump). */
    public float currentRangeLY(CampaignFleetAPI fleet) {
        if (isCharged()) return fullRangeLY(fleet);
        if (canEmergencyJump()) return Math.min(EMERGENCY_RANGE_LY, fullRangeLY(fleet));
        return 0f;
    }

    // ---- fleet ---------------------------------------------------------------------------

    public static FleetMemberAPI findCitadel(CampaignFleetAPI fleet) {
        if (fleet == null) return null;
        for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            if (isCitadel(m) && !m.isMothballed()) return m;
        }
        return null;
    }

    public static boolean playerHasCitadel() {
        return findCitadel(Global.getSector().getPlayerFleet()) != null;
    }

    // ---- jump drive ------------------------------------------------------------------------

    public static List<PlanetAPI> stars(StarSystemAPI sys) {
        List<PlanetAPI> out = new ArrayList<>();
        for (PlanetAPI p : new PlanetAPI[]{sys.getStar(), sys.getSecondary(), sys.getTertiary()}) {
            if (p != null) out.add(p);
        }
        return out;
    }

    /** Radius from the star's centre at which its corona (the damaging zone) ends. */
    public static float hazardRadius(StarSystemAPI sys, PlanetAPI star) {
        float r = star.getRadius();
        for (CampaignTerrainAPI t : sys.getTerrainCopy()) {
            CampaignTerrainPlugin p = t.getPlugin();
            if (!(p instanceof StarCoronaTerrainPlugin)) continue;
            if (Misc.getDistance(t.getLocation(), star.getLocation()) > 10f) continue;
            BaseRingTerrain.RingParams rp = ((BaseRingTerrain) p).getRingParams();
            if (rp != null) r = Math.max(r, rp.middleRadius + rp.bandWidthInEngine / 2f);
        }
        return r;
    }

    /** True when the fleet is inside any star hazard (corona, pulsar beam, event horizon). */
    public static boolean inStarHazard(CampaignFleetAPI fleet, StarSystemAPI sys) {
        for (CampaignTerrainAPI t : sys.getTerrainCopy()) {
            CampaignTerrainPlugin p = t.getPlugin();
            String cls = p.getClass().getSimpleName();
            boolean hazard = p instanceof StarCoronaTerrainPlugin || cls.contains("Pulsar")
                    || cls.contains("EventHorizon");
            if (hazard && p.containsEntity(fleet)) return true;
        }
        return false;
    }

    /** True while the fleet sits in a hyperspace cell that is storming: the drive drinks the storm's energy. */
    public static boolean inHyperStorm(CampaignFleetAPI fleet) {
        if (fleet == null || !fleet.isInHyperspace()) return false;
        com.fs.starfarer.api.impl.campaign.terrain.HyperspaceTerrainPlugin hyper = Misc.getHyperspaceTerrainPlugin();
        if (hyper == null) return false;
        com.fs.starfarer.api.impl.campaign.terrain.HyperspaceTerrainPlugin.CellStateTracker cell = hyper.getCellAt(fleet, 0f);
        return cell != null && cell.isStorming();
    }

    /** True in hyperspace's deep clouds, where storms form. */
    public static boolean inDeepHyperspace(CampaignFleetAPI fleet) {
        if (fleet == null || !fleet.isInHyperspace()) return false;
        com.fs.starfarer.api.impl.campaign.terrain.HyperspaceTerrainPlugin hyper = Misc.getHyperspaceTerrainPlugin();
        return hyper != null && hyper.isInClouds(fleet);
    }

    /** Null when the fleet can charge the jump drive here; otherwise the reason it can't. */
    public static String chargeBlocker(CampaignFleetAPI fleet) {
        if (fleet == null) return "No fleet.";
        if (findCitadel(fleet) == null) return "The Citadel is not in your fleet.";
        CitadelOps self = peek();
        if (self != null && self.terminal) return "Jump drive offline until her systems are back online.";
        if (driveStrength(findCitadel(fleet)) <= 0f) {
            return "Jump drive offline: field repairs (Restoration duty) bring it back to 60%, a dock does the rest.";
        }
        if (fleet.isInHyperspace()) {
            if (inHyperStorm(fleet)) return null;
            if (inDeepHyperspace(fleet)) return "In deep hyperspace: the drive charges while a storm is on her.";
            return "In hyperspace the drive only charges inside a storm. Head into deep hyperspace.";
        }
        StarSystemAPI sys = fleet.getStarSystem();
        if (sys == null) return "Charge beside a star.";
        if (inStarHazard(fleet, sys)) return "Too close to the star. Move out of the corona.";
        boolean nearStar = false;
        for (PlanetAPI star : stars(sys)) {
            float outer = hazardRadius(sys, star) + CHARGE_BAND;
            if (Misc.getDistance(fleet.getLocation(), star.getLocation()) <= outer) nearStar = true;
        }
        if (!nearStar) return "Too far from the star. Move in to just outside its corona.";
        if (fleet.getVelocity().length() > Misc.getSpeedForBurnLevel(CHARGE_MAX_BURN)) {
            return "Hold still to charge (burn 1 or less).";
        }
        return null;
    }

    /** Systems the fleet could jump or send a scout to, nearest first. */
    public static List<StarSystemAPI> systemsInRange(CampaignFleetAPI fleet, float rangeLY) {
        List<StarSystemAPI> out = new ArrayList<>();
        StarSystemAPI here = fleet.getStarSystem();
        for (StarSystemAPI s : Global.getSector().getStarSystems()) {
            if (s == here || s.getStar() == null) continue;
            if (s.hasTag(Tags.THEME_HIDDEN) || s.hasTag(Tags.SYSTEM_CUT_OFF_FROM_HYPER)
                    || s.hasTag(Tags.SYSTEM_ABYSSAL)) continue;
            if (Misc.getDistanceLY(fleet.getLocationInHyperspace(), s.getLocation()) <= rangeLY) out.add(s);
        }
        final org.lwjgl.util.vector.Vector2f from = fleet.getLocationInHyperspace();
        out.sort((a, b) -> Float.compare(Misc.getDistanceLY(from, a.getLocation()),
                Misc.getDistanceLY(from, b.getLocation())));
        return out;
    }

    public static float distanceLY(CampaignFleetAPI fleet, StarSystemAPI s) {
        return Misc.getDistanceLY(fleet.getLocationInHyperspace(), s.getLocation());
    }

    public static float jumpFuelCost(CampaignFleetAPI fleet, StarSystemAPI s) {
        return (float) Math.ceil(fleet.getLogistics().getFuelCostPerLightYear() * distanceLY(fleet, s));
    }

    // ---- mining ------------------------------------------------------------------------------

    /** Name of the asteroid belt, field or ring the fleet is inside, or null. */
    public static String asteroidsHere(CampaignFleetAPI fleet) {
        if (fleet == null || fleet.isInHyperspace() || fleet.getContainingLocation() == null) return null;
        for (CampaignTerrainAPI t : fleet.getContainingLocation().getTerrainCopy()) {
            CampaignTerrainPlugin p = t.getPlugin();
            boolean rocks = p instanceof AsteroidBeltTerrainPlugin || p instanceof AsteroidFieldTerrainPlugin
                    || p instanceof RingSystemTerrainPlugin;
            if (rocks && p.containsEntity(fleet)) return p.getTerrainName();
        }
        return null;
    }
}
