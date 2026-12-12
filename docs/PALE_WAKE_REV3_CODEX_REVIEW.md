# Citadel Exiles — Adversarial review of Pale Wake Revision 3

**Verdict: Do not build Revision 3 as written.**

Revision 3 changes the scale of the checklist without sufficiently changing the nature of the player's work. It also introduces a second campaign progression system, a diplomacy system, an adaptive enemy system, bespoke combat encounters and an ending that depends on several unresolved contradictions in the existing fiction.

The biggest weakness is that **the Citadel is still largely a conventional battleship carrying a quest item that happens to be called a reactor.** Remove the reactor-specific dialogue and most of the proposed gameplay could be performed by any sufficiently powerful fleet.

I reviewed the full concept document, `DESIGN.md`, the existing campaign implementation, the mod's data files, and the installed Starsector 0.98.5a-RC8 API sources and vanilla campaign rules. This is a static design and implementation review. I did not run a campaign or modify any files.

## Assessment against the three design goals

| Goal | Assessment | Principal weakness |
|---|---|---|
| The Citadel feels highly unique | **Partially met** | Her existing mechanical identity is largely disconnected from her proposed narrative identity. |
| The player is the only possible solution | **Weak** | Exclusivity is asserted through special permissions and unexplained resonance. |
| The solution avoids repetitive cleanup | **At risk** | Hearts consolidate the cleanup into larger objectives, while their discovery adds another potentially repetitive process. |

---

# 1. The janitor problem survives

## 1.1 Hearts are larger infected planets

**Severity — Critical**

The proposed loop is still predictable.

1. Find an infected region.
2. Build or locate beacons.
3. Triangulate a Heart.
4. Travel there.
5. Defeat its defenders.
6. Destroy the Heart.
7. Repeat until the counter reaches zero.

Changing the number of targets from forty to five reduces the duration of the problem. It does little to change the decisions the player makes.

Even five genuinely different boss battles can become repetitive when surrounded by five identical investigations and travel sequences.

The proposal promises different defenses and different ways in without specifying any mechanically different resolutions.

**Fix**

Design the Hearts around different objectives, with different definitions of success.

| Heart | Objective | What the player must do |
|---|---|---|
| The Nursery | Prevent reproduction | Lure its emerging swarm away from a populated system and sever its connection during the migration. |
| The Listener | Deceive the intelligence | Feed it a false reactor signature and survive long enough for it to commit its forces to the wrong location. |
| The Hunger | Interrupt a feeding cycle | Enter an actively draining system and redirect the energy through the Citadel while defending her. |

If all three encounters ultimately resolve through reducing a flagship's hull to zero, the design has failed.

## 1.2 Choosing the order of Hearts is probably a fake strategic decision

**Severity — Major**

The document calls the order of Heart assaults a strategic decision. There is currently no reason for a player to deliberate beyond proximity, immediate danger and relative combat strength.

An experienced player will establish an optimal route through the targets.

**Fix**

Make the destruction of each Heart change the capabilities of the remaining network.

For example:

- Destroy the Nursery first and swarm reproduction stops, but the surviving Wake concentrates existing fleets around the other Hearts.
- Destroy the Listener first and the Wake loses its ability to track reactor emissions, but the player loses access to its communication network for locating other Hearts.
- Destroy the Hunger first and stellar drains stop, but the remaining biomass begins migrating toward colonies.

These consequences need to be forecast in Intel before commitment. Otherwise the player is simply guessing.

## 1.3 Beacon triangulation risks becoming a particularly expensive fetch quest

**Severity — Major**

The current beacon implementation costs:

- 40 heavy machinery.
- 15 rare metals.
- 120 supplies.
- 20 crew-days of assembly.
- A retained reserve of 20 heavy machinery for tools.

See `WakeConfig.java:69–78` and `CrewDuties.java:285–304`.

Assembly competes with Restoration, mining, refining, skimming and other duties.

The current lights also report the strongest infection reading in each 45-degree sector within 20 LY. They combine proximity and infection stage into one brightness value. Two beacons can therefore appear to point toward the same target while actually detecting two different infected systems.

See `Beacons.java:110–128`.

Making that mechanism mandatory for Heart discovery risks creating an expensive guessing game.

**Fix**

Give each Heart a distinguishable signal pattern. Let the Citadel collect bearings during ordinary travel, scouting and jump-drive charging. Record observations permanently in Intel.

Beacons should improve precision, provide remote observations or protect a region. A destroyed beacon should never erase information the player already earned.

## 1.4 Purging becomes either mandatory busywork or a dead feature

**Severity — Major**

If destroying a Heart reliably cures its entire network, rational players will ignore almost every infected planet.

If purging is required to expose or weaken every Heart, the original checklist returns.

There is already a third possibility hiding in the current implementation. Purging a single planet in a fully infected system drops it below stage 3 and causes its swarms to start withering.

See `WakeState.java:172–179` and `Swarms.java:65–69`.

The existing rules already support strategically valuable limited intervention.

**Fix**

Give every intervention an immediate tactical purpose.

- Purge one world to interrupt a drain.
- Install a beacon to protect an important supply route.
- Rescue a colony to earn a contact.
- Destroy a Heart to permanently remove a capability.

Never require a percentage of the galaxy to be clean before advancing the story.

---

# 2. The Citadel's uniqueness is insufficiently earned

## 2.1 The membrane is a colored keycard

**Severity — Critical**

The membrane is the weakest part of Pillar 1.

The Citadel emits frequency X. The membrane accepts frequency X. Therefore only the Citadel may enter.

The obvious questions are devastating.

- Why can't Tri-Tachyon record and reproduce the frequency?
- Why can't someone mount a captured beacon on another ship?
- Why can't a phase ship bypass the membrane?
- Why can't a navy bombard it from outside?
- Why would the Wake admit the one ship capable of destroying it?

The membrane exists primarily to enforce the designer's desired answer.

**Fix**

Remove the membrane.

Make the Heart ordinarily distributed across its network, with no vulnerable central body. The Citadel can provoke it into concentrating locally by presenting something it desperately wants.

The player creates the opportunity to destroy it. Other fleets can participate in the resulting battle, but they cannot create that opportunity independently.

That also gives the player a much more satisfying explanation for why the navies cannot solve the problem through overwhelming force.

## 2.2 The reactor could be installed on a frigate and the plot would still work

**Severity — Critical**

The Citadel already has a distinctive identity.

- Sixteen fighter bays.
- An eighty-fighter standard air group.
- A vast armored hull without shields.
- Sustained flak defense.
- Damage Control Parties.
- A massive civilian and industrial crew.
- An independent resource economy.
- A jump drive with demanding charge conditions.
- Persistent damage to individual systems.

Revision 3 barely uses any of this.

Give a frigate the proposed reactor resonance, detection and membrane permissions, and the narrative still functions if the player brings enough supporting ships.

That is a failure against the first design goal.

**Fix**

Require the capabilities of a mobile fortress to perform the decisive operation.

For example, the Citadel must sustain an exposed reactor transmission while:

- Her fighter groups maintain an interception perimeter.
- Her armor absorbs attacks that would overwhelm a conventional carrier.
- Her damage-control crews keep damaged systems functioning.
- Her jump drive accumulates or discharges the energy needed to complete the operation.

The player should understand why this particular vessel was built, why it survived the crossing and why a conventional fleet cannot substitute for it.

## 2.3 Resonance risks becoming another cooldown button

**Severity — Major**

Stun, lure and split are three unrelated effects bundled into a general-purpose magical ability.

Reactor strain is also undefined. The Citadel already manages CR, fuel, supplies, crew output, jump charge, fighter readiness and system damage.

Another independent resource bar adds complexity without necessarily creating decisions.

**Fix**

Use the existing jump-drive charge.

The same stored energy can be spent on escaping, investigating or provoking the Wake.

That creates a concrete dilemma. A player who broadcasts a signal to expose a Heart may surrender the ability to jump away when its defenders arrive.

Keep the first implementation on the campaign map. Let the resulting combat have special conditions instead of adding another manually operated combat ability.

## 2.4 The code recognizes a hull class, not the unique survivor

**Severity — Major**

`CitadelOps.java:30–45,578–587` recognizes any of four Citadel designs and returns the first unmothballed example in the fleet.

The start dialogue also explicitly establishes that the player's people built multiple Citadel patterns.

The proposed uniqueness therefore cannot rest on being a Citadel-class ship alone.

**Fix**

Bind the Wake connection to the original crossing survivor's fleet-member ID and the damage sustained during that specific jump. Preserve the connection through the wreck and reboot system.

Other Citadels, if introduced later, remain exceptional warships without automatically inheriting the protagonist's relationship with the Wake.

---

# 3. Contradictions with the existing fiction and campaign

## 3.1 The rift is already closed

**Severity — Critical**

Act 4 requires the player to return and close the rift.

The first page of the existing XO briefing says:

> The rift has closed behind us.

`BriefingDialog.java:56`

The implementation removes the arrival rift entity in `RiftArrival.java:435–436`.

There is also a practical problem. `GroundZero.finish()` clears `gzSystemId`, and the subsequent summary clears `gzSummarySystemId`. The collapse Intel card retains the location, but the Wake state lacks a permanent dedicated origin identifier for the finale.

**Fix**

Define what remains after the visible rift closes.

The passage collapsed, but a persistent connection between the Citadel and the Wake survived. The original arrival location is one end of that connection.

Save the origin system and coordinates permanently. Give the player evidence of the connection during Act 1.

The finale should resolve something the player has experienced throughout the campaign.

## 3.2 The crew already knows how to stop the Wake

**Severity — Major**

The current start dialogue says the crew was one beacon short of stopping the Wake back home.

See `mod/data/campaign/rules.csv:3–7` and `BriefingDialog.java:67–72`.

Revision 3 introduces hidden Hearts, resonance, an intelligence and a radically different cure.

Why is the crew discovering all of this now? Why was the original method sufficient in the previous galaxy? Why has nobody mentioned the Hearts during the opening catastrophe?

**Fix**

Make the failure of the original doctrine an explicit story event.

The crew completes its first beacon. It works exactly as expected. Then the Wake responds in a way it never did at home.

The crossing changed the organism, or revealed a behavior the crew had previously misunderstood. The player witnesses the old plan becoming inadequate.

That is a stronger Act 1 turning point than collecting a generic sample.

## 3.3 The project contains two incompatible histories of the outbreak

**Severity — Major**

The concept's original lore and `DESIGN.md:451–452` establish silent fringe colonies and a previously observed signature.

The current briefing and `SignatureIntel.java:53–57` say this galaxy has never encountered the Wake.

Meanwhile, `WakeScript.java:83–125` seeds two or three distant systems immediately, before Ground Zero finishes its ten-day sequence.

Ground Zero's collapse explicitly disables neighbor seeding.

The result is an unexplained outbreak occurring across interstellar distances before the local outbreak has matured.

**Fix**

Choose one chronology.

My preference is that the emergency crossing scattered fragments through multiple unstable exit points. Ground Zero is where the Citadel emerged. The other fragments arrived elsewhere.

Those original fragments can become the fixed Heart origins. The initial seeding then establishes the central mystery instead of contradicting it.

## 3.4 The proposed responsibility twist conflicts with the existing victory explanation

**Severity — Major**

The present win message announces:

> The Citadel's signature was never the killer.

`WakeScript.java:368–370`

Revision 3 suggests that her reactor may actually have brought the Wake through.

That is more interesting, but it changes the entire moral premise. The navies may have been correct to quarantine her, even if they were wrong to destroy her.

**Fix**

Commit to the responsibility twist and distinguish culpability from intent.

The Citadel did bring the outbreak. Her crew was fleeing extermination and did not understand what the emergency jump would do.

The conclusion should acknowledge the damage caused and the player's actions in resolving it. A universal declaration of innocence wastes the conflict.

## 3.5 The cure handoff contradicts the exclusive reactor premise

**Severity — Major**

Pillar 1 says only the Citadel can read the Wake through beacons.

Pillar 3 says handing over a beacon schematic allows other factions to build and use the cure.

If the schematic is sufficient, the reactor's exclusivity is questionable. If it is insufficient, what exactly do the allies gain?

**Fix**

Separate containment from eradication.

- Ordinary beacons suppress local spread autonomously.
- Ordinary sensors detect visible infestations.
- Navies can destroy physical swarms.
- The Citadel alone can communicate with the network and force it into a vulnerable state.

Specify these rules consistently across dialogue, Intel and gameplay.

## 3.6 The Wake's song overlaps an existing vanilla mystery

**Severity — Minor**

Starsector's vanilla Gate storyline already uses unexplained music during Gate scans. See the installed vanilla `data/campaign/rules.csv:158–188`.

A unique protagonist hearing an alien song associated with rifts and extraordinary technology will invite comparisons and assumptions about the vanilla cosmology.

**Fix**

Give the Wake a distinct sensory and scientific identity. An impossible repetition of the Citadel's own reactor telemetry, including damage-induced irregularities, would distinguish it from the Music and support the responsibility twist.

---

# 4. Hostility, diplomacy and the vanilla campaign

## 4.1 The ally progression cannot work through ordinary reputation

**Severity — Critical**

`Signature.enforce()` resets covered factions to -1 reputation. `CitadelCampaignScript.java:125–131` invokes it daily while the Citadel is active.

A navy that accepts the evidence and grants positive reputation will become Vengeful again.

Shadow ports are a commercial exception. They do not establish diplomatic recognition, safe passage or military cooperation.

There is also an existing loophole. `CitadelCampaignScript.java:38` returns before the daily enforcement when no active Citadel is present. Mothballing or losing her can suspend enforcement while the separate Wake simulation continues.

**Fix**

Define three separate states of recognition.

| State | Behavior |
|---|---|
| Marked | Existing hostility rules apply. |
| Confidential cooperation | Specific contacts, response fleets and facilities cooperate while the government publicly maintains hostility. |
| Recognized | A faction is explicitly exempted from the lock and can resume normal reputation changes. |

Keep the first ally confidential. A smuggler network or a disobedient naval officer is considerably more plausible than an entire government changing its policy after receiving one sample.

Move lock enforcement to a campaign-level owner independent of whether the ship is currently deployed or mothballed.

## 4.2 A captured sample is terrible proof

**Severity — Major**

A sample establishes that the Citadel possesses the organism.

That is evidence supporting the prosecution.

A beacon schematic establishes that the crew knows something about the organism. It does not prove the Citadel is safe or that the proposed cure works.

**Fix**

Make proof a witnessed prediction followed by an intervention.

The player identifies a carrier before an outbreak, predicts where the infection will occur, and demonstrates a way to prevent or reverse it at an independently monitored location.

The witness has a reason to believe the Citadel's claims. They can remain suspicious of her motives.

Provide several eligible witnesses so the destruction of one market cannot block progression.

## 4.3 Helping a colony currently means attacking it

**Severity — Major**

The existing colony purge depends on vanilla tactical bombardment.

`WakeScript.java:320–347` detects disruption of the Spore Colony industry and treats that as a purge.

Vanilla `MarketCMD.java:2654–2685,2891–2925` collects eligible military targets, disrupts them and applies bombardment consequences including unrest.

This is particularly problematic for Act 2. The player supposedly earns trust by curing a colony while disabling its defenses and triggering the consequences of attacking it.

**Fix**

Retain bombardment as the desperate, unauthorized intervention.

Once a cooperating contact exists, unlock a consensual operation that directly removes the infection through the mod's own state management. Give it a different cost, duration and strategic risk.

This creates a meaningful distinction between saving a colony without permission and working with its inhabitants.

## 4.4 The hostility lock undermines the vanilla main story

**Severity — Major**

Revision 2 correctly identified that preserving planets and markets is necessary for compatibility. That alone does not preserve the campaign.

The vanilla story also depends on travel, stealth, contacts, negotiations and reputation adjustments.

Two concrete examples from the installed vanilla `data/campaign/rules.csv`:

- **Kallichore, lines 16104–16108.** Installation of the Aztlan relay hack is blocked if a fleet has recently detected the player. Additional persistent hunters would complicate an already stealth-dependent objective.
- **At the Gates, lines 20589–20606.** The hostile-reputation branch for arranging Daud's meeting raises Hegemony relations toward Suspicious. The Citadel's daily enforcement can erase that diplomatic accommodation.

The latter does not establish a guaranteed hard lock. It demonstrates that the mod overrides a deliberate vanilla story intervention.

**Fix**

Offer a credible route to limited diplomatic recognition before the entire Wake campaign is finished.

Never require completion of the vanilla story to solve the Wake or vice versa. Avoid spawning new hunters directly into scripted vanilla encounters, and preserve the ability to undertake covert missions without the Citadel present.

## 4.5 Universal neutrality trivializes the player's conduct

**Severity — Major**

`WakeScript.win()` resets every qualifying faction to Neutral.

A player who spent two years indiscriminately attacking civilian shipping receives the same diplomatic outcome as one who carefully avoided unnecessary casualties.

A player can also exploit the lock because ordinary reputation penalties are largely meaningless while already Vengeful.

**Fix**

Track recognition of the Wake threat separately from crimes committed during exile.

At resolution, remove the forced hostility. Restore a reasonable diplomatic baseline for each faction, modified by recorded assistance and serious offenses.

A government can acknowledge that the Citadel saved civilization and still demand accountability.

---

# 5. Agency, failure states and campaign pacing

## 5.1 Losing the Citadel inside a restricted encounter can permanently break the run

**Severity — Critical**

The existing recovery system creates a wreck at the fleet's location and preserves the original ship.

`CitadelWreck.java:68–128,176–210`

An emergency recovery returns her at 3% hull and 0 CR, with a 21-day terminal reboot. The supplied recovery takes seven days. Terminal recovery progresses only inside a star system.

`Terminal.java:22–31,50–74`

If a membrane requires a functioning Citadel and her wreck is behind it, surviving escorts or lifeboats may be unable to recover her.

A similar problem arises if the encounter occupies a temporary location that is removed after defeat.

**Fix**

Keep the encounter in a persistent ordinary system. Guarantee that any wreck, surviving fleet and lifeboat respawn are placed outside the restricted encounter area.

Specify outcomes for:

- Retreat.
- Defeat with surviving escorts.
- Complete fleet loss.
- Deliberate combat scuttle.
- Simultaneous Heart and Citadel destruction.
- Recovery followed by another defeat.
- Saving and loading during recovery.

Give the player a recovery window before the Wake actively hunts her again. A 3% hull ship with no available systems should not immediately face an enemy designed to defeat a restored Citadel.

Also handle permanent removal outside combat, including storage, sale or campaign scuttling wherever permitted. The current loss listener only covers battles.

## 5.2 The existing scuttle mechanic undermines reactor sacrifice

**Severity — Major**

`DESIGN.md:619–630` establishes that the player can detonate the Citadel's reactors and subsequently recover the ship.

That creates two issues.

First, deliberately detonating the Citadel may become the optimal way to destroy a Heart.

Second, a supposedly permanent reactor sacrifice in the ending sounds unconvincing when the crew has already rebuilt the ship after destroying its reactors repeatedly.

**Fix**

Define the irreplaceable element as the connection created during the crossing, rather than a replaceable reactor assembly.

Scuttling can destroy defenders and interrupt a Heart operation, but successful severance requires sustaining the connection through its completion.

If deliberate sacrifice is intended as a solution, make it a supported ending with explicit consequences.

## 5.3 The starting economy can swallow Act 1

**Severity — Major**

The player begins with:

- 10% hull.
- 15% CR.
- Two fitted wings.
- No fuel.
- 100 supplies.
- Approximately 85% of minimum crew.
- Extensive system damage.

`WormholeStart.java:34–44,104–117`

A single beacon costs more supplies than the starting stock and consumes machinery needed for restoration and industry.

The player is already learning an unusually complex survival game. Ground Zero then introduces an outbreak, darkness, swarms and universal hostility within ten days.

Adding mandatory investigation, strain management and hunters at this stage risks making the story inaccessible during the period when the player most needs to understand it.

**Fix**

Give the first reactor observation automatically during Ground Zero. It should continue working at minimal strength even with the jump drive offline.

Introduce active resonance only after a meaningful restoration milestone.

Do not require the player to manufacture multiple beacons before understanding why the Citadel matters.

## 5.4 Ignoring the Wake has no designed equilibrium

**Severity — Critical**

The proposal does not answer the most important sandbox question.

What happens if I spend five cycles exploring, trading, establishing colonies and completing the Academy story?

The current implementation has:

- Roughly 60–120 days of spread.
- A 365-day stellar drain.
- Neighbor seeding within 5 LY.
- Carrier-based intersystem transmission.
- Up to four swarms per infected system.
- Blight penalties reaching three stability and three production units.

See `WakeConfig.java:43–58,80–93` and `SporeBlight.java:23–31`.

A neglected campaign could become economically crippled or saturated with hostile fleets. Conversely, if the simulation rarely reaches populated systems, the supposed existential threat becomes background decoration.

**Fix**

Establish a bounded outbreak model.

- A fixed number of Hearts.
- A finite capacity for each Heart to sustain active infestations.
- A sector-wide cap on roaming Wake forces.
- Dormancy or migration when a Heart exceeds its capacity.
- Permanent consequences from individual collapses that remain recoverable.
- No escalating requirement to clear additional systems before accessing the finale.

The Wake can become more dangerous without making the amount of mandatory work grow indefinitely.

## 5.5 A player can solve too much too early

**Severity — Critical**

Suppose the player successfully purges every infected planet before discovering a Heart. Alternatively, suppose the player cures Ground Zero and relights its star before Act 4.

Can the story still happen?

The current `WakeScript.checkWin()` automatically ends the outbreak when no infected worlds, carriers or swarms remain. `Darkstar.daily()` relights a cured system with a beacon.

Revision 3 does not specify how early success interacts with dormant Hearts or the location of the finale.

**Fix**

Hearts must exist independently of visible infection. Allow complete containment of the surface outbreak without destroying the underlying network.

A relit Ground Zero must remain a valid finale location. Early success should improve the player's position in the finale.

Do not secretly reinfect a world or nullify a successful cure just to preserve a scripted sequence.

## 5.6 A requirement to find one willing faction creates a fragile story dependency

**Severity — Major**

The player can alienate contacts, attack markets, lose cargo, miss an encounter or reach Act 2 after extensive changes to the campaign.

A single required person or sample is a soft-lock opportunity.

**Fix**

Store scientific discoveries as persistent knowledge. Use recoverable physical samples where appropriate, but never make one irreplaceable cargo item the only progression route.

Allow several forms of cooperation and a more difficult solitary route.

The player should be able to complete the campaign even if every government remains hostile.

---

# 6. The adaptive Wake is currently a punishment system

## 6.1 The proposed counters punish the player for using the mod

**Severity — Critical**

The Citadel is a battle carrier. Its defining feature is its enormous air group.

The proposed response to using fighters is an enemy that eats fighters.

The player restores fourteen bays, produces spare airframes and learns carrier tactics. The game then adapts by suppressing the very capability that motivated the player to install the mod.

Similarly, beacon use attracts beacon hunters, and purging causes the infection to hide.

Every success causes the game to make that success less useful.

**Fix**

Adapt to tactics while preserving the ship's identity.

For example, the Wake develops a slow-moving interceptor cloud. The player can:

- Recall fighters while it passes.
- Draw it away with a forward strike.
- Use concentrated flak to disperse it.
- Attack its generating organism.
- Commit an expendable fighter screen to create a corridor.

The new behavior should create additional opportunities for carrier command.

## 6.2 Some proposed adaptation already exists

**Severity — Major**

Swarms currently hunt beacons opportunistically.

`Swarms.java:76–80,171–193`

A player relying on beacons will naturally experience more beacon attacks without any adaptation tracking.

Presenting this as evidence of a learning intelligence will be unconvincing unless its reaction is distinguishable from ordinary spawning and targeting.

**Fix**

Make adaptation visible, limited and attributable.

An intercepted communication, unusual movement or altered formation should reveal what the Wake has learned and suggest a countermeasure.

Use a small number of persistent behavioral changes. Avoid a continuous hidden scoring system that silently adjusts every encounter.

## 6.3 Dormancy threatens to restore the worst part of the original win condition

**Severity — Major**

A hidden last infection is one of the most frustrating possible objectives in a procedurally generated sector.

The player should never have to search hundreds of systems because the Wake responded to effective purging by becoming invisible.

**Fix**

Dormancy removes a node's ability to spread or drain. It is already a partial victory.

A dormant network can remain discoverable through the Citadel's investigation mechanic, but it cannot block campaign progress indefinitely or reactivate without warning.

---

# 7. Starsector API and engine feasibility

The proposed systems are broadly programmable in Java 17. The largest risks come from crossing the boundaries between campaign simulation, fleet encounters, tactical combat and persistent saves.

I checked these against the installed `D:\Starsector\starsector-core\starfarer.api.zip`, alongside the existing mod implementation. Public API references include [SectorAPI](https://starsectorcommunityapidocs.github.io/CommunityApiDocs/com/fs/starfarer/api/campaign/SectorAPI.html), [BattleCreationPlugin](https://jaghaimo.github.io/starsector-api/BattleCreationPlugin_8java_source.html) and [BaseCampaignPlugin](https://jaghaimo.github.io/starsector-api/classcom_1_1fs_1_1starfarer_1_1api_1_1campaign_1_1BaseCampaignPlugin.html).

| Proposed feature | Feasibility | Recommended implementation |
|---|---|---|
| Reactor-based detection | Straightforward | Campaign script, persistent observations, existing Intel and overlay rendering. |
| Campaign resonance | Straightforward | Custom ability consuming existing jump charge and applying temporary fleet effects. |
| Heart networks | Moderate | Persistent IDs, explicit ownership and lifecycle states. |
| Scripted adaptation | Moderate | A few saved behavioral states and tagged fleets. |
| Autonomous faction cleanup | Moderate | Abstract operations resolved by campaign scripts. |
| Authored Heart battles | Moderate to hard | Tagged opponents with custom battle creation and combat plugins. |
| Physical one-ship membrane | Hard and fragile | Replace it with an interaction or activation condition. |
| Fully simulated adaptive intelligence | Expensive and unnecessary | Cut it. |

## 7.1 The engine operates on campaign fleets, not individual ships crossing terrain

**Severity — Critical**

`SectorAPI.doHyperspaceTransition()` operates on a `CampaignFleetAPI`.

The Citadel's existing Red Line Jump similarly moves the fleet. It can place that fleet near a destination star without following a conventional jump-point approach.

`RedLineJump.java:40–48`

A literal membrane raises difficult cases involving escorts, stations, allied fleets, AI interception, emergency jumps, ordinary travel and respawn.

Temporarily removing every escort from the player fleet introduces further problems involving cargo capacity, crew, officers, fuel, assignments and save integrity.

**Fix**

Keep the fleet intact.

Represent the Heart as an interaction that requires the active original Citadel to initiate resonance. Nearby naval fleets may be excluded from the ensuing encounter through the fleet interaction configuration.

The vanilla `FleetInteractionDialogPluginImpl` exposes `pullInAllies`, `pullInEnemies` and `pullInStations`. These control fleet participation and do not themselves implement a physical barrier or restrict deployment to one member.

If the operation requires the Citadel personally, verify her actual deployment and continued participation in combat.

## 7.2 A campaign darkstar is not automatically a bespoke combat environment

**Severity — Major**

`Darkstar.java:122–137` creates normal asteroid terrain.

`WakeOverlayPlugin.java` renders campaign darkness and spore effects. `WakeScript.java:136–149` modifies campaign sensor statistics.

Those changes do not automatically produce a tactical battlefield with the proposed darkness, membrane geometry, special hazards or encounter objectives.

Vanilla `BattleCreationPluginImpl` independently constructs battlefield terrain from the surrounding campaign environment.

**Fix**

Use a tagged opponent and select a custom `BattleCreationPlugin` through the existing campaign plugin infrastructure.

The installed API supports:

- `initBattle()` and `afterDefinitionLoad()`.
- Custom map setup.
- Objectives and asteroid fields.
- `EveryFrameCombatPlugin`.
- Combat-specific rendering and victory conditions.

Prototype one such encounter before promising several.

Keep darkness visually readable. A player commanding a 1.5 km carrier and dozens of fighters needs clear silhouettes, readable projectiles and conspicuous objectives.

## 7.3 A Heart can be killed without satisfying the intended encounter

**Severity — Critical**

The encounter must account for AI fleets fighting independently, pursuit, retreat, multiple engagements, combat scuttle and autoresolution.

The existing `WakeBattleListener.java:14–19` illustrates the risk. Although the description says defeating a carrier cleans it, the implementation cleans opposing carrier snapshots after a player-involved battle without checking which side won.

Reusing that pattern for Hearts could award progression after a defeat.

**Fix**

Store separate conditions for:

1. The Heart being exposed.
2. The original Citadel participating.
3. The required operation completing.
4. The physical target being destroyed or disabled.
5. The final campaign result being committed.

Commit the outcome exactly once. A conventional fleet may destroy a manifestation, but that alone cannot permanently sever a Heart.

## 7.4 Faction cleanup is a new campaign simulation

**Severity — Major**

Star­sector provides assignments for travel, interception, orbiting, patrolling and raiding.

It has no built-in assignment for recognizing this mod's infestation, constructing its custom commodity, choosing a purge target and resolving its cure rules.

There is also a hidden side effect. `Beacons.install()` creates a player-owned entity and removes the stable location it replaces. `Beacons.destroy()` removes the beacon without recreating that stable location.

`Beacons.java:46–67,100–108`

Letting NPCs indiscriminately use that implementation could consume valuable stable locations across the sector.

**Fix**

Start with abstract response operations.

A cooperating organization has a limited number of teams. Each team selects an eligible target, requires a specified number of days and resolves its work through the Wake state.

Use an Intel entry to explain its destination, progress and result. Reserve physical fleets for missions where the player can meaningfully intervene.

NPC containment should use temporary or orbital installations that preserve existing stable locations and ownership.

## 7.5 The current victory implementation freezes unfinished cleanup

**Severity — Critical**

Revision 3 explicitly states that allied factions finish the cleanup after victory.

The existing implementation prevents this.

- `WakeScript.win()` sets `st.won = true`.
- `Signature.clear()` sets the cleared flag.
- `WakeScript.running()` returns false if either condition is satisfied.
- `WakeScript.advance()` then stops processing the outbreak.
- `TdsoWake.java:41` also disables player purge and installation interactions.

Any surviving infection, Blight, unfinished relighting or remaining swarm risks becoming stranded in its final state.

**Fix**

Separate the story outcome from the simulation lifecycle.

| State | Active behavior |
|---|---|
| Outbreak | Normal spread, drains, swarms and campaign progression. |
| Severed | No further reproduction. Existing infection and swarms decay. |
| Recovery | Allied operations, market recovery and stellar relighting continue. |
| Resolved | All required cleanup has finished and the simulation can sleep. |

The hostility lock should be controlled separately from all four states.

## 7.6 Heart ownership and reinfection are undefined

**Severity — Critical**

Current infection state is organized by system. Carriers store the system they came from. Swarms store their home system.

There is no Heart identifier.

See `WakeState.java:26–48` and `WakeConfig.java:18–25`.

Suppose a carrier originating from Heart A infects a system geographically surrounded by Heart B. Heart A is then destroyed.

Does the infection disappear? Does B inherit it? Can a carrier already in hyperspace restart A's network?

The current rules cannot answer these questions.

**Fix**

Assign every infection source, carrier and swarm an immutable originating Heart ID.

For the first implementation, permit one owning Heart per system and define deterministic rules for contested infections. When a Heart dies, its descendants immediately lose reproductive capability, including carriers already traveling.

Use fixed Hearts generated at campaign creation. Never spawn additional mandatory Hearts because the player took too long.

Existing saves also need explicit migration, including saves with a cleared signature, partially relit stars and no recorded permanent origin.

## 7.7 Sector-wide simulation costs will grow with the outbreak

**Severity — Major**

The current carrier scan examines fleets across every star system approximately ten times per campaign day.

`WakeScript.java:63–68,175–206`

Swarm counting repeatedly enumerates all swarms. Beacon updates iterate across beacon and infection records. Additional adaptive tracking and autonomous response fleets would increase those costs.

`Swarms.java:44–100`, `Beacons.java:111–128`

This is a scaling risk, not a measured performance failure.

**Fix**

Maintain indexes by Heart and system, count active forces once per update, stagger expensive operations, and simulate distant responses abstractly.

Benchmark a neglected multi-cycle campaign with accelerated time before expanding the number of active systems.

## 7.8 The existing Intel exposes information the new mystery needs to conceal

**Severity — Minor**

`WakeIntel.java:49,123–125` reports the global infected-system count and automatically recognizes stage 3 systems.

The debug setting is also enabled in `mod/data/config/settings.json:9`, which reveals all infected systems in the current Intel implementation.

`WakeOverlayPlugin.java:140–148` renders visible carrier glows without requiring the Citadel's reactor.

**Fix**

Separate world state from player knowledge. Track observations, confidence and expired intelligence independently.

Preserve visible signs of obvious infection. Reserve the Citadel's special detection for latent network connections and predictive information.

---

# 8. The ending is a fake choice

## 8.1 The proposed sacrifice has almost no postgame cost

**Severity — Critical**

The proposed ending removes the ability to hear and manipulate the Wake immediately after eliminating the Wake.

What exactly has the player lost?

If the ability has no remaining targets, surrendering it is equivalent to discarding a completed quest's access key.

Meanwhile, the reward is the restoration of normal diplomacy and an end to the outbreak.

Almost every rational player will accept.

The alternative appears to be voluntarily continuing universal hostility indefinitely. That is an unfinished campaign state masquerading as a second ending.

**Fix**

Both endings must resolve the outbreak. Each should permanently affect something the player values during the remaining Starsector campaign.

The existing fiction already contains a much stronger sacrifice.

**The crew wants to go home.**

The opening mentions this repeatedly. The finale should force the player to confront what saving this galaxy means for the people left behind.

## 8.2 The proposed ending forgets the original galaxy

**Severity — Major**

The crew fled a galaxy being consumed by the Wake while one beacon short of stopping it.

There are questions that matter more than losing a detection ability.

- Did the original galaxy survive?
- Did the emergency jump abandon a population that could have been saved?
- Can the Citadel transmit the completed cure home?
- Would reopening the connection allow another incursion?
- Does the crew accept permanent exile?

Revision 3 currently leaves all of these untouched.

**Fix**

Make the fate of the original galaxy central to the ending. Establish evidence of survivors during the investigation so that the final decision concerns actual people.

Avoid requiring a second playable galaxy. A response transmission, a surviving commander's report and a delayed epilogue are sufficient.

---

# 9. Scope — What should actually be built

**Severity — Critical**

Revision 3 substantially expands an existing outbreak simulation whose newest Ground Zero sequence has not completed its documented test plan.

It proposes implementing several expensive and interdependent features simultaneously. If the result is boring, it will be difficult to identify which subsystem caused the failure.

## Smallest version that can satisfy the goals

| Feature | Decision |
|---|---|
| Existing Ground Zero sequence | Keep, with revised dialogue and one anomalous reactor observation. |
| Existing survival and restoration | Keep. Use it to establish why the Citadel matters. |
| Purges and beacons | Keep as optional containment tools. |
| Reactor resonance | Build one campaign ability using jump charge. |
| Hearts | Build two fixed, mechanically distinct Hearts and one finale. |
| Investigation | Persistent reactor observations integrated into normal travel and scouting. |
| Cooperation | One recurring contact with alternative ways to establish proof. |
| NPC cleanup | Abstract timed operations. |
| Adaptive behavior | One explicit response to the player's first major success. |
| Unique combat | One authored battle framework reused with different objectives. |
| Ending | Two genuine outcomes with permanent campaign consequences. |

## Cut from the first implementation

- Physical membranes.
- A separate reactor strain economy.
- Continuous player-habit tracking.
- Procedurally multiplying Hearts.
- A full faction trust system.
- Individually simulated NPC beacon construction and logistics.
- Separate bespoke combat environments for every Heart.
- Mandatory hidden-carrier hunting.
- Any progression gate based on the number of cleaned planets.
- A playable second galaxy.

## The first prototype should answer one question

Can the player undertake a single operation that makes them feel they are commanding the Citadel, in a way that could not be reproduced by buying a larger vanilla fleet?

Build one such operation before committing to the remaining campaign.

If that operation cannot carry an enjoyable encounter on its own, adding four more Hearts will make the problem worse.

---

# 10. My stronger alternative — The Citadel is the missing Heart

I would replace the current membrane, resonance and extermination premise with a single underlying idea.

**During the emergency crossing, the Citadel accidentally became part of the Wake's nervous system.**

The ship is still human-built. The crew is still human. The reactor is still machinery. But the crossing established a connection that the Wake now recognizes as one of its own organs.

The Citadel is a Heart that the Wake cannot control.

That explains why she shares its signature, why she can perceive its network, why it seeks her, why ordinary navies cannot reproduce her capabilities and why destroying her may be catastrophic.

It also changes the central question of the campaign.

*Can you exploit your connection to an alien intelligence without completing its control over you?*

## Act 1 — The impossible echo

The existing opening proceeds largely as written.

During the collapse, the science crew detects something disturbing. The dying star reproduces a brief reactor fluctuation from the Citadel, including an irregularity caused by damage sustained during the crossing.

The first spore ship refuses to attack because it recognizes the Citadel.

The player eventually completes a beacon. The surrounding infestation stops spreading, but the reactor hears a response from another system.

Something is answering.

This establishes the mystery through existing events and gives the first nonaggressive swarm a narrative purpose.

## Act 2 — Teach the player to lie

The restored jump drive permits the Citadel to transmit through the connection.

Introduce a single ability, **Broadcast**, with several contextual uses unlocked through discoveries.

| Use | Effect | Price |
|---|---|---|
| Listen | Reveals a network connection or predicts a swarm migration. | Time spent stationary and exposed. |
| Summon | Draws nearby swarms toward the Citadel. | Jump charge and increased visibility. |
| Redirect | Sends a false instruction that changes a swarm's destination. | The Wake begins investigating the deception. |
| Sever | Forces a network node into a vulnerable state. | Requires a sustained and dangerous operation. |

The first major proof mission involves a threatened colony.

The player can save it by broadcasting a summons, deliberately drawing the approaching infestation onto the Citadel.

A local observer watches a supposedly hostile warship voluntarily take the attack intended for their population.

That is proof worth acting on.

## Act 3 — Dismantle the intelligence

Two surviving Hearts embody different functions of the organism.

### The Nursery

It produces and distributes new organisms.

The player must convince it that the Citadel is requesting reinforcement.

The Nursery commits its reproductive mass to a migration toward the player. The player chooses the interception site and prepares for the consequences.

The decisive battle is a sustained defensive engagement. The Citadel must survive while preventing the concentrated organism from escaping or reaching a suitable world.

Destroying the Nursery permanently stops new swarm production.

### The Listener

It coordinates the network and is beginning to recognize the Citadel's deception.

It can identify when the player broadcasts, predict the likely destination of a jump and dispatch existing forces to intercept her.

The player must create contradictory signals using an ordinary beacon, the Citadel's own broadcasts and her ability to jump between systems.

The objective is to make the Listener reveal itself by issuing a correction to its network.

The decisive operation involves interception and disruption. Raw damage alone cannot expose it.

Destroying the Listener permanently removes coordinated hunting and opens the final connection.

### The order matters

| First target | Benefit | Remaining danger |
|---|---|---|
| Nursery | Enemy numbers become finite. | The Listener intelligently concentrates surviving forces. |
| Listener | The player can operate without coordinated interception. | The Nursery continues producing a growing, bounded population of swarms. |

The player is choosing which kind of war to fight.

## Act 4 — The last beacon

The Citadel returns to Ground Zero.

The crew discovers that the final beacon they were constructing back home was based on an incomplete understanding of the Wake. The missing component was a node capable of issuing an instruction from inside the network.

They now possess one.

The Citadel herself.

The finale requires the ship to hold position while transmitting a terminating instruction through the remaining connection. The Wake recognizes the betrayal and commits its surviving biomass.

The ship's existing systems become relevant together.

- Fighter wings intercept incoming threats.
- Flak protects the transmission operation.
- Armor and Damage Control Parties sustain the ship under pressure.
- Previously damaged systems affect how difficult the defense becomes.
- Earlier containment and cooperation determine the support available.
- The jump drive is committed to the transmission, making escape a deliberate abandonment of the attempt.

The player can retreat and try again. The attempt costs resources and readiness, but destroying the ship does not delete the campaign.

This should be the encounter that justifies building a super-capital.

## The final choice

Both outcomes eliminate the local Wake and end the compulsory hostility lock.

| | **Seal the connection** | **Send the cure home** |
|---|---|---|
| Persean Sector | Saved | Saved |
| Original galaxy | Its survivors must find their own solution. The connection is permanently lost. | The terminating instruction reaches the original network, giving the survivors a chance. |
| Citadel | Retains her full interstellar jump-drive capabilities. | The transmission consumes an irreplaceable part of her jump technology. Conventional travel remains available. |
| Crew | Faces permanent exile with an intact ship. | Knows it fulfilled the mission it fled from, at the cost of part of its extraordinary mobility. |
| Postgame | Full mobility and normal diplomacy. | Reduced jump capability, compensated by unique survivor technology or another enduring strategic benefit. |

The second ending needs careful balancing. Because ordinary hyperspace travel is deliberately penalized for the Citadel, permanently removing her jump drive without adjusting that penalty would be punitive. A reduced range, removal of emergency overreach, or loss of one jump mode would be safer.

Foreshadow both outcomes early enough for the player to form an attachment to the people back home and understand the mechanical consequences.

---

## Final recommendation

The fundamental change I would make is to stop treating the Wake as an infestation the player must eventually eradicate through superior military capability.

Make it an intelligence that has accidentally granted the player authority over part of itself.

Let the navies be capable of destroying spores, containing outbreaks and defending their own populations. Let them be genuinely dangerous and occasionally competent.

Give the Citadel the one capability they cannot acquire through fleet production, reverse engineering or overwhelming firepower.

**She can make the Wake believe a lie.**

The player spends the campaign learning what to tell it, when to tell it, what it will cost, and how to survive when it finally realizes who has been speaking.