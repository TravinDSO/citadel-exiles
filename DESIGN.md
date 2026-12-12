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
| Right-click defense | Canister Flak | **Flak Barrage** (custom) | Battlestar flak barrage |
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

**Flak Barrage** (`tdso_flak_barrage`, `TdsoFlakBarrageStats`) replaces Canister Flak on the right-click.
Canister Flak fired one short burst in every direction; the Battlestar defense is a sustained,
aimed wall of flak. Hold right-click: shells (`tdso_barrage_flak`, 120 frag) stream toward the cursor at 24 a second from the hidden `SYSTEM` slots on the
side of the hull that faces it. Each shell bursts on a missile or fighter it passes, otherwise near
the aim point (plus or minus 150), up to 1,400 out. Letting go stops it. It draws on a magazine of
45 seconds of fire that refills in 60 while off; running dry locks it out for 8. An AI-flown Citadel
fires it on its own at the nearest threat when 3+ hostile missiles or 6+ fighters are in range (`TdsoFlakBarrageAI`, aiType CUSTOM: the ship AI calls the right-click system's AI every frame and
crashed on aiType NONE). It aims at the thickest knot of threats, re-picked every 0.25 s; on autopilot the
AI aims, not the cursor. Shells are red-hot tracers so the stream reads apart from the gold flak turrets. Tuning: `tdso_flakBarrage` in settings.json.

Flak only: the shells have collision class NONE and the script applies each burst by hand (full damage
within 45, half to 85) to enemy missiles and fighters only, and knocks each enemy ballistic shell in the
burst down at `shellKillChance` (0.5). Ships, shields, stations and the Citadel's own fighters are never hit.

The slots come from `tools/build_hull.py` (`system_slots`): 16 per design, `SYS 00`-`SYS 15`, spaced
evenly along the hull edge and facing out. Variants never list them.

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
| Cargo | 100 supplies, no fuel, 40 heavy machinery, 20,000 credits |
| Location | random uninhabited, unflagged system 4-10 LY from the nearest market (fallback: Corvus) |

The start knocks every Wormhole Tech system offline (see "Wormhole Tech damage (v0.16)" for the hullmod
and the repair records). Repair queue, worked one job a day by `RestorationScript`, shown on Intel > Fleet
log > Citadel Restoration:

| Job (standard repair order) | Where | Work days |
|---|---|---|
| Mining rig | field | 10 |
| Red-line jump drive | field to 60%, then dock | 30 (18 in the field) |
| Fuel skimmer | field | 8 |
| Scout hangar | field | 8 |
| Damage Control Parties | field | 20 |
| Freighter bay | field | 12 |
| Survey suite | field | 8 |
| Drill hall | field | 6 |
| Picket control | field | 6 |
| Forward engagement deck | field | 10 |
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
- Field total is about 196 days (~980 supplies), the first 10 on the mining rig, then 18 on the jump drive; dock total 87 work days
  (the drive's last 12 plus 75) = 29 days docked.
- **Utility systems** (`fuel_skimmer`, `scout_hangar`, `mining_rig`, `freighter_bay`, `survey_suite`, `drill_hall`,
  `picket_control`, `forward_engagement`; settings.json `tdso_wormholeTech.workDays`): outside the battle list, so only the start and a
  terminal reboot break them. While offline (below half strength): no Fuel skimming duty, no Mining duty and no
  planet work during Restoration, no Launch Scout (a wing already out can still be recalled), no Trade Run, no
  Survey prep, no Drills, no Picket Screen, no Forward Engagement. Above half, skimming runs at the skimmer's strength. The
  refining duties still dig ore on site, so a stranded start can always make supplies. Saves started before
  this version have no such jobs, so the systems count as online.

## Wormhole Tech damage (v0.16)

Every Citadel's special systems can be damaged or knocked offline, not just the wormhole start's. All the
numbers below are defaults: they live in `data/config/settings.json`, block `tdso_wormholeTech`, read by
`campaign/WormholeTechConfig`.

- **Hullmod:** Wormhole Tech (`tdso_wormhole_damage`, the id kept for saves; it was "Wormhole Damage") is
  built into all four hulls. It reads the ship's repair record and applies each system's strength.
- **Records:** one `Restoration` per Citadel, in a map under persistent data key `tdso_restorations`, keyed
  by fleet member id. No record, or no unfinished job, means fully online. Older saves: the single record
  under `tdso_restoration` moves into the map on load, and the old perma-mod copy of the hullmod is removed.
- **Only her crews repair it.** Restoration duty in the field, faster at a dock. No credits-for-repairs, and
  vanilla hull restoration or d-mod removal doesn't touch it (decided in issue #1).

### Partial damage

A damaged system works at a **strength equal to its repair progress**, once that is at least `offlineBelow`
(0.5). Below that it is offline (strength 0). `Restoration.strength(memberId, id)`.

| System | Damaged (strength s) | Offline |
|---|---|---|
| Fighter bay | its wing's replacement rate capped at s | cut from the bay list before battle; mid-battle, rate held at 1% |
| Damage Control Parties | armor and hull repair rates x s (caps unchanged); weapon/engine repair bonus x s | nothing |
| Magazine Resupply | share restocked each cycle x s | nothing |
| Expanded missile racks | missile ammo bonus -100% x (1 - s), set at deployment | -100% |
| Nuclear torpedo tubes | rearm rate x s | disabled |
| Siege Drive | burn speed and acceleration bonus x s (braking stays full) | held on cooldown |

Strength is read live in combat, so a system that fails mid-fight weakens at once. Bay count and max missile
ammo can only be set when the ship is created, so those follow the next battle.

### Bays

The game can only cut fighter bays from the end of the list. So bay labels follow the damage
(`Restoration.relabelBays`): the least repaired bay is always the highest number, and offline bays are always
the tail. "Fighter bay 16 offline" is the bay whose wing is grounded. Pre-v0.16 records (numbered from bay 1)
are relabelled on load. Bay n in combat is `ship.getLaunchBaysCopy().get(n - 1)`.

### Repair order

Crews work one job at a time (`Restoration.pickJob`). Standard order: Damage Control, the fighter bays (lowest
number first, which is the most repaired, so the bays come back one at a time), Magazine Resupply, then the
dock-only systems: missile racks, nukes, jump drive, Siege Drive. Docked, dock-only jobs go first; in the field
they are skipped.

**Repair first** (Crew Duty menu, per Citadel): the player picks one system, or "the fighter bays" as one choice.
`Restoration.priority` holds the system id, `bay_` for the bays, or null. `pickJob` takes the chosen system first
whenever it can be worked here; a dock-only choice waits for a dock while the crews work the standard order, and
the status line says so. The choice is kept until changed and lapses once that system is repaired. The intel
shows the order and marks the job `[first]`.

### When systems fail

- **Tracking** (`SystemDamage.track`, every frame from the hullmod, campaign battles only, player ships):
  for each engagement, the worst hull loss and worst armor loss from its start, and the CR she deployed at.
  severity = 0.6 x hull lost + 0.4 x armor lost (fractions of max; engagements in one battle add up, capped
  at 1), times up to 2 below 40% CR at deployment (2 at 0 CR). Below 0.10 nothing breaks.
- **Chance:** p(s) = min(0.95, (s - 0.10) x exposure x acquire), per fully repaired system and per fully
  repaired bay, for the whole battle.
- **Mid-battle:** each time severity crosses another 0.05 step, the slice since the last roll is rolled at
  once with the conditional chance q = (p(s_b) - p(s_a)) / (1 - p(s_a)), so the slices multiply out to
  p(final severity). Each failure is announced in the combat log and as floating text ("SIEGE DRIVE
  OFFLINE", "FIGHTER BAY DAMAGED"). A system hit earlier in the battle isn't rolled again. When combat ends
  between steps, the remainder is rolled; if she left the field before that, it is rolled after the battle.
- **After the battle** (`CitadelLossListener` -> `SystemDamage.afterBattle`): one campaign message per
  Citadel listing what failed. `reportBattleOccurred` fires once per player battle, after every engagement
  including pursuit (`FleetEncounterContext.java:903`, called when the encounter dialog closes), so
  engagements add up as intended.
- **Vanilla skills** (`useDmodSkills`): the ship's `DMOD_ACQUIRE_PROB_MOD` (computed from 1, clamped 0..1)
  multiplies every chance, and `DMOD_AVOID_PROB_MOD` (from 0) is the chance a hit is shrugged off, as vanilla
  does for d-mods (`FleetEncounterContext` ~1703-1712). Hull Restoration and similar skills protect Wormhole
  Tech too.
- **Repair work per hit:** max(0.25, min(1, 0.25 + s x (0.5 + 0.5 x random))) of a full repair, using the
  severity at that moment. Hitting a system that is already damaged sets its repair back.
- Rolls are seeded from the member id, the player battle seed and the step, like vanilla d-mods, so the
  same damage gives the same result.

| System | Exposure | Where repaired | Work days |
|---|---|---|---|
| Fighter bay (each) | 0.30 | field | 6 |
| Magazine Resupply | 0.25 | field | 15 |
| Expanded missile racks | 0.20 | dock | 20 |
| Damage Control Parties | 0.12 | field | 20 |
| Nuclear torpedo tubes | 0.10 | dock | 25 |
| Siege Drive | 0.06 | dock | 30 |

- Rough results with 16 bays online: a hard fight (30% hull, 60% armor lost) costs about 1.5 bays, with an
  8% chance for Magazine Resupply and 2% for the Siege Drive. A brutal one (50% / 90%) about 2.7 bays. With
  partial damage, a hit leaves the system working when it adds no more than half a repair: about one hit
  in five at the end of a hard fight (share 0.46-0.67), more often for hits early in a fight, when severity
  is still low.
- **Losing her** (`CitadelWreck.create` -> `SystemDamage.applyLoss`): each bay 50% x acquire, each other
  system exposure x 2.5 x acquire (max 85%: Magazine 62%, racks 50%, Damage Control 30%, nukes 25%, Siege
  Drive 15%), each hit avoidable by the skills, and always at least one system besides the bays (that one
  ignores skills). Each hit adds 60-100% of a full repair. Mid-battle hits before she died stay on her record.
- Autoresolved battles (no combat) can't be measured, so only losing the ship damages systems there.

### Combat readouts

When the player pilots a Citadel: one status line per damaged system ("Siege Drive: working at 70%"), one
for the bays ("2 of 16 offline, 1 damaged"), and Damage Control's progress ("armor 42% / 60%, hull 35% / 50%,
repairing"; or "slowed: under fire", "at caps", "offline"). The hullmod tooltip lists each damaged system.

### Open items

Tracked in GitHub issue #1 (https://github.com/TravinDSO/citadel-exiles/issues/1).

**Check in a play test:**
1. Wings in cut bays: when a bay is offline at deployment, does refit leave its wing in the variant or move
   it to cargo?
2. Old save conversion: a 0.15 save mid-restoration keeps its progress, drops the old perma-mod, and its bays
   are relabelled to the tail.
3. Balance, including partial damage and the 50% offline line.
4. Mid-battle failures: messages, floating text and live effects (a bay failing mid-fight, nukes slowing).

**Later:**
5. Autoresolved battles only damage systems on a loss. Could estimate from the hull she lost
   (`SystemDamage.applyBattle` is kept for that).
6. Citadel Restoration only lists Citadels in the fleet; a wreck's damage is invisible until reclaimed.

**Release prep:** version 0.16.0 in `mod_info.json`, turn "Unreleased" in the changelog into 0.16.0, update
the mod description, `packageRelease`.

## Citadel status panel (v0.16)

`ui/CitadelPanel`, a transient `CampaignUIRenderingListener` + `CampaignInputListener` registered on every game
load. Drawn with GL quads and `SettingsAPI.createLabel` labels in UI coordinates, above the UI and below tooltips;
hidden in dialogs, menus, core tabs (map, fleet...), with the UI hidden, or with no Citadel in the fleet.
- **Rows:** title (ship name); jump drive charge bar, its state or blocker, range, drive damage, emergency
  jump; six indicator lights; crew duty and the first sentence of its status; Wormhole Tech repairs and the
  next job; the scout wing; five buttons; the hovered button's hint (or why it can't be used).
- **Lights** (green = working now, amber = possible here, dark = not here):
  Charge (`chargeBlocker == null` / in the star band), Skim (gas giant or star band; green on Fuel skimming
  holding still), Mine (asteroids or a minable planet; "Mine: rock" when a big asteroid is in reach; green while
  `miningActive`), Survey (`surveyTargetHere`; green on Survey prep holding still), Planet (Restoration planet
  work, green while `planetMiningActive`), Dock (`RestorationScript.findDock`; green when repairs are pending).
- **Buttons** JUMP, HYPER, SCOUT, DUTY, PICKET call the abilities themselves (`AbilityPlugin.activate`, PICKET
  toggles), so every rule and dialog is the ability's own. State refreshes every 250 ms.
- **Ability bar:** with `tdso_citadelPanel.hideAbilityButtons` (default true) the abilities stay granted but
  `grantAbilities` takes them off every bar; set it false to get the bar buttons back.
- **Duty light:** beside "Duty:", green while the current duty can carry on, pulsing red when it can't.
  Live checks: Mining = `miningActive` and holding still; Fuel skimming = Skim light green and room in the
  tanks; Survey prep = Survey light green and the target not fully prepared; Restoration = repairs pending and
  docked, or the Restoration status not halted/paused/needing a dock (with nothing to repair, green only while
  working a planet); other duties = the duty status has no stop words (halted, nothing to, at its maximum, not
  enough...). Hovering the duty row shows the full status.
- **Light hover text:** hovering a light shows what is possible now in its state (in the hint line under the
  buttons): e.g. Dock green = docked at X, repairs 3x faster on any duty and the dock-only systems can be
  repaired; amber = docked but nothing to repair; dark = where to go for it.
- **Updates box** (`ui/CitadelLog`): every campaign message the mod posts goes through `CitadelLog.post`, kept
  in sector persistent data (`tdso_panel_log`, last 30), and drawn in a box under the panel: the newest update,
  or with MORE the newest and the 10 before it, newest first, dated, wrapped; under a day old reads "new".
  They go to the game's message feed instead when the panel is off or there is no Citadel in the fleet (she
  was lost), and also with `tdso_citadelPanel.alsoInMessageFeed`. Combat messages are unchanged.
- **Input:** clicks, scrolls and right clicks over the panel are consumed before the game sees them, so they
  don't move the fleet. Drag the title bar to move it; click it to fold. Position (screen fractions) and fold
  are in sector persistent data (`tdso_panel_x`, `tdso_panel_y`, `tdso_panel_folded`).

## Rift jumps (v0.16)

`arrival/RiftJump` (EveryFrameScript, campaign time) wraps both jumps' transition, reusing the opening's
`RiftFxPlugin` (no fire). Direction: from her hyperspace position to the destination's.
- **Departure:** turn to face the destination (0-2 s, held in place), rift opens 700 ahead (from 1.2 s, 1 s),
  cubic acceleration into it (2.2-3.8 s), flash, then `doHyperspaceTransition`.
- **Arrival** (not in hyperspace): rift opens at her arrival point (0.35 s), she is thrown 600 along the jump
  direction, braking hard (2.5 s, decay 2.6), and it closes (2-4 s). The result message posts on arrival.
- Costs and rolls (fuel, CR, failure damage) happen when the jump is ordered. Errors fall back to a plain
  transition; a transition that doesn't finish within 30 s ends the script.

## Citadel campaign systems (v0.8)

Run by `CitadelCampaignScript` whenever a Citadel is in the player fleet; state in `CitadelOps`
(persistent key `tdso_citadel_ops`). Abilities are granted and put in empty hotbar slots automatically.

### Red Line Jump (`tdso_red_line_jump`)
- Charge: 7 days, holding still (burn <= 1.5) within 1500 units outside a star's corona. Inside the corona, a pulsar beam or an event horizon it won't charge. Leaving pauses the charge.
- In hyperspace the drive charges (same 7 days) only while the fleet is in a storming cell of deep hyperspace
  (`HyperspaceTerrainPlugin.getCellAt(fleet, 0).isStorming()`); no need to hold still. Red Line and Hyperspace
  Jump can both be made from hyperspace. A collapsed emergency jump from hyperspace simply drops her at the fall-short point.
- Passive charge: every light-year flown in hyperspace adds 5% of a full charge (`PASSIVE_CHARGE_PER_LY`),
  on top of any normal charging, while the drive is online (strength > 0). Measured from
  `getLocationInHyperspace()` frame to frame; a step over 0.5 LY (`PASSIVE_MAX_STEP_LY`) is a jump, not flight,
  and earns nothing. 20 light-years of hyperspace travel fills the drive.
- Storms can't push her: while she is in hyperspace the campaign script removes the storm's
  `HyperStormBoost` scripts from the fleet every frame. The storm's burn penalty still applies. Storm strikes
  do 40% of their usual CR and hull damage (`STORM_DAMAGE_MULT`): every member's `corona_resistance` stat gets
  a x0.4 mult while in hyperspace, removed outside it so star coronas hurt as usual.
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

### Hyperspace Jump (`tdso_hyper_jump`)
- Set a course on the map (any destination: a system, a planet, a point in hyperspace), then use the ability.
  A dialog shows the destination, distance, range, odds and costs before you commit.
- Needs a full charge; can start from hyperspace (charge in a storm), coming out at the course point. Costs what a Red Line Jump costs: the whole charge, 15% CR,
  and fuel for the full distance (charged even if the jump fails).
- Range is the Red Line range (6-10 LY by CR), times the jump drive's strength.
- Within range: always works; she comes out within 400 units of the destination's place in hyperspace.
- Beyond range: chance of success = range / distance. With F = 1 - chance, a failure:
  - drops her at the edge of range on the line to the destination;
  - damages round(F x systems) of her Wormhole Tech systems (at least one), chosen at random from the five
    systems plus each fighter bay counted as one, each by F of a full repair;
  - always damages the jump drive by F.
  - Example: a 25% jump that fails hits 75% of her systems by 75%, and the drive by 75%.
- The **red-line jump drive** is a Wormhole Tech system (`jump_drive`, 30 work-days). Battle never damages it;
  a failed Hyperspace Jump, the wormhole start and a terminal reboot do. Partial strength cuts both jumps' range in
  proportion; below half it is offline, and neither jump nor charging works. Field crews can bring it back to 60%
  (`jumpDriveFieldCap`); past that only a dock repairs it.
- **Repair order** (standard, before any Repair first pick): mining rig, jump drive, fuel skimmer, scout hangar,
  Damage Control, freighter bay, survey suite, drill hall, picket control, forward engagement deck, fighter bays, Magazine, missile racks,
  nukes, Siege Drive. Docked, the dock-only jobs still go first.
- **Terminal reboot:** reclaiming the wreck knocks the jump drive and every utility system fully offline.

### The Pale Wake (`campaign/Signature`, `SignatureIntel`)

- Wormhole start only (`Restoration.isWormholeStart()`), until `tdso_signature_cleared` is set in persistent data
  (`Signature.clear(why)`, for the future event that destroys the real source). The planned source, the spore
  organism, is in [docs/PALE_WAKE_CONCEPT.md](docs/PALE_WAKE_CONCEPT.md).
- Lore: the rift left her reactor bleeding a broad low-band electromagnetic wake that matches the only thing found
  in the logs of fringe colonies that went silent, which the navies call the Pale Wake. Every faction takes her for it.
- Lock: at the start and every day, every faction listed on the Intel screen (not neutral, not derelict) is set
  to -1 (Vengeful) toward the player, whatever raised it in between.
- Shadow ports (`Signature.isShadowPort`): every free port, and every pirate or independent market. (A first
  version also required stability <= 5, which shut nearly all of them.)
  `Signature.welcomes(market)` = player-owned, or not hostile, or (marked and a shadow port). Used for dock repairs
  (`RestorationScript.findDock`) and Trade Run markets. In person, rules.csv `tdsoShadowPortOpen` (MarketPostOpen,
  condition `TdsoShadowPort`, score 90) sets `$tradeMode = OPEN` at a hostile shadow port, so the open market (and
  its crew and marines) trades with her. Recent-raid commotion (`playerHostileTimeout`, score 100) and being sought
  by patrols still close it. Personnel stock is vanilla's, which shrinks at bad reputation.
- The briefing's first page warns of it; Intel > Fleet log > "Marked: the Pale Wake" has the story and the rules.

### Forward Engagement (`tdso_forward_engagement`, `campaign/ForwardEngagement`)

- Target: the player fleet's interaction target (click a fleet on the map), a live hostile fleet in the same
  location within 4000 units (beyond both radii). Needs the forward engagement deck working; off while terminal.
- Needs a fighter wing fitted in a working bay; the first such wing goes. Fighters have no burn, so the wing is
  not a fleet: it is a drawn custom entity (`tdso_strike_wing`, `StrikeWingPlugin`: three of that wing's craft in a
  V) that ForwardEngagement moves at burn 20 speed. No fleet AI, so it starts and joins no fight by itself, and
  nothing can attack it.
- On contact it pins the target: target max burn x0.15, the wing circling it, 3 days on the clock.
- The player's battle with the target begins: the wing lands and fights from her bays (3-day turnaround).
  Target gone or recalled: it flies back to the Citadel (lands at once if she has left the location).
- Clock runs out: the wing is lost; 40 supplies and 25 days to replace.
- The panel shows the wing's state; its button reads ENGAGE, or RECALL while out. Seven buttons go on two rows.

### Trade Run (`tdso_trade_run`)
- `TradeRun` (state in sector persistent data `tdso_trade_run`), `TradeRunDialog`, `TradeRunIntel` (Fleet log).
- Dialog: warns of the risk, then the vanilla cargo picker over the player's cargo minus crew, marines and fuel
  (capacity 1000 units, worth shown live), then a market: not hostile (or player-owned), size 3+, not hidden,
  within 15 LY, nearest 12, each with the hostile fleets now in its system (red when any).
- Freighter: one Buffalo (player faction, transponder on, no auto despawn), +2 burn every frame to outrun
  trouble. GO_TO the market, ORBIT_PASSIVE 1 day, then paid the cargo's base value (`CargoStackAPI
  .getBaseValuePerUnit`, no tariffs) and the goods go to the market's open market; then GO_TO the player,
  despawned on arrival, 2-day turnaround.
- Attacked (`FreighterListener.reportBattleOccurred`): if its side won, it keeps the cargo. If not, the primary
  winner takes it: thief marked important for 60 days, Intel points at it, the empty freighter (if alive)
  heads home. Destroyed: 20 days and 40 supplies for a new one.
- Recovery (`RecoveryListener`, transient campaign listener): a battle the player's side wins with the thief
  in it puts the stolen cargo back in the player's holds. The thief dying elsewhere, or 60 days, loses it.
- Panel: TRADE button, and a freighter line (destination, selling, returning, cooldown, or stolen in red).

### Launch Scout (`tdso_launch_scout`)
- One wing (Wolf + Kite, player faction) flies to the current system or one within 10 LY.
- It surveys for 2 days: preliminary survey of every planet, and the system marked as visited.
- It files a Scout Report intel (settlements, hostile and other fleets, salvage, asteroid sites, bodies), kept 120 days, then flies home.
- Turnaround: 3 days. Lost wing: 25 supplies and a 20-day rebuild.
- Recall: while the wing is out and not already heading home, the scout button (RECALL on the panel) calls it
  back: it drops its assignments and flies straight to the Citadel. A sweep files what it found so far; an
  unfinished survey of another system files nothing.
- **Sweeping the current system (`ScoutSweep`).** Instead of orbiting the star, the wing flies a loop of up to 14
  route points, nearest first: hunches (each still-hidden object, 40% per pass, a point within 300 of it),
  objects of interest not yet reported, and 5 open-space points 2000 units out to the system's edge. Points within
  1500 (plus radius) of a hostile fleet or hostile market are dropped, at planning and again whenever a hostile
  moves near the next point.
- Sight 1600 for objects already on the map; 900 for hidden ones, which get one roll per pass: 50%, or 25% for
  rare finds (coronal tap, cryosleeper, caches). Hidden = waiting to be discovered (`isDiscoverable`), or a sensor-profile object not currently visible to the
  player (`hasSensorProfile && !isVisibleToPlayerFleet`: most derelicts, debris and caches). Uncovering calls the
  game's `DiscoverEntityPlugin` (the usual "Discovered" message and XP) for the first kind, and for both clears the
  sensor profile so the object stays on the map from anywhere, as discovered objects do. Marked finds that were in
  sight already get the same. Objects are reported once ever (`tdso_scout_known` in sector persistent data).
- Reported: salvage (`salvageable` tag; derelict ships, stations, probes, caches), debris fields, cargo pods,
  objectives (relay/buoy/array, with owner), gates, coronal taps, cryosleepers, warning beacons, jump points,
  hostile colonies, planets that are unsurveyed / minable / gas giants. Never asteroids.
- Marked on the map (`Misc.makeImportant`, reason `tdso_scout`, 90 days or until the fleet comes within 400):
  salvage, debris, cargo pods, gates, coronal taps, cryosleepers, unclaimed objectives.
- Hostile fleets and stations in sight are uncovered (+5000 detected range for 0.25 days, refreshed while seen)
  and reported, never approached.
- Chased (a hostile fleet targeting the wing, or within 500 beyond both radii): the wing drops the sweep and runs
  straight back to the Citadel at +3 burn. The pass ends there.
- End of a pass: the usual preliminary survey and Scout Report, plus a summary in the Updates box (finds,
  hazards: pulsar beam, event horizon, magnetic field, warning beacon) and whether another pass may find more.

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
| Fuel skimming | gas or ice giant (within 800 of surface) or a star's charge band | — | richest source in reach (`CitadelOps.skimSourceHere`), x crew output, up to tank room: gas giant 30/day, ice giant 20; stars by type (`skimRate`, table `STAR_SKIM_RATES`, also shown in the `FuelSkimmingIntel` Fleet log entry): brown dwarf 8, red dwarf 10, orange 14, yellow 16, white 20, red giant 20, blue giant 24, blue supergiant 28, neutron 32, nebula 6, black hole 0 (doubled in v0.16) |
| Readiness drills | anywhere | 4 supplies/day | +2% CR/day up to max (longer jump range) |
| Fabrication | anywhere | 3 supplies + 1 heavy machinery per pack, pro-rata | 1 spare airframe pack per 3 days, max 10 |
| Survey prep | beside a planet needing a full survey (radius + 400) | — | three stages in order, each cutting that cost by up to 50% (never below the game's 5 / crew 10): supplies (7 days), heavy machinery (5 days), crew (9 days); 21 days total at full readiness; progress kept per planet. The panel's duty section shows three bars (supplies, machinery, crew) whenever there's a survey target and the duty is Survey prep or its prep has begun: each bar's length is 1 - 0.5 x that stage's progress, so it lands exactly on the 50% tick when the stage is done; the number beside it is the game's real current cost (rounded to tens by the game, so it moves in steps and can end a little under or over half). The stage being worked has a soft pulsing orange border; a finished stage a solid green one. Since v0.13 no mining meanwhile: the fleet pays upkeep while it waits (before, it cut costs to the minimum and mined to break even) |
| Refining (supplies / heavy machinery) — v0.14 | anywhere, >= 20 heavy machinery | 0.25 heavy machinery/day while working | smelts up to 120 ore/day (2 ore -> 1 metal) and 20 rare ore/day (2 -> 1 rare metal), then makes up to 30 supplies/day (2 metals each) or 12 heavy machinery/day (2 metals + 0.25 rare metal each). Uses any ore/metals in the holds, mined or bought. Holding still at an ore site (belt/field/ring or minable planet), the crews also dig the site's ore and rare ore themselves (Mining's daily ore amounts, times crew output; no supplies or other goods; planetside accidents apply) and smelt it the same day. Never targets big asteroids (Mining only). Lights the panel's mine light. The duty light is orange while the crews dig at the site (holding still at an ore site with the tools, checked live), green while they work from the holds, red when stopped. Follows vanilla's Refining -> Heavy Industry chain; the labor adds value: 4 ore (~40 cr) -> 1 supply (~100 cr), 4 ore + 0.5 rare ore (~65 cr) -> 1 heavy machinery (~150 cr). Two menu entries, one per product |

- **Asteroid mining** (`AsteroidMining`, Mining duty in a belt or field; rings have no asteroid entities):
  - Target: the biggest asteroid (`LocationAPI.getAsteroids()`, by radius) whose edge is within 500 of the
    fleet's edge. Kept in `CitadelOps.rockTargetId`; dropped if it drifts past 1000 (belt orbits carry rocks off).
  - Work: 0.75 + radius / 10 days, clamped 1-4, at crew output per day (`rockProgress`).
  - Daily yield, times crew output: 1.5x belt ore and rare ore (90 + 4.5; was 3x before v0.16), plus the nearest planet or moon within
    1500 of the rock, scaled by closeness (1 - gap / 1500): ice/frozen/cryovolcanic 8 volatiles, gas giant 5
    volatiles, lava/volcanic 6 rare ore, toxic/irradiated 3 rare ore + 3 volatiles, terran/jungle/water/arid/
    desert/tundra 6 organics, barren/rocky 30 ore + 2 rare ore. Plus the star: neutron/black hole 8 rare ore,
    blue/white 4 rare ore, red giant 30 ore, red/brown dwarf 4 volatiles, nebula 3 volatiles, yellow/orange
    2 organics. Everything above is then multiplied by the size factor radius / 12, clamped 0.5-2 (`sizeMult`),
    so a big rock is both longer and richer per day; after that, ore and rare ore never drop below 1.25x belt
    work (75 + 3.75, `MIN_ORE_MULT`), so even the smallest rock beats the belt. Supplies are unchanged (upkeep x 1.1).
  - Done: `removeEntity` takes the rock off the map for good (asteroids are saved with the location), a dust
    burst plays, and the crews take the next biggest rock in reach, else ordinary belt mining.
  - Finds: 1% a day of rock work. Debris 40% (20-50 metals, 3-10 heavy machinery), jettisoned cargo 40%
    (10-40 of supplies, fuel, food, domestic goods, luxury goods, hand weapons or drugs), a weapon 20% (1-2 of a
    tier 0-2 vanilla weapon, no restricted/no_drop/system ones).
  - Marker: every 0.6 s a faint amber hit-glow (radius x 4 + 30, brightness 0.18) on the rock, and a spark
    drifting off its edge every 0.2-0.5 s, only while mining is active and the player is in that system.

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
