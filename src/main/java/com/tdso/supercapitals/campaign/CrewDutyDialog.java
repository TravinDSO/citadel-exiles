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
        opts.addOption("Leave it as it is", CLOSE);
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
            String risk = planet == null ? "" : String.format("; accident risk %d%% a day",
                    Math.round(PlanetMining.accidentChance(PlanetMining.hazard(planet)) * 100f));
            return String.format("possible here (%s, %.1f supplies and %s a day%s)", where,
                    CitadelOps.miningYieldPerDay(fleet), PlanetMining.describe(PlanetMining.miningYield(planet)), risk);
        }
        if (CitadelOps.DUTY_SKIMMING.equals(d)) {
            PlanetAPI g = CitadelOps.gasGiantHere(fleet);
            if (g != null) return "possible here (" + g.getName() + ", " + (int) CitadelOps.SKIM_GAS_GIANT_PER_DAY + " fuel a day)";
            if (CitadelOps.inStarBand(fleet)) return "possible here (the star, " + (int) CitadelOps.SKIM_STAR_PER_DAY + " fuel a day)";
            return "needs a gas giant or a star";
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
                    + "has settled or claimed. The crews mine enough supplies to "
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
            return "Hold position near a gas giant (" + (int) CitadelOps.SKIM_GAS_GIANT_PER_DAY + " fuel a day) or "
                    + "just outside a star's corona (" + (int) CitadelOps.SKIM_STAR_PER_DAY + " fuel a day). Beside a "
                    + "star you can skim while the jump drive charges.";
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
        if (CitadelOps.DUTY_SURVEY.equals(d)) {
            return "Hold position beside a planet that still needs a full survey. The crews cut what the survey "
                    + "needs by up to " + Math.round(CitadelOps.SURVEY_PREP_CUT * 100f) + "% in three stages: heavy "
                    + "machinery (" + (int) CitadelOps.SURVEY_MACHINERY_DAYS + " days), then supplies ("
                    + (int) CitadelOps.SURVEY_SUPPLIES_DAYS + " days), then crew (" + (int) CitadelOps.SURVEY_CREW_DAYS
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
