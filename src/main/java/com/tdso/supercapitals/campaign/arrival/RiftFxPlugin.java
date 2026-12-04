package com.tdso.supercapitals.campaign.arrival;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEngineLayers;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Draws the wormhole arrival: the rift (behind the fleets), and fire, smoke, sparks and debris
 * (above them). It only draws and simulates; {@link RiftArrival} drives it every frame through
 * {@link #step}, so it keeps running while the plugin's own advance would not.
 *
 * Particles are transient: a save made mid-sequence reloads with the rift but without them.
 */
public class RiftFxPlugin extends BaseCustomEntityPlugin {

    // Set by RiftArrival every frame. Saved, so a reload mid-sequence shows the rift in the same state.
    public float riftScale = 0f;      // 0..1 of full size
    public float riftAlpha = 0f;
    public float riftAngle = 0f;
    public float riftSize = 700f;     // world units at full size
    public float fireLevel = 0f;      // 0..1

    private transient List<Particle> glows;
    private transient List<Particle> smokes;
    private transient List<Particle> chunks;
    private transient Random rng;
    private transient float fireSpawn, smokeSpawn;
    private transient float time;
    private transient SpriteAPI sRift, sGlow, sSmoke;
    private transient SpriteAPI[] sDebris;

    private static final class Particle {
        float x, y, vx, vy, age, life, size, grow, angle, spin, drag, alpha;
        Color color;
        int sprite;
    }

    @Override
    public void init(SectorEntityToken entity, Object pluginParams) {
        super.init(entity, pluginParams);
        readResolve();
    }

    Object readResolve() {
        glows = new ArrayList<>();
        smokes = new ArrayList<>();
        chunks = new ArrayList<>();
        rng = new Random();
        return this;
    }

    private void ensure() {
        if (glows == null) readResolve();
        if (sRift == null) {
            sRift = Global.getSettings().getSprite("tdso_fx", "rift");
            sGlow = Global.getSettings().getSprite("tdso_fx", "glow");
            sSmoke = Global.getSettings().getSprite("tdso_fx", "smoke");
            sDebris = new SpriteAPI[]{Global.getSettings().getSprite("tdso_fx", "debris0"),
                    Global.getSettings().getSprite("tdso_fx", "debris1"),
                    Global.getSettings().getSprite("tdso_fx", "debris2")};
        }
    }

    @Override
    public float getRenderRange() {
        return 6000f;
    }

    private float rand(float a, float b) {
        return a + rng.nextFloat() * (b - a);
    }

    /** Move every particle and keep the fire going around the burning ship. */
    public void step(float dt, Vector2f shipLoc, Vector2f shipVel, float shipRadius) {
        ensure();
        time += dt;
        if (fireLevel > 0f && shipLoc != null) {
            float r = Math.max(30f, shipRadius);
            fireSpawn += dt * 45f * fireLevel;
            while (fireSpawn >= 1f) {
                fireSpawn -= 1f;
                Particle p = new Particle();
                float a = rand(0f, 6.2832f), d = (float) Math.sqrt(rng.nextFloat()) * r * 0.6f;
                p.x = shipLoc.x + (float) Math.cos(a) * d;
                p.y = shipLoc.y + (float) Math.sin(a) * d;
                p.vx = shipVel.x * 0.25f + rand(-15f, 15f);
                p.vy = shipVel.y * 0.25f + rand(-15f, 15f);
                p.life = rand(0.5f, 1.3f);
                p.size = rand(0.25f, 0.6f) * r;
                p.grow = -p.size * 0.4f;
                p.drag = 1.5f;
                p.alpha = 1f;
                p.color = rng.nextFloat() < 0.3f ? new Color(255, 230, 150) : new Color(255, (int) rand(90f, 150f), 40);
                glows.add(p);
            }
            smokeSpawn += dt * 14f * fireLevel;
            while (smokeSpawn >= 1f) {
                smokeSpawn -= 1f;
                Particle p = new Particle();
                float a = rand(0f, 6.2832f), d = (float) Math.sqrt(rng.nextFloat()) * r * 0.5f;
                p.x = shipLoc.x + (float) Math.cos(a) * d;
                p.y = shipLoc.y + (float) Math.sin(a) * d;
                // smoke trails behind the moving ship and spreads
                p.vx = -shipVel.x * 0.15f + rand(-12f, 12f);
                p.vy = -shipVel.y * 0.15f + rand(-12f, 12f);
                p.life = rand(2.5f, 4.5f);
                p.size = rand(0.5f, 0.9f) * r;
                p.grow = r * 0.6f;
                p.drag = 0.6f;
                p.alpha = rand(0.35f, 0.6f);
                p.angle = rand(0f, 360f);
                p.spin = rand(-20f, 20f);
                int g = (int) rand(25f, 55f);
                p.color = new Color(g, g, g);
                smokes.add(p);
            }
        }
        update(glows, dt);
        update(smokes, dt);
        update(chunks, dt);
    }

    private void update(List<Particle> list, float dt) {
        for (Iterator<Particle> it = list.iterator(); it.hasNext(); ) {
            Particle p = it.next();
            p.age += dt;
            if (p.age >= p.life) {
                it.remove();
                continue;
            }
            float k = (float) Math.exp(-p.drag * dt);
            p.vx *= k;
            p.vy *= k;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.size = Math.max(1f, p.size + p.grow * dt);
            p.spin *= k;
            p.angle += p.spin * dt;
        }
    }

    /**
     * Throw wreckage out of the rift: hull fragments that slow to a drift, and a spray of sparks.
     * Angles in degrees, 0 = +x.
     */
    public void burst(Vector2f from, float dirDeg, float spreadDeg, int count, float minSpeed, float maxSpeed) {
        ensure();
        for (int i = 0; i < count; i++) {
            float a = (float) Math.toRadians(dirDeg + rand(-spreadDeg, spreadDeg));
            float sp = rand(minSpeed, maxSpeed);
            Particle p = new Particle();
            p.x = from.x + rand(-20f, 20f);
            p.y = from.y + rand(-20f, 20f);
            p.vx = (float) Math.cos(a) * sp;
            p.vy = (float) Math.sin(a) * sp;
            p.life = rand(35f, 50f);
            p.size = rand(6f, 22f);
            p.drag = rand(0.45f, 0.8f);
            p.angle = rand(0f, 360f);
            p.spin = rand(-200f, 200f);
            p.alpha = 1f;
            int g = (int) rand(90f, 160f);
            p.color = new Color(g, g - 5, g - 12);
            p.sprite = rng.nextInt(3);
            chunks.add(p);
        }
        for (int i = 0; i < count; i++) {
            float a = (float) Math.toRadians(dirDeg + rand(-spreadDeg * 1.3f, spreadDeg * 1.3f));
            float sp = rand(minSpeed, maxSpeed * 1.6f);
            Particle p = new Particle();
            p.x = from.x;
            p.y = from.y;
            p.vx = (float) Math.cos(a) * sp;
            p.vy = (float) Math.sin(a) * sp;
            p.life = rand(0.6f, 1.6f);
            p.size = rand(8f, 20f);
            p.grow = -4f;
            p.drag = 1.2f;
            p.alpha = 1f;
            p.color = rng.nextBoolean() ? new Color(210, 150, 255) : new Color(140, 230, 255);
            glows.add(p);
        }
    }

    /** A single bright glow that swells in and fades: explosions and the rift's opening flash. */
    public void flash(Vector2f at, Vector2f vel, float size, float life, Color color) {
        ensure();
        Particle p = new Particle();
        p.x = at.x;
        p.y = at.y;
        p.vx = vel == null ? 0f : vel.x;
        p.vy = vel == null ? 0f : vel.y;
        p.life = life;
        p.size = size;
        p.grow = size * 0.6f / life;
        p.drag = 1f;
        p.alpha = 1f;
        p.color = color;
        glows.add(p);
    }

    @Override
    public void render(CampaignEngineLayers layer, ViewportAPI viewport) {
        ensure();
        float am = viewport.getAlphaMult();
        Vector2f c = entity.getLocation();
        if (layer == CampaignEngineLayers.BELOW_STATIONS) {
            if (riftScale <= 0.001f || riftAlpha <= 0.001f) return;
            float s = riftSize * riftScale;
            float pulse = 0.85f + 0.15f * (float) Math.sin(time * 5f);
            sGlow.setAdditiveBlend();
            sGlow.setColor(new Color(150, 90, 255));
            sGlow.setAlphaMult(am * riftAlpha * 0.55f * pulse);
            sGlow.setSize(s * 1.6f, s * 1.6f);
            sGlow.renderAtCenter(c.x, c.y);
            sRift.setAdditiveBlend();
            sRift.setColor(Color.WHITE);
            sRift.setAngle(riftAngle);
            sRift.setSize(s * 0.75f, s);
            sRift.setAlphaMult(am * riftAlpha * pulse);
            sRift.renderAtCenter(c.x, c.y);
            sRift.setAngle(-riftAngle * 0.6f + 20f);   // a second, fainter layer turning the other way
            sRift.setAlphaMult(am * riftAlpha * 0.45f);
            sRift.renderAtCenter(c.x, c.y);
            return;
        }
        if (layer != CampaignEngineLayers.ABOVE) return;

        for (Particle p : chunks) {
            float fade = Math.min(1f, (p.life - p.age) / 8f);
            SpriteAPI sp = sDebris[p.sprite];
            sp.setNormalBlend();
            sp.setColor(p.color);
            sp.setAngle(p.angle);
            sp.setSize(p.size, p.size);
            sp.setAlphaMult(am * fade * p.alpha);
            sp.renderAtCenter(p.x, p.y);
        }
        sSmoke.setNormalBlend();
        for (Particle p : smokes) {
            float f = p.age / p.life;
            float a = p.alpha * Math.min(1f, f * 6f) * (1f - f);
            sSmoke.setColor(p.color);
            sSmoke.setAngle(p.angle);
            sSmoke.setSize(p.size, p.size);
            sSmoke.setAlphaMult(am * a);
            sSmoke.renderAtCenter(p.x, p.y);
        }
        sGlow.setAdditiveBlend();
        for (Particle p : glows) {
            float f = p.age / p.life;
            float a = p.alpha * Math.min(1f, f * 8f) * (1f - f);
            sGlow.setColor(p.color);
            sGlow.setAngle(0f);
            sGlow.setSize(p.size, p.size);
            sGlow.setAlphaMult(am * a);
            sGlow.renderAtCenter(p.x, p.y);
        }
    }
}
