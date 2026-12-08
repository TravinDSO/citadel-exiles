package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEngineLayers;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;
import org.lwjgl.util.vector.Vector2f;

/**
 * Draws the Forward Engagement strike wing on the campaign map: three of the wing's own craft in a V,
 * facing the way they fly. {@link ForwardEngagement} moves the entity and sets the facing.
 */
public class StrikeWingPlugin extends BaseCustomEntityPlugin {

    public String wingId;
    public float facing = 0f;
    /** Where it is on its circle round a pinned target, degrees. */
    public float orbitAngle = 0f;

    private transient SpriteAPI sprite;
    private transient String spriteFor;

    /** Formation: {offset back along the heading, offset sideways}, in craft lengths. */
    private static final float[][] V = {{0f, 0f}, {1.1f, 0.9f}, {1.1f, -0.9f}};

    @Override
    public void init(SectorEntityToken entity, Object params) {
        super.init(entity, params);
        if (params instanceof String) wingId = (String) params;
    }

    @Override
    public float getRenderRange() {
        return 400f;
    }

    @Override
    public void render(CampaignEngineLayers layer, ViewportAPI viewport) {
        if (layer != CampaignEngineLayers.FLEETS) return;
        SpriteAPI s = sprite();
        if (s == null) return;
        float len = Math.max(s.getWidth(), s.getHeight());
        float scale = 18f / Math.max(1f, len);   // about the size of a small fleet icon
        float w = s.getWidth() * scale, h = s.getHeight() * scale;
        Vector2f c = entity.getLocation();
        double a = Math.toRadians(facing);
        float fx = (float) Math.cos(a), fy = (float) Math.sin(a);
        float sx = -fy, sy = fx;
        s.setAngle(facing - 90f);
        s.setSize(w, h);
        s.setAlphaMult(viewport.getAlphaMult());
        s.setNormalBlend();
        for (float[] o : V) {
            float back = o[0] * h * 1.2f, side = o[1] * w * 1.2f;
            s.renderAtCenter(c.x - fx * back + sx * side, c.y - fy * back + sy * side);
        }
    }

    private SpriteAPI sprite() {
        if (wingId == null) return null;
        if (sprite != null && wingId.equals(spriteFor)) return sprite;
        try {
            String path = Global.getSettings().getFighterWingSpec(wingId).getVariant().getHullSpec().getSpriteName();
            sprite = Global.getSettings().getSprite(path);
            spriteFor = wingId;
        } catch (Throwable t) {
            sprite = null;
        }
        return sprite;
    }
}
