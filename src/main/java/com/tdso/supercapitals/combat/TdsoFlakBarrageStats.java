package com.tdso.supercapitals.combat;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.json.JSONObject;
import org.lwjgl.input.Mouse;
import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.combat.DamageType;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatEntityAPI;
import com.fs.starfarer.api.combat.DamagingProjectileAPI;
import com.fs.starfarer.api.combat.MissileAPI;
import com.fs.starfarer.api.combat.MutableShipStatsAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipCommand;
import com.fs.starfarer.api.combat.ShipSystemAPI;
import com.fs.starfarer.api.combat.WeaponAPI.WeaponType;
import com.fs.starfarer.api.impl.combat.BaseShipSystemScript;
import com.fs.starfarer.api.loading.WeaponSlotAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * Flak Barrage: the Citadel's right-click system. While the button is held, a stream of flak shells
 * pours toward the cursor from the hidden SYSTEM slots on the side of the hull that faces it. Each shell
 * bursts on any missile or fighter it passes, and otherwise bursts near the aim point, so holding the
 * button over a missile lane hangs a wall of flak across it. Letting go stops the barrage.
 *
 * Flak only: bursts damage missiles and fighters and can knock enemy ballistic shells out of the sky
 * (shellKillChance each). Shells fly with collision class NONE, so ships, shields and stations are
 * never hit.
 *
 * It fires from a magazine of magazineSeconds of continuous fire that refills while the barrage is off.
 * Running it dry locks it out for emptyCooldown seconds.
 *
 * An AI-flown Citadel (on autopilot, or not the player's ship) opens fire on its own when enough hostile
 * missiles or fighters close in, aiming at the thickest knot of them: TdsoFlakBarrageAI calls runAI.
 * (The system must have an AI script: the ship AI calls the right-click system's AI every frame and
 * crashes on aiType NONE.)
 *
 * runScriptWhileIdle is set, so apply() runs every frame: it refills the magazine and bursts shells
 * still in flight after the barrage stops.
 */
public class TdsoFlakBarrageStats extends BaseShipSystemScript {

    public static final String WEAPON_ID = "tdso_barrage_flak";
    private static final String DATA_KEY = "tdso_flakBarrage";
    private static final Object STATUS_KEY = new Object();
    private static final String ICON = "graphics/icons/hullsys/canister_flak.png";
    private static final float MIN_BURST = 250f;    // never burst on top of the hull
    private static final float FUSE = 45f;          // a shell bursts this close to a missile or fighter
    private static final float CORE = 45f;          // full damage within this of a burst
    private static final float RADIUS = 85f;        // half damage out to this; ballistic shells caught here
    private static final float SLOT_ARC = 70f;      // slots fire at targets within this far of their facing
    private static final float AI_CHECK = 0.25f;
    private static final float AI_QUIET = 1.5f;     // AI stops this long after the last threat leaves
    private static final Color FLASH = new Color(255, 110, 60, 255);
    private static final Color BURST = new Color(255, 90, 40, 160);

    // --- tuning, from tdso_flakBarrage in settings.json ---
    private static boolean loaded;
    private static float range = 1400f, rate = 24f, spread = 8f, jitter = 150f;
    private static float magazine = 45f, refill = 60f, emptyCooldown = 8f;
    private static int aiMissiles = 3, aiFighters = 6;
    private static float shellKillChance = 0.5f;

    private static void load() {
        if (loaded) return;
        loaded = true;
        try {
            JSONObject j = Global.getSettings().getJSONObject("tdso_flakBarrage");
            range = (float) j.optDouble("range", range);
            rate = (float) j.optDouble("shellsPerSecond", rate);
            spread = (float) j.optDouble("spread", spread);
            jitter = (float) j.optDouble("burstJitter", jitter);
            magazine = Math.max(1f, (float) j.optDouble("magazineSeconds", magazine));
            refill = Math.max(1f, (float) j.optDouble("refillSeconds", refill));
            emptyCooldown = (float) j.optDouble("emptyCooldown", emptyCooldown);
            aiMissiles = j.optInt("aiMissiles", aiMissiles);
            aiFighters = j.optInt("aiFighters", aiFighters);
            shellKillChance = (float) j.optDouble("shellKillChance", shellKillChance);
        } catch (Exception e) {
            Global.getLogger(TdsoFlakBarrageStats.class).warn("tdso_flakBarrage settings unreadable, using defaults", e);
        }
    }

    /** Per-ship state, kept in the ship's custom data for the length of the battle. */
    static class Barrage {
        float mag = magazine;
        float shotClock;
        int shots;
        int bursts;
        float aiClock;
        float aiQuiet;
        Vector2f aiAim;
        boolean wasFiring;
        boolean logShot;
        boolean aiStarted;      // the AI switched it on (autopilot); the player has not taken over
        List<WeaponSlotAPI> slots;
        final List<Shell> shells = new ArrayList<Shell>();
    }

    private static class Shell {
        final DamagingProjectileAPI proj;
        final Vector2f from;
        final float burstAt;
        Shell(DamagingProjectileAPI proj, Vector2f from, float burstAt) {
            this.proj = proj; this.from = from; this.burstAt = burstAt;
        }
    }

    public void apply(MutableShipStatsAPI stats, String id, State state, float effectLevel) {
        if (!(stats.getEntity() instanceof ShipAPI)) return;
        ShipAPI ship = (ShipAPI) stats.getEntity();
        CombatEngineAPI engine = Global.getCombatEngine();
        if (engine == null) return;
        ShipSystemAPI sys = ship.getPhaseCloak();
        if (sys == null) return;
        load();
        Barrage b = barrage(ship);
        float dt = engine.getElapsedInLastFrame();
        // The player's own ship aims at the cursor whenever right-click is held, autopilot or not, and
        // letting go stops it. Only a barrage the AI started (autopilot, or any other Citadel) runs on its
        // own; holding right-click takes it over.
        boolean playerShip = ship == engine.getPlayerShip();
        boolean held = playerShip && Mouse.isButtonDown(1);
        if (held || state == State.OUT || state == State.COOLDOWN) b.aiStarted = false;
        boolean manual = playerShip && !b.aiStarted;

        if (!ship.isAlive() || ship.isHulk()) {
            burstShells(engine, ship, b);
            return;
        }

        if (state == State.ACTIVE && !b.wasFiring) {
            Global.getLogger(TdsoFlakBarrageStats.class).info("tdso: flak barrage on, aimed by "
                    + (held ? "the cursor" : "the AI") + " (player ship " + playerShip + ", autopilot "
                    + engine.isUIAutopilotOn() + "), " + b.slots.size() + " flak slots, magazine "
                    + Math.round(100f * b.mag / magazine) + "%");
            b.logShot = true;
        }
        b.wasFiring = state == State.ACTIVE;
        if (state == State.ACTIVE) {
            if (manual && !held) {
                sys.deactivate();                       // button released
            } else {
                Vector2f aim = held ? ship.getMouseTarget() : b.aiAim;
                if (aim == null) {                      // nothing picked yet: straight ahead
                    aim = Misc.getUnitVectorAtDegreeAngle(ship.getFacing());
                    aim.scale(range * 0.7f);
                    Vector2f.add(aim, ship.getLocation(), aim);
                }
                fire(engine, ship, b, aim, dt);
                b.mag -= dt;
                if (b.mag <= 0f) {
                    b.mag = 0f;
                    sys.deactivate();
                    sys.setCooldownRemaining(emptyCooldown);
                }
            }
        } else if (state == State.IDLE || state == State.COOLDOWN) {
            b.mag = Math.min(magazine, b.mag + dt * magazine / refill);
        }

        burstShells(engine, ship, b);

        if (ship == engine.getPlayerShip()) {
            int pct = Math.round(100f * b.mag / magazine);
            engine.maintainStatusForPlayerShip(STATUS_KEY, ICON, "Flak Barrage",
                    "magazine " + pct + "%" + (state == State.ACTIVE ? " - firing" : ""), b.mag <= 0f);
        }
    }

    static Barrage barrage(ShipAPI ship) {
        Object o = ship.getCustomData().get(DATA_KEY);
        if (o instanceof Barrage) return (Barrage) o;
        Barrage b = new Barrage();
        b.slots = new ArrayList<WeaponSlotAPI>();
        for (WeaponSlotAPI s : ship.getHullSpec().getAllWeaponSlotsCopy()) {
            if (s.isSystemSlot()) b.slots.add(s);
        }
        ship.setCustomData(DATA_KEY, b);
        return b;
    }

    // --- firing ---------------------------------------------------------------------

    private static void fire(CombatEngineAPI engine, ShipAPI ship, Barrage b, Vector2f aim, float dt) {
        b.shotClock += dt * rate;
        while (b.shotClock >= 1f) {
            b.shotClock -= 1f;
            fireOne(engine, ship, b, aim);
        }
    }

    private static void fireOne(CombatEngineAPI engine, ShipAPI ship, Barrage b, Vector2f aim) {
        // Slots on the side of the hull facing the aim point; if none face it, the nearest one.
        List<WeaponSlotAPI> facing = new ArrayList<WeaponSlotAPI>();
        WeaponSlotAPI nearest = null;
        float best = Float.MAX_VALUE;
        for (WeaponSlotAPI s : b.slots) {
            Vector2f loc = s.computePosition(ship);
            float toAim = Misc.getAngleInDegrees(loc, aim);
            if (Math.abs(Misc.getAngleDiff(ship.getFacing() + s.getAngle(), toAim)) <= SLOT_ARC) facing.add(s);
            float d = Misc.getDistance(loc, aim);
            if (d < best) { best = d; nearest = s; }
        }
        WeaponSlotAPI slot = facing.isEmpty() ? nearest : facing.get((int) (Math.random() * facing.size()));
        Vector2f loc;
        if (slot != null) {
            loc = slot.computePosition(ship);
        } else {                                        // no SYSTEM slots: fire from inside the hull edge
            loc = Misc.getUnitVectorAtDegreeAngle(Misc.getAngleInDegrees(ship.getLocation(), aim));
            loc.scale(ship.getCollisionRadius() * 0.4f);
            Vector2f.add(loc, ship.getLocation(), loc);
        }

        float dist = Math.max(MIN_BURST, Math.min(range, Misc.getDistance(loc, aim)));
        float burstAt = dist + (float) (Math.random() * 2 - 1) * jitter;
        burstAt = Math.max(MIN_BURST, Math.min(range, burstAt));
        float angle = Misc.getAngleInDegrees(loc, aim) + (float) (Math.random() * 2 - 1) * spread;

        CombatEntityAPI e = engine.spawnProjectile(ship, null, WEAPON_ID, loc, angle, ship.getVelocity());
        if (e instanceof DamagingProjectileAPI) {
            b.shells.add(new Shell((DamagingProjectileAPI) e, new Vector2f(loc), burstAt));
        }
        if (b.logShot) {
            b.logShot = false;
            Global.getLogger(TdsoFlakBarrageStats.class).info("tdso: first barrage shell " + (e == null ? "FAILED to spawn"
                    : e.getClass().getSimpleName()) + " at " + loc + " toward " + aim + ", bursts at " + (int) burstAt);
        }
        engine.addSmoothParticle(loc, ship.getVelocity(), 70f, 1f, 0.15f, FLASH);
        if (b.shots++ % 3 == 0) {
            Global.getSoundPlayer().playSound("flak_fire", 0.9f + (float) Math.random() * 0.2f, 0.6f,
                    loc, ship.getVelocity());
        }
    }

    /**
     * Each frame, for every shell in flight: burst it if an enemy missile or fighter is within FUSE, or once
     * it has flown its distance. Shells collide with nothing (collision class NONE) and bursts are applied
     * here by hand, so the barrage never touches ships, shields or stations.
     */
    private static void burstShells(CombatEngineAPI engine, ShipAPI ship, Barrage b) {
        if (b.shells.isEmpty()) return;
        List<CombatEntityAPI> targets = new ArrayList<CombatEntityAPI>();
        for (MissileAPI m : engine.getMissiles()) {
            if (m.getOwner() != ship.getOwner() && !m.isFizzling()) targets.add(m);
        }
        for (ShipAPI f : engine.getShips()) {
            if (f.isFighter() && f.isAlive() && f.getOwner() != ship.getOwner() && f.getOwner() <= 1) targets.add(f);
        }
        Iterator<Shell> it = b.shells.iterator();
        while (it.hasNext()) {
            Shell s = it.next();
            DamagingProjectileAPI p = s.proj;
            if (p.isFading() || !engine.isEntityInPlay(p)) {
                it.remove();
                continue;
            }
            boolean near = false;
            for (CombatEntityAPI t : targets) {
                if (Misc.getDistance(p.getLocation(), t.getLocation()) <= FUSE + t.getCollisionRadius() * 0.5f) {
                    near = true;
                    break;
                }
            }
            if (near || Misc.getDistance(s.from, p.getLocation()) >= s.burstAt) {
                burst(engine, ship, b, new Vector2f(p.getLocation()), p.getDamageAmount(), targets);
                engine.removeEntity(p);
                it.remove();
            }
        }
    }

    /**
     * One flak burst: full damage to missiles and fighters within CORE, half out to RADIUS, and a chance to
     * knock each enemy ballistic shell in RADIUS out of the sky. Nothing else is touched.
     */
    private static void burst(CombatEngineAPI engine, ShipAPI ship, Barrage b, Vector2f at, float damage,
                              List<CombatEntityAPI> targets) {
        engine.spawnExplosion(at, new Vector2f(), BURST, RADIUS * 1.4f, 0.45f);
        engine.addHitParticle(at, new Vector2f(), RADIUS, 1f, 0.1f, FLASH);
        if (b.bursts++ % 2 == 0) {
            Global.getSoundPlayer().playSound("explosion_flak", 0.9f + (float) Math.random() * 0.2f, 0.7f, at, new Vector2f());
        }
        for (CombatEntityAPI t : targets) {
            if (t instanceof ShipAPI && !((ShipAPI) t).isAlive()) continue;
            float d = Misc.getDistance(at, t.getLocation()) - t.getCollisionRadius() * 0.5f;
            if (d > RADIUS) continue;
            float dmg = d <= CORE ? damage : damage * 0.5f;
            engine.applyDamage(t, t.getLocation(), dmg, DamageType.FRAGMENTATION, 0f, false, false, ship, false);
        }
        if (shellKillChance <= 0f) return;
        for (DamagingProjectileAPI p : engine.getProjectiles()) {
            if (p instanceof MissileAPI || p.getOwner() == ship.getOwner() || p.isFading()) continue;
            if (p.getWeapon() == null || p.getWeapon().getType() != WeaponType.BALLISTIC) continue;
            if (Misc.getDistance(at, p.getLocation()) > RADIUS) continue;
            if (Math.random() >= shellKillChance) continue;
            engine.addHitParticle(p.getLocation(), new Vector2f(), 30f, 1f, 0.15f, FLASH);
            engine.removeEntity(p);
        }
    }

    // --- AI ---------------------------------------------------------------------------

    /** Called every frame by TdsoFlakBarrageAI while the AI flies the ship. */
    static void runAI(CombatEngineAPI engine, ShipAPI ship, ShipSystemAPI sys, float dt) {
        if (ship == engine.getPlayerShip() && Mouse.isButtonDown(1)) return;   // the player is aiming it
        load();
        Barrage b = barrage(ship);
        b.aiClock -= dt;
        if (b.aiClock > 0f) return;
        b.aiClock = AI_CHECK;

        int missiles = 0, fighters = 0;
        List<Vector2f> threats = new ArrayList<Vector2f>();
        for (MissileAPI m : engine.getMissiles()) {
            if (m.getOwner() == ship.getOwner() || m.isFizzling() || m.isFlare()) continue;
            if (Misc.getDistance(ship.getLocation(), m.getLocation()) > range) continue;
            missiles++;
            threats.add(m.getLocation());
        }
        for (ShipAPI s : engine.getShips()) {
            if (!s.isFighter() || !s.isAlive() || s.getOwner() == ship.getOwner() || s.getOwner() > 1) continue;
            if (Misc.getDistance(ship.getLocation(), s.getLocation()) > range) continue;
            fighters++;
            threats.add(s.getLocation());
        }
        Vector2f nearest = null;
        int bestCount = -1;
        float best = Float.MAX_VALUE;
        for (Vector2f t : threats) {
            int n = 0;
            for (Vector2f o : threats) if (Misc.getDistance(t, o) < 300f) n++;
            float d = Misc.getDistance(ship.getLocation(), t);
            if (n > bestCount || (n == bestCount && d < best)) { bestCount = n; best = d; nearest = t; }
        }

        boolean threat = nearest != null && (missiles >= aiMissiles || fighters >= aiFighters);
        if (threat) {
            b.aiAim = new Vector2f(nearest);
            b.aiQuiet = AI_QUIET;
            boolean ready = !sys.isOn() && !sys.isCoolingDown() && b.mag >= magazine * 0.25f;
            if (ready) {
                ship.giveCommand(ShipCommand.TOGGLE_SHIELD_OR_PHASE_CLOAK, null, 0);
                b.aiStarted = true;
            }
        } else {
            b.aiQuiet -= AI_CHECK;
            if (sys.isOn() && b.aiQuiet <= 0f) sys.deactivate();
        }
    }

    public void unapply(MutableShipStatsAPI stats, String id) {
    }

    public StatusData getStatusData(int index, State state, float effectLevel) {
        if (index == 0 && state == State.ACTIVE) return new StatusData("flak barrage firing", false);
        return null;
    }
}
