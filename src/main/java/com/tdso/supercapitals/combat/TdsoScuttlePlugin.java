package com.tdso.supercapitals.combat;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.DamageType;
import com.fs.starfarer.api.combat.DamagingProjectileAPI;
import com.fs.starfarer.api.combat.MissileAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;
import org.lwjgl.input.Keyboard;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * Scuttle: the Citadel's reactors and nuclear magazines are set to go up together. Press the scuttle key
 * (default K) twice within two seconds to start a 60-second countdown; press it once more to stand down.
 * At zero the blast covers about a quarter of the battle map: everything near her is destroyed, friend or
 * foe, and damage falls off toward the edge. The Citadel herself is lost, which leaves her wreck in the
 * campaign as usual. Works whether or not you are piloting her; the AI never uses it.
 */
public class TdsoScuttlePlugin extends BaseEveryFrameCombatPlugin {

    public static final float BUILD_SECONDS = 60f;
    public static final float CONFIRM_SECONDS = 2f;
    /** Inside this share of the radius the blast is at full strength. */
    public static final float CORE_FRACTION = 0.4f;
    public static final float MIN_RADIUS = 3000f;
    /** Total damage to a ship at full strength, spread over several hits; enough for anything. */
    public static final float FULL_DAMAGE = 600000f;
    private static final int HITS_PER_SHIP = 6;
    private static final String SETTINGS_KEY = "tdso_scuttleKey";
    private static final Object STATUS_KEY = new Object();

    private CombatEngineAPI engine;
    private ShipAPI armed;
    private float timeLeft = -1f;
    private float confirmUntil = -1f;
    private int lastShown = -1;
    private int key = Keyboard.KEY_K;

    @Override
    public void init(CombatEngineAPI engine) {
        this.engine = engine;
        try {
            int k = Global.getSettings().getInt(SETTINGS_KEY);
            if (k > 0) key = k;
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void processInputPreCoreControls(float amount, List<InputEventAPI> events) {
        if (engine == null || events == null) return;
        for (InputEventAPI e : events) {
            if (e.isConsumed() || !e.isKeyDownEvent() || e.getEventValue() != key) continue;
            e.consume();
            onKey();
        }
    }

    private void onKey() {
        float now = engine.getTotalElapsedTime(true);
        if (armed != null) {
            message("Scuttle aborted. The " + name(armed) + "'s reactors stand down.", Misc.getPositiveHighlightColor());
            cancel();
            return;
        }
        ShipAPI c = findCitadel();
        if (c == null) return; // no Citadel of ours on the field: leave the key alone
        if (now <= confirmUntil) {
            armed = c;
            timeLeft = BUILD_SECONDS;
            lastShown = -1;
            confirmUntil = -1f;
            message("SCUTTLE ARMED. The " + name(c) + " detonates in " + (int) BUILD_SECONDS
                    + " seconds. Everything near her will be destroyed. Press " + Keyboard.getKeyName(key)
                    + " to abort.", Misc.getNegativeHighlightColor());
            Global.getSoundPlayer().playUISound("cr_allied_critical", 1f, 1f);
            Global.getLogger(TdsoScuttlePlugin.class).info("tdso: scuttle armed");
        } else {
            confirmUntil = now + CONFIRM_SECONDS;
            message("Scuttle the " + name(c) + "? Press " + Keyboard.getKeyName(key) + " again within "
                    + (int) CONFIRM_SECONDS + " seconds to start the " + (int) BUILD_SECONDS + "-second countdown.",
                    Misc.getHighlightColor());
        }
    }

    @Override
    public void advance(float amount, List<InputEventAPI> events) {
        if (engine == null || armed == null || engine.isPaused()) return;
        if (!armed.isAlive() || armed.isHulk() || armed.isRetreating() || !engine.isEntityInPlay(armed)) {
            message("Scuttle countdown lost: the " + name(armed) + " is no longer in the fight.", Misc.getGrayColor());
            cancel();
            return;
        }
        timeLeft -= amount;
        int secs = (int) Math.ceil(Math.max(0f, timeLeft));
        if (armed == engine.getPlayerShip()) {
            engine.maintainStatusForPlayerShip(STATUS_KEY, "graphics/icons/hullsys/damper_field.png", "SCUTTLE",
                    secs + " seconds to detonation", true);
        }
        if (secs != lastShown && (secs % 10 == 0 || secs <= 5)) {
            lastShown = secs;
            if (secs > 0) {
                engine.addFloatingText(armed.getLocation(), "SCUTTLE " + secs, 60f, Color.RED, armed, 1f, 0.5f);
                if (secs <= 30 && secs % 10 == 0) {
                    message("Scuttle: " + secs + " seconds.", Misc.getNegativeHighlightColor());
                }
                if (secs == 10) Global.getSoundPlayer().playUISound("gate_explosion_windup", 1f, 1f);
            }
        }
        if (timeLeft <= 0f) detonate();
    }

    private void detonate() {
        ShipAPI c = armed;
        cancel();
        Vector2f at = new Vector2f(c.getLocation());
        float radius = blastRadius();
        float core = radius * CORE_FRACTION;
        Global.getLogger(TdsoScuttlePlugin.class).info("tdso: scuttle detonated, radius " + (int) radius);

        // Several warheads going off at once.
        engine.addSmoothParticle(at, new Vector2f(), radius * 2f, 1f, 2.5f, new Color(255, 245, 230, 255));
        engine.addSmoothParticle(at, new Vector2f(), radius, 1f, 4f, new Color(255, 180, 90, 255));
        engine.spawnExplosion(at, new Vector2f(), new Color(255, 200, 120, 255), core * 1.5f, 5f);
        for (int i = 0; i < 8; i++) {
            Vector2f p = Misc.getPointWithinRadius(at, c.getCollisionRadius() + 600f);
            engine.spawnExplosion(p, new Vector2f(), new Color(255, 120 + (int) (Math.random() * 100), 60, 255),
                    1500f + (float) Math.random() * 1500f, 3f + (float) Math.random() * 2f);
        }
        Global.getSoundPlayer().playUISound("gate_explosion", 1f, 1f);
        Global.getSoundPlayer().playSound("system_orion_device_explosion", 0.5f, 1f, at, new Vector2f());

        for (ShipAPI s : new ArrayList<>(engine.getShips())) {
            if (s == c || s.isHulk()) continue;
            float dist = Misc.getDistance(at, s.getLocation()) - s.getCollisionRadius();
            if (dist > radius) continue;
            float f = strength(Math.max(0f, dist), core, radius);
            if (s.isPhased() && s.getPhaseCloak() != null) s.getPhaseCloak().deactivate();
            float each = FULL_DAMAGE * f / HITS_PER_SHIP;
            for (int i = 0; i < HITS_PER_SHIP; i++) {
                Vector2f p = i == 0 ? nearSide(s, at) : Misc.getPointWithinRadius(s.getLocation(), s.getCollisionRadius() * 0.6f);
                engine.applyDamage(s, p, each, DamageType.HIGH_EXPLOSIVE, each * 0.5f, true, false, c, false);
            }
            Vector2f push = Misc.getUnitVector(at, s.getLocation());
            push.scale(400f * f);
            Vector2f.add(s.getVelocity(), push, s.getVelocity());
        }
        for (MissileAPI m : new ArrayList<>(engine.getMissiles())) {
            if (Misc.getDistance(at, m.getLocation()) <= radius) {
                engine.applyDamage(m, m.getLocation(), 100000f, DamageType.HIGH_EXPLOSIVE, 0f, true, false, c, false);
            }
        }
        for (DamagingProjectileAPI p : new ArrayList<>(engine.getProjectiles())) {
            if (!(p instanceof MissileAPI) && Misc.getDistance(at, p.getLocation()) <= radius) engine.removeEntity(p);
        }

        // She goes with it.
        if (c.isPhased() && c.getPhaseCloak() != null) c.getPhaseCloak().deactivate();
        for (int i = 0; i < HITS_PER_SHIP; i++) {
            Vector2f p = Misc.getPointWithinRadius(c.getLocation(), c.getCollisionRadius() * 0.5f);
            engine.applyDamage(c, p, 10000000f, DamageType.HIGH_EXPLOSIVE, 0f, true, false, c, false);
        }
        message("The " + name(c) + " is gone.", Misc.getNegativeHighlightColor());
    }

    /** About a quarter of the map's area. */
    private float blastRadius() {
        float area = engine.getMapWidth() * engine.getMapHeight();
        return Math.max(MIN_RADIUS, (float) Math.sqrt(area / (4f * Math.PI)));
    }

    /** 1 inside the core, falling off (squared) to 0 at the edge. */
    private static float strength(float dist, float core, float radius) {
        if (dist <= core) return 1f;
        float t = 1f - (dist - core) / Math.max(1f, radius - core);
        return Math.max(0f, t * t);
    }

    private static Vector2f nearSide(ShipAPI s, Vector2f from) {
        Vector2f dir = Misc.getUnitVector(s.getLocation(), from);
        dir.scale(s.getCollisionRadius() * 0.7f);
        return Vector2f.add(s.getLocation(), dir, null);
    }

    private ShipAPI findCitadel() {
        ShipAPI player = engine.getPlayerShip();
        if (isOurCitadel(player)) return player;
        for (ShipAPI s : engine.getShips()) {
            if (isOurCitadel(s)) return s;
        }
        return null;
    }

    private static boolean isOurCitadel(ShipAPI s) {
        return s != null && s.getOwner() == 0 && s.isAlive() && !s.isHulk() && !s.isFighter()
                && s.getHullSpec() != null && CitadelOps.HULL_ID.equals(s.getHullSpec().getBaseHullId());
    }

    private static String name(ShipAPI s) {
        if (s.getFleetMember() != null && s.getFleetMember().getShipName() != null) return s.getFleetMember().getShipName();
        return "Citadel";
    }

    private void cancel() {
        armed = null;
        timeLeft = -1f;
        lastShown = -1;
    }

    private void message(String text, Color color) {
        try {
            engine.getCombatUI().addMessage(1, color, text);
        } catch (Throwable ignored) {
        }
    }
}
