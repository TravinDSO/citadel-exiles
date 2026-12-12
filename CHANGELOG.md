# Changelog

[DESIGN.md](DESIGN.md) has the details and numbers for every version.

## Unreleased
- **Fix: carriers cleaned on a loss.** Beating a spore carrier cleans it; losing to one no longer does.
- **Fix: the mark held only while the Citadel was active.** The every-faction-hostile lock now holds even when
  she is mothballed, stored or lost.
- **Fix: lost beacons used up stable locations.** A beacon built on a stable location gives it back when the
  swarms destroy it (beacons installed before this version do not).
- **Wake debug cheat off by default.** Set `"tdso_wakeDebug": true` in `data/config/settings.json` to get
  Ctrl+Shift+W back for testing.
- **Scout picker shows only new ground.** Systems with a scout report on file are left off the scout list. The
  current system shows what is still hidden there (hidden objects, how many are rare, and unsurveyed planets), so
  you can judge whether another pass is worth it.
- **Darkstar cards in Major events.** Every darkstar collapse now posts a card under Intel > Major events, with
  the date, the system on the map and the systems its spores swept into. Ground zero gets its own card, marked
  important. A card notes when its star has relit.
- **Fuel Skimming intel.** A new Fleet log entry, *Citadel: Fuel Skimming*, explains how to skim and lists the
  fuel a day from every source: gas giant 30, ice giant 20, and each star type from neutron star (32) down to
  nebula (6); black holes give none.
- **Fix: snap back to the rift.** On a new game the Citadel sometimes jumped back to the rift just as it
  faded, before the briefing. She now holds where the throw leaves her until the briefing opens.

## 0.16.0
- **Passive jump drive charge.** Every light-year the Citadel flies through hyperspace adds 5% charge, on top of
  the usual charging, while the drive is online. Twenty light-years of travel fills it. Jumps themselves don't count.
- **Flak Barrage replaces Canister Flak on the right-click.** Hold the button and the Citadel pours flak toward
  the cursor (24 shells a second, bursting around the aim point up to 1,400 out) until you let go: a Battlestar
  wall against missiles and fighters. It runs on a 45-second magazine that refills while off, and it can't hit
  your own fighters. It is pure flak: bursts hit missiles and fighters, and can swat enemy ballistic
  shells out of the sky, but never damage ships, shields or stations. An AI-flown Citadel fires it by itself when missiles or fighters close in. Tuning is in
  `tdso_flakBarrage` in `data/config/settings.json`. (Canister Flak had never fired at all: the hull had no
  system slots for it. Every design now has 16, which the barrage fires from.)
- **Wider combat zoom.** You can zoom out to 3.0 in battle (vanilla stops at 2.0), so the whole Citadel and her
  weapon ranges fit on screen. Set by `maxCombatZoom` in `data/config/settings.json`.
- **Marked by the Pale Wake.** In the wormhole start, every faction is now hostile (Vengeful) and stays that way.
  Since the rift, the Citadel's reactor bleeds the electromagnetic signature found in the logs of every fringe
  colony that went silent, and every navy takes her for whatever did it. Reputation can't rise while she is marked;
  a later event (destroying the real source) will lift it. Only shadow ports deal with her: free ports, and pirate
  or independent markets. She can dock there for repairs, the freighter can trade there,
  and you can open their market in person to trade and hire crew, transponder on or off. The briefing and a new Intel entry (Fleet log > Marked: the Pale Wake) explain it. Existing wormhole-start
  saves turn hostile on the next day.
- **Forward Engagement.** A new ENGAGE button (and ability) launches one of the Citadel's own fighter wings at the
  hostile fleet you are heading for: click a fleet on the map, then ENGAGE. The wing runs it down and pins it,
  cutting its burn to 15%, for up to 3 days so the Citadel can catch up. When she engages, the wing rejoins her air
  group for the fight. If she doesn't engage in time, the wing is overwhelmed and lost (25 days and 40 supplies to
  replace). Needs a wing fitted in a working bay. Targets
  within 4000 units; use the button again to recall it. Its system, the forward engagement deck (10 days), starts
  broken in the wormhole start and breaks on a terminal reboot. The panel's buttons now sit on two rows.
- **Survey prep order.** Supplies are cut first (7 days), then heavy machinery (5), then crew (9).
- **A harder start.** The wormhole start now begins with 100 supplies and empty fuel tanks. The jump drive and
  seven utility systems start broken and join the repair queue: fuel skimmer (8 days), scout hangar (8), mining rig
  (10), freighter bay (12), survey suite (8), drill hall (6) and picket control (6). Until each is repaired, its
  duty or button is off: Fuel skimming, Launch Scout, Mining and planet work, Trade Run, Survey prep, Drills, Picket
  Screen. The refining duties still dig ore on site, so you can always make supplies. Existing saves are unaffected.
- **Jump drive field repairs.** Field crews can now bring an offline jump drive back to 60% (18 work-days); a dock
  still does the rest.
- **New repair order:** mining rig, jump drive, fuel skimmer, scout hangar, Damage Control, freighter bay, survey
  suite, drill hall, picket control, fighter bays, Magazine, then the dock-only missile racks, nukes and Siege Drive.
- **Terminal reboot breaks more.** Reclaiming the wreck now also knocks the jump drive and every utility system
  offline.
- **Refining duty light.** On either refining duty the duty light is orange while the crews dig ore right at
  the belt or planet, and green while they work from ore and metals already in the holds.
- **Fix: refit crash.** Opening the Citadel's weapon groups in the refit screen crashed the game: her
  loadout had 8 weapon groups and the game allows 7. Flak batteries and PD Vulcans now share one point-defense
  group, and Citadels in existing saves are fixed on load.
- **Fuel skimming doubled.** Gas giants now give 30 fuel a day, ice giants 20, and stars 8-32 by type
  (yellow 16, neutron 32, nebula 6; still none from a black hole).
- **Asteroid ore halved.** A rock now yields 1.5 times the belt's ore and rare ore (was 3), still scaled by its
  size, and never less than 1.25 times belt mining, so even a small rock is worth it. Local extras are unchanged.
- **Scout sweeps.** Sent to sweep the system you're in, the scout wing flies a loop and reports as it goes.
  Salvage, derelicts, caches, structures and planets worth working are reported, and the salvage and structures
  are marked on the map. Hidden things are uncovered with luck, so it can take more than one pass. Hostile fleets
  and stations are uncovered but kept clear of, and if anything chases the wing it runs straight back to the
  Citadel. Asteroids are never marked. Uncovered and marked things stay on the map wherever you are, including
  derelicts, debris and caches that normally only show inside sensor range. Done early? The scout button becomes RECALL while the wing is out.
- **Survey prep bars.** The status panel shows three bars, for supplies, heavy machinery and crew, falling to
  half as prep goes on. The stage being worked flashes a soft orange border, and a finished one turns solid green.
- **Storms can't push the Citadel.** In hyperspace, storm strikes no longer throw her off course, and they do
  40% of their usual damage to her fleet.
- **Refining digs its own ore.** Holding position at an ore site (asteroid belt, field or ring, or an
  unclaimed rocky planet), the refining duties dig the site's ore and rare ore (as much as Mining would) and
  refine it straight into metals and then supplies or heavy machinery. They leave the big asteroids to Mining.
- **Charge in a storm.** Stuck in hyperspace, the jump drive now charges while a hyperspace storm is on her,
  and both Red Line Jump and Hyperspace Jump can be made from hyperspace.
- **Wormhole Tech can be damaged.** The hullmod formerly called *Wormhole Damage* is now **Wormhole Tech**,
  built into every Citadel. Heavy battle damage can knock her special systems offline: fighter bays most
  easily, then Magazine Resupply, the missile racks, Damage Control, the nukes, and the Siege Drive least.
  A hard fight usually costs a bay or two. Low combat readiness makes it worse, and losing the ship wrecks
  many systems at once. Repairs work as before (Restoration duty in the field, faster at a dock), for
  every Citadel you own.
- **Partial damage.** A damaged system keeps working at a strength equal to its repair progress, until it
  falls below half: Damage Control repairs slower, Magazine Resupply restocks less, the nukes reload
  slower, the Siege Drive burns weaker, and a damaged bay rebuilds its wing slower.
- **Systems can fail mid-battle**, announced in the combat log and over the ship, and take effect at once.
- **Combat readouts.** Status lines for each damaged system, the fighter bays, and Damage Control's progress
  toward its repair caps.
- **Skills help.** Vanilla skills that reduce d-mods (such as Hull Restoration) also protect Wormhole Tech.
- **Bay numbers are honest.** The bay listed as offline is now the bay whose wing is grounded. Older saves
  are renumbered on load.
- Only the Citadel's own crews can repair Wormhole Tech: no yard, credits or hull restoration.
- Every Wormhole Tech damage number is now in `data/config/settings.json` (`tdso_wormholeTech`).
- **Hyperspace Jump (new ability).** Set a course on the map, then throw the charged Citadel into hyperspace
  at that destination. Safe within the drive's range. Beyond it, the chance of success is range / distance,
  and a failure drops her at the edge of range and damages that share of her systems, and always the jump
  drive, by that share of a full repair. The jump drive is a new dock-repaired Wormhole Tech system; a
  damaged drive shortens both jumps.
- **Citadel status panel.** A panel on the campaign screen shows the jump drive's charge and range, the crews'
  duty, repairs and the scout wing, with indicator lights for what can be done where she is: drive charging,
  fuel skimming, mining, survey prep, planet work and dock repairs (green working, amber possible here). Its
  buttons (Jump, Hyper, Scout, Duty, Picket) replace the Citadel's buttons on the ability bar. Drag it by the
  title; click the title to fold it. `tdso_citadelPanel` in settings.json can bring the bar buttons back.
- **Trade Run (new).** Send the Citadel's freighter with up to 1000 units of cargo to a friendly market within
  15 light-years, to sell at base price with no tariffs. The dialog warns that it flies alone: if hostiles catch
  it and it can't get away, they take the cargo. The thief is marked on the map, and beating it in battle gets
  the cargo back. A destroyed freighter takes 20 days and 40 supplies to replace. TRADE button on the panel.
- **Fuel skimming varies by source.** Stars give fuel by type, from 4 a day (brown dwarf) to 16 (neutron star);
  a black hole gives none. Gas giants give 15 a day and ice giants 10, now from up to 800 from the surface
  (was 500). The richest source in reach is used. The Skim light's hover text names the source and its rate,
  and lists every kind of source when there's nothing here.
- **Updates box.** The Citadel's updates (charge, duties, repairs, the scout, finds) now appear in a box under
  the status panel instead of the game's message feed: the latest one, or press MORE for the latest and the 10
  before it. Hovering a status light explains what is possible now in that state. A light beside the duty shows green while
  the crews can carry on, red when the duty has stopped (hover it for why).
- **Rift jumps.** Red Line and Hyperspace jumps now look like the opening: she turns toward the destination, a
  rift tears open, she races into it, and comes out of another rift at the far end, braking hard.
- **Asteroid mining.** On Mining duty in an asteroid belt or field, the crews go for the biggest asteroid in
  reach, marked with a faint glow and sparks. A rock yields three times the ore and rare ore, plus volatiles,
  organics or rare ore depending on the nearest planet or moon and the star; bigger rocks give more a day. Each rock is mined once, then it
  is gone and the crews move to the next; with none in reach they mine the belt as before. About 1% of days
  turn up something extra: ship debris, jettisoned cargo or a lost weapon.
- **Repair first.** Crew Duty has a new *Repair first* choice: pick which damaged system (or the fighter bays)
  the crews fix before the rest. Citadel Restoration shows the current order.
- Fixed a crash when opening Citadel Restoration in the Fleet log.

## 0.15.0
- **Four Citadel designs.** The wormhole start asks which pattern your Citadel was built to: Keep (the
  original), Spearhead, Monolith or Asteroid. All four have the same stats, guns and air group; only the
  look differs. Each has its own painted sprite. Existing saves keep the Keep pattern.
- **Rift arrival.** The wormhole start opens with the Citadel thrown out of a rift, on fire, with escort
  wrecks and debris. She drifts and turns slowly until you give her a move order. The game's crew and
  combat readiness popups wait until the briefing.
- **Critical start.** She arrives with 10% hull, 20% armor and 15% CR. Red alarm lights flash on her until
  repairs bring the hull above 25%.
- **New XO's briefing window.** The briefing now opens in a two-page window, so all the text fits.
- **Mining yields ore.** In an asteroid belt, field or ring: 60 ore and 3 rare ore a day, on top of the
  supplies.
- **Planet mining.** Mining also works beside an unclaimed terran, rocky or barren planet: 30 ore a day,
  plus more for each resource the planet has (ore, rare ore, volatiles, organics, food). Planetside work
  can kill crew in accidents.
- **Faster refining.** Up to 120 ore and 20 rare ore smelted a day, and up to 30 supplies or 12 heavy
  machinery made a day. The ratios are the same.
- **Crew output.** Every crew duty, Restoration included, scales with crew: 100% at minimum crew, down to
  25% short-handed, up to 200% with every berth filled. The cost per unit stays the same.

## 0.14.1
- Renamed from *TDSO Super Capitals* to **Citadel Exiles**. The mod folder and jar are now `CitadelExiles`;
  the mod id (`tdso_supercapitals`) and every internal id are unchanged, so saves carry over. Delete the old
  `mods/TDSO-SuperCapitals` folder when you install this one.

## 0.14.0
- New crew duty, **Refining**, with two entries: one makes supplies, the other heavy machinery. It smelts ore
  into metals and rare ore into rare metals, then turns metals into supplies or heavy machinery. It uses
  whatever is in the holds, mined or bought.

## 0.13.0 — balance
- Holding beside a planet is no longer free.
- Mining covers the fleet's upkeep only, not repairs.
- Working an unclaimed planet on Restoration duty covers upkeep with nothing extra. It now risks fatal
  accidents that are more frequent and deadlier the more hazardous the planet is.
- Survey prep cuts survey costs by up to half instead of to the minimum, and no longer mines.
- Field Restoration costs 5 supplies a day (was 3). Docked work is unchanged.

## 0.12.1
- Fixed a crash when rebooting the Citadel at her wreck.

## 0.12.0
- **Scuttle:** press K twice in combat to arm a 60-second countdown. The blast covers about a quarter of
  the map.

## 0.11.0
- Rebooting at the wreck is always possible: with supplies and heavy machinery, or as a free emergency reboot.
- After a reboot she is in a **terminal state** until her crews bring her systems back online in a star
  system: burn 2, nearly invisible to sensors, and no jump drive, bays or crew duties.

## 0.10.0
- If the Citadel is destroyed her wreck remains, and only you can reclaim it. Survivors escape in lifeboats
  that join the fleet, or start a new fleet if everything else was lost too.

## 0.9.0
- **Crew Duty:** Restoration, Mining, Fuel skimming, Readiness drills, Fabrication, and Survey prep.
  Replaces the Mining Run ability.
- **Picket Screen**, and planet work on Restoration duty.

## 0.8.0
- Campaign systems: **Red Line Jump**, **Launch Scout**, Mining Run, and briefing intel.

## 0.7.0
- **Wormhole start:** a new-game option that begins with a damaged Citadel and a Restoration queue.

## 0.5.0 – 0.6.0
- Damage Control Parties, Magazine Resupply and nuke reloads. 0.6 toned the field repairs down.

## 0.4.0
- Bigger Citadel fighter wings: about 80 fighters.

## 0.3.0
- **Siege Drive** ship system.

## 0.2.0
- Flak batteries, 16 fighter bays, more missiles.

## 0.1.0
- First version: the Citadel-class battle carrier and a test mission.
