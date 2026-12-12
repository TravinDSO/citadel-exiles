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

## Revision 3 (2026-12-12, proposed, not built): only the Citadel can end it

Status: design direction for discussion. Nothing here is built. It replaces the win condition and reshapes
the loop; purging, beacons and darkstars stay, but as early tools rather than the whole game.

### The problem with revisions 1-2

The cure is a checklist: purge every planet, install a beacon, repeat until the map is clean. Nothing in it
needs the Citadel. Any fleet with fuel and a beacon could do it, so the player is the galaxy's janitor, and
the work gets more repetitive as the Wake grows instead of less.

### The X

> You command the one ship that came through the rift with the Pale Wake. Her reactor hums the same song as
> the plague, so every navy hunts her, and only she can hear it, follow it and silence it.

Test for every feature: does it make the Citadel more singular, or the Wake more of a mind to outthink? If
neither, it is cut or postponed.

### Pillar 1: the Citadel is uniquely capable

The reactor's shared signature stops being only a curse. It is also why she is the only answer.

- **She hears the Wake.** Her reactor resonates with it. She alone detects dormant spores, hidden carriers and
  the hive's structure. The beacon lights become a reading that only her reactor can take, not a device any
  fleet could build and use.
- **She sings back.** A reactor resonance ability: stuns, lures or splits spore growth and swarms. It costs
  reactor strain and makes her signature louder, which draws hunters. No other ship has it.
- **She gets inside.** Wake strongholds deep in darkstars sit behind a membrane only her signature can pass.
  Navies physically cannot follow. That is why the factions end up needing her even while they hunt her.
- **Optional twist.** The Wake did not just come with her; it came through because of her reactor. The
  navies are half right, so "only you can end it" is responsibility, not convenience.

### Pillar 2: hunt the mind, not the mess

- The Wake has structure: a few **Hearts** (hive nodes). Each Heart drives a network of infected systems.
- Killing a Heart withers its whole network over weeks: spread stops, swarms wither, drains slow and stop.
- Choosing which Heart to hit, and when, is the strategic decision. It replaces mopping up every planet.
- Each Heart is a distinct set-piece: a different darkstar, a different defence, a different way in. A
  handful of memorable assaults instead of forty identical purges.
- Hearts are hidden. Finding one takes listening with the reactor, scouting and triangulating beacon readings.

### Pillar 3: the grind is handed off

- Once the Citadel proves the cure works (a captured sample, a beacon schematic) to a willing party, that
  party starts purging and building beacons itself. Smugglers and free ports first, then one navy.
- Allied factions handle leftover infection on their own. The player's role grows from exile, to the one who
  knows, to the one who leads the response.
- The grind shrinks as the story advances. That is the reverse of revisions 1-2.

### Pillar 4: the Wake adapts

- It counters the player's habits. Leaning on beacons makes swarms hunt beacons. Leaning on fighters brings
  spore clouds that eat fighters. Purging everything makes it go dormant and hide, so it must be heard out.
- Each act adds a behaviour: spreading, then hiding, then hunting the Citadel directly.

### Story arc: one new verb per act

| Act | Verb | What the player does | What changes |
|---|---|---|---|
| 1 | Survive | Ground zero, hunted, scouting, learning what the Wake is | Mostly built today |
| 2 | Prove it | Capture evidence, find one faction that listens, hand over the cure | Allies start the mop-up |
| 3 | Hunt the Hearts | Locate and assault Hearts inside darkstars; only the Citadel can enter | Networks wither one by one |
| 4 | Close the rift | Return to where she came in and end the source | The win, at a price |

The ending costs something real: tuning her reactor away from the Wake's song for good. That lifts the
curse but also takes the gifts (hearing, resonance). The player chooses.

### What stays, what changes

- **Stays:** purging, beacons, darkstars, Spore Blight, swarms, carriers, ground zero.
- **Changes:** the win is no longer "every trace gone". It is "every Heart dead and the rift closed", after
  which allied factions finish the cleanup.
- **New work:** the Heart structure and its networks; the resonance ability; faction hand-off and trust; act
  gates; the Heart set-pieces; the adaptive behaviours; the ending choice.

### Open questions

- How many Hearts, and are they fixed at game start or spawned as the Wake grows?
- What exactly is proof in Act 2, and which faction listens first? How does that sit with the hostility lock?
- How is "only the Citadel can enter" enforced in play, and what stops it feeling like an arbitrary key?
- Does the resonance ability work in combat, on the campaign map, or both?
- What happens if the Citadel is lost? (Today she is the run.)
- How much of revisions 1-2 becomes dead weight once Hearts exist?

## Revision 3 review (2026-12-12): what to change before building

An adversarial review of Revision 3 (Codex, GPT-6.3, high effort) is saved in full in
[PALE_WAKE_REV3_CODEX_REVIEW.md](PALE_WAKE_REV3_CODEX_REVIEW.md). Verdict: do not build Revision 3 as written.
This section keeps what we accept from it and where we disagree.

### Accepted problems

- **Hearts are still janitor work at a bigger scale.** Find, travel, fight, kill, repeat. Each Heart needs a
  different objective (not just a different look), and killing one must change what the rest of the Wake can
  do, so the order is a real choice of which war to fight. Forecast those consequences in Intel.
- **The membrane is a keycard.** "Only her frequency opens it" fails obvious questions (why can't anyone record
  the frequency?). Cut it.
- **The plan barely uses the ship.** A frigate with the same reactor powers would carry the plot. Decisive
  operations must need what only a mobile fortress has: the air group, the armour, Damage Control Parties,
  flak and the jump drive, all at once.
- **The ending is a fake choice.** Losing the power to hear the Wake after the Wake is gone costs nothing. Use
  the sacrifice the opening already sets up: the crew wants to go home.
- **"Adapts to you" punishes playing the mod.** An enemy that eats fighters undercuts a carrier mod.
  Adaptations should open new ways to use the carrier, be visible and few, and never be a hidden score.
- **Contradictions with what is built:** the briefing says the rift has closed; the crew already knows the
  beacon cure from home; the win message says the signature "was never the killer"; and today, curing a
  colony means bombarding it, which cannot earn trust.
- **Separate the story from the simulation.** The current win freezes the outbreak simulation, so any cleanup
  left for allies would stall. States: outbreak, severed, recovery, resolved; the hostility lock separate.
- **Every infection, carrier and swarm needs an owning Heart id**, with fixed Hearts made at game start. Never
  spawn more mandatory Hearts because the player took too long.
- **Bound the outbreak.** A player who ignores the Wake for cycles must not drown in it, and a player who
  clears everything early must not break the story. Never gate progress on a count of cleaned planets.
- **No single point of failure.** Several witnesses, persistent knowledge rather than one cargo item, and a
  harder solo route if every government stays hostile.
- **Loss of the Citadel near a Heart** must never strand the wreck or soft-lock the run.

### The direction we prefer: the Citadel is the missing Heart

From the review's alternative. The crossing made the Citadel part of the Wake's nervous system: a Heart it
cannot control. That explains the shared signature, why she can sense the network, why it seeks her and why
navies cannot copy her.

- **Her power is deception: she can make the Wake believe a lie.** One campaign ability (Broadcast) spending
  the existing jump-drive charge, not a new resource: Listen (reveal a link, predict a migration), Summon (draw
  swarms onto herself), Redirect (send them elsewhere; the Wake starts to suspect), Sever (force a node into a
  vulnerable state).
- **Proof is witnessed sacrifice.** Summon an attack onto the Citadel to save a colony while its people watch.
- **Navies stay capable.** They can fight swarms and contain outbreaks; only she can end it.
- **The finale:** the beacon cure from home was missing one part, a node that can give an order from inside the
  network. That is her. She holds position at ground zero and transmits while the Wake throws everything at
  her: fighters, flak, armour, damage control and the committed jump drive all matter. Retreat is allowed.
- **The choice:** both endings save this Sector. Seal the connection (exile, full jump drive), or send the cure
  home (the crew keeps its promise, at the cost of part of her jump capability).
- **Commit to the responsibility twist.** She did bring the Wake through, fleeing extermination without knowing.
  The ending acknowledges the damage instead of declaring her innocent. Navies can thank her and still demand
  accountability: rebuild reputation from a baseline adjusted by what she did in exile.

### Where we disagree with the review

- **Its smallest version is still too big** (two Hearts, a four-use ability, a contact system, a battle
  framework, two endings). Build one Heart-style operation first, play it, and only then commit to the rest.
  This is the review's own closing test: can one operation make the player feel they command the Citadel in a
  way a bigger vanilla fleet could not?
- **The Listener Heart** (bait it with contradictory signals) is clever but likely hard to read in play. Keep
  it on paper until the first operation proves out.

### Fixed in the current build from the review

- Carriers were cleaned after any battle the player was in, even a loss. Now only a win cleans them.
- The hostility lock paused while the Citadel was mothballed, stored or lost. It now always runs.
- A destroyed beacon permanently used up a stable location. It now gives it back.
- The Wake debug cheat (and its Intel reveal) was on by default. Now off.

### Next step

Prototype one operation: Summon at a threatened colony, using jump charge, with the Citadel holding while the
colony watches. Play it before building Hearts, Acts or endings.
