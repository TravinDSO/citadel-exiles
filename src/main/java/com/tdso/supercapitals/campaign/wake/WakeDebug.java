package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.VisualPanelAPI;
import com.fs.starfarer.api.campaign.listeners.CampaignInputListener;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.util.Misc;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Test-build cheats for the Pale Wake: Ctrl+Shift+W in the campaign opens this menu, when
 * "tdso_wakeDebug" is true in data/config/settings.json. Turn it off for a release.
 */
public class WakeDebug implements InteractionDialogPlugin {

    public static boolean enabled() {
        try {
            return Global.getSettings().getBoolean("tdso_wakeDebug");
        } catch (Throwable t) {
            return false;
        }
    }

    /** The hotkey. Registered (transient) on every game load. */
    public static class Hotkey implements CampaignInputListener {
        public int getListenerInputPriority() {
            return 0;
        }

        public void processCampaignInputPreCore(List<InputEventAPI> events) {
            if (!enabled() || Global.getSector().getCampaignUI().isShowingDialog()) return;
            for (InputEventAPI e : events) {
                if (e.isConsumed() || !e.isKeyDownEvent() || e.getEventValue() != Keyboard.KEY_W) continue;
                if (!e.isCtrlDown() || !e.isShiftDown()) continue;
                e.consume();
                Global.getSector().getCampaignUI().showInteractionDialog(new WakeDebug(),
                        Global.getSector().getPlayerFleet());
                return;
            }
        }

        public void processCampaignInputPreFleetControl(List<InputEventAPI> events) {
        }

        public void processCampaignInputPostCore(List<InputEventAPI> events) {
        }
    }

    private InteractionDialogAPI dialog;

    public void init(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        dialog.setPromptText("");
        status();
        options();
    }

    private StarSystemAPI here() {
        LocationAPI loc = Global.getSector().getPlayerFleet().getContainingLocation();
        return loc instanceof StarSystemAPI ? (StarSystemAPI) loc : null;
    }

    private void status() {
        TextPanelAPI t = dialog.getTextPanel();
        WakeState st = WakeState.get();
        t.addPara("Pale Wake debug. Running: " + WakeScript.running() + ", seeded: " + st.seeded + ", won: " + st.won
                + ", supernovas: " + st.supernovas + ".");
        for (WakeState.SysInfo i : st.systems.values()) {
            StarSystemAPI s = WakeState.system(i.systemId);
            if (s == null || i.infected.isEmpty()) continue;
            t.addPara(String.format("%s: stage %d, %d/%d planets, next spread %.0f d, drain %.0f d, %.1f ly away%s",
                    s.getName(), st.stage(s), i.infected.size(), WakeState.planets(s).size(), i.nextSpreadDays,
                    i.drainDays, Misc.getDistanceLY(Global.getSector().getPlayerFleet().getLocationInHyperspace(),
                            s.getLocation()), st.hasBeacon(s) ? ", beacon" : ""), Misc.getGrayColor());
        }
        int carriers = 0;
        for (LocationAPI loc : WakeScript.allLocations()) {
            for (CampaignFleetAPI f : loc.getFleets()) if (WakeScript.isCarrier(f)) carriers++;
        }
        t.addPara("Carriers in the Sector: " + carriers + ". Swarms: " + Swarms.allSwarms().size() + ". Beacons: "
                + st.beacons.size() + ".", Misc.getGrayColor());
    }

    private void options() {
        OptionPanelAPI o = dialog.getOptionPanel();
        o.clearOptions();
        boolean sys = here() != null;
        o.addOption("Infect one more planet here", "infect");
        o.addOption("Fully infect this system (stage 3)", "full");
        o.addOption("Drain +60 days in every stage 3 system", "drain");
        o.addOption("Collapse this star into a darkstar now (with blast)", "nova");
        o.addOption("Relight this darkstar now", "relight");
        o.addOption("Spawn a swarm here", "swarm");
        o.addOption("Make the nearest NPC fleet a carrier", "carrier");
        o.addOption("Give 1 Wake Beacon", "beacon");
        o.addOption("Purge every planet here", "cure");
        o.addOption("Finish the current purge now", "purgeNow");
        o.addOption("Seed again (2-3 new systems)", "seed");
        o.addOption("Start the 10-day ground zero countdown here", "gzStart");
        o.addOption("Ground zero: skip to the next step", "gzSkip");
        o.addOption("Check the win now", "win");
        o.addOption("Clear the whole Wake now (all planets, swarms, carriers), then check the win", "clearAll");
        o.addOption("Repair the fleet: hull, armor, CR, full fuel, +2000 supplies", "repairShips");
        o.addOption("Repair every Citadel system (jump drive, bays, utilities)", "repairSystems");
        o.addOption("Close", "close");
        o.setShortcut("close", Keyboard.KEY_ESCAPE, false, false, false, true);
        if (!sys) {
            for (String id : new String[]{"infect", "full", "nova", "relight", "swarm", "cure", "gzStart"}) o.setEnabled(id, false);
        }
    }

    public void optionSelected(String optionText, Object optionData) {
        WakeState st = WakeState.get();
        StarSystemAPI s = here();
        TextPanelAPI t = dialog.getTextPanel();
        String id = (String) optionData;
        switch (id) {
            case "close":
                dialog.dismiss();
                return;
            case "infect":
            case "full":
                for (PlanetAPI p : WakeState.planets(s)) {
                    if (st.isInfected(p)) continue;
                    st.infect(p, "debug");
                    if ("infect".equals(id)) break;
                }
                t.addPara(s.getName() + " is now stage " + st.stage(s) + ".");
                break;
            case "drain":
                for (WakeState.SysInfo i : st.systems.values()) {
                    StarSystemAPI x = WakeState.system(i.systemId);
                    if (x != null && st.stage(x) >= 3) i.drainDays += 60f;
                }
                t.addPara("Drain clocks moved 60 days on. Alerts and supernovas fire on the next day tick.");
                break;
            case "nova":
                dialog.dismiss();
                Darkstar.collapse(st, s, true, true);
                return;
            case "relight": {
                WakeState.DarkInfo d = st.dark(s);
                if (d == null) {
                    t.addPara("This system is not a darkstar.");
                } else {
                    Darkstar.relight(st, s, d);
                    t.addPara("Relit.");
                }
                break;
            }
            case "swarm":
                Swarms.spawn(s, st.rng());
                t.addPara("A swarm spawned near the star.");
                break;
            case "carrier": {
                CampaignFleetAPI best = null;
                float bestD = Float.MAX_VALUE;
                CampaignFleetAPI pf = Global.getSector().getPlayerFleet();
                for (CampaignFleetAPI f : pf.getContainingLocation().getFleets()) {
                    if (!WakeScript.canCarry(f)) continue;
                    float d = Misc.getDistance(f, pf);
                    if (d < bestD) {
                        bestD = d;
                        best = f;
                    }
                }
                if (best == null) {
                    t.addPara("No NPC fleet here.");
                } else {
                    WakeScript.makeCarrier(best, "debug");
                    t.addPara(best.getName() + " now carries spores.");
                }
                break;
            }
            case "beacon":
                Global.getSector().getPlayerFleet().getCargo().addCommodity(WakeConfig.BEACON_ITEM, 1f);
                t.addPara("A Wake Beacon is in the hold.");
                break;
            case "cure":
                for (PlanetAPI p : new ArrayList<>(WakeState.planets(s))) {
                    if (st.isInfected(p)) WakeScript.finishPurge(st, p);
                }
                t.addPara(s.getName() + " purged.");
                break;
            case "purgeNow": {
                com.fs.starfarer.api.campaign.SectorEntityToken p = st.purgePlanetId == null ? null
                        : Global.getSector().getEntityById(st.purgePlanetId);
                if (p instanceof PlanetAPI) {
                    WakeScript.finishPurge(st, (PlanetAPI) p);
                    t.addPara("Purge finished.");
                } else {
                    t.addPara("No purge under way.");
                }
                break;
            }
            case "seed":
                st.seeded = false;
                WakeScript.seed(st, false);
                t.addPara("Seeded again.");
                break;
            case "gzStart":
                GroundZero.start(st, s);
                t.addPara("Ground zero countdown started in " + s.getName() + ". The first step comes on day 2.");
                break;
            case "gzSkip":
                if (GroundZero.running(st)) {
                    GroundZero.skipDay(st);
                    t.addPara("The next ground zero day plays when you close this menu.");
                } else {
                    t.addPara("No ground zero countdown is running.");
                }
                break;
            case "clearAll": {
                int planets = 0, swarms = 0, carriers = 0;
                for (com.fs.starfarer.api.campaign.StarSystemAPI sys : Global.getSector().getStarSystems()) {
                    for (PlanetAPI p : new ArrayList<>(WakeState.planets(sys))) {
                        if (st.isInfected(p)) {
                            WakeScript.finishPurge(st, p);
                            planets++;
                        }
                    }
                }
                for (com.fs.starfarer.api.campaign.LocationAPI loc : WakeScript.allLocations()) {
                    for (CampaignFleetAPI f : new ArrayList<>(loc.getFleets())) {
                        if (WakeScript.isSwarm(f)) {
                            f.despawn();
                            swarms++;
                        } else if (WakeScript.isCarrier(f)) {
                            WakeScript.clean(f);
                            carriers++;
                        }
                    }
                }
                t.addPara("Purged " + planets + " planets, removed " + swarms + " swarms, cleaned " + carriers
                        + " carriers. Darkstars relight on their own where a beacon stands.");
                WakeScript.checkWin(st);
                t.addPara(st.won ? "Won: every faction is Neutral." : "Not yet: infection, carriers or swarms remain.");
                break;
            }
            case "win":
                WakeScript.checkWin(st);
                t.addPara(st.won ? "Won: every faction is Neutral." : "Not yet: infection, carriers or swarms remain.");
                break;
            case "repairShips":
                for (com.fs.starfarer.api.fleet.FleetMemberAPI m
                        : Global.getSector().getPlayerFleet().getFleetData().getMembersListCopy()) {
                    m.getStatus().repairFully();
                    m.getRepairTracker().setCR(m.getRepairTracker().getMaxCR());
                }
                com.fs.starfarer.api.campaign.CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
                cargo.addFuel(Math.max(0f, cargo.getMaxFuel() - cargo.getFuel()));
                cargo.addSupplies(2000f);
                t.addPara("Every ship is at full hull, full armor and full CR. Fuel tanks are full. 2000 supplies added.");
                break;
            case "repairSystems": {
                int fixed = 0;
                for (com.tdso.supercapitals.campaign.Restoration r
                        : com.tdso.supercapitals.campaign.Restoration.inFleet(Global.getSector().getPlayerFleet())) {
                    for (com.tdso.supercapitals.campaign.Restoration.Job j : r.jobs) {
                        if (!j.done) fixed++;
                        j.progress = j.workDays;
                        j.done = true;
                    }
                    r.prune();
                    r.status = "";
                }
                for (com.fs.starfarer.api.fleet.FleetMemberAPI m
                        : Global.getSector().getPlayerFleet().getFleetData().getMembersListCopy()) {
                    m.updateStats();
                }
                t.addPara(fixed + " damaged systems repaired.");
                break;
            }
            default:
                break;
        }
        status();
        options();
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
