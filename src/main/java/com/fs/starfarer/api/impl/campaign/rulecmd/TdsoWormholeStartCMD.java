package com.fs.starfarer.api.impl.campaign.rulecmd;

import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.rules.MemKeys;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.characters.CharacterCreationData;
import com.fs.starfarer.api.util.Misc.Token;
import com.tdso.supercapitals.campaign.WormholeStart;

import java.util.List;
import java.util.Map;

/**
 * rules.csv command for the TDSO wormhole start. Registers the setup script that runs once
 * the sector exists. Rule commands are looked up in this package by simple name.
 */
public class TdsoWormholeStartCMD extends BaseCommandPlugin {

    @Override
    public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params,
                           Map<String, MemoryAPI> memoryMap) {
        CharacterCreationData data = (CharacterCreationData) memoryMap.get(MemKeys.LOCAL).get("$characterData");
        if (data == null) return false;
        data.addScript(new WormholeStart());
        return true;
    }
}
