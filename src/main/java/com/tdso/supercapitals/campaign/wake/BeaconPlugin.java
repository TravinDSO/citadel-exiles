package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEngineLayers;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;

/**
 * Draws a Wake Beacon's eight lights around it. A lit light also throws a faint ray in its direction, so
 * the way to the infection reads on the system map.
 */
public class BeaconPlugin extends BaseCustomEntityPlugin {

    private transient SpriteAPI glow;
    private transient float time;

    @Override
    public void advance(float amount) {
        time += amount;
    }

    @Override
    public float getRenderRange() {
        return 1200f;
    }

    @Override
    public void render(CampaignEngineLayers layer, ViewportAPI viewport) {
        if (layer != CampaignEngineLayers.ABOVE_STATIONS) return;
        if (glow == null) glow = Global.getSettings().getSprite("tdso_fx", "glow");
        WakeState st = WakeState.peek();
        float[] lights = st == null ? null : st.beaconLights.get(entity.getId());
        float am = viewport.getAlphaMult();
        Vector2f c = entity.getLocation();
        float pulse = 0.75f + 0.25f * (float) Math.sin(time * 3f);
        glow.setAdditiveBlend();
        for (int i = 0; i < 8; i++) {
            float level = lights == null ? 0f : lights[i];
            double a = Math.toRadians(Beacons.angleOf(i));
            float x = c.x + (float) Math.cos(a) * 34f, y = c.y + (float) Math.sin(a) * 34f;
            if (level > 0.01f) {
                // the ray
                glow.setColor(new Color(255, 90, 60));
                glow.setAngle(Beacons.angleOf(i));
                float len = 120f + 380f * level;
                glow.setSize(len, 14f);
                glow.setAlphaMult(am * 0.35f * level * pulse);
                float rx = c.x + (float) Math.cos(a) * (34f + len / 2f), ry = c.y + (float) Math.sin(a) * (34f + len / 2f);
                glow.renderAtCenter(rx, ry);
                // the lamp
                glow.setAngle(0f);
                glow.setColor(new Color(255, 70, 50));
                glow.setSize(22f + 18f * level, 22f + 18f * level);
                glow.setAlphaMult(am * (0.5f + 0.5f * level) * pulse);
                glow.renderAtCenter(x, y);
            } else {
                glow.setAngle(0f);
                glow.setColor(new Color(90, 110, 130));
                glow.setSize(12f, 12f);
                glow.setAlphaMult(am * 0.35f);
                glow.renderAtCenter(x, y);
            }
        }
    }
}
