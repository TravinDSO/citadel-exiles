# Citadel Exiles

A [Starsector](https://fractalsoftworks.com/) mod that adds the **Citadel-class battle carrier**: a
1.5 km flying fortress with no shield, 80,000 hull, 16 fighter bays, a battery of flak, and nuclear
torpedoes. It anchors a fight, and it is slow and costly to bring back afterwards.

The mod builds a whole campaign around owning one ship that big: a hard start where she's stranded far from
home, a jump drive of her own, crews that work the ship between battles, and a way back if she falls.

> **Status:** playable, in active development. Expect balance changes between versions. Saves carry forward between versions unless the changelog says
> otherwise.

## Requirements

- Starsector **0.98.5a** (built and tested against 0.98.5a-RC8)
- No other mods needed

## Install

1. Download the zip for the latest version from the **Releases** page.
2. Unzip it into `<Starsector>/mods`, so that `mods/CitadelExiles/mod_info.json` exists.
3. In the launcher, open **Mods...** and tick **Citadel Exiles**.

Upgrading from a version called *TDSO Super Capitals* (0.14.0 or earlier)? Delete the old
`mods/TDSO-SuperCapitals` folder first: both use the same mod id, and the launcher can't load two copies.
Saves carry over.

The mod adds code and campaign data, so add it at the start of a new game. Removing it from a game in
progress breaks that save.

## Getting the Citadel

- **New game:** pick the start *"A stranded commander. A wounded battle carrier. A wormhole that went
  wrong."* (hard). Pick one of four designs (Keep, Spearhead, Monolith or Asteroid). She is thrown out of a
  rift barely alive and short of crew, with nothing else in the fleet, 100 supplies and dry tanks. Her jump
  drive, fuel skimmer, scout hangar, mining rig, freighter bay, survey suite, drill hall, picket control and
  forward engagement deck are broken too: repair them before using them. She fled her own galaxy one beacon
  short of stopping the Pale Wake, and a spore came through the rift with her. Over ten days it takes the
  system she lands in (a story message every two days while she stays): one planet, then all of them, then swarms,
  then the star collapses into a darkstar. From then on every faction takes her for the source and is
  hostile, and only shadow ports (free ports, and pirate or independent stations) will deal with her.
- **Mission:** *Citadel Trial* in the Missions menu, to try her in combat.

## Features

### In combat
- **No shield, heavy armor:** 80,000 hull and 2,500 armor.
- **Flak Barrage (right-click):** hold the button and she pours red flak toward the cursor, 24 shells a second
  bursting around the aim point up to 1,400 out, until you let go. It's pure flak: bursts shred missiles and
  fighters and can knock enemy ballistic shells out of the sky, but never touch ships, shields, stations or your
  own fighters. A 45-second magazine refills while it rests. Flown by the AI (or on autopilot), she fires it
  herself when missiles or fighters close in. Tuning: `tdso_flakBarrage` in `data/config/settings.json`.
- **16 fighter bays** with enlarged Citadel wings: about 80 fighters in the air.
- **Flak batteries** (20 medium turrets) and **nuclear torpedo tubes** in the nose. The nukes have a big
  blast that hits your own ships too.
- **Siege Drive** ship system: a one-way burn.
- **Wider combat zoom:** zoom out to 3.0 (vanilla stops at 2.0) so all of her and her weapon ranges fit on
  screen.
- **Damage control and magazine resupply:** armor and hull patch themselves up to a cap during the fight,
  and the missile launchers slowly rearm.
- **Wormhole Tech:** heavy battle damage can damage or knock out her special systems, even mid-fight
  (fighter bays first, the armored Siege Drive rarely), and losing her wrecks many at once. A damaged
  system keeps working, weaker, until its repair falls below half. Only her own crews can repair it;
  complex systems need a dock. Status lines in combat show what's damaged; progress is in Intel > Fleet log
  > Citadel Restoration. The numbers are in `data/config/settings.json` (`tdso_wormholeTech`).
- **Scuttle:** press **K** twice within two seconds to arm a 60-second countdown, and once more to stand
  down. The blast covers about a quarter of the battlefield and spares no one, her included. To change the
  key, set `tdso_scuttleKey` (an LWJGL key code) in `data/config/settings.json`.

### In the campaign
- **Marked by the Pale Wake (wormhole start):** from the collapse of her arrival system, every faction is
  hostile and stays that way until the Pale Wake itself is wiped out (see *The Pale Wake* below). Shadow ports (every free port, pirate and independent market)
  still let her dock for repairs, take Trade Runs, and open their market in person to trade and hire crew.
  Intel > Fleet log > *Marked: the Pale Wake* has the details.
- **Forward Engagement:** click a hostile fleet, then ENGAGE: one of her own fighter wings races out and pins it for
  up to 3 days so the slow Citadel can catch it, then rejoins her air group for the fight. Engage in time, or the
  wing is lost.
- **Citadel status panel:** one place for the jump drive, crew duty, repairs and the scout, with lights that
  show what she can do where she is, and buttons for all her abilities. Jumps tear open a rift like the opening.
- **Red Line Jump:** charge the drive beside a star for a week, then jump straight to a system 6-10
  light-years away. Emergency jumps from a partial charge can fall short. She crawls in hyperspace, but storms can't
  push her, and the drive charges inside a storm so she can jump out. Flying through hyperspace charges it
  too: 5% for every light-year.
- **Hyperspace Jump:** jump into hyperspace at the course set on the map. Beyond the drive's range it's a
  gamble: a failed jump falls short and tears through her systems and the drive itself.
- **Trade Run:** send a freighter to sell cargo at base price at a friendly market or shadow port. It can be robbed; hunt down
  the thieves to get the cargo back.
- **Launch Scout:** send her scout wing to survey a nearby system and file a report, or to sweep the system
  you're in, marking salvage and structures and uncovering hidden ones (it runs home if chased).
- **Crew Duty:** her crews work one job a day. Every duty goes faster with more crew, up to double at full
  berths:
  - **Restoration** of damaged Wormhole Tech. Beside an unclaimed planet, they also work it for upkeep and raw
    materials, at a risk of fatal accidents that rises with the planet's hazard.
  - **Mining** for supplies and ore in an asteroid belt, or beside an unclaimed terran or rocky planet,
    which also gives up its other resources. In a belt the crews cut up the biggest asteroids one by one for
    extra ore and local extras, and sometimes find debris, lost cargo or a weapon.
  - **Fuel skimming** at a gas giant or a star.
  - **Readiness drills.**
  - **Fabrication** of spare fighter airframes.
  - **Survey prep**, which cuts a planet's survey costs by up to half.
  - **Refining** ore and metals into supplies or heavy machinery.
  - **Beacon assembly** of a Wake Beacon: 20 crew-days, paid as it goes from 40 heavy machinery, 15 rare
    metals and 120 supplies.
- **Picket Screen:** fighters patrol around the fleet for extra sensor range while it holds position.
- **If she falls:** survivors escape in lifeboats, and her wreck stays where she died. Only you can claim it.
  Reboot her at the wreck, and she limps home nearly invisible until her systems come back online.

### The Pale Wake (wormhole start)
The killer of fringe colonies is real: a spore bloom that lives on planets and eats stars.
- **Spread:** spores ride on passing fleets (carriers, marked by a green glow) to new systems, then creep from
  planet to planet. Beat a carrier in battle to clean it.
- **Darkstars:** once every planet in a system is infected, the spores drain its star for a year, with alerts at 90
  and 30 days left. Then the star collapses into a darkstar: a black, green-veined husk. The blast seeds every
  clean system within 5 light-years. A darkstar system is almost pitch dark, lit only faintly by infected
  planets, ships and beacons, and a belt of spore rocks drifts around the dead star. Like a nebula, the dark halves every fleet's sensor range and the range it is seen from.
- **Swarms:** infected systems breed spore swarm fleets that raid nearby systems and hunt Wake Beacons. Cure
  their home system and they wither away.
- **Purge:** bombard the spores off an empty planet from its dialog (costs fuel). On a colony, use vanilla
  **tactical bombardment** and target the *Spore Colony*: the people live, and the owner reacts as usual.
- **Wake Beacons:** build one with the Beacon assembly duty and install it at a free stable location (or
  in a wide orbit of the star, if the system has none). A beacon stops the spores in its system, cleans
  carriers that arrive and points the way to nearby infections. Swarms will besiege it.
- **Relight:** a darkstar system with no spores left and a beacon in place slowly relights, over about 120
  days.
- **Win:** clear every infected planet, swarm and carrier, and every faction drops to Neutral.

[docs/PALE_WAKE_CONCEPT.md](docs/PALE_WAKE_CONCEPT.md) has the design, and
[docs/PALE_WAKE_TESTING.md](docs/PALE_WAKE_TESTING.md) has the test plan and the debug menu.

[DESIGN.md](DESIGN.md) has every number and how each system works. [CHANGELOG.md](CHANGELOG.md) lists
what changed in each version.

## Building from source

You need a Starsector install: the build compiles against the game's own jars, and the game's bundled
Java 17 runs the build.

1. Create `local.properties` in this folder, with one line:

   ```properties
   starsectorDir=C:/Games/Starsector
   ```

   Or set the `STARSECTOR_DIR` environment variable instead.

2. Build with the game's Java (Windows PowerShell):

   ```powershell
   $env:JAVA_HOME = "C:\Games\Starsector\jre"
   .\gradlew.bat jar
   ```

   That writes `mod/jars/CitadelExiles.jar`. The `mod/` folder is exactly what ships.

3. Other Gradle tasks:
   - `deployMod` copies `mod/` into `<Starsector>/mods/CitadelExiles`. Close the game first.
   - `packageRelease` writes a release zip to `build/release/`.

4. Debug menu: set `"tdso_wakeDebug": true` in `mod/data/config/settings.json`, then press
   **Ctrl+Shift+W** on the campaign map for Pale Wake cheats. Set it back to `false` before a release.

### Layout

| Path | What it is |
|---|---|
| `mod/` | The mod as the game sees it: data, graphics, `mod_info.json`, and the built jar |
| `src/main/java/` | Java source for the jar (the Pale Wake is in `campaign/wake/`) |
| `docs/` | Pale Wake design notes and test plan |
| `art/darkstar/` | Source art for the darkstar texture |
| `tools/build_hull.py` | Generates the four Citadel hull files, their sprites (from the paintings in `art/codex/`) and the mission icon (needs Pillow) |
| `tools/build_fx.py` | Builds the rift arrival's effect sprites in `mod/graphics/fx/` (needs Pillow) |
| `tools/check_variant.py` | Checks ship variants against their hulls without starting the game |
| `tools/JaninoCheck.java` | Checks that loose scripts in `mod/data` compile the way the game compiles them |

## Credits and legal

- The game, its art, sounds and code belong to Fractal Softworks. This mod includes none of them: it uses
  vanilla sprites and sounds by path, from your own install.
- This is a fan-made mod, not affiliated with or endorsed by Fractal Softworks.
- The mod's own code, data and art are released under the [MIT License](LICENSE).
