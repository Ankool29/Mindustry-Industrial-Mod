package industrial;

import arc.graphics.*;
import mindustry.content.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.graphics.g3d.*;
import mindustry.maps.planet.*;
import mindustry.type.*;
import mindustry.world.*;

import static mindustry.Vars.*;

/**
 * A separate, peaceful copy of Serpulo. Its sectors, saves and stocks are stored under its own planet name,
 * so they never share data with the classic campaign. No waves, no enemy bases, no invasions.
 */
public class IndustrialPlanet extends Planet{

    public IndustrialPlanet(String name){
        super(name, Planets.sun, 1f, 3);
        generator = new SerpuloPlanetGenerator();
        meshLoader = () -> new HexMesh(this, 6);
        sectorSeed = 2;
        startSector = 170;
        alwaysUnlocked = true;
        //the tech tree and its shown planets are assigned by IndustrialTechTree
        autoAssignPlanet = false;
        allowLaunchLoadout = true;
        allowLaunchSchematics = true;
        allowSelfSectorLaunch = true;
        allowCampaignRules = false;
        enemyInfiniteItems = false;
        launchCapacityMultiplier = 0.5f;
        iconColor = Color.valueOf("e0a040");
        atmosphereColor = Color.valueOf("8f5a1b");
        icon = "hammer";
        peaceful();
    }

    private void peaceful(){
        allowWaves = false;
        allowSectorInvasion = false;
        clearSectorOnLose = false;
        campaignRules.sectorInvasion = false;
        campaignRules.randomWaveAI = false;
        campaignRules.rtsAI = false;
        campaignRules.clearSectorOnLose = false;
        campaignRuleDefaults.sectorInvasion = false;
    }

    @Override
    public void init(){
        super.init();
        peaceful();
        for(Sector sector : sectors){
            sector.generateEnemyBase = false;
        }
    }

    @Override
    public void applyRules(Rules rules, boolean customGame){
        peaceful();
        super.applyRules(rules, customGame);
        applyPeace(rules);
    }

    /** Rules of a peaceful industrial game. Applied again after world generation and after loading a save. */
    public static void applyPeace(Rules rules){
        rules.waves = false;
        rules.waveTimer = false;
        rules.waveSending = false;
        rules.attackMode = false;
        rules.pvp = false;
        rules.winWave = 0;
        rules.canGameOver = false;
        rules.spawns.clear();
        rules.hideBannedBlocks = true;
        rules.blockWhitelist = false;
        rules.unitWhitelist = false;

        for(Block block : content.blocks()){
            if(block.synthetic() && !CivilianFilter.civilian(block)) rules.bannedBlocks.add(block);
        }
        for(UnitType unit : content.units()){
            if(!CivilianFilter.civilian(unit)) rules.bannedUnits.add(unit);
        }
    }

    /** Removes what the generator or an older save may contain: enemy spawns, buildings and units. */
    public static void cleanWorld(){
        if(net.client()) return;

        applyPeace(state.rules);
        Sector sector = state.rules.sector;
        if(sector != null){
            sector.info.waves = false;
            sector.info.attack = false;
            sector.info.hasSpawns = false;
            sector.info.winWave = 0;
        }

        Team player = state.rules.defaultTeam;
        for(Tile tile : world.tiles){
            if(tile.overlay() == Blocks.spawn) tile.setOverlay(Blocks.air);
            if(tile.build != null && tile.team() != player && tile.team() != Team.derelict){
                tile.setBlock(Blocks.air);
            }
        }
        Groups.unit.each(u -> {
            if(u.team != player) u.remove();
        });
        spawner.reset();
        state.enemies = 0;
    }
}
