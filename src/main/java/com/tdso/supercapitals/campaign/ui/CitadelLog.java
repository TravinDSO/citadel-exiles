package com.tdso.supercapitals.campaign.ui;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.util.Misc;
import com.tdso.supercapitals.campaign.CitadelOps;
import org.json.JSONObject;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Citadel's updates (charge, duties, repairs, scout, finds...). Every campaign message this mod posts
 * goes through {@link #post}: it is kept here, newest last, and shown in the Updates box under the Citadel
 * status panel instead of the game's message feed.
 *
 * Falls back to the game's message feed when the panel is off or can't be seen (no Citadel in the fleet,
 * as when she is lost), and also posts there when "alsoInMessageFeed" is set in tdso_citadelPanel.
 * Saved with the game, in sector persistent data.
 */
public final class CitadelLog {

    private CitadelLog() {
    }

    private static final String KEY = "tdso_panel_log";
    /** Updates kept with the save. The box shows the newest and up to SHOWN_PREVIOUS before it. */
    public static final int KEEP = 30;
    public static final int SHOWN_PREVIOUS = 10;

    /** One update: when (campaign timestamp), its color (RGB) and the text. */
    public static final class Entry {
        public long timestamp;
        public int rgb;
        public String text;
    }

    @SuppressWarnings("unchecked")
    public static List<Entry> entries() {
        Map<String, Object> data = Global.getSector().getPersistentData();
        Object o = data.get(KEY);
        if (!(o instanceof List)) {
            o = new ArrayList<Entry>();
            data.put(KEY, o);
        }
        return (List<Entry>) o;
    }

    /** Posts an update: into the panel's Updates box, or the game's message feed when that can't be seen. */
    public static void post(String text, Color color) {
        if (text == null || text.isEmpty()) return;
        if (color == null) color = Misc.getHighlightColor();
        boolean inPanel = false;
        try {
            CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
            inPanel = CitadelPanel.enabled() && fleet != null && CitadelOps.findCitadel(fleet) != null;
            Entry e = new Entry();
            e.timestamp = Global.getSector().getClock().getTimestamp();
            e.rgb = color.getRGB() & 0xFFFFFF;
            e.text = text;
            List<Entry> list = entries();
            list.add(e);
            while (list.size() > KEEP) list.remove(0);
        } catch (Throwable t) {
            inPanel = false;
        }
        if (!inPanel || alsoInFeed()) Global.getSector().getCampaignUI().addMessage(text, color);
    }

    private static boolean alsoInFeed() {
        try {
            JSONObject j = Global.getSettings().getJSONObject("tdso_citadelPanel");
            return j != null && j.optBoolean("alsoInMessageFeed", false);
        } catch (Throwable t) {
            return false;
        }
    }
}
