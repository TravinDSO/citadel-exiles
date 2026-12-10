package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.arrival.CriticalAlarm;
import org.lwjgl.input.Keyboard;

import java.awt.Color;
import java.util.Map;

/**
 * The XO's briefing at the wormhole start, as a full interaction dialog in two pages. (It used to be
 * a message popup, whose fixed-size box cut the text off.) The full reference stays on the Intel screen.
 */
public class BriefingDialog implements InteractionDialogPlugin {

    private static final String NEXT = "tdso_briefing_next";
    private static final String CLOSE = "tdso_briefing_close";
    private InteractionDialogAPI dialog;

    /** Open the briefing over the campaign map. Adds the Intel entry too. */
    public static void show() {
        try {
            BriefingIntel.add();
            CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
            Global.getSector().getCampaignUI().showInteractionDialog(new BriefingDialog(), fleet);
        } catch (Throwable t) {
            Global.getLogger(BriefingDialog.class).warn("tdso: could not show the briefing", t);
        }
    }

    public void init(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        dialog.setPromptText("");
        try {
            FleetMemberAPI c = CitadelOps.findCitadel(Global.getSector().getPlayerFleet());
            if (c != null) dialog.getVisualPanel().showFleetMemberInfo(c);
        } catch (Throwable ignored) {
        }
        pageOne();
    }

    private void pageOne() {
        TextPanelAPI text = dialog.getTextPanel();
        Color h = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        text.addPara("XO's briefing", Misc.getBasePlayerColor());
        text.addPara("The rift has closed behind us. What came through with us is drifting off our bow: the wrecks "
                + "of our escorts and a field of debris. Salvage it if you can. Nobody else is coming.");
        text.addPara("We're alone, Commander, and she is barely holding together. Hull at %s, armor at %s, "
                + "combat readiness at %s. Fires on half the decks; the alarms won't stop until the hull is back "
                + "above %s. Most of the bays are wrecked, and the Siege Drive, the nuclear tubes and the extended "
                + "racks are dead.", bad,
                pct(WormholeStart.HULL_FRACTION), pct(WormholeStart.ARMOR_FRACTION), pct(WormholeStart.START_CR),
                pct(CriticalAlarm.CLEAR_AT_HULL));
        text.addPara("Avoid every fight you can until she is patched up. Crews are already at work with supplies "
                + "and heavy machinery. The complex systems need a dock with a spaceport that will have us. Watch supplies: we are a "
                + "long way from anywhere.", h, "Avoid every fight you can");
        text.addPara("We made it out, Commander. Barely. Back home the fleets were sure this ship was the source of "
                + "the Pale Wake, and they came for us in force when we were one beacon short of stopping it. The "
                + "emergency jump bought us time, and the drive tore itself apart doing it.", bad,
                "one beacon short of stopping it");
        text.addPara("This is not our galaxy. Nobody here has heard of the Wake, or of us. It is clean. We repair, "
                + "we finish the first beacon, and we find a way home.", h, "This is not our galaxy");
        OptionPanelAPI opts = dialog.getOptionPanel();
        opts.clearOptions();
        opts.addOption("Go on", NEXT);
        opts.addOption("Close the briefing", CLOSE);
        opts.setShortcut(CLOSE, Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    private void pageTwo() {
        TextPanelAPI text = dialog.getTextPanel();
        Color h = Misc.getHighlightColor();
        text.addPara("The jump drive works. Hold still just outside a star's corona for a week to charge it, then "
                + "jump to any system inside the red line. Send the scout wing ahead first.", h,
                "Hold still just outside a star's corona");
        text.addPara("While we wait, Crew Duty sets what the crews work on: Restoration, mining, fuel skimming, "
                + "drills, spare airframes or survey prep. Restoration away from a dock only happens on Restoration "
                + "duty. Picket Screen puts fighters out around us for longer sensor range while we hold position.",
                h, "Crew Duty", "Picket Screen");
        text.addPara("Everything is on the ability bar. The full briefing, the Restoration queue and the jump range "
                + "map are on the Intel screen under Fleet log.", h, "ability bar", "Intel screen");
        OptionPanelAPI opts = dialog.getOptionPanel();
        opts.clearOptions();
        opts.addOption("Understood", CLOSE);
        opts.setShortcut(CLOSE, Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    private static String pct(float f) {
        return Math.round(f * 100f) + "%";
    }

    public void optionSelected(String optionText, Object optionData) {
        if (NEXT.equals(optionData)) {
            dialog.getTextPanel().clear();
            pageTwo();
            return;
        }
        dialog.dismiss();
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
