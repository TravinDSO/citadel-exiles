package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.List;
import java.util.Map;

/** Picks a destination system for a red-line jump or a scout. */
public class SystemPickerDialog implements InteractionDialogPlugin {

    public enum Mode { JUMP, SCOUT }

    private static final String CANCEL = "tdso_cancel";
    private static final String CLOSE = "tdso_close";
    private static final int MAX_OPTIONS = 18;

    private final Mode mode;
    private InteractionDialogAPI dialog;
    private StarSystemAPI pendingJump;

    public SystemPickerDialog(Mode mode) {
        this.mode = mode;
    }

    public void init(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        dialog.setPromptText("");
        showList();
    }

    private CampaignFleetAPI fleet() {
        return Global.getSector().getPlayerFleet();
    }

    private void showList() {
        CampaignFleetAPI fleet = fleet();
        CitadelOps ops = CitadelOps.get();
        TextPanelAPI text = dialog.getTextPanel();
        OptionPanelAPI opts = dialog.getOptionPanel();
        opts.clearOptions();
        Color h = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();

        float range;
        if (mode == Mode.JUMP) {
            range = ops.currentRangeLY(fleet);
            if (ops.isCharged()) {
                text.addPara("The jump drive is charged. Navigation can plot a jump out to %s.", h,
                        String.format("%.1f light-years", range));
            } else {
                text.addPara("The drive is at %s charge. An emergency jump can reach %s, but there is a %s chance "
                        + "it collapses and drops the fleet into hyperspace part way.", h,
                        Math.round(ops.chargeFraction() * 100f) + "%", String.format("%.1f light-years", range),
                        Math.round(ops.emergencyFailChance() * 100f) + "%");
                text.highlightInLastPara(bad, Math.round(ops.emergencyFailChance() * 100f) + "%");
            }
            text.addPara("Fuel on board: %s.", h, "" + (int) fleet.getCargo().getFuel());
        } else {
            range = CitadelOps.SCOUT_RANGE_LY;
            text.addPara("Flight control has a scout wing ready. It can reach systems within %s, survey the "
                    + "target and come back.", h, (int) range + " light-years");
        }

        List<StarSystemAPI> systems = CitadelOps.systemsInRange(fleet, range);
        StarSystemAPI here = fleet.getStarSystem();
        if (mode == Mode.SCOUT && here != null) {
            String label = "This system: " + here.getBaseName();
            if (ScoutReportIntel.forSystem(here) != null) label += " - scouted";
            opts.addOption(label, here.getId());
            opts.setTooltip(here.getId(), "Sweep the system the fleet is in. The wing flies a loop and reports "
                    + "as it goes: salvage, derelicts, caches, structures and planets worth working are marked on the "
                    + "map; hidden ones are uncovered with luck, so it can take several passes. Hostile fleets and "
                    + "stations are uncovered but kept clear of, and if anything chases the wing it runs straight "
                    + "home. Also a preliminary survey of every planet.");
        } else if (systems.isEmpty()) {
            text.addPara("No star systems in range.", bad);
        }
        int n = 0;
        for (StarSystemAPI s : systems) {
            if (n++ >= MAX_OPTIONS) break;
            float ly = CitadelOps.distanceLY(fleet, s);
            StringBuilder label = new StringBuilder(s.getBaseName()).append(String.format(" (%.1f LY", ly));
            if (mode == Mode.JUMP) {
                label.append(", ").append((int) CitadelOps.jumpFuelCost(fleet, s)).append(" fuel");
            }
            label.append(")");
            if (!s.isEnteredByPlayer()) label.append(" - unexplored");
            if (!Misc.getMarketsInLocation(s).isEmpty() && hasRealMarket(s)) label.append(" - inhabited");
            if (ScoutReportIntel.forSystem(s) != null) label.append(" - scouted");
            opts.addOption(label.toString(), s.getId());
            if (mode == Mode.JUMP && CitadelOps.jumpFuelCost(fleet, s) > fleet.getCargo().getFuel()) {
                opts.setEnabled(s.getId(), false);
                opts.setTooltip(s.getId(), "Not enough fuel.");
            }
        }
        if (systems.size() > MAX_OPTIONS) {
            text.addPara("(Showing the nearest " + MAX_OPTIONS + " of " + systems.size() + " systems in range.)",
                    Misc.getGrayColor());
        }
        opts.addOption("Cancel", CANCEL);
        opts.setShortcut(CANCEL, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    private static boolean hasRealMarket(StarSystemAPI s) {
        for (com.fs.starfarer.api.campaign.econ.MarketAPI m : Misc.getMarketsInLocation(s)) {
            if (!m.isPlanetConditionMarketOnly()) return true;
        }
        return false;
    }

    public void optionSelected(String optionText, Object optionData) {
        if (CANCEL.equals(optionData) || CLOSE.equals(optionData)) {
            dialog.dismiss();
            return;
        }
        if ("tdso_confirm_jump".equals(optionData) && pendingJump != null) {
            StarSystemAPI target = pendingJump;
            dialog.dismiss();
            RedLineJump.execute(fleet(), target);
            return;
        }
        if (!(optionData instanceof String)) return;
        StarSystemAPI target = Global.getSector().getStarSystem((String) optionData);
        if (target == null) {
            for (StarSystemAPI s : Global.getSector().getStarSystems()) {
                if (s.getId().equals(optionData)) target = s;
            }
        }
        if (target == null) return;

        if (mode == Mode.SCOUT) {
            String result = ScoutMission.launch(fleet(), target);
            dialog.getTextPanel().addPara(result);
            dialog.getOptionPanel().clearOptions();
            dialog.getOptionPanel().addOption("Close", CLOSE);
            return;
        }

        CitadelOps ops = CitadelOps.get();
        if (ops.isCharged()) {
            StarSystemAPI t = target;
            dialog.dismiss();
            RedLineJump.execute(fleet(), t);
            return;
        }
        pendingJump = target;
        dialog.getTextPanel().addPara("Emergency jump to %s: %s chance the jump collapses part way. "
                + "The Citadel takes %s CR either way.", Misc.getNegativeHighlightColor(), target.getBaseName(),
                Math.round(ops.emergencyFailChance() * 100f) + "%",
                Math.round(CitadelOps.EMERGENCY_CR_COST * 100f) + "%");
        OptionPanelAPI opts = dialog.getOptionPanel();
        opts.clearOptions();
        opts.addOption("Jump anyway", "tdso_confirm_jump");
        opts.addOption("Cancel", CANCEL);
        opts.setShortcut(CANCEL, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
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
