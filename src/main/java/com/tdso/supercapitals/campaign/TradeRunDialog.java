package com.tdso.supercapitals.campaign;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoPickerListener;
import com.fs.starfarer.api.campaign.CargoStackAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.InteractionDialogPlugin;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.combat.EngagementResultAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

import java.awt.Color;
import java.util.List;
import java.util.Map;

/** Sends the freighter: pick the cargo, then the market, with the risk spelled out. */
public class TradeRunDialog implements InteractionDialogPlugin {

    private static final String CLOSE = "tdso_close";
    private static final String PICK = "tdso_trade_pick";
    private static final String GO = "tdso_trade_go:";
    private InteractionDialogAPI dialog;
    private CargoAPI picked;

    public void init(InteractionDialogAPI dialog) {
        this.dialog = dialog;
        dialog.setPromptText("");
        intro();
    }

    private CampaignFleetAPI player() {
        return Global.getSector().getPlayerFleet();
    }

    private void intro() {
        TextPanelAPI text = dialog.getTextPanel();
        OptionPanelAPI opts = dialog.getOptionPanel();
        Color h = Misc.getHighlightColor();
        Color bad = Misc.getNegativeHighlightColor();
        opts.clearOptions();
        text.addPara("The Citadel's freighter can carry up to %s of cargo to a friendly market within %s and sell it "
                + "at its base price: no tariffs, no haggling. The credits arrive when it sells.", h,
                (int) TradeRun.CAPACITY + " units", (int) TradeRun.RANGE_LY + " light-years");
        text.addPara("Warning: the freighter flies alone. Pirates and other hostile fleets may intercept it. It runs "
                + "hard to evade them, but if it is caught and loses, they take the whole cargo. Beat the thieves in "
                + "battle to get it back (they're marked on the map). If the freighter is destroyed, a new one takes "
                + (int) TradeRun.REBUILD_DAYS + " days and " + (int) TradeRun.LOSS_SUPPLIES + " supplies.", bad);
        String b = TradeRun.get().blocker(player());
        if (b != null) {
            text.addPara(b, bad);
        } else {
            opts.addOption("Choose the cargo", PICK);
        }
        opts.addOption("Cancel", CLOSE);
        opts.setShortcut(CLOSE, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    private void pickCargo() {
        dialog.showCargoPickerDialog("Load the freighter", "Load", "Cancel", true, 310f,
                TradeRun.sendable(player()), new CargoPickerListener() {
                    public void pickedCargo(CargoAPI cargo) {
                        cargo.sort();
                        if (cargo.isEmpty()) {
                            intro();
                            return;
                        }
                        picked = cargo;
                        chooseMarket();
                    }

                    public void cancelledCargoSelection() {
                        intro();
                    }

                    public void recreateTextPanel(TooltipMakerAPI panel, CargoAPI cargo, CargoStackAPI pickedUp,
                                                  boolean pickedUpFromSource, CargoAPI combined) {
                        float used = combined.getSpaceUsed();
                        Color h = Misc.getHighlightColor();
                        Color bad = Misc.getNegativeHighlightColor();
                        panel.addPara("Cargo space: %s of %s.", 0f, used > TradeRun.CAPACITY ? bad : h,
                                "" + Math.round(used), "" + (int) TradeRun.CAPACITY);
                        panel.addPara("Worth at base prices: %s.", 10f, h, Misc.getDGSCredits(TradeRun.valueOf(combined)));
                        panel.addPara("Sold at base price, with no tariffs. If hostiles catch the freighter and win, "
                                + "they take all of it.", Misc.getGrayColor(), 10f);
                    }

                    public boolean enableConfirm(CargoAPI selected) {
                        return !selected.isEmpty() && selected.getSpaceUsed() <= TradeRun.CAPACITY;
                    }
                });
    }

    private void chooseMarket() {
        TextPanelAPI text = dialog.getTextPanel();
        OptionPanelAPI opts = dialog.getOptionPanel();
        Color h = Misc.getHighlightColor();
        opts.clearOptions();
        text.addPara("Loaded: cargo worth %s (%s units). Where should it be sold?", h,
                Misc.getDGSCredits(TradeRun.valueOf(picked)), "" + Math.round(picked.getSpaceUsed()));
        List<MarketAPI> markets = TradeRun.markets(player());
        int shown = 0;
        for (MarketAPI m : markets) {
            if (shown++ >= 12) break;
            int hostiles = TradeRun.hostilesNear(m);
            String risk = hostiles == 0 ? "no hostile fleets seen there" : hostiles + " hostile fleet"
                    + (hostiles == 1 ? "" : "s") + " in that system";
            String id = GO + m.getId();
            opts.addOption(String.format("%s (%s, %.1f ly) - %s", m.getName(), m.getFaction().getDisplayName(),
                    TradeRun.distanceLY(player(), m), risk), id);
            if (hostiles > 0) dialog.setOptionColor(id, Misc.getNegativeHighlightColor());
        }
        opts.addOption("Cancel", CLOSE);
        opts.setShortcut(CLOSE, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
    }

    public void optionSelected(String optionText, Object optionData) {
        if (PICK.equals(optionData)) {
            pickCargo();
            return;
        }
        if (optionData instanceof String && ((String) optionData).startsWith(GO) && picked != null) {
            MarketAPI m = Global.getSector().getEconomy().getMarket(((String) optionData).substring(GO.length()));
            if (m != null) {
                String result = TradeRun.get().launch(player(), picked, m);
                dialog.getTextPanel().addPara(result, Misc.getHighlightColor());
                com.tdso.supercapitals.campaign.ui.CitadelLog.post(result, Misc.getHighlightColor());
            }
            picked = null;
            dialog.getOptionPanel().clearOptions();
            dialog.getOptionPanel().addOption("Close", CLOSE);
            dialog.getOptionPanel().setShortcut(CLOSE, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
            return;
        }
        dialog.dismiss();
    }

    public void optionMousedOver(String optionText, Object optionData) {
    }

    public void advance(float amount) {
    }

    public void backFromEngagement(EngagementResultAPI battleResult) {
    }

    public Object getContext() {
        return null;
    }

    public Map<String, MemoryAPI> getMemoryMap() {
        return null;
    }
}
