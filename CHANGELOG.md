# Changelog

[DESIGN.md](DESIGN.md) has the details and numbers for every version.

## Unreleased
- **Wormhole Tech can be damaged.** The hullmod formerly called *Wormhole Damage* is now **Wormhole Tech**,
  built into every Citadel. Heavy battle damage can knock her special systems offline: fighter bays most
  easily, then Magazine Resupply, the missile racks, Damage Control, the nukes, and the Siege Drive least.
  A hard fight usually costs a bay or two. Low combat readiness makes it worse, and losing the ship wrecks
  many systems at once. Repairs work as before (Restoration duty in the field, faster at a dock), for
  every Citadel you own.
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
