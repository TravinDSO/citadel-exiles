package com.fs.starfarer.api.impl.campaign.rulecmd;

import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc.Token;
import com.tdso.supercapitals.campaign.Signature;

import java.util.List;
import java.util.Map;

/**
 * Rule condition: true at a hostile shadow port while the Citadel is marked by the Pale Wake. rules.csv then opens
 * the market for trade (and so for hiring crew), which vanilla would refuse a hostile visitor.
 */
public class TdsoShadowPort extends BaseCommandPlugin {

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
                           Map<String, MemoryAPI> memoryMap) {
        if (dialog == null || dialog.getInteractionTarget() == null) return false;
        MarketAPI m = dialog.getInteractionTarget().getMarket();
        if (m == null || m.isPlanetConditionMarketOnly() || m.getFaction() == null) return false;
        return Signature.active() && Signature.isShadowPort(m) && m.getFaction().isHostileTo(Factions.PLAYER);
    }
}
