package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CampaignUIAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;
import com.tdso.supercapitals.campaign.Signature;
import com.tdso.supercapitals.campaign.ui.CitadelLog;
import org.lwjgl.input.Keyboard;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Ground zero: the arrival system falls to the Pale Wake in ten days, counted from the end of the XO's briefing,
 * in five steps (STEP_DAYS): day 2 one planet blooms, day 4 every planet, day 6 swarms rise, day 8 the star dims,
 * day 10 it collapses into a darkstar and every faction turns hostile (Signature.arm). While the player is in the
 * system, each step opens a story dialog; the last plays just before the collapse, which happens when it closes.
 * Away from the system the steps play out with log messages only. Inside this class "day" means the step, 1..5.
 */
public final class GroundZero {

    private GroundZero() {
    }

    /** Number of steps (one planet, every planet, swarms, dimming, collapse). */
    public static final int DAYS = 5;
    /** The day after the briefing on which each step plays: the system falls over ten days. */
    public static final int[] STEP_DAYS = {2, 4, 6, 8, 10};
    /** Swarms born on day 3 leave the Citadel alone this long, so she has a chance to get away. */
    public static final float SWARM_GRACE_DAYS = WakeConfig.START_SWARM_GRACE_DAYS;
    private static final Color GREEN = new Color(150, 230, 120);

    /** True while the last dialog is open (the collapse waits for it). */
    private static boolean finalOpen;

    public static void start(WakeState st, StarSystemAPI s) {
        st.gzSystemId = s.getId();
        st.gzStage = 0;
        st.gzDays = 0f;
        st.gzLight = 0;
        Global.getLogger(GroundZero.class).info("tdso wake: ground zero countdown in " + s.getName());
    }

    public static boolean running(WakeState st) {
        return st.gzSystemId != null;
    }

    /** Debug: jump to the next step now. */
    public static void skipDay(WakeState st) {
        if (running(st) && st.gzStage < DAYS) st.gzDays = Math.max(st.gzDays, STEP_DAYS[st.gzStage]);
    }

    /** Every frame the campaign runs (not while paused or in a dialog). */
    static void advance(WakeState st, float days) {
        summary(st);
        if (!running(st) || finalOpen) return;
        StarSystemAPI s = WakeState.system(st.gzSystemId);
        if (s == null) {   // the system is gone: just arm the mark
            st.gzSystemId = null;
            Signature.arm();
            return;
        }
        CitadelOps ops = CitadelOps.get();
        if (ops != null && !ops.briefingShown) return;   // the countdown starts after the XO's briefing
        st.gzDays += days;
        int due = 0;
        while (due < DAYS && st.gzDays >= STEP_DAYS[due]) due++;
        if (st.gzStage >= due) return;
        int day = st.gzStage + 1;
        CampaignFleetAPI pf = Global.getSector().getPlayerFleet();
        boolean here = pf != null && pf.getContainingLocation() == s;
        if (here) {
            CampaignUIAPI ui = Global.getSector().getCampaignUI();
            if (ui.isShowingDialog() || ui.getCurrentCoreTab() != null) return;   // wait for a quiet moment
            st.gzStage = day;
            String extra = day < DAYS ? play(st, s, day) : null;
            if (day == DAYS) finalOpen = true;
            if (!Dialog.show(s, day, extra)) {   // could not open: carry on without it
                finalOpen = false;
                if (day == DAYS) finish(st, s, true);
            }
        } else {
            st.gzStage = day;
            String text;
            if (day < DAYS) {
                play(st, s, day);
                text = awayText(s, day);
            } else {
                finish(st, s, false);
                text = null;
            }
            if (text != null) {
                CitadelLog.post(text, Misc.getNegativeHighlightColor());
                Global.getSector().getCampaignUI().addMessage(text, Misc.getNegativeHighlightColor());
            }
        }
    }

    /** Applies days 1 to 4. Returns a detail for the dialog (a planet name, a swarm count), or null. */
    static String play(WakeState st, StarSystemAPI s, int day) {
        List<PlanetAPI> ps = WakeState.planets(s);
        switch (day) {
            case 1: {
                if (ps.isEmpty()) return null;
                List<PlanetAPI> shuffled = new ArrayList<>(ps);
                Collections.shuffle(shuffled, st.rng());
                PlanetAPI p = shuffled.get(0);
                st.infect(p, "ground zero, day 1");
                holdSwarms(st, s);
                return p.getName();
            }
            case 2:
                for (PlanetAPI p : ps) st.infect(p, "ground zero, day 2");
                holdSwarms(st, s);
                return String.valueOf(ps.size());
            case 3: {
                int n = 1;   // one lone spore ship: the Citadel starts too weak for more
                for (int i = 0; i < n; i++) {
                    CampaignFleetAPI f = Swarms.spawn(s, st.rng(), 1, new String[]{"lumen_Standard"});
                    MemoryAPI m = f.getMemoryWithoutUpdate();
                    m.unset(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
                    m.set(MemFlags.MEMORY_KEY_MAKE_NON_AGGRESSIVE, true, SWARM_GRACE_DAYS);
                }
                WakeState.SysInfo info = st.systems.get(s.getId());
                if (info != null) info.swarmTimer = WakeConfig.SWARM_SPAWN_EVERY_DAYS;
                return String.valueOf(n);
            }
            case 4: {
                Color now = s.getLightColor() == null ? Color.WHITE : s.getLightColor();
                st.gzLight = now.getRGB();
                s.setLightColor(Darkstar.mix(now, Darkstar.DARK_LIGHT, 0.5f));
                return null;
            }
            default:
                return null;
        }
    }

    /** The last step (day 10): the star collapses, and every faction turns hostile. */
    static void finish(WakeState st, StarSystemAPI s, boolean here) {
        finalOpen = false;
        st.gzStage = DAYS;
        st.gzSystemId = null;
        for (PlanetAPI p : WakeState.planets(s)) st.infect(p, "ground zero, day 10");
        if (st.gzLight != 0) s.setLightColor(new Color(st.gzLight, true));   // the darkstar keeps the true light
        Darkstar.collapse(st, s, here, false, false, true);
        WakeState.SysInfo info = st.systems.get(s.getId());
        if (info != null && info.swarmTimer > WakeConfig.SWARM_SPAWN_EVERY_DAYS) info.swarmTimer = WakeConfig.SWARM_SPAWN_EVERY_DAYS;
        Signature.arm();
        st.gzSummarySystemId = s.getId();
        st.gzCollapsedAt = Global.getSector().getClock().getTimestamp();
        String text = (here ? "" : s.getName() + "'s star collapsed into a darkstar. ")
                + "Every faction now takes the Citadel for the source of the Pale Wake.";
        CitadelLog.post(text, Misc.getNegativeHighlightColor());
        Global.getSector().getCampaignUI().addMessage(text, Misc.getNegativeHighlightColor());
        Global.getLogger(GroundZero.class).info("tdso wake: ground zero " + s.getName() + " collapsed, mark armed");
    }

    /** A day after the collapse, wherever the player is: what a darkstar system means (not how it relights). */
    static void summary(WakeState st) {
        if (st.gzSummarySystemId == null) return;
        if (Global.getSector().getClock().getElapsedDaysSince(st.gzCollapsedAt) < 1f) return;
        CampaignUIAPI ui = Global.getSector().getCampaignUI();
        if (ui.isShowingDialog() || ui.getCurrentCoreTab() != null) return;
        StarSystemAPI s = WakeState.system(st.gzSummarySystemId);
        st.gzSummarySystemId = null;
        if (s != null) Dialog.show(s, SUMMARY, null);
    }

    /** Dialog id for the darkstar summary (after the five steps). */
    static final int SUMMARY = DAYS + 1;

    /** Keeps the system from breeding swarms before day 3. */
    static void holdSwarms(WakeState st, StarSystemAPI s) {
        WakeState.SysInfo info = st.systems.get(s.getId());
        if (info != null) info.swarmTimer = 9999f;
    }

    static String awayText(StarSystemAPI s, int day) {
        switch (day) {
            case 1: return "Long-range sensors: a green bloom on a planet in " + s.getName() + ".";
            case 2: return "Every planet in " + s.getName() + " is under spores.";
            case 3: return "A spore ship has risen in " + s.getName() + ".";
            case 4: return s.getName() + "'s star is dimming fast.";
            default: return null;
        }
    }

    /** The day's story dialog. */
    static class Dialog implements InteractionDialogPlugin {
        private final StarSystemAPI system;
        private final int day;
        private final String extra;
        private InteractionDialogAPI dialog;

        Dialog(StarSystemAPI system, int day, String extra) {
            this.system = system;
            this.day = day;
            this.extra = extra;
        }

        static boolean show(StarSystemAPI s, int day, String extra) {
            try {
                Global.getSector().getCampaignUI().showInteractionDialog(new Dialog(s, day, extra),
                        Global.getSector().getPlayerFleet());
                return true;
            } catch (Throwable t) {
                Global.getLogger(GroundZero.class).warn("tdso wake: could not show the ground zero dialog", t);
                return false;
            }
        }

        public void init(InteractionDialogAPI dialog) {
            this.dialog = dialog;
            dialog.setPromptText("");
            visual();
            TextPanelAPI t = dialog.getTextPanel();
            Color h = Misc.getHighlightColor();
            Color bad = Misc.getNegativeHighlightColor();
            String sys = system.getName();
            String star = system.getStar() != null ? system.getStar().getName() : sys;
            t.addPara(day == SUMMARY ? sys + ": what the darkstar means" : sys + ", day " + STEP_DAYS[day - 1],
                    Misc.getBasePlayerColor());
            OptionPanelAPI o = dialog.getOptionPanel();
            o.clearOptions();
            switch (day) {
                case SUMMARY:
                    t.addPara("%s is dead. What is left is a darkstar: a black husk veined with green, still feeding "
                            + "the spores. The XO has written up what it means for us.", bad, star);
                    t.addPara("Darkness. Hardly any light reaches the planets. Infected worlds, ships and beacons glow "
                            + "faintly; everything else is shadow.", h, "Darkness.");
                    t.addPara("Blind and hidden. Like in a nebula, every fleet in a darkstar system has %s its sensor "
                            + "range, and can only be seen from %s the usual distance. It cuts both ways: we can slip "
                            + "past the swarms, and they can be on us before we see them.", h, "half", "half");
                    t.addPara("Spore drift. A belt of spore masses circles the dead star. In battle they hit ships like "
                            + "asteroids.", h, "Spore drift.");
                    t.addPara("Swarms. The system breeds spore swarms about once a month. They raid nearby systems and "
                            + "hunt our beacons.", h, "Swarms.");
                    t.addPara("Spread. Fleets that pass close to infected planets can carry spores to clean systems. "
                            + "And when another fully infected star dies, its collapse throws spores into every clean "
                            + "system within %s light-years.", h, "Spread.", String.valueOf((int) WakeConfig.SUPERNOVA_RANGE_LY));
                    t.addPara("What we can do: bombard the spores off empty planets from the planet's menu (it costs "
                            + "fuel), use tactical bombardment on infected colonies to hit the Spore Colony, and build "
                            + "Wake Beacons with Crew Duty to stop the spread in a system. The Intel screen tracks "
                            + "every system we know is infected.", h, "bombard the spores", "tactical bombardment",
                            "Wake Beacons");
                    o.addOption("Understood", "close");
                    break;
                case 1:
                    t.addPara("Science section flags something on %s: a faint green film creeping across the day "
                            + "side. It was not there when we came through the rift.", GREEN, extra == null ? sys : extra);
                    t.addPara("The chief calls it sensor damage from the jump, but doesn't sound sure. Back home we saw "
                            + "that color on every world the Pale Wake took.");
                    t.addPara("This galaxy has never seen the Wake. Nobody here knows us, or what we fled. We repair, "
                            + "we finish the first beacon, and we find a way home.");
                    o.addOption("Keep watching it", "close");
                    break;
                case 2:
                    t.addPara("It is not sensor damage. %s is under the bloom now.", GREEN,
                            "Every planet in " + sys);
                    t.addPara("A spore came through the rift with us, clinging to the hull, and it found new ground. At "
                            + "home the Wake took months to cover a system. Here it took two days.");
                    t.addPara("Commander, it is spreading faster than anything we fought at home. Whatever the jump did "
                            + "to us, it did to the spores too.", h, "faster than anything we fought at home");
                    o.addOption("Track the spread", "close");
                    break;
                case 3:
                    t.addPara("%s has lifted off one of the planets: a small drone, grown from the bloom. It circles the "
                            + "system and spreads the spores. It is not hunting us. Yet.", bad, "A spore ship");
                    t.addPara("At home the first ship was always followed by swarms. She can barely hold together, and "
                            + "the first beacon was never finished. We cannot fight this here. Stay clear of it.", h,
                            "Stay clear of it");
                    o.addOption("Keep our distance", "close");
                    break;
                case 4:
                    t.addPara("%s is dimming. At home a drained star took a year to die. This one has days. A green "
                            + "haze is eating its light.", bad, star);
                    t.addPara("We cannot save this system. But if the Wake gets loose in this galaxy, there will be "
                            + "nothing left to rebuild with and no way home.");
                    t.addPara("So we fight it here: build beacons, burn the spores off every world they touch, and keep "
                            + "it contained. Then we find our way back to the people we left behind.", h,
                            "build beacons", "burn the spores off");
                    o.addOption("Prepare", "close");
                    break;
                default:
                    t.addPara("%s is going. Its light is pouring inward, the corona folding into green veins. All hands, "
                            + "brace for the collapse.", bad, star);
                    t.addPara("Commander, one more thing. When this star goes dark, every navy in this galaxy will see "
                            + "it, and find a strange warship at its heart, bleeding the same signal as the spores. They "
                            + "will not ask where we came from. To them, we brought this.");
                    t.addPara("Let them think it. We know what is coming, and somebody has to stop it. From now on "
                            + "%s. Only shadow ports (free ports, and pirate or independent stations) will deal with us.",
                            bad, "every faction will shoot on sight");
                    t.addPara("The work starts here.", h);
                    o.addOption("Brace", "close");
                    break;
            }
            o.setShortcut("close", Keyboard.KEY_ESCAPE, false, false, false, true);
        }

        private void visual() {
            try {
                if (day == 3) {
                    for (CampaignFleetAPI f : system.getFleets()) {
                        if (WakeScript.isSwarm(f)) {
                            dialog.getVisualPanel().showFleetInfo("Spore Swarm", f, null, null);
                            return;
                        }
                    }
                }
                PlanetAPI target = system.getStar();
                if (day <= 2) {
                    for (PlanetAPI p : WakeState.planets(system)) {
                        if (day == 2 || p.getName().equals(extra)) {
                            target = p;
                            break;
                        }
                    }
                }
                if (target != null) dialog.getVisualPanel().showPlanetInfo(target);
            } catch (Throwable ignored) {
            }
        }

        public void optionSelected(String optionText, Object optionData) {
            dialog.dismiss();
            if (day == DAYS) finish(WakeState.get(), system, true);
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
}
