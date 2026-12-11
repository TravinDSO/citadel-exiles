package com.tdso.supercapitals.campaign.wake;

/**
 * Numbers for the Pale Wake infestation (docs/PALE_WAKE_CONCEPT.md). First guesses, to tune after playing.
 */
public final class WakeConfig {

    private WakeConfig() {
    }

    public static final String FACTION = "tdso_pale_wake";
    public static final String BEACON_ITEM = "tdso_wake_beacon";
    public static final String BEACON_ENTITY = "tdso_wake_beacon";
    public static final String BEACON_TAG = "tdso_wake_beacon";
    public static final String OVERLAY_ENTITY = "tdso_wake_overlay";
    public static final String BLIGHT = "tdso_spore_blight";

    /** Fleet memory: system id the spores came from. */
    public static final String MEM_CARRIER = "$tdso_sporeCarrier";
    /** Fleet memory prefix: this fleet already rolled near this planet (one roll per pass). */
    public static final String MEM_PASSED = "$tdso_sporePass_";
    /** Fleet memory: home system id of a swarm. */
    public static final String MEM_SWARM = "$tdso_swarmHome";
    /** Fleet memory: the swarm is out on a raid or a beacon hunt until this expires. */
    public static final String MEM_SWARM_BUSY = "$tdso_swarmBusy";

    // Seeding
    public static final int SEED_MIN = 2, SEED_MAX = 3;
    /** Seeded systems are at least this far from the Sector's center (core worlds), in light-years. */
    public static final float SEED_MIN_CORE_LY = 14f;
    public static final float SEED_MIN_APART_LY = 12f;

    // Carriers
    /** How close (beyond the planet's radius) a fleet must pass to pick up or drop spores. */
    public static final float PASS_RANGE = 250f;
    public static final float PICKUP_CHANCE = 0.10f;
    public static final float INFECT_CHANCE = 0.25f;
    /** Days a fleet stays a carrier if it never reaches a new system. */
    public static final float CARRIER_DAYS = 180f;
    /** Days before the same fleet can roll again at the same planet. */
    public static final float PASS_MEMORY_DAYS = 15f;

    // Stages
    /** Days for the infection to reach every planet in a system, from the first (random in this range). */
    public static final float SPREAD_TOTAL_MIN = 60f, SPREAD_TOTAL_MAX = 120f;
    public static final float DRAIN_DAYS = 365f;
    public static final float ALERT_1_DAYS_LEFT = 90f, ALERT_2_DAYS_LEFT = 30f;
    public static final float SUPERNOVA_RANGE_LY = 5f;

    // Darkstars: a drained star collapses instead of exploding (see Darkstar)
    public static final String DARKSTAR_TYPE = "tdso_darkstar";
    /** Days for a cured darkstar system (no infected planet, beacon installed) to relight fully. */
    public static final float RELIGHT_DAYS = 120f;
    /** Planets infected in each clean system within SUPERNOVA_RANGE_LY when a star collapses. */
    public static final int DARK_SEED_MIN = 1, DARK_SEED_MAX = 2;
    /** Days before the start system (ground zero) spawns its first swarm. */
    public static final float START_SWARM_GRACE_DAYS = 60f;
    public static final String ROCK_TAG = "tdso_spore_rock";
    /** In a full darkstar, every fleet's sensor range and the range it is seen from (like a nebula). Fades as it relights. */
    public static final float DARK_SENSOR_MULT = 0.5f, DARK_DETECTED_MULT = 0.5f;
    /** The fake structure an infected colony gets: vanilla tactical bombardment can target it. */
    public static final String SPORE_COLONY = "tdso_spore_colony";

    // Purge
    public static final float PURGE_RANGE = 400f;
    public static final float PURGE_FUEL_PER_RADIUS = 0.6f;
    public static final float PURGE_DAYS_BASE = 2f, PURGE_RADIUS_PER_DAY = 75f;

    // Wake Beacon
    public static final float BEACON_MACHINERY = 40f, BEACON_RARE_METALS = 15f, BEACON_SUPPLIES = 120f;
    public static final float BEACON_DAYS = 20f;
    public static final float BEACON_HULL = 400f;
    public static final float BEACON_REPAIR_PER_DAY = 0.02f;   // share of full hull
    /** Fleet points a swarm loses each day it besieges a beacon (the beacon's guns). */
    public static final float BEACON_DAMAGE_PER_DAY = 40f;
    /** Beacon hull lost per day per swarm fleet point. */
    public static final float SWARM_SIEGE_PER_FP = 0.5f;
    public static final float LIGHT_RANGE_LY = 20f;

    // Swarms
    public static final float SWARM_SPAWN_EVERY_DAYS = 30f;
    public static final float SWARM_EXTRA_EVERY_DRAIN_DAYS = 120f;
    public static final int SWARM_MAX_PER_SYSTEM = 4;
    public static final float SWARM_RAID_CHANCE_PER_DAY = 0.02f;
    public static final float SWARM_RAID_RANGE_LY = 6f;
    public static final float SWARM_HUNT_RANGE_LY = 10f;
    public static final float SWARM_WITHER_EVERY_DAYS = 3f;
    /** Stand-in hulls (vanilla) until the swarm's own bio-ships exist. Missing variants are skipped. */
    public static final String[] SWARM_VARIANTS = {"lumen_Standard", "lumen_Standard", "glimmer_Support",
            "glimmer_Assault"};
    /** Swarms are a skirmish, not a battle: a handful of small, worn frigates. */
    public static final int SWARM_SHIPS_MIN = 4, SWARM_SHIPS_MAX = 7;
    public static final float SWARM_CR = 0.5f;
}
