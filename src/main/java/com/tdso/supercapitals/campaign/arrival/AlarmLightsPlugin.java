package com.tdso.supercapitals.campaign.arrival;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEngineLayers;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;

/**
 * Flashing red alarm lights on the Citadel while her hull is critical. {@link CriticalAlarm} keeps
 * this entity on top of the player fleet and turns it off when the hull is repaired.
 */
public class AlarmLightsPlugin extends BaseCustomEntityPlugin {

    /** Set by CriticalAlarm every frame. */
    public float shipRadius = 60f;
    public float facing = 0f;

    /** Light positions: {angle from the bow in degrees, distance as a share of the ship radius, phase 0..1}. */
    private static final float[][] LIGHTS = {
            {0f, 0.75f, 0f}, {180f, 0.8f, 0.5f},
            {60f, 0.55f, 0.5f}, {-60f, 0.55f, 0f},
            {120f, 0.6f, 0f}, {-120f, 0.6f, 0.5f},
            {25f, 0.3f, 0.25f}, {-155f, 0.35f, 0.75f},
    };
    private static final float PERIOD = 1.1f;   // seconds per flash, real time (keeps flashing when paused)

    private transient SpriteAPI glow;

    @Override
    public float getRenderRange() {
        return 2000f;
    }

    @Override
    public void render(CampaignEngineLayers layer, ViewportAPI viewport) {
        if (layer != CampaignEngineLayers.ABOVE) return;
        if (glow == null) glow = Global.getSettings().getSprite("tdso_fx", "glow");
        float am = viewport.getAlphaMult();
        float now = (System.nanoTime() % 1_000_000_000_000L) / 1e9f;
        Vector2f c = entity.getLocation();
        float r = Math.max(30f, shipRadius);

        // a faint red wash over the whole ship, beating with the alarm
        float beat = flash(now, 0f);
        glow.setAdditiveBlend();
        glow.setAngle(0f);
        glow.setColor(new Color(255, 30, 20));
        glow.setSize(r * 3f, r * 3f);
        glow.setAlphaMult(am * 0.12f * beat);
        glow.renderAtCenter(c.x, c.y);

        for (float[] l : LIGHTS) {
            double a = Math.toRadians(facing + l[0]);
            float x = c.x + (float) Math.cos(a) * r * l[1];
            float y = c.y + (float) Math.sin(a) * r * l[1];
            float f = flash(now, l[2]);
            if (f <= 0.01f) continue;
            glow.setColor(new Color(255, 40, 30));
            glow.setSize(r * 0.55f, r * 0.55f);
            glow.setAlphaMult(am * 0.8f * f);
            glow.renderAtCenter(x, y);
            glow.setColor(new Color(255, 200, 190));
            glow.setSize(r * 0.14f, r * 0.14f);
            glow.setAlphaMult(am * f);
            glow.renderAtCenter(x, y);
        }
    }

    /** A sharp on, quick fade: 1 at the start of each period, near 0 for most of it. */
    private static float flash(float now, float phase) {
        float u = (now / PERIOD + phase) % 1f;
        return u < 0.08f ? u / 0.08f : (float) Math.exp(-(u - 0.08f) * 9f);
    }
}
