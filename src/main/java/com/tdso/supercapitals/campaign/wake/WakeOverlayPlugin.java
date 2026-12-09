package com.tdso.supercapitals.campaign.wake;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignEngineLayers;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.combat.ViewportAPI;
import com.fs.starfarer.api.graphics.SpriteAPI;
import com.fs.starfarer.api.impl.campaign.BaseCustomEntityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.vector.Vector2f;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * One invisible entity that follows the player from location to location and draws the Pale Wake there:
 * spore haze on infected planets, a glow around visible carriers, and in a darkstar system the darkness
 * itself (lit only near the star, faintly by infected planets, fleets and beacons), its pale green glow,
 * the darkstar's rim and wisps, the spore masses, and the collapse blast.
 */
public class WakeOverlayPlugin extends BaseCustomEntityPlugin {

    private transient SpriteAPI glow, smoke;
    private transient float time;
    private transient boolean blastSound;

    private static transient SectorEntityToken current;

    /** A purge bombardment being shown: real-time based, so it plays even if the game is paused. */
    private static final class PurgeAnim {
        final String planetId;
        final long start = System.currentTimeMillis();
        int bursts;

        PurgeAnim(String id) {
            planetId = id;
        }
    }

    private static final List<PurgeAnim> purges = new ArrayList<>();
    public static final float PURGE_SECONDS = 4.5f;

    /** Plays the bombardment on this planet: blasts walk across it while its spore haze burns away. */
    public static void playPurge(PlanetAPI p) {
        purges.add(new PurgeAnim(p.getId()));
    }

    /** Called every frame by WakeScript: keep one overlay entity in the player's location. */
    static void keepWithPlayer() {
        CampaignFleetAPI player = Global.getSector().getPlayerFleet();
        if (player == null) return;
        LocationAPI here = player.getContainingLocation();
        if (here == null) return;
        if (current != null && current.getContainingLocation() == here) {
            current.setLocation(player.getLocation().x, player.getLocation().y);
            return;
        }
        // The player changed location (or the game was loaded): rescan, keep one, drop the rest.
        SectorEntityToken found = null;
        for (LocationAPI loc : WakeScript.allLocations()) {
            for (SectorEntityToken e : loc.getEntitiesWithTag(WakeConfig.OVERLAY_ENTITY)) {
                if (loc == here && found == null) {
                    found = e;
                } else {
                    loc.removeEntity(e);
                }
            }
        }
        if (found == null) {
            found = here.addCustomEntity(null, null, WakeConfig.OVERLAY_ENTITY, Factions.NEUTRAL);
            found.addTag(WakeConfig.OVERLAY_ENTITY);
        }
        current = found;
        found.setLocation(player.getLocation().x, player.getLocation().y);
    }

    @Override
    public void advance(float amount) {
        time += amount;
        WakeState st = WakeState.peek();
        WakeState.DarkInfo d = st == null || entity == null ? null : st.dark(entity.getContainingLocation());
        if (d != null && d.blastAge >= 0f) {
            if (!blastSound) {
                blastSound = true;
                Global.getSoundPlayer().playUISound("gate_explosion", 0.7f, 1f);
            }
            d.blastAge += amount;
            if (d.blastAge > NovaRemnantPlugin.BLAST_SECONDS + 3f) d.blastAge = -1f;
        } else {
            blastSound = false;
        }
    }

    @Override
    public float getRenderRange() {
        return 100000f;
    }

    @Override
    public void render(CampaignEngineLayers layer, ViewportAPI viewport) {
        if (layer != CampaignEngineLayers.ABOVE) return;
        WakeState st = WakeState.peek();
        if (st == null) return;
        if (glow == null) {
            glow = Global.getSettings().getSprite("tdso_fx", "glow");
            smoke = Global.getSettings().getSprite("tdso_fx", "smoke");
        }
        float am = viewport.getAlphaMult();
        LocationAPI loc = entity.getContainingLocation();
        float dark = st.darkness(loc);
        if (dark > 0f) renderDarkness(st, loc, viewport, dark * am);

        WakeState.SysInfo info = st.info(loc);
        if (info != null && !info.infected.isEmpty()) {
            for (PlanetAPI p : WakeState.planets(loc)) {
                if (!info.infected.contains(p.getId())) continue;
                float r = p.getRadius();
                float pulse = 0.7f + 0.3f * (float) Math.sin(time * 1.3f + p.getRadius());
                glow.setAdditiveBlend();
                glow.setAngle(0f);
                glow.setColor(new Color(140, 220, 110));
                glow.setSize(r * 3.2f, r * 3.2f);
                glow.setAlphaMult(am * 0.35f * pulse);
                glow.renderAtCenter(p.getLocation().x, p.getLocation().y);
                smoke.setNormalBlend();
                smoke.setColor(new Color(190, 200, 170));
                smoke.setAngle(time * 4f + r);
                smoke.setSize(r * 2.5f, r * 2.5f);
                smoke.setAlphaMult(am * 0.22f * (1f - 0.6f * dark));
                smoke.renderAtCenter(p.getLocation().x, p.getLocation().y);
            }
        }
        glow.setAdditiveBlend();
        for (CampaignFleetAPI f : loc.getFleets()) {
            if (!WakeScript.isCarrier(f)) continue;
            if (f.getVisibilityLevelToPlayerFleet() == SectorEntityToken.VisibilityLevel.NONE) continue;
            float r = Math.max(40f, f.getRadius()) * 2.6f;
            glow.setAngle(0f);
            glow.setColor(new Color(150, 240, 110));
            glow.setSize(r, r);
            glow.setAlphaMult(am * (0.45f + 0.2f * (float) Math.sin(time * 4f)));
            glow.renderAtCenter(f.getLocation().x, f.getLocation().y);
        }
        renderPurges(loc, am);
        WakeState.DarkInfo d = st.dark(loc);
        if (d != null && d.blastAge >= 0f && loc instanceof StarSystemAPI && ((StarSystemAPI) loc).getStar() != null) {
            renderBlast(((StarSystemAPI) loc).getStar().getLocation(), d.blastAge, am, viewport);
        }
    }

    // ---- darkness ----

    private static final class Light {
        final float x, y, r, power;

        Light(Vector2f at, float r, float power) {
            this.x = at.x;
            this.y = at.y;
            this.r = r;
            this.power = power;
        }
    }

    private List<Light> lights(WakeState st, LocationAPI loc) {
        List<Light> out = new ArrayList<>();
        if (loc instanceof StarSystemAPI) {
            for (PlanetAPI s : Darkstar.stars((StarSystemAPI) loc)) {
                out.add(new Light(s.getLocation(), s.getRadius() * 3f + 600f, 1.2f));
            }
        }
        WakeState.SysInfo info = st.info(loc);
        for (PlanetAPI p : WakeState.planets(loc)) {
            if (info != null && info.infected.contains(p.getId())) {
                out.add(new Light(p.getLocation(), p.getRadius() * 2f + 200f, 0.45f));
            }
        }
        for (CampaignFleetAPI f : loc.getFleets()) {
            boolean me = f.isPlayerFleet();
            out.add(new Light(f.getLocation(), (me ? 380f : 240f) + f.getRadius() * 2f, me ? 0.5f : 0.35f));
        }
        for (SectorEntityToken b : loc.getEntitiesWithTag(WakeConfig.BEACON_TAG)) {
            out.add(new Light(b.getLocation(), 420f, 0.6f));
        }
        return out;
    }

    private static float lightAt(List<Light> lights, float x, float y) {
        float sum = 0f;
        for (Light l : lights) {
            float dx = x - l.x, dy = y - l.y;
            float d2 = dx * dx + dy * dy;
            if (d2 >= l.r * l.r) continue;
            float k = 1f - (float) Math.sqrt(d2) / l.r;
            sum += l.power * k * k;
            if (sum >= 1f) return 1f;
        }
        return sum;
    }

    private void renderDarkness(WakeState st, LocationAPI loc, ViewportAPI vp, float strength) {
        List<Light> lights = lights(st, loc);
        float pad = 200f;
        float x0 = vp.getLLX() - pad, y0 = vp.getLLY() - pad;
        float w = vp.getVisibleWidth() + pad * 2f, h = vp.getVisibleHeight() + pad * 2f;
        int nx = 48, ny = 30;
        float[][] a = new float[nx + 1][ny + 1];
        for (int i = 0; i <= nx; i++) {
            for (int j = 0; j <= ny; j++) {
                float x = x0 + w * i / nx, y = y0 + h * j / ny;
                a[i][j] = 0.93f * strength * (1f - lightAt(lights, x, y));
            }
        }
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glBegin(GL11.GL_QUADS);
        float cr = 4f / 255f, cg = 12f / 255f, cb = 7f / 255f;
        for (int i = 0; i < nx; i++) {
            float xa = x0 + w * i / nx, xb = x0 + w * (i + 1) / nx;
            for (int j = 0; j < ny; j++) {
                float ya = y0 + h * j / ny, yb = y0 + h * (j + 1) / ny;
                GL11.glColor4f(cr, cg, cb, a[i][j]);
                GL11.glVertex2f(xa, ya);
                GL11.glColor4f(cr, cg, cb, a[i + 1][j]);
                GL11.glVertex2f(xb, ya);
                GL11.glColor4f(cr, cg, cb, a[i + 1][j + 1]);
                GL11.glVertex2f(xb, yb);
                GL11.glColor4f(cr, cg, cb, a[i][j + 1]);
                GL11.glVertex2f(xa, yb);
            }
        }
        GL11.glEnd();
        GL11.glPopAttrib();

        // the pale green glow that fills the dark (it helps the mood, not the eyes)
        float cell = 2600f;
        int cx0 = (int) Math.floor(x0 / cell), cy0 = (int) Math.floor(y0 / cell);
        int cx1 = (int) Math.floor((x0 + w) / cell), cy1 = (int) Math.floor((y0 + h) / cell);
        smoke.setAdditiveBlend();
        for (int cx = cx0 - 1; cx <= cx1 + 1; cx++) {
            for (int cy = cy0 - 1; cy <= cy1 + 1; cy++) {
                long hsh = (cx * 73856093L) ^ (cy * 19349663L);
                java.util.Random r = new java.util.Random(hsh);
                float px = (cx + r.nextFloat()) * cell, py = (cy + r.nextFloat()) * cell;
                float size = cell * (1.2f + r.nextFloat());
                smoke.setColor(new Color(90, 190, 110));
                smoke.setAngle(r.nextFloat() * 360f + time * (r.nextFloat() - 0.5f) * 3f);
                smoke.setSize(size, size);
                smoke.setAlphaMult(strength * (0.05f + 0.04f * (float) Math.sin(time * 0.4f + r.nextFloat() * 6f)));
                smoke.renderAtCenter(px, py);
            }
        }

        // the darkstar: a green rim and slow wisps, like a dead sun still leaking light
        if (loc instanceof StarSystemAPI) {
            for (PlanetAPI s : Darkstar.stars((StarSystemAPI) loc)) {
                float r = s.getRadius();
                glow.setAdditiveBlend();
                glow.setAngle(0f);
                glow.setColor(new Color(90, 210, 100));
                glow.setSize(r * 2.6f, r * 2.6f);
                glow.setAlphaMult(strength * 0.1f);
                glow.renderAtCenter(s.getLocation().x, s.getLocation().y);
                java.util.Random wr = new java.util.Random(s.getId().hashCode());
                smoke.setAdditiveBlend();
                for (int k = 0; k < 12; k++) {
                    float ang = wr.nextFloat() * 360f + time * (wr.nextFloat() - 0.5f) * 2f;
                    float dist = r * (1.1f + wr.nextFloat() * 0.9f);
                    float size = r * (0.9f + wr.nextFloat() * 0.9f);
                    smoke.setColor(new Color(70, 170, 85));
                    smoke.setAngle(ang * 2f);
                    smoke.setSize(size, size * 0.6f);
                    smoke.setAlphaMult(strength * 0.22f);
                    smoke.renderAtCenter(s.getLocation().x + (float) Math.cos(Math.toRadians(ang)) * dist,
                            s.getLocation().y + (float) Math.sin(Math.toRadians(ang)) * dist);
                }
            }
        }

        // the spore masses glow faintly, so the hazard can be seen
        glow.setAdditiveBlend();
        glow.setAngle(0f);
        glow.setColor(new Color(120, 230, 110));
        for (SectorEntityToken rock : loc.getAsteroids()) {
            if (!rock.hasTag(WakeConfig.ROCK_TAG) || !vp.isNearViewport(rock.getLocation(), 100f)) continue;
            float s = 30f + rock.getRadius() * 4f;
            glow.setSize(s, s);
            glow.setAlphaMult(strength * 0.4f);
            glow.renderAtCenter(rock.getLocation().x, rock.getLocation().y);
        }
    }

    // ---- purge bombardment ----

    private void renderPurges(LocationAPI loc, float am) {
        if (purges.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (java.util.Iterator<PurgeAnim> it = purges.iterator(); it.hasNext(); ) {
            PurgeAnim a = it.next();
            float age = (now - a.start) / 1000f;
            if (age > PURGE_SECONDS + 1f) {
                it.remove();
                continue;
            }
            SectorEntityToken e = Global.getSector().getEntityById(a.planetId);
            if (!(e instanceof PlanetAPI) || e.getContainingLocation() != loc) continue;
            PlanetAPI p = (PlanetAPI) e;
            float r = p.getRadius();
            Vector2f c = p.getLocation();
            float t = Math.min(1f, age / PURGE_SECONDS);

            // the spore haze, burning off
            float fade = 1f - t;
            if (fade > 0f) {
                glow.setAdditiveBlend();
                glow.setAngle(0f);
                glow.setColor(new Color(140, 220, 110));
                glow.setSize(r * 3.2f, r * 3.2f);
                glow.setAlphaMult(am * 0.35f * fade);
                glow.renderAtCenter(c.x, c.y);
                smoke.setNormalBlend();
                smoke.setColor(new Color(190, 200, 170));
                smoke.setAngle(time * 4f + r);
                smoke.setSize(r * 2.5f * (1f + 0.3f * t), r * 2.5f * (1f + 0.3f * t));
                smoke.setAlphaMult(am * 0.22f * fade);
                smoke.renderAtCenter(c.x, c.y);
            }

            // the blasts: a new one every 0.12 s for the first 3.6 s, each flaring for half a second
            int due = Math.min(30, (int) (age / 0.12f));
            while (a.bursts < due) {
                a.bursts++;
                if (a.bursts % 3 == 1) {
                    Global.getSoundPlayer().playSound("explosion_ship", 0.8f + (a.bursts % 5) * 0.08f, 0.6f, c,
                            new Vector2f());
                }
            }
            for (int i = 0; i < due; i++) {
                float born = i * 0.12f, life = age - born;
                if (life < 0f || life > 0.5f) continue;
                java.util.Random rr = new java.util.Random(a.planetId.hashCode() * 31L + i);
                double ang = rr.nextDouble() * Math.PI * 2.0;
                float dist = (float) Math.sqrt(rr.nextFloat()) * r * 0.9f;
                float x = c.x + (float) Math.cos(ang) * dist, y = c.y + (float) Math.sin(ang) * dist;
                float k = life / 0.5f;
                float size = r * (0.25f + 0.45f * k);
                glow.setAdditiveBlend();
                glow.setAngle(0f);
                glow.setColor(new Color(255, 200, 120));
                glow.setSize(size, size);
                glow.setAlphaMult(am * (1f - k));
                glow.renderAtCenter(x, y);
                glow.setColor(new Color(255, 250, 230));
                glow.setSize(size * 0.4f, size * 0.4f);
                glow.renderAtCenter(x, y);
                smoke.setNormalBlend();
                smoke.setColor(new Color(90, 80, 70));
                smoke.setAngle(i * 47f);
                smoke.setSize(size * 1.3f, size * 1.3f);
                smoke.setAlphaMult(am * 0.4f * (1f - k));
                smoke.renderAtCenter(x, y);
            }
        }
    }

    // ---- the collapse blast ----

    private void renderBlast(Vector2f c, float age, float am, ViewportAPI viewport) {
        float blastRadius = 12000f;
        float t = age / NovaRemnantPlugin.BLAST_SECONDS;
        glow.setAdditiveBlend();
        glow.setAngle(0f);
        if (age < 3f) {
            float f = 1f - age / 3f;
            float size = 1500f + 6000f * (age / 3f);
            glow.setColor(new Color(220, 255, 210));
            glow.setSize(size, size);
            glow.setAlphaMult(am * f);
            glow.renderAtCenter(c.x, c.y);
            Vector2f v = viewport.getCenter();
            float w = Math.max(viewport.getVisibleWidth(), viewport.getVisibleHeight()) * 3f;
            glow.setSize(w, w);
            glow.setAlphaMult(am * f * f * 0.9f);
            glow.renderAtCenter(v.x, v.y);
        }
        if (t < 1f) {
            float ringR = blastRadius * (1f - (1f - t) * (1f - t));
            float alpha = (1f - t) * 0.8f;
            int n = 96;
            float dot = 500f + 1500f * t;
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2.0 * i / n;
                glow.setColor(i % 2 == 0 ? new Color(160, 255, 140) : new Color(90, 220, 110));
                glow.setSize(dot, dot * 0.6f);
                glow.setAngle((float) Math.toDegrees(a) + 90f);
                glow.setAlphaMult(am * alpha);
                glow.renderAtCenter(c.x + (float) Math.cos(a) * ringR, c.y + (float) Math.sin(a) * ringR);
            }
        }
    }
}
