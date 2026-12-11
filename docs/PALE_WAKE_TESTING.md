# Pale Wake — Test Plan

How to test the Pale Wake spore system in game.
Mark each box when the test passes.

## Before you start

1. Close the game before you install a new build.
2. Install with:
   ```
   .\gradlew.bat deployMod "-PstarsectorDir=C:/Program Files (x86)/Fractal Softworks/Starsector"
   ```
3. Make sure `mod/data/config/settings.json` has `"tdso_wakeDebug": true`.
4. Start the game. Press **Ctrl+Shift+W** on the campaign map to open the debug menu.
5. Use a copy of your save for tests that change factions (the win test).

**Set `tdso_wakeDebug` to `false` before a public release.**

## Debug menu (Ctrl+Shift+W)

| Option | What it does |
|---|---|
| Infect one more planet here | Infects one clean planet in this system |
| Fully infect this system (stage 3) | Infects all planets here |
| Drain +60 days in every stage 3 system | Moves the darkstar timer forward |
| Collapse this star into a darkstar now (with blast) | Instant collapse, with the blast and seeding |
| Relight this darkstar now | Instant cure of the darkstar |
| Spawn a swarm here | Makes a spore swarm fleet |
| Make the nearest NPC fleet a carrier | Makes a fleet carry spores |
| Give 1 Wake Beacon | Adds a beacon to your cargo |
| Purge every planet here | Cures all planets here |
| Finish the current purge now | Ends a running purge |
| Seed again (2-3 new systems) | Starts new infections |
| Check the win now | Runs the win check |
| Start the 10-day ground zero countdown here | Restarts the arrival countdown in this system |
| Ground zero: skip to the next step | The next countdown step plays when the menu closes |
| Clear the whole Wake now | Purges every planet, removes all swarms, cleans all carriers, then checks the win |
| Repair the fleet | Hull, armor, CR, full fuel, +2000 supplies |
| Repair every Citadel system | Jump drive, bays, utilities |

## Already confirmed

- [x] Start system is a darkstar on a new game, with all planets infected. (Before the countdown change: now it falls over 10 days.)
- [x] Purge of an empty planet: dialog closes, bombard animation plays, green haze clears.
- [x] Start system can be cured (beacon + all planets clean → relight).
- [x] Collapse plays the blast and infects nearby systems.
- [x] Darkstar shows the veined black look.

## Ground zero countdown (new game)

The arrival system falls over 10 days, counted from when the XO's briefing closes. A step plays every 2 days.

1. Start a new game with the wormhole start. Stay in the arrival system.
- [ ] Factions are not hostile before day 10. The briefing tells the new story.
- [ ] Day 2: a dialog. One planet gets the green haze.
- [ ] Day 4: a dialog. Every planet has the haze.
- [ ] Day 6: a dialog. 1 small spore ship appears. It does not chase you.
- [ ] Day 8: a dialog. The system gets darker.
- [ ] Day 10: a dialog shows first. When you close it, the star collapses with the blast. Your fleet takes no damage.
- [ ] Day 11: a summary dialog explains the darkstar (dark, half sensors, spore drift, swarms, spread, what to do). It shows even if you left the system.
- [ ] After day 10: every faction is hostile. Intel shows "Marked: the Pale Wake".
2. Start another new game. Leave the system before day 10 (or use the debug countdown in a system, then leave).
- [ ] No dialogs. Small log messages only.
- [ ] The system still becomes a darkstar on day 10, and factions turn hostile.
3. About 60 days later:
- [x] The day 3 swarms start to chase you.

## Tests passed before the countdown change

### 1. Spore Colony and vanilla tactical bombardment
1. Go to a system with a colony owned by another faction.
2. Use "Infect one more planet here" until the colony planet is infected.
3. Wait 1 day.
- [x] The colony shows a "Spore Colony" building.
4. Open the colony. Do a **tactical** bombardment.
- [x] "Spore Colony" is a target.
- [x] Next day, the planet is clean. The colony keeps its size.
- [x] The owner faction reacts like a normal tactical bombardment.

### 2. Darker star look
- [x] The darkstar is dark, not bright green. The veins still show.
- [x] The rim glow is faint.

### 3. Beacon lights and swarm siege
1. Use "Give 1 Wake Beacon". Install it at a stable location or the star.
- [x] The beacon shows its light on the map.
2. Go to a nearby infected system. Use "Spawn a swarm here". Wait some days.
- [x] The swarm moves to attack the beacon.
- [x] The beacon hull goes down in the intel screen.

### 4. Carriers
1. Use "Make the nearest NPC fleet a carrier".
- [x] The fleet has a green glow.
2. Fight and beat that fleet.
- [x] The glow is gone after the battle.
3. Make another carrier and let it travel.
- [x] It infects a new system later.

### 5. Swarms die out
1. Spawn a swarm. Then use "Purge every planet here".
- [x] The swarm loses a ship about every 3 days.
- [x] The swarm goes away at the end.

### 6. Natural drain alerts
1. Fully infect a system. Use "Drain +60 days" a few times.
- [x] An alert shows at 90 days left.
- [x] An alert shows at 30 days left.
- [x] At 0, the star collapses with the blast and seeding.

### 7. Beacon assembly crew duty
1. Set the crew duty to "Beacon assembly". Carry the materials.
2. Let some days pass.
- [x] Progress goes up each day.
- [x] Materials go down each day.
- [x] A beacon is added to cargo at 100%.

### 8. Win
**Use a save copy.**
1. Use "Clear the whole Wake now". It also runs the win check.
2. Darkstars do not have to be relit for the win.
- [x] All factions go to Neutral.

### 9. Darkness and spore rocks
- [x] Far from the star, the system is hard to see.
- [x] Infected planets, ships and beacons give a small light.
- [x] Spore rocks in battle hit ships and do damage.
- [ ] In a darkstar system, the sensor range tooltip shows a "Darkstar" x0.5. Fleets see you later.

### 10. Save and load
1. Save while a darkstar is relighting. Load the save.
- [x] The darkness is still there.
- [x] The relight % is the same.
- [x] The star look is still dark.

## Report a problem

Send:
- A screenshot.
- The last lines of `C:\Program Files (x86)\Fractal Softworks\Starsector\starsector-core\starsector.log`.
- What you did just before.
