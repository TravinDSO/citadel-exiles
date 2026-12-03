package data.missions.tdso_citadel_trial;

import com.fs.starfarer.api.fleet.FleetGoal;
import com.fs.starfarer.api.fleet.FleetMemberType;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.mission.MissionDefinitionAPI;
import com.fs.starfarer.api.mission.MissionDefinitionPlugin;

// Loose mission script, compiled by the game at startup like the vanilla missions.
public class MissionDefinition implements MissionDefinitionPlugin {

    public void defineMission(MissionDefinitionAPI api) {
        api.initFleet(FleetSide.PLAYER, "CSS", FleetGoal.ATTACK, false, 5);
        api.initFleet(FleetSide.ENEMY, "HSS", FleetGoal.ATTACK, true);

        api.setFleetTagline(FleetSide.PLAYER, "Citadel battle group");
        api.setFleetTagline(FleetSide.ENEMY, "Hegemony heavy battle fleet");

        api.addBriefingItem("Defeat all enemy forces");
        api.addBriefingItem("The Citadel has no shield: it is meant to absorb the fight");
        api.addBriefingItem("Nuclear torpedoes damage friendly ships and fighters too");

        api.addToFleet(FleetSide.PLAYER, "tdso_citadel_Standard", FleetMemberType.SHIP, "CSS Unbroken", true);
        api.addToFleet(FleetSide.PLAYER, "eagle_Assault", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.PLAYER, "enforcer_Assault", FleetMemberType.SHIP, false);

        api.defeatOnShipLoss("CSS Unbroken");

        api.addToFleet(FleetSide.ENEMY, "onslaught_Standard", FleetMemberType.SHIP, "HSS Iron Verdict", true);
        api.addToFleet(FleetSide.ENEMY, "onslaught_Elite", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "legion_Strike", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "dominator_Assault", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "dominator_Assault", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "eagle_Assault", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "enforcer_Assault", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "enforcer_Assault", FleetMemberType.SHIP, false);
        api.addToFleet(FleetSide.ENEMY, "condor_Strike", FleetMemberType.SHIP, false);

        float width = 30000f;
        float height = 24000f;
        api.initMap(-width / 2f, width / 2f, -height / 2f, height / 2f);
    }
}
