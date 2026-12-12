package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.impl.campaign.ids.Terrain;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.ui.CitadelLog;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A drained star collapses into a darkstar. Nothing is removed (missions, contacts and the story stay
 * safe): the star turns black with green veins, the system goes dark, spore masses gather in an asteroid
 * belt, and every clean system within SUPERNOVA_RANGE_LY is seeded. Purge every planet and install a beacon
 * and the star relights over RELIGHT_DAYS.
 */
public final class Darkstar {

    private Darkstar() {
    }

    public static final Color DARK_LIGHT = new Color(40, 60, 45);

    public static boolean isDark(StarSystemAPI s) {
        return s != null && WakeState.get().darkstars().containsKey(s.getId());
    }

    static List<PlanetAPI> stars(StarSystemAPI s) {
        List<PlanetAPI> out = new ArrayList<>();
        if (s.getStar() != null) out.add(s.getStar());
        if (s.getSecondary() != null) out.add(s.getSecondary());
        if (s.getTertiary() != null) out.add(s.getTertiary());
        return out;
    }

    /**
     * Collapses the system's star(s). blast: play the flash and shockwave and hurt a player fleet inside.
     * seedNeighbors: seed every clean system within range.
     */
    public static void collapse(WakeState st, StarSystemAPI s, boolean blast, boolean seedNeighbors) {
        collapse(st, s, blast, seedNeighbors, blast);
    }

    /** As above; hurtPlayer false plays the blast without damaging the player's fleet. */
    public static void collapse(WakeState st, StarSystemAPI s, boolean blast, boolean seedNeighbors, boolean hurtPlayer) {
        collapse(st, s, blast, seedNeighbors, hurtPlayer, false);
    }

    /** As above; groundZero marks the arrival system's collapse (the one that turns every faction hostile). */
    public static void collapse(WakeState st, StarSystemAPI s, boolean blast, boolean seedNeighbors, boolean hurtPlayer,
                                boolean groundZero) {
        if (s == null || st.darkstars().containsKey(s.getId())) return;
        WakeState.DarkInfo d = new WakeState.DarkInfo();
        d.systemId = s.getId();
        d.originalLight = s.getLightColor() == null ? Color.WHITE.getRGB() : s.getLightColor().getRGB();
        for (PlanetAPI star : stars(s)) {
            d.originalTypes.put(star.getId(), star.getTypeId());
            d.looks().put(star.getId(), StarLook.capture(star.getSpec()));
            darken(star);
        }
        s.setLightColor(DARK_LIGHT);
        addRocks(st, s, d);
        d.blastAge = blast ? 0f : -1f;
        st.darkstars().put(s.getId(), d);
        WakeState.SysInfo info = st.systems.get(s.getId());
        if (info != null) {
            info.drainDays = 0f;
            info.alert1 = false;
            info.alert2 = false;
        }

        int seeded = 0;
        List<String> seededNames = new ArrayList<>();
        if (seedNeighbors) {
            for (StarSystemAPI o : Global.getSector().getStarSystems()) {
                if (o == s || o.getStar() == null || o.hasTag(Tags.THEME_HIDDEN)) continue;
                if (Misc.getDistanceLY(s.getLocation(), o.getLocation()) > WakeConfig.SUPERNOVA_RANGE_LY) continue;
                if (st.hasBeacon(o) || st.stage(o) > 0) continue;
                List<PlanetAPI> ps = WakeState.planets(o);
                if (ps.isEmpty()) continue;
                Collections.shuffle(ps, st.rng());
                int n = WakeConfig.DARK_SEED_MIN + st.rng().nextInt(WakeConfig.DARK_SEED_MAX - WakeConfig.DARK_SEED_MIN + 1);
                boolean any = false;
                for (int i = 0; i < n && i < ps.size(); i++) any |= st.infect(ps.get(i), "darkstar collapse in " + s.getName());
                if (any) {
                    seeded++;
                    seededNames.add(o.getName());
                }
            }
        }

        CampaignFleetAPI pf = Global.getSector().getPlayerFleet();
        if (blast && hurtPlayer && pf != null && pf.getContainingLocation() == s) {
            for (com.fs.starfarer.api.fleet.FleetMemberAPI m : pf.getFleetData().getMembersListCopy()) {
                m.getRepairTracker().setCR(Math.min(m.getRepairTracker().getCR(), 0.05f));
                m.getStatus().applyHullFractionDamage(0.3f);
            }
        }
        if (blast) {
            String text = s.getName() + "'s star collapsed into a darkstar. The system has gone dark"
                    + (seeded > 0 ? ", and spores swept into " + seeded + " nearby system" + (seeded == 1 ? "" : "s") : "")
                    + ".";
            CitadelLog.post(text, Misc.getNegativeHighlightColor());
            Global.getSector().getCampaignUI().addMessage(text, Misc.getNegativeHighlightColor());
        }
        st.supernovas++;
        DarkstarCollapseIntel.report(s, seededNames, groundZero);
        Global.getLogger(Darkstar.class).info("tdso wake: " + s.getName() + " collapsed into a darkstar, seeded "
                + seeded + " systems, blast " + blast);
    }

    /** A belt of spore masses around the star: vanilla asteroids (they hit ships as usual), tinted by the overlay. */
    static void addRocks(WakeState st, StarSystemAPI s, WakeState.DarkInfo d) {
        PlanetAPI star = s.getStar();
        if (star == null) return;
        float r = star.getRadius() * 2f + 1400f + st.rng().nextFloat() * 800f;
        Set<SectorEntityToken> before = new HashSet<>(s.getAsteroids());
        SectorEntityToken belt = s.addAsteroidBelt(star, 90, r, 400f, 160f, 260f, Terrain.ASTEROID_BELT, "Spore Drift");
        d.rockIds.add(belt.getId());
        SectorEntityToken ring = s.addRingBand(star, "misc", "rings_dust0", 256f, 1, new Color(90, 200, 100, 140),
                256f, r, 220f, null, null);
        if (ring != null) d.rockIds.add(ring.getId());
        for (SectorEntityToken a : s.getAsteroids()) {
            if (before.contains(a)) continue;
            a.addTag(WakeConfig.ROCK_TAG);
        }
    }

    /** Daily: a cured darkstar system (no infected planet, beacon in place) slowly relights. */
    static void daily(WakeState st) {
        for (WakeState.DarkInfo d : new ArrayList<>(st.darkstars().values())) {
            StarSystemAPI s = WakeState.system(d.systemId);
            if (s == null) {
                st.darkstars().remove(d.systemId);
                continue;
            }
            WakeState.SysInfo info = st.systems.get(s.getId());
            boolean clean = info == null || info.infected.isEmpty();
            if (!clean || !st.hasBeacon(s)) continue;
            float before = d.relight;
            d.relight = Math.min(1f, d.relight + 1f / WakeConfig.RELIGHT_DAYS);
            if (before == 0f) {
                WakeScript.alert(s.getName() + "'s darkstar is stirring: with no spores left and a beacon in place, "
                        + "the star has begun to relight.");
            }
            Color dark = DARK_LIGHT, orig = new Color(d.originalLight);
            s.setLightColor(mix(dark, orig, d.relight));
            if (d.relight >= 1f) relight(st, s, d);
        }
    }

    static void relight(WakeState st, StarSystemAPI s, WakeState.DarkInfo d) {
        for (Map.Entry<String, String> e : d.originalTypes.entrySet()) {
            SectorEntityToken star = Global.getSector().getEntityById(e.getKey());
            if (star instanceof PlanetAPI) {
                PlanetAPI p = (PlanetAPI) star;
                StarLook look = d.looks().get(p.getId());
                try {
                    if (WakeConfig.DARKSTAR_TYPE.equals(p.getTypeId())) p.changeType(e.getValue(), null);
                    if (look != null) look.restore(p.getSpec());
                    p.applySpecChanges();
                    p.setLightColorOverrideIfStar(new Color(d.originalLight));
                } catch (Throwable ex) {
                    Global.getLogger(Darkstar.class).warn("tdso wake: could not relight " + p.getName(), ex);
                }
            }
        }        s.setLightColor(new Color(d.originalLight));
        for (String id : d.rockIds) {
            SectorEntityToken t = Global.getSector().getEntityById(id);
            if (t != null && t.getContainingLocation() != null) t.getContainingLocation().removeEntity(t);
        }
        for (SectorEntityToken a : new ArrayList<>(s.getAsteroids())) {
            if (a.hasTag(WakeConfig.ROCK_TAG)) s.removeEntity(a);
        }
        st.darkstars().remove(s.getId());
        String text = s.getName() + "'s star burns again. The darkstar is gone.";
        CitadelLog.post(text, Misc.getPositiveHighlightColor());
        Global.getSector().getCampaignUI().addMessage(text, Misc.getPositiveHighlightColor());
    }

    /** Gives a star the darkstar look by editing its own spec (changeType to a mod star type breaks the spec). */
    static void darken(PlanetAPI star) {
        try {
            StarLook.applyDark(star.getSpec());
            star.applySpecChanges();
            star.setLightColorOverrideIfStar(DARK_LIGHT);
        } catch (Throwable ex) {
            Global.getLogger(Darkstar.class).warn("tdso wake: could not darken " + star.getName(), ex);
        }
    }

    /**
     * Once per game load, from WakeScript: re-applies the darkstar look. Repairs stars from the test build that
     * used changeType (their spec was lost): change them back to their real type first.
     */
    public static void refreshAll() {
        WakeState st = WakeState.peek();
        if (st == null) return;
        for (WakeState.DarkInfo d : st.darkstars().values()) {
            for (Map.Entry<String, String> e : d.originalTypes.entrySet()) {
                SectorEntityToken ent = Global.getSector().getEntityById(e.getKey());
                if (!(ent instanceof PlanetAPI)) continue;
                PlanetAPI star = (PlanetAPI) ent;
                try {
                    if (WakeConfig.DARKSTAR_TYPE.equals(star.getTypeId())) star.changeType(e.getValue(), null);
                    if (!d.looks().containsKey(star.getId()) && star.getSpec() != null) {
                        d.looks().put(star.getId(), StarLook.capture(star.getSpec()));
                    }
                } catch (Throwable ex) {
                    Global.getLogger(Darkstar.class).warn("tdso wake: could not repair " + star.getName(), ex);
                    continue;
                }
                darken(star);
            }
        }
    }

    /** A star's look before it went dark, to put back when it relights. */
    public static class StarLook {
        public String texture, coronaTexture;
        public int planetColor, atmosphereColor, coronaColor, iconColor;
        public float atmosphereThickness, atmosphereThicknessMin, coronaSize;

        static StarLook capture(com.fs.starfarer.api.campaign.PlanetSpecAPI s) {
            StarLook l = new StarLook();
            l.texture = s.getTexture();
            l.coronaTexture = s.getCoronaTexture();
            l.planetColor = s.getPlanetColor().getRGB();
            l.atmosphereColor = s.getAtmosphereColor().getRGB();
            l.coronaColor = s.getCoronaColor() == null ? Color.WHITE.getRGB() : s.getCoronaColor().getRGB();
            l.iconColor = s.getIconColor() == null ? Color.WHITE.getRGB() : s.getIconColor().getRGB();
            l.atmosphereThickness = s.getAtmosphereThickness();
            l.atmosphereThicknessMin = s.getAtmosphereThicknessMin();
            l.coronaSize = s.getCoronaSize();
            return l;
        }

        static void applyDark(com.fs.starfarer.api.campaign.PlanetSpecAPI s) {
            s.setTexture("graphics/planets/tdso_darkstar.jpg");
            s.setPlanetColor(new Color(105, 130, 110, 255));   // darkens the whole disk; the veins stay visible
            s.setAtmosphereColor(new Color(110, 220, 110, 150));
            s.setAtmosphereThickness(0.12f);
            s.setAtmosphereThicknessMin(14f);
            s.setCoronaColor(new Color(70, 190, 90, 55));
            s.setCoronaSize(2.6f);
            s.setIconColor(new Color(90, 200, 100, 255));
        }

        void restore(com.fs.starfarer.api.campaign.PlanetSpecAPI s) {
            s.setTexture(texture);
            if (coronaTexture != null) s.setCoronaTexture(coronaTexture);
            s.setPlanetColor(new Color(planetColor, true));
            s.setAtmosphereColor(new Color(atmosphereColor, true));
            s.setAtmosphereThickness(atmosphereThickness);
            s.setAtmosphereThicknessMin(atmosphereThicknessMin);
            s.setCoronaColor(new Color(coronaColor, true));
            s.setCoronaSize(coronaSize);
            s.setIconColor(new Color(iconColor, true));
        }
    }
    static Color mix(Color a, Color b, float t) {
        return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }
}
