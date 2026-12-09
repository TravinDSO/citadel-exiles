package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEngineLayers;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.util.Random;

/**
 * What a Pale Wake supernova leaves in hyperspace: a dead-star nebula where each destroyed system was.
 * The cloud for the exploded star itself also plays the blast: a flash, then a shockwave that runs out to the
 * edge of the destroyed area. Fleets inside a cloud burn slower.
 */
public class NovaRemnantPlugin extends BaseCustomEntityPlugin {

    public static final String ENTITY = "tdso_nova_remnant";
    /** Shockwave run time, in seconds of unpaused campaign time. */
    public static final float BLAST_SECONDS = 10f;
    public static final float BURN_MULT = 0.5f;

    /** Saved: seconds since the blast, cloud size, whether this cloud is the star that blew, and fade-in delay. */
    private float age;
    private float radius;
    private boolean origin;
    private float delay;
    private float blastRadius;
    private long seed;

    private transient SpriteAPI glow, smoke;
    private transient float slowTimer;
    private transient boolean soundPlayed;

    /** Adds a remnant cloud to hyperspace at a destroyed system's map position. */
    public static SectorEntityToken spawn(Vector2f at, String systemName, boolean origin, float distanceLY) {
        LocationAPI hyper = Global.getSector().getHyperspace();
        SectorEntityToken e = hyper.addCustomEntity(null, systemName + " Remnant", ENTITY, Factions.NEUTRAL);
        e.setLocation(at.x, at.y);
        NovaRemnantPlugin p = (NovaRemnantPlugin) e.getCustomPlugin();
        p.origin = origin;
        p.radius = origin ? 1500f : 900f;
        p.blastRadius = WakeConfig.SUPERNOVA_RANGE_LY * Misc.getUnitsPerLightYear();
        p.delay = origin ? 0f : BLAST_SECONDS * Math.min(1f, distanceLY / WakeConfig.SUPERNOVA_RANGE_LY);
        p.seed = (long) (at.x * 31 + at.y * 17);
        return e;
    }

    @Override
    public void advance(float amount) {
        age += amount;
        if (origin && !soundPlayed && age < BLAST_SECONDS) {
            soundPlayed = true;
            CampaignFleetAPI pf = Global.getSector().getPlayerFleet();
            if (pf != null && pf.getContainingLocation() == entity.getContainingLocation()
                    && Misc.getDistance(pf.getLocation(), entity.getLocation()) < blastRadius * 1.5f) {
                Global.getSoundPlayer().playUISound("gate_explosion", 0.7f, 1f);
            }
        }
        slowTimer -= amount;
        if (slowTimer > 0f) return;
        slowTimer = 0.25f;
        for (CampaignFleetAPI f : entity.getContainingLocation().getFleets()) {
            if (Misc.getDistance(f.getLocation(), entity.getLocation()) > radius) continue;
            f.getStats().addTemporaryModMult(0.1f, "tdso_nova_remnant", "Supernova remnant", BURN_MULT,
                    f.getStats().getFleetwideMaxBurnMod());
        }
    }

    @Override
    public float getRenderRange() {
        return origin && age < BLAST_SECONDS + 2f ? blastRadius + 3000f : radius * 1.6f;
    }

    @Override
    public void render(CampaignEngineLayers layer, ViewportAPI viewport) {
        if (glow == null) {
            glow = Global.getSettings().getSprite("tdso_fx", "glow");
            smoke = Global.getSettings().getSprite("tdso_fx", "smoke");
        }
        float am = viewport.getAlphaMult();
        Vector2f c = entity.getLocation();
        if (layer == CampaignEngineLayers.BELOW_STATIONS) {
            renderCloud(c, am);
        } else if (layer == CampaignEngineLayers.ABOVE && origin && age < BLAST_SECONDS + 2f) {
            renderBlast(c, am, viewport);
        }
    }

    private void renderCloud(Vector2f c, float am) {
        float fade = Math.max(0f, Math.min(1f, (age - delay) / 6f));
        if (fade <= 0f) return;
        Random r = new Random(seed);
        int puffs = origin ? 22 : 12;
        smoke.setNormalBlend();
        for (int i = 0; i < puffs; i++) {
            float a = r.nextFloat() * 360f, d = (float) Math.sqrt(r.nextFloat()) * radius * 0.75f;
            float size = radius * (0.5f + r.nextFloat() * 0.6f);
            float spin = (r.nextFloat() - 0.5f) * 2f;
            boolean violet = r.nextFloat() < 0.4f;
            smoke.setColor(violet ? new Color(120, 60, 150) : new Color(170, 50, 45));
            smoke.setAngle(a + age * spin);
            smoke.setSize(size, size);
            smoke.setAlphaMult(am * fade * 0.35f);
            smoke.renderAtCenter(c.x + (float) Math.cos(Math.toRadians(a)) * d,
                    c.y + (float) Math.sin(Math.toRadians(a)) * d);
        }
        glow.setAdditiveBlend();
        glow.setAngle(0f);
        float pulse = 0.8f + 0.2f * (float) Math.sin(age * 0.8f);
        glow.setColor(new Color(255, 90, 70));
        glow.setSize(radius * 1.4f, radius * 1.4f);
        glow.setAlphaMult(am * fade * 0.25f * pulse);
        glow.renderAtCenter(c.x, c.y);
        if (origin) {
            // the dead core: a small, cold blue-white point
            glow.setColor(new Color(180, 200, 255));
            glow.setSize(160f, 160f);
            glow.setAlphaMult(am * fade * 0.8f * pulse);
            glow.renderAtCenter(c.x, c.y);
        }
    }

    private void renderBlast(Vector2f c, float am, ViewportAPI viewport) {
        float t = age / BLAST_SECONDS;
        glow.setAdditiveBlend();
        glow.setAngle(0f);
        // the flash
        if (age < 3f) {
            float f = 1f - age / 3f;
            float size = 1500f + 6000f * (age / 3f);
            glow.setColor(new Color(255, 240, 210));
            glow.setSize(size, size);
            glow.setAlphaMult(am * f);
            glow.renderAtCenter(c.x, c.y);
            // a screen flash for anyone close by
            CampaignFleetAPI pf = Global.getSector().getPlayerFleet();
            if (pf != null && Misc.getDistance(pf.getLocation(), c) < blastRadius) {
                Vector2f v = new Vector2f(viewport.getCenter());
                float w = Math.max(viewport.getVisibleWidth(), viewport.getVisibleHeight()) * 3f;
                glow.setSize(w, w);
                glow.setAlphaMult(am * f * f * 0.9f);
                glow.renderAtCenter(v.x, v.y);
            }
        }
        // the shockwave: a ring of glows running out to the edge of the destroyed area
        if (t < 1f) {
            float ringR = blastRadius * (1f - (1f - t) * (1f - t));
            float alpha = (1f - t) * 0.8f;
            int n = 96;
            float dotSize = 500f + 1500f * t;
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2.0 * i / n;
                glow.setColor(i % 2 == 0 ? new Color(255, 160, 90) : new Color(255, 100, 80));
                glow.setSize(dotSize, dotSize * 0.6f);
                glow.setAngle((float) Math.toDegrees(a) + 90f);
                glow.setAlphaMult(am * alpha);
                glow.renderAtCenter(c.x + (float) Math.cos(a) * ringR, c.y + (float) Math.sin(a) * ringR);
            }
        }
    }
}
