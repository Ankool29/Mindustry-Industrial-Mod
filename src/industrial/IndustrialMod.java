package industrial;

import arc.*;
import mindustry.game.EventType.*;
import mindustry.mod.*;

import static mindustry.Vars.*;

public class IndustrialMod extends Mod{
    public static IndustrialPlanet planet;

    @Override
    public void loadContent(){
        Iridium.loadOre();
        planet = new IndustrialPlanet("serpulo-industrielle");
        Intermediates.load();
        Iridium.loadDrill();
        Kits.load();
        IndustrialTechTree.load(planet);
    }

    @Override
    public void init(){
        SectorRegions.init(planet);
        LaunchLogistics.init();
        Intermediates.init();
        Kits.init();
        ResearchProfiles.init(planet);
        TutorialHints.init(planet);
        ExportRoutes.init(planet);
        LogisticsMap.init();
        SafeSaves.init(planet);

        Events.on(WorldLoadEvent.class, e -> {
            if(state.isCampaign() && state.getPlanet() == planet){
                IndustrialPlanet.cleanWorld();
            }
        });
    }
}
