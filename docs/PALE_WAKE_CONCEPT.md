# The Pale Wake: concept (locked for the first test build)

Status: first test build written (branch `pale-wake-infestation`), not yet played. Decisions come from the
design grilling on 2026-12-08. Numbers are first guesses in `campaign/wake/WakeConfig.java`.

## Test build: how to test

- Code: `src/main/java/com/tdso/supercapitals/campaign/wake/`, plus `rulecmd/TdsoWake.java` (purge and
  install options), the `tdso_spore_blight` condition, the `tdso_wake_beacon` commodity and entities, the
  `tdso_pale_wake` faction, and the Beacon assembly crew duty.
- Starts in any wormhole-start game, including existing saves: 2-3 systems are seeded on load.
- **Ctrl+Shift+W** opens the cheat menu while `"tdso_wakeDebug": true` in `data/config/settings.json`
  (set it to false before a release). It shows every infected system and can infect, fully infect, add drain
  days, set off a supernova, spawn a swarm, make a carrier, give a beacon, purge, finish a purge, reseed and
  check the win.
- Purge: open an infected planet's dialog, "Purge the spores from orbit". Install: open a stable location
  (or the star, if the system has none free) with a beacon in the hold, "Install a Wake Beacon here".
- Intel > Fleet log > "The Pale Wake: infestation" lists known infected systems, beacons and their lights.
- Stand-ins in this build: swarms fly vanilla Remnant hulls; beacon sieges are resolved by numbers (no
  station battle); the beacon uses the makeshift comm relay sprite; carriers have a glow but no tooltip line.

## Lore

The Pale Wake is an alien spore organism. It came through the wormhole accident with the Citadel. The
Citadel's reactor still bleeds the same signature, so every navy takes her for it (the existing hostility
lock in `campaign/Signature`). The silent fringe colonies in the navies' logs were its first victims.

It spreads to planets, then drains the system's star until the star goes supernova. When the last trace
of it is gone, `Signature.clear(...)` runs: the lock lifts and every faction goes to Neutral.

## Start of the game

- At game start, 2-3 random fringe systems (far from the core worlds) are infected, at stage 1 or 2.
- Only in the wormhole start, like the hostility lock.

## Carriers (spread between systems)

- Only NPC fleets carry spores. The player never does.
- An NPC fleet that passes close to an infected planet picks up spores: about 10% per close pass.
- When a carrier enters an uninfected system, each planet it passes close to has about a 25% chance to be
  infected. After the first try (success or not), the fleet is clean.
- A carrier entering a system with a Wake Beacon is cleaned on arrival. Nothing is infected.
- Carriers are visible inside sensor range: a sickly glow, and a line in their tooltip.
- Beating a carrier fleet in combat cleans it.

## Stages (per system)

| Stage | What happens | Time |
|---|---|---|
| 1. Seeded | One planet infected | until it spreads |
| 2. Spreading | The infection spreads to the other planets in the system | about 2-4 months to reach all |
| 3. Draining | Every planet infected. The star drain starts, and swarms appear | 12 months to supernova |
| Supernova | The system and every system within about 5 light-years are destroyed for good, core worlds too | - |

- Purging any planet in stage 3 drops the system back to stage 2. The drain clock stops.
- Sector-wide alerts at 3 months and 1 month before a supernova.
- Colonized planets get a **Spore Blight** market condition: lower stability and production, worse with
  each stage.

## Purging a planet

- Any player fleet at an infected planet gets a "Purge the spores" option.
- It costs fuel by planet size, like the game's bombardment, and takes a few days in orbit.
- On a colony it also counts as a saturation bombardment, with the game's usual losses.
- Only the player purges. The factions do not fight the infection, but their fleets fight swarms they meet.

## Wake Beacon (the device)

- Built by a new Citadel crew job from heavy machinery, rare metals and supplies, over some days. Faster
  with more crew (crew output). Carried as cargo.
- Installed at a free stable location. If the system has none free, it orbits the star.
- Effects:
  - The system cannot be infected again.
  - Any carrier that enters the system is cleaned.
- It is a station with defenses and heavy armor: weaker than the Citadel, strong enough to survive one or
  two swarm attacks. A destroyed beacon must be built again.
- Eight lights, one for each 45-degree compass sector (N, NE, E, SE, S, SW, W, NW). A light glows if an
  infected system lies in that direction within about 20 light-years. Brighter means closer or further
  along. Lights from two beacons far apart cross on a target.

## A system is cured when

Every planet in it is purged, **and** a Wake Beacon is installed in it.

## Swarms

- New faction with organic bio-ship hulls (original art, painted with Codex): a few small, medium and
  large forms.
- Weapons fire phasing spore shots: they ignore shields and hit armor directly, but are weak against heavy
  armor. The Citadel (no shield, heavy armor, big air group) is the only ship with a real chance.
- Out of combat: they guard their stage 3 system, raid neighbor systems now and then, and hunt beacons
  nearby. More stage 3 systems means more pressure.
- When their home system is cured, they wither: they lose strength each day and die out in a few weeks.

## Win

All traces gone: no infected planets, no carriers, no swarms. Then `Signature.clear(...)`: every faction
goes to Neutral, and reputation works normally again.

## First test build: scope

Campaign loop first. Swarm art and combat tuning come after.

1. Infection state per system and planet, saved with the game. Seeding at start.
2. Carriers: pickup, spread on arrival, cleaning, the visible marker.
3. Stage clock, star drain, alerts, supernova (removes the systems).
4. Spore Blight market condition.
5. Purge action at an infected planet.
6. Wake Beacon: crew job, cargo item, install, station entity with defenses, cleaning, the eight lights.
7. Stand-in swarm fleets (simple, vanilla-like) that guard, raid, hunt beacons and wither.
8. Win check that calls `Signature.clear(...)`.
9. Intel entry: infected systems, stage, time to supernova, beacons.
10. Debug commands (Console Commands mod): infect a system, set a stage, speed up the clock, spawn a
    swarm, give a beacon, cure a system, check the win.

## Open questions for later

- Swarm fleet strength by stage, and the exact anti-shield weapon rules.
- Beacon cost and build time; beacon station stats.
- Purge fuel cost and days.
- How the supernova looks (effect, and what is left: a nebula, a black hole or nothing).

## Revision 2 (2026-12-08): darkstars instead of destroyed systems

Removing systems breaks missions, contacts and the main story (vanilla only flags about 30 colonies as
story-critical; Galatia Academy, gates and mission sites are not flagged). So a drained star no longer
destroys anything:

- **Darkstar.** When the drain ends, the star collapses into a darkstar. The system stays, with its planets,
  colonies, stations and jump points. The blast (flash and shockwave) still plays.
- **Seeding chain.** Every system within 5 light-years is seeded (1-2 infected planets, stage 1). They spread
  over months, so the player has time to answer.
- **Cure.** Purge every planet and install a beacon in a darkstar system: the star relights slowly over some
  months.
- **Darkness.** A darkstar system is nearly black. Only the space close to the star is lit. A faint pale
  green glow fills the dark but does not help much. Infected planets and fleets give off a little light,
  enough to help in encounters.
- **Spore asteroids.** Darkstar systems have asteroid-size spore masses floating in fields. On the map and in
  battles they act like normal asteroids: ships that hit them take damage. No loot.
- **Start system.** The system the Citadel arrives in is ground zero: a darkstar from day one, every planet infected. Its first swarm waits 60 days.
- **Colonies: vanilla tactical bombardment.** An infected colony gets a "Spore Colony" target in vanilla's
  tactical bombardment (a structure tagged `tactical_bombardment`, which is how vanilla picks targets). Bombing it
  clears the colony's spores; the people live. Vanilla counts this as an attack, so the owner faction turns
  hostile, as with any tactical bombardment.
- **Planets with no colony** keep the mod's own "Purge the spores from orbit" option. Vanilla bombardment only
  exists at colonies: uninhabited planets have no bombardment menu at all (MarketCMD checks
  `isPlanetConditionMarketOnly`). The purge text and picture will match vanilla's bombardment.
- The hyperspace remnant nebula (revision 1) goes away: nothing is destroyed, so there is no scar to show.
