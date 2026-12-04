# Citadel-class Battle Carrier — design spec

The mod ships as **Citadel Exiles** (it was TDSO Super Capitals up to 0.14.0). Keep every id (`tdso_*`), the
mod id `tdso_supercapitals` and the `com.tdso.supercapitals` package as they are: saves store them.

## Fantasy

A flying fortress you anchor the fight on. No shield and no shield
management. It soaks fire, keeps launching fighters and throwing flak, and
outlasts everything around it. The cost is paid after the battle: it is slow
and expensive to bring back to full readiness.

## Scale

| | Value |
|---|---|
| Sprite | 4 designs (Keep, Spearhead, Monolith, Asteroid), each 1200 px long, 440-560 px wide, nose up. Made by `tools/build_hull.py`; hull textures painted with Codex image generation, stored in `art/codex/<hull>_raw.png` |
| Lore length | ~1.5 km (the sprite is "scale-bent": ~0.75 m/px would give 900 m) |
| vs Invictus | 2.9× the sprite length (420 px) |

## Stats vs the Invictus (largest vanilla ship you can own)

| Stat | Invictus | **Citadel** | Why |
|---|---|---|---|
| Hull | 40,000 | **80,000** | "doesn't go down" |
| Armor rating | 10,000 (ablative: counts as far less) | **2,500**, no ablative | Real armor. At 2,500 most hits do near the 15% floor, and the 1200 px hull has ~3× the armor cells |
| Shield | none (phase-type slot) | **none** | Same trick as the Invictus: `PHASE` type with a non-phase defense |
| Right-click defense | Canister Flak | **Canister Flak** | Battlestar flak barrage |
| Ship system | Lidar Array | **Siege Drive** (v0.3.1; was Reserve Deployment) | One-direction burn. Must be the main system: see the crash note below |
| Fighter bays | 0 (+Converted Hangar) | **16** | Launch pods on both flanks (v0.2: was 8). v0.4: bigger Citadel wings, **80 fighters** up |
| Flux cap / diss | 30,000 / 500 | 50,000 / 1,800 | No shield, so flux is only for guns |
| Ordnance points | 240 | 1,250 | v0.4: raised to fit the bigger wings |
| Speed / turn | 35 / 4 | **20 / 2** | Slow, ponderous |
| Mass | 10,000 | 30,000 | Shrugs off rams |
| Deploy points | 60 | **120** | 40% of a 300-point battle |
| Peak performance | 1,200 s | **2,400 s** | Stays through the whole engagement |
| CR loss after peak | 0.25 %/s | 0.20 %/s | |
| CR recovery | 3 %/day | **1 %/day** | The "LONG repair" — about 2+ months from low CR |
| Supplies / recovery | 60 | **150** | Expensive to bring back |
| Supplies / month | 60 | 100 | |
| Crew min / max | 4,000 / 6,000 | 7,000 / 10,000 | |
| Burn | 6 | 5 | |

Built-in hullmods: Reinforced Bulkheads, Armored Weapon Mounts, Distributed
Fire Control (weapons stay online under fire), Expanded Missile Racks (v0.2).

## Weapon layout

| Slots | Count | Role |
|---|---|---|
| Large missile hardpoint (nose) | 2 | **Nuke tubes** — custom `tdso_nuke` |
| Large ballistic turret (spine) | 6 | Main battery |
| Medium ballistic turret (pod edges, bow, stern) | 20 | **Flak batteries** — custom `tdso_flak_battery` |
| Large missile turret (spine) | 4 | Squall barrage ×2, Locust anti-fighter ×2 |
| Medium missile turret (spine edges) | 10 | Harpoon pods ×6, Pilum ×4 |
| Small ballistic turret | 6 | Close-in PD |
| Launch bays | 2 slots × 6 launch points | 16 fighter bays |

## The flak battery — `tdso_flak_battery` (v0.2)

v0.1 used vanilla Dual Flak: 400 range, point defense only, frag damage. On a
1200 px hull most threats never came within 400 px of a given mount, and it
never fired at ships. Play test verdict: useless.

| | Dual Flak (vanilla) | **Bulwark Flak Battery** |
|---|---|---|
| Range | 400 | **900** |
| Damage | 150 frag (¼ vs armor) | **80 HE** per shell, 6-shell bursts |
| Targets | missiles, fighters only | **fighters and ships first, missiles when nothing else** |
| Fuse | close proximity only | Devastator-style random fuse: bursts fill the air |
| Turn rate | 60 | 60 |
| OP | 12 | 14 |

## Citadel air group — bigger wings (v0.4)

Replaces the lost Reserve Deployment surge with a permanently larger screen.
Same vanilla fighters, more per wing, OP scaled per fighter. Tagged
`no_drop, no_sell` so they never appear in markets or loot.

| Wing id | Fighter | Vanilla size | Citadel size | OP |
|---|---|---|---|---|
| `tdso_broadsword_wing` | Broadsword | 3 | 6 | 16 |
| `tdso_thunder_wing` | Thunder | 2 | 5 | 25 |
| `tdso_longbow_wing` | Longbow | 2 | 5 | 30 |
| `tdso_xyphos_wing` | Xyphos | 2 | 4 | 36 |

4 of each = 80 fighters (was 36). 6 is the vanilla maximum wing size.

## Hold the line — field repair and resupply (v0.5)

Built in. Loose hullmod scripts in `mod/data/hullmods/`.

| Piece | Effect |
|---|---|
| **Nuke reload** (weapon data) | Each tube rearms 1 warhead every 90 s, up to its magazine |
| **Magazine Resupply** `tdso_magazine_resupply` | Every 45 s, each missile launcher that does not rearm itself regains 25% of max ammo |
| **Damage Control Parties** `tdso_damage_control` | Armor cells patched back to **60%**, hull restored to **50%**, at 0.6%/s and 0.12%/s; **35%** rate if hit in the last 3 s. Weapon and engine repair 50% faster. (v0.6; v0.5 was 75%/60%, 1%/0.2%/s, 50% under fire: too tanky) |

The caps are the point: field repairs keep it fighting, damage below the
caps waits for the yards. Note Expanded Missile Racks also doubles the nuke
magazine (2 → 4 per tube).

## Siege Drive — `tdso_siegedrive` (v0.3)

A Burn Drive for a 1200 px hull: commit to a heading, build speed slowly,
brake fast, wait a long time to do it again. Loose stats script
`data/shipsystems/scripts/TdsoSiegeDriveStats.java`, compiled by the game
like vanilla's `BurnDriveStats`.

| Phase | Time | Effect |
|---|---|---|
| Line up (charge up) | 5 s | Turning and strafing locked; no thrust bonus |
| Burn (active, toggle) | up to 20 s | Top speed +140 (20 → 160), acceleration only +12 (~9 s to full speed); forward only; weapons and fighters keep working |
| Brake (down) | 3 s | Speed bonus gone, deceleration +60 |
| Recover (cooldown) | 40 s | |

v0.3 put it in the right-click (defense) slot. **That crashed the game on
deploy**: the Burn Drive AI reads the ship's main system and failed to cast
Reserve Deployment to a drive. v0.3.1 moves it to the main system slot and
restores Canister Flak on right-click; Reserve Deployment is gone.

If braking feels slow, set `clampMaxSpeedAfter` to `true` in the `.system` file.

## The nuke — `tdso_nuke_launcher` (data-only)

| | Value |
|---|---|
| Slot | Large missile |
| Ammo | 2 per launcher, no reload |
| Damage | 10,000 high explosive, area |
| Blast | 300 px full-damage core, 600 px radius |
| Guidance | Slow, lightly guided; 1,500 HP so point defense struggles to kill it |
| Friendly fire | **Yes** — the blast hits everything, including your own fighters |
| Art | Reuses vanilla Cyclone launcher and torpedo sprites by path (not copied) |

## Still to do

- How the player gets one outside the wormhole start: unique derelict/quest, rare blueprint, or a faction.
- Real art to replace the placeholder sprite.
- More balance passes after play testing.

## Play test log

- **v0.1 (2026-12-02):** loaded and ran cleanly. Verdict: needs a lot more
  fighters and missiles; flak useless. → v0.2.
- **v0.2 (2026-12-02):** loaded and ran cleanly. Verdict: went well.
  Main guns set to autofire (nukes stay manual). Asked for a one-way drive → v0.3.
- **v0.3 (2026-12-02):** Siege Drive in the right-click slot crashed on deploy → v0.3.1 moved it to the system key.
- **v0.4 (2026-12-02):** ran cleanly. Asked for slow nuke reloads and critical repair, "alone in the black" → v0.5.
- **v0.5 (2026-12-02):** ran cleanly. Verdict: a little too tanky → v0.6 cut the field repairs (base hull/armor unchanged).

## Open questions

1. Final ship name and class name.
2. Ship system: Reserve Deployment (fighter ops) vs Damper Field (pure tank).
3. Who builds it / how the player gets it.

## Wormhole start (v0.7)

New-game option "A stranded commander. A wounded battle carrier..." (`data/campaign/rules.csv`,
`TdsoWormholeStartCMD` -> `campaign/WormholeStart`). After vanilla's standard starting script:

| State | Value |
|---|---|
| Player faction name | Citadel Exiles |
| Crew | 85% of minimum (5950 / 7000) |
| Hull / armor / CR | 10% / 20% (every cell) / 15%: critical, one step above terminal. Red alarm lights flash until repairs bring the hull to 25% (`arrival/CriticalAlarm`) |
| Wings | 2 of 16 bays fitted; the 14 stripped wings go to cargo |
| Cargo | 200 supplies, 40 heavy machinery, 20,000 credits |
| Location | random uninhabited, unflagged system 4-10 LY from the nearest market (fallback: Corvus) |

The start knocks every Wormhole Tech system offline (see "Wormhole Tech damage (v0.16)" for the hullmod
and the repair records). Repair queue, worked one job a day by `RestorationScript`, shown on Intel > Fleet
log > Citadel Restoration:

| Job | Where | Work days |
|---|---|---|
| Damage Control Parties | field | 20 |
| Fighter bays 1-14 | field | 6 each |
| Magazine Resupply | field | 15 |
| Expanded missile racks | dock | 20 |
| Nuclear torpedo tubes | dock | 25 |
| Siege Drive | dock | 30 |

- Field: needs >= 20 heavy machinery in cargo, costs 5 supplies (3 before v0.13) and 0.25 heavy machinery per day.
- Docked (within radius+400 of a non-hostile market with a spaceport): 3x speed, 9 supplies/day,
  no machinery; dock jobs go first.
- Hull, armor and crew recover the normal way (supplies, hiring).
- All jobs done: the systems are online; the hullmod and the intel stay (v0.16; before, both were removed).
- Field total is about 119 days (~600 supplies); dock total 75 work days = 25 days docked.

## Wormhole Tech damage (v0.16)

Every Citadel's special systems can be knocked offline, not just the wormhole start's.

- **Hullmod:** Wormhole Tech (`tdso_wormhole_damage`, the id kept for saves; it was "Wormhole Damage") is
  built into all four hulls. It reads the ship's repair record and switches off whatever is offline: bays
  (fewer fighter bays), Damage Control, Magazine Resupply, missile racks (-100% ammo), nukes (disabled
  weapons), Siege Drive (held on cooldown). Its tooltip lists what is offline, or "all systems online".
- **Records:** one `Restoration` per Citadel, in a map under persistent data key `tdso_restorations`, keyed
  by fleet member id. No record, or no unfinished job, means fully online. Older saves: the single record
  under `tdso_restoration` moves into the map on load, and the old perma-mod copy of the hullmod is removed.
- **Combat tracking** (`SystemDamage.track`, from the hullmod, campaign battles only): for each engagement,
  the worst hull loss and worst armor loss from the start of it, and the CR she deployed at.
- **After each battle** (`CitadelLossListener` -> `SystemDamage.afterBattle`):
  severity = 0.6 x hull lost + 0.4 x armor lost (fractions of max; engagements in one battle add up, capped
  at 1). Below 40% CR at deployment it is multiplied by up to 2 (at 0 CR). Below 0.10 nothing breaks.
  Each online system then breaks with chance (severity - 0.10) x exposure (max 95%):

| System | Exposure | Where repaired | Work days |
|---|---|---|---|
| Fighter bay (each) | 0.30 | field | 6 |
| Magazine Resupply | 0.25 | field | 15 |
| Expanded missile racks | 0.20 | dock | 20 |
| Damage Control Parties | 0.12 | field | 20 |
| Nuclear torpedo tubes | 0.10 | dock | 25 |
| Siege Drive | 0.06 | dock | 30 |

- A hit adds 25% to 100% of a full repair (more for worse fights); hitting a system that is already offline
  sets its repair back.
- Rough results with 16 bays online: a hard fight (30% hull, 60% armor lost) costs about 1.5 bays, with an
  8% chance for Magazine Resupply and 2% for the Siege Drive. A brutal one (50% / 90%) about 2.7 bays.
- **Losing her** (`CitadelWreck.create` -> `SystemDamage.applyLoss`): each bay 50%, each other system
  exposure x 2.5 (max 85%: Magazine 62%, racks 50%, Damage Control 30%, nukes 25%, Siege Drive 15%), and
  always at least one system besides the bays. Each hit adds 60-100% of a full repair.
- Rolls are seeded from the member id and the player battle seed, like vanilla d-mods, so reloading does
  not reroll them.
- Autoresolved battles (no combat) can't be measured, so only losing the ship damages systems there.
- Each Citadel's own crews work her queue each day, with the same field/dock rules and costs as above.

### Open items (v0.16)

Tracked in GitHub issue #1 (https://github.com/TravinDSO/citadel-exiles/issues/1).

**Check before release (one play test):**
1. Wings in broken bays: bays are cut from the end (`getNumFighterBays` -1 per broken bay), so "Fighter bay 3"
   can be listed while bay 16's wing stops launching. Check whether refit leaves that wing or moves it to cargo.
2. Battles with several fights: assumed `reportBattleOccurred` fires once per battle, with engagements adding
   up. If it fires per engagement, each gets its own roll (a little harsher than intended).
3. Old save conversion: a 0.15 save mid-restoration should keep its progress and drop the old perma-mod.
4. Balance: about 1.5 bays per hard fight is simulated, not play tested.

**Gaps:**
5. Autoresolved battles only damage systems on a loss. Could estimate from the hull she lost.
6. Citadel Restoration only lists Citadels in the fleet; a wreck's damage is invisible until reclaimed.
7. Systems only break after the battle. Could fail mid-combat at hull thresholds (more dramatic, more work).
8. Bay jobs are numbered but not tied to a slot. Either disable that exact bay or show "N of 16 bays offline".

**Not built yet:**
9. Combat readouts: per-system offline lines, and Damage Control progress toward its caps.
10. Vanilla skills: let the d-mod avoid/acquire stats (`DMOD_AVOID_PROB_MOD`, `DMOD_ACQUIRE_PROB_MOD`) cut
    Wormhole Tech damage too.
11. Pay to repair at a dock: credits for an instant fix, like vanilla restore.
12. Partial damage: a damaged Siege Drive or nuke tube works at reduced strength instead of off.
13. Move exposure values and damage rates into `settings.json`.

**Release prep:** version 0.16.0 in `mod_info.json`, turn "Unreleased" in the changelog into 0.16.0, update
the mod description, `packageRelease`.

Suggested order: 1-4 first; then 6 and 9 (most value for the least work); 7 and 12 are bigger design changes.

## Citadel campaign systems (v0.8)

Run by `CitadelCampaignScript` whenever a Citadel is in the player fleet; state in `CitadelOps`
(persistent key `tdso_citadel_ops`). Abilities are granted and put in empty hotbar slots automatically.

### Red Line Jump (`tdso_red_line_jump`)
- Charge: 7 days, holding still (burn <= 1.5) within 1500 units outside a star's corona. Inside the corona, a pulsar beam or an event horizon it won't charge. Leaving pauses the charge.
- Range: 6 LY at <= 50% of max CR, rising linearly to 10 LY at max CR.
- Each jump costs 15% CR, plus fuel equal to flying the distance.
- Emergency jump: from 25% charge, up to 6 LY, costs 25% CR.
  - Chance to fail = 1 - charge.
  - A failed jump drops the fleet into hyperspace 25-85% of the way there.
- Can't jump from hyperspace.
- Hyperspace drag: fleet max burn x0.4 in hyperspace (Citadel 5 -> 2).
- Jump range on the map: the Intel entry "Red Line: jump range" (Fleet log) draws arrows to every reachable system.
  - Green: full charge only. Orange: also within emergency range.
  - The API doesn't allow a custom range circle like vanilla's fuel range.

### Launch Scout (`tdso_launch_scout`)
- One wing (Wolf + Kite, player faction) flies to the current system or one within 10 LY.
- It surveys for 2 days: preliminary survey of every planet, and the system marked as visited.
- It files a Scout Report intel (settlements, hostile and other fleets, salvage, asteroid sites, bodies), kept 120 days, then flies home.
- Turnaround: 3 days. Lost wing: 25 supplies and a 20-day rebuild.

### Mining Run (`tdso_mining_run`) — retired in v0.9
- Replaced by the Mining crew duty. The abilities.csv row stays so older saves load; the campaign
  script removes the old button from the player and the bars.

## Crew duties and picket screen (v0.9)

The crews work one duty a day (`tdso_crew_duty`, opens a menu). Field repairs only run on Repairs duty;
yard work at a dock is unaffected. Duties needing a place also need the fleet to hold position.

**Crew output (all duties, Restoration included):** a factor on every duty's daily output, from `CitadelOps.crewFactor`: 1.0 at the fleet's minimum crew; below it crew / minimum, floor 0.25; above it a straight line to 2.0 at the fleet's maximum crew (unmothballed ships). Mining supplies and goods, skimming fuel, drill CR, refining limits, fabrication, Restoration and survey prep speed all scale. Where output uses inputs (fabrication, Restoration supplies, refining), inputs scale with it, so the cost per unit stays the same.

| Duty | Where | Cost | Gain |
|---|---|---|---|
| Restoration (default, was "Repairs") | anywhere | per Restoration | the wormhole-damage queue away from a dock |
| Restoration + planet work | holding beside a planet with no colony or owner (condition-only market, radius + 400), >= 20 heavy machinery | 0.25 heavy machinery/day; crew lost to accidents | Restoration as normal, plus supplies = upkeep x 1.00 (no surplus, repairs not covered; v0.13), plus raw materials per day by resource tier (1st..5th): ore 1-5, rare ore 0.4-2, volatiles / organics / food (farmland) 0.5-2; capped by cargo space; weekly message |
| Mining | asteroid belt/field/ring, or beside an unclaimed terran/rocky/barren planet (radius + survey range); >= 20 heavy machinery | 0.25 heavy machinery/day; planetside accidents as for Restoration planet work | upkeep x 1.1, plus ore: 60 ore + 3 rare ore/day from asteroids, or 30 ore/day from a planet plus 120 credits' worth per tier of each resource condition (ore, rare ore, volatiles, organics, food; units = credits / base price), as cargo space allows. Refining: 120 ore + 20 rare ore smelted/day (2:1), up to 30 supplies (2 metals each) or 12 heavy machinery (2 metals + 0.25 rare metal) a day. One belt day = 15 supplies after refining, about 4 days of Citadel upkeep. Upkeep = ships' monthly maintenance / 30 + personnel + over-capacity costs. Since v0.13 supplies spent on repairs and CR recovery are not covered (before, they were, for extra heavy machinery) |
| Fuel skimming | gas giant (within 500 of surface) or the star's charge band | — | 15 fuel/day (gas giant), 8/day (star), up to tank room |
| Readiness drills | anywhere | 4 supplies/day | +2% CR/day up to max (longer jump range) |
| Fabrication | anywhere | 3 supplies + 1 heavy machinery per pack, pro-rata | 1 spare airframe pack per 3 days, max 10 |
| Survey prep | beside a planet needing a full survey (radius + 400) | — | three stages in order, each cutting that cost by up to 50% (never below the game's 5 / crew 10): heavy machinery (5 days), supplies (7 days), crew (9 days); 21 days total at full readiness; progress kept per planet. Since v0.13 no mining meanwhile: the fleet pays upkeep while it waits (before, it cut costs to the minimum and mined to break even) |
| Refining (supplies / heavy machinery) — v0.14 | anywhere, >= 20 heavy machinery | 0.25 heavy machinery/day while working | smelts up to 120 ore/day (2 ore -> 1 metal) and 20 rare ore/day (2 -> 1 rare metal), then makes up to 30 supplies/day (2 metals each) or 12 heavy machinery/day (2 metals + 0.25 rare metal each). Uses any ore/metals in the holds, mined or bought. Follows vanilla's Refining -> Heavy Industry chain; the labor adds value: 4 ore (~40 cr) -> 1 supply (~100 cr), 4 ore + 0.5 rare ore (~65 cr) -> 1 heavy machinery (~150 cr). Two menu entries, one per product |

- **Spare airframes:** vanilla replaces fighters free after battle, so airframes are a combat boost
  instead. While any are racked, the Citadel's fighter refit time is x0.65 and the replacement rate
  drains half as fast. Each campaign battle uses 2 (once per battle, in the hullmod's `advanceInCombat`).
- **Survey prep** progress per day = fleet readiness (average of each active ship's CR / its max CR),
  never below 0.2, so a fully ready fleet finishes in 3 weeks and a battered one takes up to 15.
  - Machinery and supplies use the game's own survey-cost reduction (`Stats.getSurveyCostReductionId`)
    through the Citadel Command hullmod, like vanilla's surveying equipment. SurveyPluginImpl rounds to
    tens and clamps at 5; a finished stage reduces the cost by 50% of its base, never below 5.
  - Vanilla has no crew reduction, so the crew stage is a temporary mult on the fleet's
    `Stats.SURVEY_COST_MULT`, applied each frame only while the fleet is beside the prepared planet.
    It cuts crew by up to 50%, never below 10. Survey XP is unaffected (vanilla copies the
    XP mult before it adds fleet mods).
- **Planetside accidents (v0.13):** while working a planet, each day rolls an accident: chance
  1% + 5% x hazard (capped at 30%), where hazard is the sum of the planet's condition hazards as the game
  rates them for colonies (0.25 = +25%). An accident kills (10..30) x (1 + hazard) crew; the cause in
  the message comes from the planet's worst condition (quake, radiation, toxic air, storm...). Planets
  never run out: the cost of staying is crew, not depletion.
- **Why v0.13:** holding beside a planet had become free, because mining paid for upkeep and repairs
  while survey prep and Restoration ran. Now waiting costs supplies (repairs, field Restoration) and,
  on a planet, crew.
- **Picket Screen** (`tdso_picket_screen`, toggle): runs alongside any duty. While holding position in
  a system: sensor range +50% x (online bays / 16), 1 supply/day. Recalled automatically when supplies run out.

## If the Citadel falls (v0.10, reboot v0.11)

- **Vanilla can't take her.** The hull has the `UNBOARDABLE` hint (and each Citadel variant the `unboardable`
  tag, added on load), so the post-battle recovery screen never offers her, and the `no_derelict` tag stops
  `CoreScript` spawning a vanilla derelict of her that anyone could recover with D-mods.
- **The wreck** (`campaign/wreck/CitadelWreck`): after any player battle, `CitadelLossListener` checks
  `Misc.getSnapshotMembersLost(playerFleet)`. If the Citadel is among them, a vanilla `wreck` entity
  (DerelictShipEntityPlugin, drawn with `tdso_citadel_Standard`, no expiry) is placed at the fleet's position,
  tagged `tdso_citadel_wreck`. The original `FleetMemberAPI` is kept in persistent data, so reclaiming brings
  back the same ship: name, id, Restoration progress.
- **Only the player can claim it.** `TdsoCampaignPlugin.pickInteractionDialogPlugin` opens `WreckDialog` for the
  tag at MOD_SPECIFIC priority, so the vanilla salvage screen never appears. AI fleets don't interact with wrecks.
- **Reboot (v0.11), always possible at the wreck:**
  - With materials: 100 supplies + 40 heavy machinery; she returns at 10% hull.
  - Emergency: free, the crews strip the wreck; she returns at 3% hull.
  - Both return her at 0 CR with repairs on, in the **terminal state** (`wreck/Terminal`, state in `CitadelOps.terminal`):
    - Fleet burn capped at 2 everywhere (one per-frame fleetwide burn mult; it replaces the hyperspace drag).
    - Detected range ×0.1 for the whole fleet (Go Dark is ×0.5).
    - Jump drive, Launch Scout, Picket Screen, crew duties and field Restoration are off.
    - Days count only while in a star system (not hyperspace), moving or not: 7 with materials, 21 emergency.
      Then the state clears with a message and everything works again.
- **Survivors:** 25% of her minimum crew (1750) in Citadel Lifeboats (a skin of the vanilla Kite using the
  vanilla aeroshuttle sprite, weapons removed, 300 crew each via the `tdso_lifeboat` hullmod, up to 8 boats).
  - Other ships survived: the lifeboats and crew join the fleet, with a message.
  - Whole fleet lost: `TdsoCampaignPlugin.pickRespawnPlugin` replaces the game's respawn with
    `LifeboatRespawnDialog`: a new player fleet of lifeboats (officers kept, 10 supplies and 25 fuel per boat)
    600 units from the wreck. Modeled on vanilla `StandardRespawnDialogPluginImpl`.
- **Fleet log:** "Wreck of the <name>" intel, marked important, with the wreck as its map location.

## Scuttle (v0.12)

- `combat/TdsoScuttlePlugin`, an EveryFrameCombatPlugin registered in `mod/data/config/settings.json` ("plugins").
- Press the key (`tdso_scuttleKey`, default 37 = K) twice within 2 s to arm; press it again to abort. It works
  for the player's Citadel whether or not you pilot her; the AI never uses it.
- Countdown: 60 s of combat time. Floating text every 10 s (each second for the last 5), a status line when
  piloting her, and the gate-explosion windup sound at 10 s. It's cancelled if she dies, retreats or leaves play.
- Blast: radius = sqrt(map area / 4π) (a quarter of the map's area), at least 3000. Full strength inside 40% of
  the radius, falling off with the square of the distance to 0 at the edge. Ships take up to 600k HE, bypassing
  shields, in 6 hits (phase cloaks are forced off), and are pushed outward. Missiles in range are destroyed and
  shots in range removed. Friendlies are not spared.
- She is then destroyed, so the campaign wreck, lifeboat and reboot flow (v0.10/0.11) follows as for any loss.

## Telling the player (v0.8)

- **Citadel Command Systems** (`tdso_citadel_command`): a visible built-in hullmod. Since v0.9 it also applies
  the survey-prep reduction and the spare-airframe bonus.
  - Its tooltip lists everything unusual in battle and in the campaign.
  - It shows live status: jump charge, range, scout wing, crew duty, airframes, and wormhole damage left.
  - Keep its text in step with the constants it reads.
- **XO's briefing**: wormhole start only.
  - A one-time popup on the first frame with no dialog open.
  - Also a permanent intel (Fleet log, marked important) covering repairs, moving, scouting and supplies.
- **Ability tooltips**: rules plus live status. Intel entries: Citadel Restoration, Red Line, Scout reports.
