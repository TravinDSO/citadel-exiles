package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.Map;

/** Picks what the Citadel's crews work on each day. */
public class CrewDutyDialog implements InteractionDialogPlugin {

    private static final String CLOSE = "tdso_close";
    private static final String PRIORITY = "tdso_priority";
    private static final String BACK = "tdso_back";
    /** Option data for a priority choice: PRIORITY_SET + memberId + "|" + choice (empty for the standard order). */
    private static final String PRIORITY_SET = "tdso_priority_set:";
    private InteractionDialogAPI dialog;

    public void init(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        dialog.setPromptText("");
        show();
    }

    private void show() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        CitadelOps ops = CitadelOps.get();
        TextPanelAPI text = dialog.getTextPanel();
        OptionPanelAPI opts = dialog.getOptionPanel();
        Color h = Misc.getHighlightColor();
        opts.clearOptions();

        text.addPara("The crews can work one duty at a time. Current duty: %s.", h, CitadelOps.dutyName(ops.duty()));
        text.addPara("Crew output: %s. Every duty works at this rate: 100%% at the fleet's minimum crew, down to %s "
                        + "short-handed, up to %s with every berth filled.", h, CitadelOps.crewFactorLabel(fleet),
                Math.round(CitadelOps.CREW_FACTOR_FLOOR * 100f) + "%", Math.round(CitadelOps.CREW_FACTOR_MAX * 100f) + "%");
        if (ops.dutyStatus != null && !ops.dutyStatus.isEmpty()) text.addPara("%s", Misc.getGrayColor(), Misc.getGrayColor(), ops.dutyStatus);

        for (String d : CitadelOps.DUTIES) {
            String label = CitadelOps.dutyName(d) + " - " + summary(d, fleet);
            if (d.equals(ops.duty())) label += " (current)";
            opts.addOption(label, d);
            opts.setTooltip(d, details(d));
            if (CitadelOps.DUTY_MINING.equals(d)
                    || (CitadelOps.DUTY_REPAIRS.equals(d) && PlanetMining.planetHere(fleet) != null)) {
                final String duty = d;
                opts.addOptionTooltipAppender(d, (tooltip, hadOtherText) -> MiningPlan.forDuty(
                        Global.getSector().getPlayerFleet(), duty).addTo(tooltip, hadOtherText ? 10f : 0f));
            }
        }
        if (!damagedCitadels(fleet).isEmpty()) {
            opts.addOption("Repair first - " + priorityLabel(fleet), PRIORITY);
            opts.setTooltip(PRIORITY, "Choose which Wormhole Tech system the crews repair first. Otherwise they "
                    + "follow the standard order: Damage Control, the fighter bays, Magazine Resupply, then the "
                    + "dock-only systems. A dock-only system can only be worked at a dock; until then the crews "
                    + "carry on with the rest.");
        }
        opts.addOption("Leave it as it is", CLOSE);
        opts.setShortcut(CLOSE, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    /** Citadels in the fleet with repairs still to do. */
    private static java.util.List<com.fs.starfarer.api.fleet.FleetMemberAPI> damagedCitadels(CampaignFleetAPI fleet) {
        java.util.List<com.fs.starfarer.api.fleet.FleetMemberAPI> out = new java.util.ArrayList<>();
        if (fleet == null) return out;
        for (com.fs.starfarer.api.fleet.FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            Restoration r = CitadelOps.isCitadel(m) ? Restoration.forMember(m.getId()) : null;
            if (r != null && r.offlineCount() > 0) out.add(m);
        }
        return out;
    }

    private static String priorityLabel(CampaignFleetAPI fleet) {
        java.util.List<com.fs.starfarer.api.fleet.FleetMemberAPI> ships = damagedCitadels(fleet);
        StringBuilder sb = new StringBuilder();
        for (com.fs.starfarer.api.fleet.FleetMemberAPI m : ships) {
            String first = Restoration.forMember(m.getId()).priorityName();
            if (sb.length() > 0) sb.append("; ");
            if (ships.size() > 1) sb.append(m.getShipName()).append(": ");
            sb.append(first == null ? "standard order" : first);
        }
        return sb.toString();
    }

    private void showPriority() {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        TextPanelAPI text = dialog.getTextPanel();
        OptionPanelAPI opts = dialog.getOptionPanel();
        opts.clearOptions();
        text.addPara("Which system should the crews repair first? They stay on it until it is fully repaired, "
                + "then go back to the standard order. A dock-only system waits for a dock; the crews work the "
                + "rest meanwhile.");
        java.util.List<com.fs.starfarer.api.fleet.FleetMemberAPI> ships = damagedCitadels(fleet);
        for (com.fs.starfarer.api.fleet.FleetMemberAPI m : ships) {
            Restoration r = Restoration.forMember(m.getId());
            String prefix = ships.size() > 1 ? m.getShipName() + ": " : "";
            String standard = PRIORITY_SET + m.getId() + "|";
            opts.addOption(prefix + "Standard order" + (r.priorityName() == null ? " (current)" : ""), standard);
            for (String[] c : r.priorityChoices()) {
                boolean current = c[0].equals(r.priority) && r.priorityName() != null;
                opts.addOption(prefix + c[1] + (current ? " (current)" : ""), PRIORITY_SET + m.getId() + "|" + c[0]);
            }
        }
        opts.addOption("Back", BACK);
        opts.setShortcut(CLOSE, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    /** One line on whether the duty can be worked here. */
    private static String summary(String d, CampaignFleetAPI fleet) {
        if (CitadelOps.DUTY_REPAIRS.equals(d)) {
            String base = Restoration.anyOfflineInFleet(fleet) ? "damaged Wormhole Tech, anywhere" : "nothing to repair";
            PlanetAPI planet = PlanetMining.planetHere(fleet);
            if (planet != null) {
                base += String.format("; also works %s here (%.1f supplies a day, %s; accident risk %d%% a day)",
                        planet.getName(), MiningPlan.planet(fleet).yield,
                        PlanetMining.describe(PlanetMining.materials(planet)),
                        Math.round(PlanetMining.accidentChance(PlanetMining.hazard(planet)) * 100f));
            }
            return base;
        }
        if (CitadelOps.DUTY_MINING.equals(d)) {
            String rocks = CitadelOps.asteroidsHere(fleet);
            PlanetAPI planet = rocks == null ? PlanetMining.miningPlanetHere(fleet) : null;
            if (rocks == null && planet == null) return "needs asteroids or a terran or rocky planet";
            String where = planet == null ? rocks : planet.getName();
            com.fs.starfarer.api.campaign.SectorEntityToken rock = planet == null ? AsteroidMining.biggestInReach(fleet) : null;
            if (rock != null) {
                return String.format("possible here (big asteroid in reach%s: %.1f supplies and %s a day)",
                        AsteroidMining.sourceNote(rock), CitadelOps.miningYieldPerDay(fleet),
                        PlanetMining.describe(PlanetMining.scaled(AsteroidMining.rockYield(rock), CitadelOps.crewFactor(fleet))));
            }
            String risk = planet == null ? "" : String.format("; accident risk %d%% a day",
                    Math.round(PlanetMining.accidentChance(PlanetMining.hazard(planet)) * 100f));
            return String.format("possible here (%s, %.1f supplies and %s a day%s)", where,
                    CitadelOps.miningYieldPerDay(fleet), PlanetMining.describe(PlanetMining.miningYield(planet)), risk);
        }
        if (CitadelOps.DUTY_SKIMMING.equals(d)) {
            CitadelOps.SkimSource s = CitadelOps.skimSourceHere(fleet);
            if (s != null) return "possible here (" + s.name + ", " + Math.round(s.rate * CitadelOps.crewFactor(fleet))
                    + " fuel a day)";
            return "needs a gas or ice giant, or a star";
        }
        if (CitadelOps.DUTY_DRILLS.equals(d)) {
            return "+" + Math.round(CitadelOps.DRILL_CR_PER_DAY * 100f) + "% CR a day for "
                    + (int) CitadelOps.DRILL_SUPPLIES_PER_DAY + " supplies";
        }
        if (CitadelOps.DUTY_FABRICATION.equals(d)) {
            CitadelOps ops = CitadelOps.get();
            return "spare airframes " + ops.airframes + " / " + CitadelOps.AIRFRAMES_MAX;
        }
        if (CitadelOps.DUTY_REFINE_SUPPLIES.equals(d)) return Refinery.summary(fleet.getCargo(), false);
        if (CitadelOps.DUTY_REFINE_MACHINERY.equals(d)) return Refinery.summary(fleet.getCargo(), true);
        if (CitadelOps.DUTY_BEACON.equals(d)) {
            CitadelOps ops = CitadelOps.get();
            return "next Wake Beacon " + Math.round(100f * ops.beaconProgress
                    / com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_DAYS) + "% built, "
                    + (int) fleet.getCargo().getCommodityQuantity(com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_ITEM)
                    + " in the hold";
        }
        if (CitadelOps.DUTY_SURVEY.equals(d)) {
            PlanetAPI p = CitadelOps.surveyTargetHere(fleet);
            if (p == null) return "no unsurveyed planet close by";
            float days = CitadelOps.get().surveyPrepDays.getOrDefault(p.getId(), 0f);
            String stage = CitadelOps.surveyStage(days);
            return "possible here (" + p.getName() + ", " + Math.round(100f * days / CitadelOps.SURVEY_DAYS_TO_MIN)
                    + "% prepared" + ("done".equals(stage) ? "" : ", now cutting " + stage) + ")";
        }
        return "";
    }

    private static String details(String d) {
        if (CitadelOps.DUTY_REPAIRS.equals(d)) {
            return "Repairs to damaged Wormhole Tech systems, using supplies and heavy machinery. Restoration at a dock "
                    + "continues whatever the duty. Holding position beside a planet nobody has settled or claimed, "
                    + "the crews also work the planet: enough supplies to cover the fleet's upkeep (not repairs, "
                    + "nothing extra; it needs the same " + (int) CitadelOps.MINING_MACHINERY_REQUIRED + " heavy "
                    + "machinery as Mining), plus raw materials from its resources: ore, rare ore, volatiles, "
                    + "organics or food. Planetside work has accidents that kill crew: from "
                    + Math.round(PlanetMining.ACCIDENT_BASE_CHANCE * 100f) + "% a day on a gentle world, more often "
                    + "and deadlier the more hazardous the planet. In the field Restoration uses "
                    + (int) RestorationScript.SUPPLIES_PER_WORK_DAY + " supplies a day.";
        }
        if (CitadelOps.DUTY_MINING.equals(d)) {
            return "Hold position inside an asteroid belt, field or ring, or beside a terran or rocky planet nobody "
                    + "has settled or claimed. In a belt or field the crews first go for the biggest asteroid within "
                    + "reach: it yields " + (int) AsteroidMining.YIELD_MULT + " times the ore and rare ore, plus "
                    + "volatiles, organics or rare ore depending on the nearest planet or moon and the star, and a bigger "
                    + "rock gives more a day (from half to double). A rock takes "
                    + (int) AsteroidMining.MIN_DAYS + "-" + (int) AsteroidMining.MAX_DAYS + " days, then it's gone and the "
                    + "crews move to the next one; with none in reach they mine the belt as usual. Now and then "
                    + "something turns up on a rock: debris, lost cargo, a weapon. The crews mine enough supplies to "
                    + "cover the fleet's daily upkeep plus " + Math.round(CitadelOps.MINING_SURPLUS * 100f)
                    + "%, and cut ore: " + (int) CitadelOps.MINING_BELT_ORE_PER_DAY + " ore and "
                    + (int) CitadelOps.MINING_BELT_RARE_ORE_PER_DAY + " rare ore a day from asteroids, or "
                    + (int) CitadelOps.MINING_PLANET_ORE_PER_DAY + " ore a day from a planet plus whatever it holds: "
                    + "more ore, rare ore, volatiles, organics or food, more on richer worlds. Refining turns ore into "
                    + "supplies and heavy machinery. Planetside work has accidents that kill crew, "
                    + "more often on hazardous worlds. Supplies spent on repairs and combat readiness are not covered. Wears out " + CitadelOps.MINING_MACHINERY_WEAR_PER_DAY
                    + " heavy machinery a day; needs at least " + (int) CitadelOps.MINING_MACHINERY_REQUIRED
                    + " heavy machinery as tools.";
        }
        if (CitadelOps.DUTY_SKIMMING.equals(d)) {
            return "Hold position within " + (int) CitadelOps.SKIM_GAS_GIANT_RANGE + " of a gas giant's surface ("
                    + (int) CitadelOps.SKIM_GAS_GIANT_PER_DAY + " fuel a day) or an ice giant's ("
                    + (int) CitadelOps.SKIM_ICE_GIANT_PER_DAY + "), or just outside a star's corona. Stars give fuel by "
                    + "type: brown dwarf 8, red dwarf 10, orange 14, yellow 16, white and red giant 20, blue giant 24, blue "
                    + "supergiant 28, neutron star 32; a black hole gives none. The richest source in reach is used, at "
                    + "crew output. Beside a star you can skim while the jump drive charges. The full table is in "
                    + "Intel > Fleet log > Citadel: Fuel Skimming.";
        }
        if (CitadelOps.DUTY_DRILLS.equals(d)) {
            return "Anywhere. Raises the Citadel's combat readiness " + Math.round(CitadelOps.DRILL_CR_PER_DAY * 100f)
                    + "% a day on top of normal recovery, for " + (int) CitadelOps.DRILL_SUPPLIES_PER_DAY
                    + " supplies a day. Higher readiness means a longer jump range.";
        }
        if (CitadelOps.DUTY_FABRICATION.equals(d)) {
            return "Anywhere. Builds a spare airframe pack every " + (int) CitadelOps.FAB_DAYS_PER_PACK + " days ("
                    + (int) CitadelOps.FAB_SUPPLIES_PER_PACK + " supplies and " + (int) CitadelOps.FAB_MACHINERY_PER_PACK
                    + " heavy machinery each), up to " + CitadelOps.AIRFRAMES_MAX + ". Each battle uses "
                    + CitadelOps.AIRFRAMES_PER_BATTLE + ": the bays refit fighters "
                    + Math.round((1f - CitadelOps.AIRFRAME_REFIT_TIME_MULT) * 100f)
                    + "% faster and the replacement rate drains half as fast.";
        }
        if (CitadelOps.DUTY_REFINE_SUPPLIES.equals(d)) return Refinery.details(false);
        if (CitadelOps.DUTY_REFINE_MACHINERY.equals(d)) return Refinery.details(true);
        if (CitadelOps.DUTY_BEACON.equals(d)) {
            return "Anywhere. Builds a Wake Beacon over " + (int) com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_DAYS
                    + " days of work, from " + (int) com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_MACHINERY
                    + " heavy machinery, " + (int) com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_RARE_METALS
                    + " rare metals and " + (int) com.tdso.supercapitals.campaign.wake.WakeConfig.BEACON_SUPPLIES
                    + " supplies, paid day by day. Install it at a stable location (or by the star, if the system has "
                    + "none free): the system can't be infected by the Pale Wake again, carriers that arrive are "
                    + "cleaned, and its eight lights point toward infected systems within "
                    + (int) com.tdso.supercapitals.campaign.wake.WakeConfig.LIGHT_RANGE_LY + " light-years.";
        }
        if (CitadelOps.DUTY_SURVEY.equals(d)) {
            return "Hold position beside a planet that still needs a full survey. The crews cut what the survey "
                    + "needs by up to " + Math.round(CitadelOps.SURVEY_PREP_CUT * 100f) + "% in three stages: supplies ("
                    + (int) CitadelOps.SURVEY_SUPPLIES_DAYS + " days), then heavy machinery ("
                    + (int) CitadelOps.SURVEY_MACHINERY_DAYS + " days), then crew (" + (int) CitadelOps.SURVEY_CREW_DAYS
                    + " days). Those are days "
                    + "at full fleet readiness: a fleet below its maximum combat readiness works slower, down to "
                    + Math.round(1f / CitadelOps.SURVEY_MIN_SPEED) + " times as long. Progress is kept per planet. The fleet pays its "
                    + "upkeep as usual while it waits.";
        }
        return "";
    }

    public void optionSelected(String optionText, Object optionData) {
        if (CLOSE.equals(optionData) || !(optionData instanceof String)) {
            dialog.dismiss();
            return;
        }
        if (BACK.equals(optionData)) {
            show();
            return;
        }
        if (PRIORITY.equals(optionData)) {
            showPriority();
            return;
        }
        if (((String) optionData).startsWith(PRIORITY_SET)) {
            String rest = ((String) optionData).substring(PRIORITY_SET.length());
            int bar = rest.indexOf('|');
            Restoration r = Restoration.forMember(rest.substring(0, bar));
            String choice = rest.substring(bar + 1);
            if (r != null) {
                r.priority = choice.isEmpty() ? null : choice;
                String name = r.priorityName();
                Global.getLogger(CrewDutyDialog.class).info("tdso: repair priority on " + r.shipName + " set to "
                        + (r.priority == null ? "standard" : r.priority));
                dialog.getTextPanel().addPara("The " + r.shipName + "'s crews will repair %s.", Misc.getHighlightColor(),
                        name == null ? "in the standard order" : name + " first");
            }
            dialog.getOptionPanel().clearOptions();
            dialog.getOptionPanel().addOption("Close", CLOSE);
            dialog.getOptionPanel().setShortcut(CLOSE, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
            return;
        }
        CitadelOps ops = CitadelOps.get();
        String d = (String) optionData;
        ops.duty = d;
        ops.dutyStatus = "";
        Global.getLogger(CrewDutyDialog.class).info("tdso: crew duty set to " + d);
        dialog.getTextPanel().addPara("Crew duty set to %s.", Misc.getHighlightColor(), CitadelOps.dutyName(d));
        if (!CitadelOps.DUTY_REPAIRS.equals(d) && Restoration.anyOfflineInFleet(Global.getSector().getPlayerFleet())) {
            dialog.getTextPanel().addPara("Restoration pauses while the crews are on this duty (except at a dock).",
                    Misc.getNegativeHighlightColor());
        }
        dialog.getOptionPanel().clearOptions();
        dialog.getOptionPanel().addOption("Close", CLOSE);
        dialog.getOptionPanel().setShortcut(CLOSE, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    public void optionMousedOver(String optionText, Object optionData) {
    }

    public void advance(float amount) {
    }

    public void backFromEngagement(EngagementResultAPI battleResult) {
    }

    public Object getContext() {
        return null;
    }

    public Map<String, MemoryAPI> getMemoryMap() {
        return null;
    }
}
