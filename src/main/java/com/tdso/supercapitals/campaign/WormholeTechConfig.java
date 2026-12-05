package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import org.json.JSONObject;

/**
 * Wormhole Tech damage numbers, read once from the "tdso_wormholeTech" object in data/config/settings.json.
 * Every value has a default here, so a missing or partial settings block still works. Change the numbers
 * in settings.json, not here.
 */
public final class WormholeTechConfig {

    private WormholeTechConfig() {
    }

    private static JSONObject json;
    private static boolean loaded;

    private static JSONObject json() {
        if (!loaded) {
            loaded = true;
            try {
                json = Global.getSettings().getJSONObject("tdso_wormholeTech");
            } catch (Throwable t) {
                json = null; // no block, or no settings yet: defaults
            }
        }
        return json;
    }

    /** Forget the cached block (the mod plugin calls this on application load). */
    public static void reload() {
        loaded = false;
        json = null;
    }

    public static float get(String key, float def) {
        JSONObject j = json();
        if (j == null) return def;
        try {
            return j.has(key) ? (float) j.getDouble(key) : def;
        } catch (Throwable t) {
            return def;
        }
    }

    /** A value from a nested object in the block, such as exposure.bay. */
    public static float get(String group, String key, float def) {
        JSONObject j = json();
        if (j == null) return def;
        try {
            JSONObject g = j.optJSONObject(group);
            return g != null && g.has(key) ? (float) g.getDouble(key) : def;
        } catch (Throwable t) {
            return def;
        }
    }

    public static boolean flag(String key, boolean def) {
        JSONObject j = json();
        if (j == null) return def;
        try {
            return j.has(key) ? j.getBoolean(key) : def;
        } catch (Throwable t) {
            return def;
        }
    }

    // ---- partial damage ---------------------------------------------------------------------

    /**
     * A damaged system whose repair is at least this far along still works, at a strength equal to how
     * far along its repair is. Below it the system is offline.
     */
    public static float offlineBelow() {
        return get("offlineBelow", 0.5f);
    }
}
