package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.PersistentUIDataAPI;
import com.fs.starfarer.api.characters.AbilityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.util.Misc;

/**
 * Runs the Citadel's campaign systems whenever it is in the player fleet:
 * hyperspace drag, jump-drive charging, mining yield, scout tracking and granting the abilities.
 * Saved with the game; re-added on load by the mod plugin if missing.
 */
public class CitadelCampaignScript implements EveryFrameScript {

    private float dayAccumulator = 0f;
    /** Separate clock for the hostility lock, which holds whether or not the Citadel is active in the fleet. */
    private float lockAccumulator = 1f;

    public boolean isDone() {
        return false;
    }

    public boolean runWhilePaused() {
        return false;
    }

    public void advance(float amount) {
        CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
        if (fleet == null) return;
        CitadelOps ops = CitadelOps.get();
        float days = Global.getSector().getClock().convertToDays(amount);

        ScoutMission.track(ops, days);
        ForwardEngagement.track(ops, days);
        TradeRun.get().advance(days);

        // The mark is on the player, not on the hull: mothballing, storing or losing her must not lift it.
        lockAccumulator += days;
        if (lockAccumulator >= 1f) {
            lockAccumulator = 0f;
            Signature.enforce();
            SignatureIntel.ensure();
        }
        if (CitadelOps.findCitadel(fleet) == null) return;

        if (!ops.briefingShown && Restoration.isWormholeStart()) maybeShowBriefing(ops, amount);

        // Rebooted from her wreck: limping, dark, nothing else works until her systems are back online.
        if (ops.terminal) {
            stormShelter(fleet, false);
            com.tdso.supercapitals.campaign.wreck.Terminal.advance(fleet, ops, days);
            dayAccumulator += days;
            if (dayAccumulator >= 1f) {
                dayAccumulator -= 1f;
                daily(fleet, ops);
            }
            return;
        }

        // The Citadel is built for its own jump drive, not hyperspace currents.
        if (fleet.isInHyperspace()) {
            fleet.getStats().addTemporaryModMult(0.1f, "tdso_hyper_crawl", "Citadel: hyperspace drag",
                    CitadelOps.HYPER_BURN_MULT, fleet.getStats().getFleetwideMaxBurnMod());
            // Too massive for storm currents: storm strikes still land, but never throw her off course.
            fleet.removeScriptsOfClass(com.fs.starfarer.api.impl.campaign.terrain.HyperStormBoost.class);
        }
        stormShelter(fleet, fleet.isInHyperspace());

        // Passive charge: every light-year flown in hyperspace tops the drive up, wherever she is.
        float passive = 0f;
        org.lwjgl.util.vector.Vector2f hyperLoc = fleet.getLocationInHyperspace();
        if (hyperLoc != null) {
            if (ops.lastHyperLoc != null && fleet.isInHyperspace()) {
                float ly = Misc.getDistanceLY(ops.lastHyperLoc, hyperLoc);
                if (ly < CitadelOps.PASSIVE_MAX_STEP_LY
                        && CitadelOps.driveStrength(CitadelOps.findCitadel(fleet)) > 0f) {
                    passive = ly * CitadelOps.PASSIVE_CHARGE_PER_LY * CitadelOps.CHARGE_DAYS;
                }
            }
            ops.lastHyperLoc = new org.lwjgl.util.vector.Vector2f(hyperLoc);
        }
        boolean charging = CitadelOps.chargeBlocker(fleet) == null;
        if (!ops.isCharged() && (charging || passive > 0f)) {
            ops.jumpCharge = Math.min(CitadelOps.CHARGE_DAYS, ops.jumpCharge + (charging ? days : 0f) + passive);
            int quarter = (int) Math.floor(ops.chargeFraction() * 4f);
            if (quarter >= 1 && quarter <= 3 && quarter > ops.chargeQuarterAnnounced) {
                ops.chargeQuarterAnnounced = quarter;
                String extra = quarter == 1 ? " Emergency jumps are possible, with a high chance of falling short." : "";
                com.tdso.supercapitals.campaign.ui.CitadelLog.post("Jump drive " + (quarter * 25) + "% charged." + extra,
                        Misc.getHighlightColor());
            }
            if (ops.isCharged() && !ops.chargeAnnounced) {
                ops.chargeAnnounced = true;
                com.tdso.supercapitals.campaign.ui.CitadelLog.post(
                        "Jump drive charged. The Citadel can jump to any system within the red line.",
                        Misc.getPositiveHighlightColor());
            }
        }

        CrewDuties.applyCrewCut(fleet, ops);
        CrewDuties.mineContinuously(fleet, ops, days);
        AsteroidMining.advance(fleet, ops, amount);

        if (picketWorking(fleet)) {
            fleet.getStats().addTemporaryModPercent(0.1f, "tdso_picket", "Citadel picket screen",
                    CitadelOps.PICKET_SENSOR_PERCENT * picketStrength(fleet), fleet.getStats().getSensorRangeMod());
        }

        dayAccumulator += days;
        if (dayAccumulator < 1f) return;
        dayAccumulator -= 1f;
        daily(fleet, ops);
    }

    private static final String STORM_SHELTER_ID = "tdso_storm_shelter";

    /**
     * In hyperspace her field shelters the fleet: storm strikes do STORM_DAMAGE_MULT of their damage, through
     * the same resistance stat the game's storm, corona and pulsar damage read. Removed outside hyperspace,
     * so star coronas hurt as usual.
     */
    private void stormShelter(CampaignFleetAPI fleet, boolean on) {
        for (com.fs.starfarer.api.fleet.FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
            com.fs.starfarer.api.combat.MutableStat s = m.getStats().getDynamic()
                    .getStat(com.fs.starfarer.api.impl.campaign.ids.Stats.CORONA_EFFECT_MULT);
            if (on) s.modifyMult(STORM_SHELTER_ID, CitadelOps.STORM_DAMAGE_MULT, "Citadel storm shelter");
            else s.unmodify(STORM_SHELTER_ID);
        }
    }

    private void daily(CampaignFleetAPI fleet, CitadelOps ops) {
        grantAbilities(false);
        RedLineIntel.ensure();
        FuelSkimmingIntel.ensure();
        CrewDuties.daily(fleet, ops);
        picketUpkeep(fleet);
    }

    /** Share of the air group available for picket duty: bays' output (damaged bays count for their strength). */
    public static float picketStrength(CampaignFleetAPI fleet) {
        com.fs.starfarer.api.fleet.FleetMemberAPI c = CitadelOps.findCitadel(fleet);
        if (c == null) return 0f;
        int bays = Math.max(1, c.getHullSpec().getFighterBays());
        Restoration r = Restoration.forMember(c.getId());
        float working = r == null ? bays : r.effectiveBays(bays);
        return Math.max(0f, working / bays);
    }

    public static boolean picketWorking(CampaignFleetAPI fleet) {
        AbilityPlugin picket = fleet.getAbility(CitadelOps.ABILITY_PICKET);
        CitadelOps ops = CitadelOps.peek();
        if (ops != null && ops.terminal) return false;
        return picket != null && picket.isActive() && !fleet.isInHyperspace() && CitadelOps.holdingStill(fleet);
    }

    private void picketUpkeep(CampaignFleetAPI fleet) {
        if (!picketWorking(fleet)) return;
        CargoAPI cargo = fleet.getCargo();
        if (cargo.getSupplies() < CitadelOps.PICKET_SUPPLIES_PER_DAY) {
            AbilityPlugin picket = fleet.getAbility(CitadelOps.ABILITY_PICKET);
            if (picket != null) picket.deactivate();
            com.tdso.supercapitals.campaign.ui.CitadelLog.post("Picket screen recalled: no supplies.",
                    Misc.getNegativeHighlightColor());
            return;
        }
        cargo.removeSupplies(CitadelOps.PICKET_SUPPLIES_PER_DAY);
    }

    /** Real seconds spent in the live campaign since this script was loaded; not saved. */
    private transient float liveSeconds = 0f;

    /**
     * The XO's briefing popup. The game also advances campaign scripts while a save is still loading
     * (title screen, no campaign UI yet), and opening a dialog then crashes, so wait until the campaign
     * screen has been live for a couple of seconds, and never let a failure here take the game down.
     */
    private void maybeShowBriefing(CitadelOps ops, float amount) {
        if (Global.getCurrentState() != com.fs.starfarer.api.GameState.CAMPAIGN) {
            liveSeconds = 0f;
            return;
        }
        if (Global.getSector().isInNewGameAdvance()) return;
        // The wormhole start's arrival plays first and opens the briefing itself.
        if (com.tdso.supercapitals.campaign.arrival.RiftArrival.pending()) return;
        liveSeconds += amount;
        if (liveSeconds < 2f) return;
        if (Global.getSector().getCampaignUI().isShowingDialog()
                || Global.getSector().getCampaignUI().getCurrentCoreTab() != null) return;
        try {
            BriefingDialog.show();
            ops.briefingShown = true;
        } catch (Throwable t) {
            ops.briefingShown = true; // the briefing is still on the Intel screen
            Global.getLogger(CitadelCampaignScript.class).warn("tdso: could not show the briefing popup", t);
        }
    }

    public static boolean isMining(CampaignFleetAPI fleet) {
        CitadelOps ops = CitadelOps.peek();
        return ops != null && CitadelOps.DUTY_MINING.equals(ops.duty());
    }

    /** Number of ability bars to search (vanilla has five, switched with PREV/NEXT). */
    private static final int ABILITY_BARS = 5;

    /**
     * Gives the player the Citadel's abilities, and makes sure each one is on some ability bar:
     * if it isn't on any bar, it goes into the first empty slot on any bar. Safe to call often.
     */
    public static void grantAbilities(boolean placeAlways) {
        if (!CitadelOps.playerHasCitadel()) return;
        String[] ids = {CitadelOps.ABILITY_JUMP, CitadelOps.ABILITY_SCOUT, CitadelOps.ABILITY_DUTY,
                CitadelOps.ABILITY_PICKET, CitadelOps.ABILITY_HYPER_JUMP, CitadelOps.ABILITY_TRADE,
                CitadelOps.ABILITY_STRIKE};
        boolean added = false;
        for (String id : ids) {
            if (!Global.getSector().getCharacterData().getAbilities().contains(id)) {
                Global.getSector().getCharacterData().addAbility(id);
                added = true;
            }
        }
        retireMiningToggle();
        if (!added && !placeAlways) return;
        try {
            if (com.tdso.supercapitals.campaign.ui.CitadelPanel.hidesAbilityButtons()) clearFromBars(ids);
            else placeOnBars(ids);
        } catch (Throwable t) {
            Global.getLogger(CitadelCampaignScript.class).warn("tdso: could not place abilities on the bar", t);
        }
    }

    /** v0.9: the Mining Run toggle became a Crew Duty. Take the old button off the player. */
    private static void retireMiningToggle() {
        String old = CitadelOps.ABILITY_MINING;
        if (!Global.getSector().getCharacterData().getAbilities().contains(old)) return;
        try {
            AbilityPlugin a = Global.getSector().getPlayerFleet().getAbility(old);
            if (a != null && a.isActive()) a.deactivate();
            PersistentUIDataAPI.AbilitySlotsAPI bars = Global.getSector().getUIData().getAbilitySlotsAPI();
            int original = bars.getCurrBarIndex();
            for (int b = 0; b < ABILITY_BARS; b++) {
                bars.setCurrBarIndex(b);
                for (PersistentUIDataAPI.AbilitySlotAPI slot : bars.getCurrSlotsCopy()) {
                    if (old.equals(slot.getAbilityId())) slot.setAbilityId(null);
                    if (old.equals(slot.getInHyperAbilityId())) slot.setInHyperAbilityId(null);
                }
            }
            bars.setCurrBarIndex(original);
        } catch (Throwable t) {
            Global.getLogger(CitadelCampaignScript.class).warn("tdso: could not clear the old mining button", t);
        }
        Global.getSector().getCharacterData().removeAbility(old);
        Global.getLogger(CitadelCampaignScript.class).info("tdso: retired the Mining Run toggle (now a Crew Duty)");
    }

    /** The Citadel status panel carries these buttons: take them off the ability bars. */
    private static void clearFromBars(String[] ids) {
        java.util.Set<String> mine = new java.util.HashSet<>(java.util.Arrays.asList(ids));
        PersistentUIDataAPI.AbilitySlotsAPI bars = Global.getSector().getUIData().getAbilitySlotsAPI();
        int original = bars.getCurrBarIndex();
        try {
            for (int b = 0; b < ABILITY_BARS; b++) {
                bars.setCurrBarIndex(b);
                for (PersistentUIDataAPI.AbilitySlotAPI slot : bars.getCurrSlotsCopy()) {
                    if (mine.contains(slot.getAbilityId())) slot.setAbilityId(null);
                    if (mine.contains(slot.getInHyperAbilityId())) slot.setInHyperAbilityId(null);
                }
            }
        } finally {
            bars.setCurrBarIndex(original);
        }
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }

    private static void placeOnBars(String[] ids) {
        PersistentUIDataAPI.AbilitySlotsAPI bars = Global.getSector().getUIData().getAbilitySlotsAPI();
        int original = bars.getCurrBarIndex();
        try {
            java.util.Set<String> placed = new java.util.HashSet<>();
            for (int b = 0; b < ABILITY_BARS; b++) {
                bars.setCurrBarIndex(b);
                for (PersistentUIDataAPI.AbilitySlotAPI slot : bars.getCurrSlotsCopy()) {
                    if (slot.getAbilityId() != null) placed.add(slot.getAbilityId());
                    if (slot.getInHyperAbilityId() != null) placed.add(slot.getInHyperAbilityId());
                }
            }
            for (String id : ids) {
                if (placed.contains(id)) continue;
                boolean done = false;
                for (int b = 0; b < ABILITY_BARS && !done; b++) {
                    bars.setCurrBarIndex(b);
                    for (PersistentUIDataAPI.AbilitySlotAPI slot : bars.getCurrSlotsCopy()) {
                        if (isEmpty(slot.getAbilityId()) && isEmpty(slot.getInHyperAbilityId())) {
                            slot.setAbilityId(id);
                            Global.getLogger(CitadelCampaignScript.class).info("tdso: put ability " + id
                                    + " on ability bar " + (b + 1) + ", slot " + slot.getSlotId());
                            done = true;
                            break;
                        }
                    }
                }
                if (!done) {
                    Global.getLogger(CitadelCampaignScript.class).warn("tdso: no empty ability slot for " + id);
                }
            }
        } finally {
            bars.setCurrBarIndex(original);
        }
    }
}
