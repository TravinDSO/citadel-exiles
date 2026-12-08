package com.tdso.supercapitals.campaign.ui;

import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.listeners.CampaignInputListener;
import com.fs.starfarer.api.campaign.listeners.CampaignUIRenderingListener;
import com.fs.starfarer.api.characters.AbilityPlugin;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.ui.Fonts;
import com.fs.starfarer.api.ui.LabelAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.AsteroidMining;
import com.tdso.supercapitals.campaign.CitadelOps;
import com.tdso.supercapitals.campaign.HyperJump;
import com.tdso.supercapitals.campaign.PlanetMining;
import com.tdso.supercapitals.campaign.Restoration;
import com.tdso.supercapitals.campaign.RestorationScript;
import org.json.JSONObject;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Citadel status panel on the campaign screen: jump drive charge and range, what can be done where
 * the fleet is (indicator lights), the crews' duty, repairs, the scout, and buttons for the Citadel's
 * abilities, which replace her buttons on the ability bar.
 *
 * Lights: green = working now, amber = possible here (hold still or pick that duty), dark = not here.
 *
 * Drag the title bar to move the panel; click it to fold the panel to its title. The position and fold
 * are saved with the game. Registered as a transient listener on every game load.
 */
public class CitadelPanel implements CampaignUIRenderingListener, CampaignInputListener {

    private static final String KEY_X = "tdso_panel_x";
    private static final String KEY_Y = "tdso_panel_y";
    private static final String KEY_FOLDED = "tdso_panel_folded";
    private static final String KEY_LOG_OPEN = "tdso_panel_log_open";

    static final float W = 300f;
    static final float PAD = 8f;
    static final float HEADER = 22f;
    static final float BUTTON_H = 22f;

    // ---- settings ---------------------------------------------------------------------------------

    private static JSONObject settings() {
        try {
            return Global.getSettings().getJSONObject("tdso_citadelPanel");
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean enabled() {
        JSONObject j = settings();
        return j == null || j.optBoolean("enabled", true);
    }

    /** The panel replaces the Citadel's buttons on the ability bar. */
    public static boolean hidesAbilityButtons() {
        JSONObject j = settings();
        return enabled() && (j == null || j.optBoolean("hideAbilityButtons", true));
    }

    public static void register() {
        if (!enabled()) return;
        Global.getSector().getListenerManager().addListener(new CitadelPanel(), true);
    }

    // ---- state, refreshed a few times a second ----------------------------------------------------

    /** Light states. */
    static final int OFF = 0, HERE = 1, ON = 2;

    private static final class Light {
        final String name;
        int state;
        String label;
        /** What is possible now, in this state: shown when the light is hovered. */
        String hint = "";
        float x, y, w, h;

        Light(String name) {
            this.name = name;
            this.label = name;
        }
    }

    private static final class Button {
        final String abilityId;
        String label;
        boolean usable, active;
        String hint;
        float x, y, w, h;

        Button(String label, String abilityId) {
            this.label = label;
            this.abilityId = abilityId;
        }
    }

    private final Light charge = new Light("Charge"), skim = new Light("Skim"), mine = new Light("Mine"),
            survey = new Light("Survey"), planet = new Light("Planet"), dock = new Light("Dock");
    private final Light[] lights = {charge, skim, mine, survey, planet, dock};
    private final Button[] buttons = {
            new Button("JUMP", CitadelOps.ABILITY_JUMP),
            new Button("HYPER", CitadelOps.ABILITY_HYPER_JUMP),
            new Button("SCOUT", CitadelOps.ABILITY_SCOUT),
            new Button("TRADE", CitadelOps.ABILITY_TRADE),
            new Button("DUTY", CitadelOps.ABILITY_DUTY),
            new Button("PICKET", CitadelOps.ABILITY_PICKET),
            new Button("ENGAGE", CitadelOps.ABILITY_STRIKE)};

    private String shipName = "";
    private float chargeFrac;
    private boolean charged, emergency;
    private String chargeLine = "";
    private String rangeLine = "";
    private String dutyLine = "";
    private String dutyStatus = "";
    /** Whether the current duty can carry on right now (green), or is stopped (red); and the full status. */
    private boolean dutyOk;
    /** Utility systems online (set each refresh, read by the hints). */
    private boolean skimmerUp = true, rigUp = true, oreHere, surveyUp = true;
    /** Refining with ore dug on the spot (orange duty light), rather than from the holds (green). */
    private boolean dutyDigging;
    private String dutyHint = "";
    private float dutyX, dutyY, dutyW, dutyH;
    private String repairLine = "";
    private String repairNext = "";
    private boolean repairsPending;
    private String scoutLine = "";
    private String strikeLine = "";
    private String tradeLine = "";
    private boolean tradeBad;
    private boolean terminal;
    private long lastRefresh;

    private void refresh(CampaignFleetAPI fleet, FleetMemberAPI citadel) {
        long now = System.currentTimeMillis();
        if (now - lastRefresh < 250L) return;
        lastRefresh = now;
        CitadelOps ops = CitadelOps.get();
        shipName = citadel.getShipName();
        terminal = ops.terminal;
        boolean still = CitadelOps.holdingStill(fleet);
        String duty = ops.duty();

        // jump drive
        chargeFrac = ops.chargeFraction();
        charged = ops.isCharged();
        emergency = ops.canEmergencyJump();
        String blocker = CitadelOps.chargeBlocker(fleet);
        if (terminal) chargeLine = "Offline until her systems are back";
        else if (charged) chargeLine = "Charged and ready";
        else if (blocker == null) chargeLine = fleet.isInHyperspace() ? "Charging from the storm" : "Charging";
        else chargeLine = blocker;
        float drive = CitadelOps.driveStrength(citadel);
        rangeLine = String.format("Range %.1f ly", CitadelOps.fullRangeLY(fleet))
                + (drive < 1f ? (drive <= 0f ? "  -  drive offline" : "  -  drive at " + Math.round(drive * 100f) + "%") : "")
                + (emergency ? "  -  emergency jump possible" : "");

        // lights
        boolean inBand = CitadelOps.inStarBand(fleet) || CitadelOps.inDeepHyperspace(fleet);
        charge.state = terminal || charged ? (charged && !terminal ? ON : OFF)
                : blocker == null ? ON : inBand ? HERE : OFF;
        charge.label = charged ? "Charged" : "Charge";

        CitadelOps.SkimSource giant = CitadelOps.skimSourceHere(fleet);
        skimmerUp = CitadelOps.sysStrength(fleet, Restoration.FUEL_SKIMMER) > 0f;
        boolean canSkim = giant != null && skimmerUp;
        skim.state = !canSkim ? OFF : CitadelOps.DUTY_SKIMMING.equals(duty) && still ? ON : HERE;

        boolean refining = CitadelOps.DUTY_REFINE_SUPPLIES.equals(duty) || CitadelOps.DUTY_REFINE_MACHINERY.equals(duty);
        rigUp = CitadelOps.sysStrength(fleet, Restoration.MINING_RIG) > 0f;
        oreHere = CitadelOps.asteroidsHere(fleet) != null || PlanetMining.miningPlanetHere(fleet) != null;
        boolean canMine = oreHere && (rigUp || refining);
        mine.state = !canMine ? OFF : (ops.miningActive && CitadelOps.DUTY_MINING.equals(duty))
                || (refining && ops.refineDigging && still) ? ON : HERE;
        boolean rock = AsteroidMining.biggestInReach(fleet) != null;
        mine.label = rock ? "Mine: rock" : "Mine";

        PlanetAPI target = CitadelOps.surveyTargetHere(fleet);
        surveyUp = CitadelOps.sysStrength(fleet, Restoration.SURVEY_SUITE) > 0f;
        survey.state = target == null || !surveyUp ? OFF : CitadelOps.DUTY_SURVEY.equals(duty) && still ? ON : HERE;

        PlanetAPI work = PlanetMining.planetHere(fleet);
        planet.state = work == null ? OFF : ops.planetMiningActive ? ON : HERE;

        MarketAPI market = RestorationScript.findDock(fleet);
        List<Restoration> recs = Restoration.inFleet(fleet);
        int damaged = 0;
        for (Restoration r : recs) damaged += r.offlineCount();
        repairsPending = damaged > 0;
        dock.state = market == null ? OFF : repairsPending ? ON : HERE;
        lightHints(fleet, ops, blocker, inBand, giant, target, work, market, damaged, rock, still, duty);
        refreshSurvey(fleet, ops, target, duty);

        // duty
        dutyLine = "Duty: " + CitadelOps.dutyName(duty);
        dutyStatus = shortStatus(ops.dutyStatus);
        dutyOk = dutyWorking(fleet, ops, duty, target, damaged, market);
        // Refining at an ore site, holding still, with the tools: the crews dig their own ore (live, not
        // waiting for the day's status).
        boolean refiningDuty = CitadelOps.DUTY_REFINE_SUPPLIES.equals(duty) || CitadelOps.DUTY_REFINE_MACHINERY.equals(duty);
        dutyDigging = refiningDuty && canMine && still && !terminal
                && fleet.getCargo().getCommodityQuantity(com.fs.starfarer.api.impl.campaign.ids.Commodities.HEAVY_MACHINERY)
                >= CitadelOps.MINING_MACHINERY_REQUIRED;
        if (dutyDigging) dutyOk = true;
        String full = ops.dutyStatus == null ? "" : ops.dutyStatus;
        if (full.length() > 320) full = full.substring(0, 317) + "...";
        String lead = dutyDigging ? "Working, digging ore right here and refining it. "
                : dutyOk && refiningDuty ? "Working from the ore and metals in the holds. "
                : dutyOk ? "Working. " : "Stopped: the crews can't carry on with this duty right now. ";
        dutyHint = lead + full;

        // repairs
        if (!repairsPending) {
            repairLine = "Wormhole Tech: all systems online";
            repairNext = "";
        } else {
            repairLine = "Wormhole Tech: " + damaged + (damaged == 1 ? " system" : " systems") + " to repair";
            Restoration r = recs.isEmpty() ? null : recs.get(0);
            Restoration.Job job = r == null ? null : r.pickJob(market != null);
            if (job != null) {
                repairNext = "Next: " + job.name + ", " + Math.round(job.fraction() * 100f) + "%"
                        + (Restoration.matches(job, r.priority) ? " (first)" : "");
            } else {
                repairNext = "The rest needs a dock";
            }
        }

        // scout
        if (ops.isScoutOut() && ops.scoutRunning) scoutLine = "Scout wing: chased, running home";
        else if (ops.isScoutOut() && ops.scoutSweep && !ops.scoutReturning) scoutLine = "Scout wing: sweeping, "
                + (ops.sweepFound == null ? 0 : ops.sweepFound.size()) + " finds";
        else if (ops.isScoutOut() && ops.scoutReturning) scoutLine = "Scout wing: returning";
        else if (ops.isScoutOut()) scoutLine = "Scout wing: out surveying";
        else if (ops.scoutCooldown > 0f) scoutLine = "Scout wing: ready in " + (int) Math.ceil(ops.scoutCooldown) + " days";
        else scoutLine = "";
        strikeLine = com.tdso.supercapitals.campaign.ForwardEngagement.statusLine(ops);
        com.tdso.supercapitals.campaign.TradeRun run = com.tdso.supercapitals.campaign.TradeRun.get();
        if (run.thief != null) {
            tradeLine = "Freighter cargo stolen by " + run.thiefName + ": beat them to get it back";
        } else if (run.isOut()) {
            tradeLine = "Freighter: " + (run.phase == com.tdso.supercapitals.campaign.TradeRun.Phase.OUTBOUND
                    ? "carrying " + Misc.getDGSCredits(run.value) + " of cargo to " : run.phase
                    == com.tdso.supercapitals.campaign.TradeRun.Phase.SELLING ? "selling at " : "returning from ")
                    + run.marketName;
        } else if (run.cooldown > 0f) {
            tradeLine = "Freighter: ready in " + (int) Math.ceil(run.cooldown) + " days";
        } else {
            tradeLine = "";
        }
        tradeBad = run.thief != null;

        // buttons
        for (Button b : buttons) {
            AbilityPlugin a = fleet.getAbility(b.abilityId);
            b.usable = a != null && a.isUsable();
            b.active = a != null && a.isActive();
        }
        buttons[0].hint = buttons[0].usable ? (charged ? "Jump to a star system within the red line."
                : "Emergency jump: may fall short into hyperspace.") : "Red Line Jump: " + chargeLine.toLowerCase();
        String hb = HyperJump.blocker(fleet);
        buttons[1].hint = hb == null ? "Jump into hyperspace at the course set on the map." : "Hyperspace Jump: " + hb;
        boolean scoutOut = ops.isScoutOut();
        buttons[2].label = scoutOut ? "RECALL" : "SCOUT";
        buttons[2].hint = scoutOut ? (buttons[2].usable ? "Recall the scout wing: it stops and flies straight back "
                + "to the Citadel." : "Scout wing: already on its way back.")
                : buttons[2].usable ? "Send the scout wing to sweep this system "
                + "(it marks finds and uncovers hidden ones, may take several passes) or survey another." : "Scout wing: "
                + (ops.isScoutOut() ? "already out." : ops.scoutCooldown > 0f ? "rearming."
                : CitadelOps.sysStrength(fleet, Restoration.SCOUT_HANGAR) <= 0f
                ? "the scout hangar is offline, repair it under Restoration." : "unavailable.");
        String tb = com.tdso.supercapitals.campaign.TradeRun.get().blocker(fleet);
        buttons[3].hint = tb == null ? "Send the freighter to sell cargo at a friendly market, at base price. It can "
                + "be robbed on the way." : "Trade run: " + tb;
        buttons[4].hint = "Choose the crews' duty, and which repair comes first.";
        {
            com.fs.starfarer.api.campaign.CampaignFleetAPI ft = com.tdso.supercapitals.campaign.ForwardEngagement.target(fleet);
            String fb = com.tdso.supercapitals.campaign.ForwardEngagement.blocker(fleet);
            boolean out = com.tdso.supercapitals.campaign.ForwardEngagement.isOut(ops);
            buttons[6].label = out ? "RECALL" : "ENGAGE";
            buttons[6].hint = out ? (buttons[6].usable ? com.tdso.supercapitals.campaign.ForwardEngagement.statusLine(ops)
                    + ". Click to recall it." : "Strike wing: on its way back.")
                    : fb == null ? "Launch a " + com.tdso.supercapitals.campaign.ForwardEngagement.wingName(
                    com.tdso.supercapitals.campaign.ForwardEngagement.readyWing(fleet)) + " wing at " + ft.getName() + ": it pins them for "
                    + (int) com.tdso.supercapitals.campaign.ForwardEngagement.HOLD_DAYS + " days. You'd reach them in about "
                    + String.format("%.1f", com.tdso.supercapitals.campaign.ForwardEngagement.citadelEta(fleet, ft))
                    + " days. Engage in time or it is lost." : "Forward engagement: " + fb;
        }
        buttons[5].hint = buttons[5].active ? "Picket screen is up: longer sensor range. Click to recall."
                : CitadelOps.sysStrength(fleet, Restoration.PICKET_CONTROL) <= 0f
                ? "Picket screen: picket control is offline, repair it under Restoration."
                : "Fighters patrol around the fleet while it holds position: longer sensor range.";
    }

    // Survey prep bars: supplies, machinery, crew. Shown in the duty section while there is a survey target
    // and the crews are on Survey prep (or its prep has begun).
    private static final String[] SURVEY_NAMES = {"Supplies", "Machinery", "Crew"};
    private boolean showSurvey = false;
    private final float[] surveyStage = new float[3];   // 0..1 progress of each stage
    private final float[] surveyFill = new float[3];    // bar length: cost now / cost when prep began
    private final int[] surveyNow = new int[3];
    private String surveyFor = null;
    private long surveyAt = 0L;

    private void refreshSurvey(CampaignFleetAPI fleet, CitadelOps ops, PlanetAPI p, String duty) {
        float days = p == null ? 0f : ops.surveyPrepDays.getOrDefault(p.getId(), 0f);
        showSurvey = p != null && (CitadelOps.DUTY_SURVEY.equals(duty) || days > 0f);
        if (!showSurvey) return;
        float m = CitadelOps.SURVEY_MACHINERY_DAYS, s = CitadelOps.SURVEY_SUPPLIES_DAYS, c = CitadelOps.SURVEY_CREW_DAYS;
        surveyStage[0] = CitadelOps.stageFraction(days, 0f, s);
        surveyStage[1] = CitadelOps.stageFraction(days, s, m);
        surveyStage[2] = CitadelOps.stageFraction(days, s + m, c);
        long now = System.currentTimeMillis();
        if (!p.getId().equals(surveyFor) || now - surveyAt > 500L) {
            surveyFor = p.getId();
            surveyAt = now;
            int[] cost = com.tdso.supercapitals.campaign.CrewDuties.surveyCostNow(fleet, p);
            // cost order there: supplies, machinery, crew; bars in the same order
            int[] order = {0, 1, 2};
            for (int i = 0; i < 3; i++) surveyNow[i] = cost == null ? 0 : cost[order[i]];
        }
        // The bar follows the stage, landing exactly on the 50% mark when it's done. The game rounds survey
        // costs to tens (and floors them), so the real numbers beside the bars move in steps.
        for (int i = 0; i < 3; i++) surveyFill[i] = 1f - 0.5f * surveyStage[i];
    }

    private void lightHints(CampaignFleetAPI fleet, CitadelOps ops, String blocker, boolean inBand,
                            CitadelOps.SkimSource giant,
                            PlanetAPI target, PlanetAPI work, MarketAPI market, int damaged, boolean rock,
                            boolean still, String duty) {
        // Charge
        if (terminal) charge.hint = "Jump drive offline until her systems are back online.";
        else if (charged) charge.hint = "Drive charged: Red Line Jump to a star system, or Hyperspace Jump to the "
                + "course set on the map.";
        else if (charge.state == ON && fleet.isInHyperspace()) charge.hint = String.format("Charging from the storm: "
                + "%d%%, about %.1f days of storm to full. Storms can't push her off course.",
                Math.round(chargeFrac * 100f), (1f - chargeFrac) * CitadelOps.CHARGE_DAYS)
                + (emergency ? " An emergency jump is already possible." : "");
        else if (charge.state == ON) charge.hint = String.format("Charging here: %d%%, about %.1f days to full. "
                + "Keep holding still.", Math.round(chargeFrac * 100f), (1f - chargeFrac) * CitadelOps.CHARGE_DAYS)
                + (emergency ? " An emergency jump is already possible." : "");
        else if (charge.state == HERE && fleet.isInHyperspace()) charge.hint = "Deep hyperspace: the drive charges "
                + "whenever a storm is on her.";
        else if (charge.state == HERE) charge.hint = "In the star's charge band, but not charging: " + blocker;
        else if (fleet.isInHyperspace()) charge.hint = "In hyperspace the drive charges only inside a storm: head "
                + "into deep hyperspace.";
        else charge.hint = "The drive charges while she holds still just outside a star's corona.";

        // Skim
        String sources = "Fuel comes from gas giants (" + (int) CitadelOps.SKIM_GAS_GIANT_PER_DAY + " a day) and ice giants ("
                + (int) CitadelOps.SKIM_ICE_GIANT_PER_DAY + ") within " + (int) CitadelOps.SKIM_GAS_GIANT_RANGE
                + " of the surface, or just outside a star's corona (8-32 a day by star type, none from a black hole).";
        if (giant != null && !skimmerUp) {
            skim.hint = "Fuel could be skimmed from " + giant.name + ", but the fuel skimmer is offline: repair it "
                    + "under Restoration.";
        } else if (giant != null) {
            int rate = Math.round(giant.rate * CitadelOps.crewFactor(fleet)
                    * CitadelOps.sysStrength(fleet, Restoration.FUEL_SKIMMER));
            boolean full = fleet.getCargo().getFuel() >= fleet.getCargo().getMaxFuel();
            if (skim.state == ON) skim.hint = "Skimming fuel from " + giant.name + ": about " + rate + " fuel a day"
                    + (full ? ", but the tanks are full." : ".");
            else skim.hint = "Fuel can be skimmed from " + giant.name + " (about " + rate + " a day): "
                    + (CitadelOps.DUTY_SKIMMING.equals(duty) ? "hold still." : "set Crew Duty to Fuel skimming and hold still.");
        } else {
            skim.hint = (inBand ? "A black hole has no fuel to skim. " : "Nothing to skim here. ") + sources;
        }

        // Mine
        String rockNote = rock ? " A big asteroid is in reach: more ore than belt work, more again for a bigger rock, plus local extras." : "";
        boolean refiningDuty = CitadelOps.DUTY_REFINE_SUPPLIES.equals(duty) || CitadelOps.DUTY_REFINE_MACHINERY.equals(duty);
        if (mine.state == ON && refiningDuty) mine.hint = "Refining crews are digging ore here and refining it straight "
                + "into metals, then " + (CitadelOps.DUTY_REFINE_MACHINERY.equals(duty) ? "heavy machinery" : "supplies")
                + ". They leave the big asteroids to Mining.";
        else if (mine.state == ON) mine.hint = "Mining: supplies for the fleet's upkeep, plus ore." + rockNote;
        else if (mine.state == HERE && refiningDuty) mine.hint = "Ore here: hold still and the refining crews dig it "
                + "and refine it themselves.";
        else if (mine.state == HERE) mine.hint = "Mining is possible here: "
                + (CitadelOps.DUTY_MINING.equals(duty) ? "hold still" : "set Crew Duty to Mining and hold still")
                + " (needs " + (int) CitadelOps.MINING_MACHINERY_REQUIRED + " heavy machinery)." + rockNote;
        else if (oreHere && !rigUp) mine.hint = "Ore here, but the mining rig is offline: repair it under "
                + "Restoration. The refining duties can still dig ore here.";
        else mine.hint = "Mine inside an asteroid belt or field, or beside an unclaimed terran or rocky planet."
                + (rigUp ? "" : " The mining rig is offline: repair it under Restoration.");

        // Survey
        if (target != null && !surveyUp) survey.hint = target.getName() + " still needs a full survey, but the "
                + "survey suite is offline: repair it under Restoration.";
        else if (survey.state == ON) survey.hint = "Preparing the survey of " + target.getName()
                + ": each stage halves one of its costs.";
        else if (survey.state == HERE) survey.hint = target.getName() + " still needs a full survey: "
                + (CitadelOps.DUTY_SURVEY.equals(duty) ? "hold still to prepare it."
                : "Survey prep duty, holding still, cuts its costs.");
        else survey.hint = "Survey prep works beside a planet that still needs a full survey.";

        // Planet
        if (planet.state == ON) planet.hint = "Working " + work.getName()
                + " during Restoration: supplies for upkeep and its raw materials. Planetside accidents can kill crew.";
        else if (planet.state == HERE) planet.hint = work.getName() + " can be worked during Restoration: "
                + (CitadelOps.DUTY_REPAIRS.equals(duty) ? "hold still beside it." : "set Crew Duty to Restoration and hold still.");
        else planet.hint = "During Restoration, the crews can also work an unclaimed terran or rocky planet nearby.";

        // Dock
        if (dock.state == ON) dock.hint = "Docked at " + market.getName() + ": Wormhole Tech repairs run "
                + (int) RestorationScript.DOCK_RATE + "x faster on any duty, and the dock-only systems can be repaired ("
                + damaged + " to repair).";
        else if (dock.state == HERE) dock.hint = "Docked at " + market.getName()
                + ": dock repairs are available, but every Wormhole Tech system is online.";
        else dock.hint = "Orbit a market with a spaceport that will have us (" + (com.tdso.supercapitals.campaign.Signature.active()
                ? "a shadow port: a free port, or a pirate or independent station" : "not hostile") + "): repairs run "
                + (int) RestorationScript.DOCK_RATE + "x faster, and the dock-only systems can be repaired.";
    }

    /** Whether the crews can carry on with the current duty right now. */
    private boolean dutyWorking(CampaignFleetAPI fleet, CitadelOps ops, String duty, PlanetAPI target, int damaged,
                                MarketAPI market) {
        if (terminal) return false;
        if (CitadelOps.DUTY_REPAIRS.equals(duty)) {
            if (damaged <= 0) return planet.state == ON;   // nothing to repair; working a planet still counts
            if (market != null) return true;
            return !blockedText(Restoration.fleetStatus(fleet));
        }
        if (CitadelOps.DUTY_MINING.equals(duty)) return ops.miningActive && CitadelOps.holdingStill(fleet);
        if (CitadelOps.DUTY_SKIMMING.equals(duty)) {
            return skim.state == ON && fleet.getCargo().getFuel() < fleet.getCargo().getMaxFuel();
        }
        if (CitadelOps.DUTY_SURVEY.equals(duty)) {
            return survey.state == ON && target != null
                    && ops.surveyPrepDays.getOrDefault(target.getId(), 0f) < CitadelOps.SURVEY_DAYS_TO_MIN;
        }
        return !blockedText(ops.dutyStatus);
    }

    /** Status texts that mean the work has stopped. */
    static boolean blockedText(String s) {
        if (s == null || s.isEmpty()) return true;
        String t = s.toLowerCase();
        String[] stops = {"halted", "paused", "nothing to", "hold position", "no survey target", "are full",
                "is full", "at its maximum", "needs at least", "need at least", "stand by", "finished",
                "offline", "not enough", "out of", "need a dock", "needs a dock", "only continue at a dock",
                "fully prepared", "not in your fleet"};
        for (String w : stops) if (t.contains(w)) return true;
        return false;
    }

    /** The first sentence of a status, kept short. */
    static String shortStatus(String s) {
        if (s == null || s.isEmpty()) return "";
        int cut = -1;
        for (int i = 20; i < s.length() - 1; i++) {
            if (s.charAt(i) == '.' && s.charAt(i + 1) == ' ') {
                cut = i + 1;
                break;
            }
        }
        String out = cut > 0 ? s.substring(0, cut) : s;
        return out.length() > 110 ? out.substring(0, 107) + "..." : out;
    }

    // ---- visibility and position ------------------------------------------------------------------

    private static boolean visible() {
        if (Global.getCurrentState() != GameState.CAMPAIGN) return false;
        if (Global.getSector() == null || Global.getSector().getPlayerFleet() == null) return false;
        CampaignUIAPI ui = Global.getSector().getCampaignUI();
        if (ui == null || ui.isHideUI() || ui.isShowingDialog() || ui.isShowingMenu() || ui.getCurrentCoreTab() != null) {
            return false;
        }
        return CitadelOps.findCitadel(Global.getSector().getPlayerFleet()) != null;
    }

    private static Map<String, Object> data() {
        return Global.getSector().getPersistentData();
    }

    private float panelLeft() {
        Object o = data().get(KEY_X);
        float sw = Global.getSettings().getScreenWidth();
        float x = o instanceof Float ? (Float) o * sw : sw - W - 12f;
        return Math.max(0f, Math.min(sw - W, x));
    }

    /** The top edge of the panel, in UI coordinates (y up). */
    private float panelTop() {
        Object o = data().get(KEY_Y);
        float sh = Global.getSettings().getScreenHeight();
        float y = o instanceof Float ? (Float) o * sh : sh * 0.72f;
        return Math.max(HEADER, Math.min(sh, y));
    }

    private boolean folded() {
        return Boolean.TRUE.equals(data().get(KEY_FOLDED));
    }

    private float lastHeight = 200f;

    // ---- input ------------------------------------------------------------------------------------

    private boolean pressing, dragging, pressedHeader, pressedToggle;
    private Button pressedButton;
    private float pressX, pressY, grabDX, grabDY;

    private static float mouseX() {
        return Mouse.getX() / Global.getSettings().getScreenScaleMult();
    }

    private static float mouseY() {
        return Mouse.getY() / Global.getSettings().getScreenScaleMult();
    }

    private boolean inPanel(float mx, float my) {
        float left = panelLeft(), top = panelTop();
        float h = folded() ? HEADER : lastHeight;
        if (mx >= left && mx <= left + W && my <= top && my >= top - h) return true;
        return logHeight > 0f && mx >= left && mx <= left + W && my <= logTop && my >= logTop - logHeight;
    }

    private boolean inToggle(float mx, float my) {
        return toggleW > 0f && mx >= toggleX && mx <= toggleX + toggleW && my >= toggleY && my <= toggleY + TOGGLE_H;
    }

    private boolean logOpen() {
        return Boolean.TRUE.equals(data().get(KEY_LOG_OPEN));
    }

    private boolean inHeader(float mx, float my) {
        float left = panelLeft(), top = panelTop();
        return mx >= left && mx <= left + W && my <= top && my >= top - HEADER;
    }

    private Button buttonAt(float mx, float my) {
        if (folded()) return null;
        for (Button b : buttons) {
            if (mx >= b.x && mx <= b.x + b.w && my >= b.y && my <= b.y + b.h) return b;
        }
        return null;
    }

    private Light lightAt(float mx, float my) {
        if (folded()) return null;
        for (Light l : lights) {
            if (mx >= l.x && mx <= l.x + l.w && my >= l.y && my <= l.y + l.h) return l;
        }
        return null;
    }

    public int getListenerInputPriority() {
        return 50;
    }

    public void processCampaignInputPreCore(List<InputEventAPI> events) {
        if (!visible()) {
            pressing = dragging = false;
            return;
        }
        float mx = mouseX(), my = mouseY();
        for (InputEventAPI e : events) {
            if (e.isConsumed()) continue;
            if (e.isMouseMoveEvent()) {
                if (pressing && pressedHeader) {
                    if (!dragging && (Math.abs(mx - pressX) > 4f || Math.abs(my - pressY) > 4f)) dragging = true;
                    if (dragging) {
                        float sw = Global.getSettings().getScreenWidth(), sh = Global.getSettings().getScreenHeight();
                        data().put(KEY_X, (mx - grabDX) / sw);
                        data().put(KEY_Y, (my - grabDY) / sh);
                    }
                    e.consume();
                }
                continue;
            }
            if (e.isLMBDownEvent() && inPanel(mx, my)) {
                pressing = true;
                dragging = false;
                pressX = mx;
                pressY = my;
                pressedHeader = inHeader(mx, my);
                grabDX = mx - panelLeft();
                grabDY = my - panelTop();
                pressedButton = buttonAt(mx, my);
                pressedToggle = inToggle(mx, my);
                e.consume();
            } else if (e.isLMBUpEvent() && pressing) {
                if (pressedHeader && !dragging) {
                    data().put(KEY_FOLDED, !folded());
                } else if (pressedToggle && inToggle(mx, my)) {
                    data().put(KEY_LOG_OPEN, !logOpen());
                    Global.getSoundPlayer().playUISound("ui_button_pressed", 1f, 1f);
                } else if (pressedButton != null && pressedButton == buttonAt(mx, my)) {
                    click(pressedButton);
                }
                pressing = dragging = pressedHeader = pressedToggle = false;
                pressedButton = null;
                e.consume();
            } else if ((e.isRMBEvent() || e.isMouseScrollEvent() || e.isLMBEvent()) && inPanel(mx, my)) {
                e.consume();
            }
        }
    }

    public void processCampaignInputPreFleetControl(List<InputEventAPI> events) {
    }

    public void processCampaignInputPostCore(List<InputEventAPI> events) {
    }

    private void click(Button b) {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        AbilityPlugin a = fleet == null ? null : fleet.getAbility(b.abilityId);
        if (a == null) return;
        try {
            if (CitadelOps.ABILITY_PICKET.equals(b.abilityId) && a.isActive()) {
                a.deactivate();
            } else if (a.isUsable()) {
                a.activate();
            } else {
                Global.getSoundPlayer().playUISound("ui_button_disabled_pressed", 1f, 1f);
                return;
            }
            Global.getSoundPlayer().playUISound("ui_button_pressed", 1f, 1f);
        } catch (Throwable t) {
            Global.getLogger(CitadelPanel.class).warn("tdso: panel button " + b.abilityId + " failed", t);
        }
        lastRefresh = 0L;
    }

    // ---- rendering --------------------------------------------------------------------------------

    public void renderInUICoordsBelowUI(ViewportAPI viewport) {
    }

    public void renderInUICoordsAboveUIBelowTooltips(ViewportAPI viewport) {
        if (!visible()) return;
        try {
            CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
            FleetMemberAPI citadel = CitadelOps.findCitadel(fleet);
            refresh(fleet, citadel);
            draw(fleet);
            drawLog(panelLeft(), panelTop() - (folded() ? HEADER : lastHeight) - 4f);
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                Global.getLogger(CitadelPanel.class).warn("tdso: citadel panel failed to draw", t);
            }
        }
    }

    public void renderInUICoordsAboveUIAndTooltips(ViewportAPI viewport) {
    }

    private boolean warned;
    private final Map<String, LabelAPI> labels = new HashMap<>();
    /** Texts queued during the shape pass, drawn after it. */
    private final java.util.List<Object[]> texts = new java.util.ArrayList<>();

    private void text(String key, String s, String font, Color c, float x, float yTop, float width) {
        texts.add(new Object[]{key, s, font, c, x, yTop, width});
    }

    /** Height a text will take (lays it out now). */
    private float measure(String key, String s, String font, float width) {
        LabelAPI l = label(key, s, font);
        l.autoSizeToWidth(width);
        return l.getPosition().getHeight();
    }

    private LabelAPI label(String key, String s, String font) {
        LabelAPI l = labels.get(key);
        if (l == null) {
            l = Global.getSettings().createLabel(s, font);
            labels.put(key, l);
        } else if (!s.equals(l.getText())) {
            l.setText(s);
        }
        return l;
    }

    private void draw(CampaignFleetAPI fleet) {
        Color base = Misc.getBasePlayerColor();
        Color dark = Misc.getDarkPlayerColor();
        Color bright = Misc.getBrightPlayerColor();
        Color gray = Misc.getGrayColor();
        Color hl = Misc.getHighlightColor();
        Color good = Misc.getPositiveHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        String small = Fonts.DEFAULT_SMALL;
        String tiny = Fonts.VICTOR_10;

        float left = panelLeft(), top = panelTop();
        float inner = W - PAD * 2f;
        boolean fold = folded();
        float mx = mouseX(), my = mouseY();
        texts.clear();

        // Lay out top-down, measuring as we go, then draw the background to the final height.
        float y = top - HEADER;
        java.util.List<Runnable> shapes = new java.util.ArrayList<>();
        Button hover = buttonAt(mx, my);

        if (!fold) {
            y -= 6f;
            // jump drive
            text("drive", "Jump drive", small, base, left + PAD, y, inner);
            String pct = charged ? "Charged" : Math.round(chargeFrac * 100f) + "%";
            text("drivePct", pct, small, charged ? good : emergency ? hl : gray, left + W - PAD - 70f, y, 70f);
            y -= 18f;
            final float barY = y - 6f;
            final Color barColor = terminal ? bad : charged ? good : emergency ? hl : base;
            shapes.add(() -> {
                rect(left + PAD, barY, inner, 6f, withAlpha(dark, 0.9f));
                rect(left + PAD, barY, inner * chargeFrac, 6f, barColor);
                frame(left + PAD, barY, inner, 6f, withAlpha(base, 0.6f));
            });
            y -= 10f;
            text("chargeLine", chargeLine, tiny, terminal ? bad : gray, left + PAD, y, inner);
            y -= measure("chargeLine", chargeLine, tiny, inner) + 2f;
            text("range", rangeLine, tiny, gray, left + PAD, y, inner);
            y -= measure("range", rangeLine, tiny, inner) + 8f;

            // lights, two rows of three
            float colW = inner / 3f;
            for (int i = 0; i < lights.length; i++) {
                final Light l = lights[i];
                final float cx = left + PAD + (i % 3) * colW + 7f;
                final float cy = y - (i / 3) * 18f - 7f;
                l.x = cx - 9f;
                l.y = cy - 9f;
                l.w = colW - 2f;
                l.h = 18f;
                shapes.add(() -> light(cx, cy, l.state));
                Color tc = l.state == ON ? good : l.state == HERE ? hl : withAlpha(gray, 0.7f);
                text("light" + i, l.label, tiny, tc, cx + 10f, cy + 6f, colW - 18f);
            }
            y -= 40f;

            // duty
            shapes.add(divider(left, y + 3f, withAlpha(dark, 1f)));
            y -= 4f;
            final float dcx = left + PAD + 5f, dcy = y - 7f;
            final boolean ok = dutyOk;
            final boolean digging = dutyDigging;
            shapes.add(() -> dutyLight(dcx, dcy, ok, digging));
            dutyX = left + PAD - 2f;
            dutyY = y - 15f;
            dutyW = inner + 4f;
            dutyH = 15f;
            text("duty", dutyLine, small, ok ? base : bad, left + PAD + 15f, y, inner - 15f);
            y -= 17f;
            if (!dutyStatus.isEmpty()) {
                text("dutyStatus", dutyStatus, tiny, gray, left + PAD, y, inner);
                y -= measure("dutyStatus", dutyStatus, tiny, inner) + 4f;
            }
            if (showSurvey) {
                // Three bars falling to the 50% tick: soft orange pulse on the stage being worked, solid
                // green once a stage is done.
                final float labelW = 62f, numW = 34f;
                final float bx = left + PAD + labelW, bw = inner - labelW - numW;
                final float pulse = 0.35f + 0.3f * (float) Math.sin(System.currentTimeMillis() / 1000.0 * 4.0);
                int working = -1;
                for (int i = 0; i < 3; i++) {
                    if (surveyStage[i] < 1f) {
                        working = i;
                        break;
                    }
                }
                for (int i = 0; i < 3; i++) {
                    final float rowY = y - 8f;
                    final float fill = surveyFill[i];
                    final boolean done = surveyStage[i] >= 1f;
                    final boolean active = i == working && (surveyStage[i] > 0f || dutyOk);
                    text("svName" + i, SURVEY_NAMES[i], tiny, done ? good : active ? hl : gray, left + PAD, y + 1f, labelW);
                    text("svNum" + i, "" + surveyNow[i], tiny, done ? good : gray, bx + bw + 6f, y + 1f, numW - 6f);
                    shapes.add(() -> {
                        rect(bx, rowY, bw, 7f, withAlpha(dark, 0.9f));
                        rect(bx, rowY, bw * fill, 7f, done ? withAlpha(good, 0.75f) : withAlpha(base, 0.85f));
                        rect(bx + bw * 0.5f - 0.5f, rowY - 2f, 1f, 11f, withAlpha(gray, 0.9f));   // the 50% mark
                        if (done) {
                            frame(bx, rowY, bw, 7f, good);
                        } else if (active) {
                            frame(bx, rowY, bw, 7f, withAlpha(new Color(255, 150, 40), pulse));
                        } else {
                            frame(bx, rowY, bw, 7f, withAlpha(base, 0.35f));
                        }
                    });
                    y -= 13f;
                }
                y -= 3f;
            }

            // repairs
            shapes.add(divider(left, y + 1f, withAlpha(dark, 1f)));
            y -= 4f;
            text("repair", repairLine, small, repairsPending ? hl : base, left + PAD, y, inner);
            y -= 17f;
            if (!repairNext.isEmpty()) {
                text("repairNext", repairNext, tiny, gray, left + PAD, y, inner);
                y -= measure("repairNext", repairNext, tiny, inner) + 4f;
            }
            if (!scoutLine.isEmpty()) {
                text("scout", scoutLine, tiny, gray, left + PAD, y, inner);
                y -= measure("scout", scoutLine, tiny, inner) + 4f;
            }
            if (!strikeLine.isEmpty()) {
                text("strike", strikeLine, tiny, strikeLine.contains("pinning") ? hl : gray, left + PAD, y, inner);
                y -= measure("strike", strikeLine, tiny, inner) + 4f;
            }
            if (!tradeLine.isEmpty()) {
                text("trade", tradeLine, tiny, tradeBad ? bad : gray, left + PAD, y, inner);
                y -= measure("trade", tradeLine, tiny, inner) + 4f;
            }

            // buttons
            y -= 4f;
            float gap = 4f;
            // Up to 6 buttons on one row; more go on two rows.
            int perRow = buttons.length > 6 ? (buttons.length + 1) / 2 : buttons.length;
            float bw = (inner - gap * (perRow - 1)) / perRow;
            for (int i = 0; i < buttons.length; i++) {
                final Button b = buttons[i];
                int col = i % perRow, row = i / perRow;
                b.x = left + PAD + col * (bw + gap);
                b.y = y - BUTTON_H - row * (BUTTON_H + gap);
                b.w = bw;
                b.h = BUTTON_H;
                final boolean hov = b == hover;
                final boolean down = hov && pressing && pressedButton == b;
                shapes.add(() -> button(b, hov, down));
                Color tc = b.active ? good : b.usable ? (hov ? bright : base) : withAlpha(gray, 0.6f);
                LabelAPI probe = label("btn" + i, b.label, tiny);
                float tw = probe.computeTextWidth(b.label);
                text("btn" + i, b.label, tiny, tc, b.x + (bw - tw) / 2f, b.y + BUTTON_H - 6f, bw);
            }
            int rows = (buttons.length + perRow - 1) / perRow;
            y -= rows * BUTTON_H + (rows - 1) * gap + 4f;

            // hover hint: a button, or a light
            Light hoverLight = lightAt(mx, my);
            if (hover != null && hover.hint != null) {
                text("hint", hover.hint, tiny, hover.usable || hover.active ? base : bad, left + PAD, y, inner);
                y -= measure("hint", hover.hint, tiny, inner) + 4f;
            } else if (!folded() && mx >= dutyX && mx <= dutyX + dutyW && my >= dutyY && my <= dutyY + dutyH) {
                text("hint", dutyHint, tiny, dutyDigging ? hl : dutyOk ? good : bad, left + PAD, y, inner);
                y -= measure("hint", dutyHint, tiny, inner) + 4f;
            } else if (hoverLight != null && !hoverLight.hint.isEmpty()) {
                Color hc = hoverLight.state == ON ? good : hoverLight.state == HERE ? hl : gray;
                text("hint", hoverLight.hint, tiny, hc, left + PAD, y, inner);
                y -= measure("hint", hoverLight.hint, tiny, inner) + 4f;
            }
            y -= 4f;
        }
        float height = top - y;
        lastHeight = height;

        // shapes
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        rect(left, top - height, W, height, new Color(0, 0, 0, 185));
        rect(left, top - HEADER, W, HEADER, withAlpha(dark, inHeader(mx, my) ? 0.95f : 0.75f));
        frame(left, top - height, W, height, withAlpha(base, 0.8f));
        for (Runnable r : shapes) r.run();
        GL11.glPopAttrib();

        // text
        text("title", "CITADEL  " + shipName, small, bright, left + PAD, top - 4f, inner - 16f);
        text("fold", fold ? "+" : "-", small, base, left + W - PAD - 8f, top - 4f, 12f);
        for (Object[] t : texts) {
            LabelAPI l = label((String) t[0], (String) t[1], (String) t[2]);
            l.setColor((Color) t[3]);
            l.autoSizeToWidth((Float) t[6]);
            float h = l.getPosition().getHeight();
            l.getPosition().setLocation((Float) t[4], (Float) t[5] - h);
            l.render(1f);
        }
    }

    // ---- updates box --------------------------------------------------------------------------------

    static final float TOGGLE_H = 15f;
    private float logTop, logHeight, toggleX, toggleY, toggleW;

    /**
     * The Updates box under the panel: the newest update, or with MORE the newest and the 10 before it,
     * newest first, each with its date and wrapped to the panel's width.
     */
    private void drawLog(float left, float top) {
        List<CitadelLog.Entry> all = CitadelLog.entries();
        if (all.isEmpty()) {
            logHeight = 0f;
            toggleW = 0f;
            return;
        }
        Color base = Misc.getBasePlayerColor();
        Color dark = Misc.getDarkPlayerColor();
        Color gray = Misc.getGrayColor();
        Color good = Misc.getPositiveHighlightColor();
        String tiny = Fonts.VICTOR_10;
        float inner = W - PAD * 2f;
        float mx = mouseX(), my = mouseY();
        boolean open = logOpen();
        int older = Math.min(all.size() - 1, CitadelLog.SHOWN_PREVIOUS);
        int n = open ? 1 + older : 1;
        texts.clear();

        logTop = top;
        text("logTitle", "UPDATES", tiny, base, left + PAD, top - 4f, 100f);
        String tl = open ? "LESS" : "MORE (" + older + ")";
        if (older > 0) {
            toggleW = 64f;
            toggleX = left + W - PAD - toggleW;
            toggleY = top - 3f - TOGGLE_H;
            LabelAPI probe = label("logToggle", tl, tiny);
            float tw = probe.computeTextWidth(tl);
            text("logToggle", tl, tiny, inToggle(mx, my) ? Misc.getBrightPlayerColor() : base,
                    toggleX + (toggleW - tw) / 2f, toggleY + TOGGLE_H - 3f, toggleW);
        } else {
            toggleW = 0f;
        }
        float y = top - 22f;
        com.fs.starfarer.api.campaign.CampaignClockAPI clock = Global.getSector().getClock();
        for (int i = 0; i < n; i++) {
            CitadelLog.Entry e = all.get(all.size() - 1 - i);
            boolean fresh = clock.getElapsedDaysSince(e.timestamp) < 1f;
            String date = clock.createClock(e.timestamp).getShortDate() + (fresh ? "  -  new" : "");
            text("logDate" + i, date, tiny, fresh ? good : withAlpha(gray, 0.8f), left + PAD, y, inner);
            y -= 12f;
            Color c = new Color(e.rgb);
            if (i > 0) c = withAlpha(c, 0.8f);
            text("logText" + i, e.text, tiny, c, left + PAD, y, inner);
            y -= measure("logText" + i, e.text, tiny, inner) + 6f;
        }
        y -= 2f;
        logHeight = top - y;

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        rect(left, top - logHeight, W, logHeight, new Color(0, 0, 0, 175));
        rect(left, top - 20f, W, 20f, withAlpha(dark, 0.6f));
        frame(left, top - logHeight, W, logHeight, withAlpha(base, 0.7f));
        if (toggleW > 0f) {
            boolean hov = inToggle(mx, my);
            rect(toggleX, toggleY, toggleW, TOGGLE_H, withAlpha(dark, hov ? 1f : 0.8f));
            frame(toggleX, toggleY, toggleW, TOGGLE_H, withAlpha(base, hov ? 1f : 0.7f));
        }
        GL11.glPopAttrib();
        for (Object[] t : texts) {
            LabelAPI l = label((String) t[0], (String) t[1], (String) t[2]);
            l.setColor((Color) t[3]);
            l.autoSizeToWidth((Float) t[6]);
            float h = l.getPosition().getHeight();
            l.getPosition().setLocation((Float) t[4], (Float) t[5] - h);
            l.render(1f);
        }
    }

    // ---- drawing helpers --------------------------------------------------------------------------

    private static Runnable divider(float left, float y, Color c) {
        return () -> rect(left + PAD, y, W - PAD * 2f, 1f, c);
    }

    private static Color withAlpha(Color c, float a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, Math.round(a * 255f))));
    }

    private static void color(Color c) {
        GL11.glColor4ub((byte) c.getRed(), (byte) c.getGreen(), (byte) c.getBlue(), (byte) c.getAlpha());
    }

    private static void rect(float x, float y, float w, float h, Color c) {
        if (w <= 0f || h <= 0f) return;
        color(c);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2f(x, y);
        GL11.glVertex2f(x + w, y);
        GL11.glVertex2f(x + w, y + h);
        GL11.glVertex2f(x, y + h);
        GL11.glEnd();
    }

    private static void frame(float x, float y, float w, float h, Color c) {
        color(c);
        GL11.glLineWidth(1f);
        GL11.glBegin(GL11.GL_LINE_LOOP);
        GL11.glVertex2f(x + 0.5f, y + 0.5f);
        GL11.glVertex2f(x + w - 0.5f, y + 0.5f);
        GL11.glVertex2f(x + w - 0.5f, y + h - 0.5f);
        GL11.glVertex2f(x + 0.5f, y + h - 0.5f);
        GL11.glEnd();
    }

    private static void circle(float cx, float cy, float r, Color c) {
        color(c);
        GL11.glBegin(GL11.GL_TRIANGLE_FAN);
        GL11.glVertex2f(cx, cy);
        for (int i = 0; i <= 20; i++) {
            double a = Math.PI * 2 * i / 20;
            GL11.glVertex2f(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r);
        }
        GL11.glEnd();
    }

    private static void light(float cx, float cy, int state) {
        if (state == OFF) {
            circle(cx, cy, 4.5f, new Color(60, 60, 60, 220));
            circle(cx, cy, 3f, new Color(25, 25, 25, 230));
            return;
        }
        Color c = state == ON ? Misc.getPositiveHighlightColor() : Misc.getHighlightColor();
        float pulse = state == ON ? 0.75f + 0.25f * (float) Math.sin(System.currentTimeMillis() / 300.0) : 0.6f;
        circle(cx, cy, 9f, withAlpha(c, 0.18f * pulse));
        circle(cx, cy, 6.5f, withAlpha(c, 0.3f * pulse));
        circle(cx, cy, 4.5f, withAlpha(c, 1f));
        circle(cx - 1.2f, cy + 1.2f, 1.6f, new Color(255, 255, 255, 170));
    }

    /**
     * The duty light: green while the duty carries on, a slowly pulsing red when it is stopped. Refining shows
     * orange while the crews dig their own ore at an ore site, green while they work from the holds.
     */
    private static void dutyLight(float cx, float cy, boolean ok, boolean digging) {
        Color c = !ok ? Misc.getNegativeHighlightColor() : digging ? new Color(255, 150, 40) : Misc.getPositiveHighlightColor();
        float pulse = ok ? 0.7f : 0.6f + 0.4f * (float) Math.sin(System.currentTimeMillis() / 250.0);
        circle(cx, cy, 9f, withAlpha(c, 0.2f * pulse));
        circle(cx, cy, 6.5f, withAlpha(c, 0.32f * pulse));
        circle(cx, cy, 4.5f, withAlpha(c, 1f));
        circle(cx - 1.2f, cy + 1.2f, 1.6f, new Color(255, 255, 255, 170));
    }

    private static void button(Button b, boolean hover, boolean down) {
        Color base = Misc.getBasePlayerColor();
        Color dark = Misc.getDarkPlayerColor();
        Color fill;
        if (b.active) fill = withAlpha(Misc.getPositiveHighlightColor(), down ? 0.45f : 0.3f);
        else if (!b.usable) fill = new Color(30, 30, 30, 200);
        else fill = withAlpha(dark, down ? 1f : hover ? 0.95f : 0.7f);
        rect(b.x, b.y, b.w, b.h, fill);
        frame(b.x, b.y, b.w, b.h, b.usable || b.active ? withAlpha(base, hover ? 1f : 0.7f) : new Color(80, 80, 80, 200));
    }
}
