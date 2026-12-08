package com.tdso.supercapitals.combat;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.ShipAPI;
import com.fs.starfarer.api.combat.ShipSystemAIScript;
import com.fs.starfarer.api.combat.ShipSystemAPI;
import com.fs.starfarer.api.combat.ShipwideAIFlags;

/**
 * AI for the Flak Barrage: runs only while the ship AI flies the Citadel (autopilot, or a Citadel the
 * player is not flying). The logic lives in TdsoFlakBarrageStats.runAI, next to the barrage's state.
 */
public class TdsoFlakBarrageAI implements ShipSystemAIScript {

    private ShipAPI ship;
    private ShipSystemAPI system;
    private CombatEngineAPI engine;

    public void init(ShipAPI ship, ShipSystemAPI system, ShipwideAIFlags flags, CombatEngineAPI engine) {
        this.ship = ship;
        this.system = system;
        this.engine = engine;
    }

    public void advance(float amount, Vector2f missileDangerDir, Vector2f collisionDangerDir, ShipAPI target) {
        if (ship == null || system == null || engine == null || !ship.isAlive()) return;
        TdsoFlakBarrageStats.runAI(engine, ship, system, amount);
    }
}
