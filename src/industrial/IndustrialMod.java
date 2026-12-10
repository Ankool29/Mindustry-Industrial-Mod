package industrial;

import arc.*;
import mindustry.game.EventType.*;
import mindustry.mod.*;

import static mindustry.Vars.*;

public class IndustrialMod extends Mod{
    public static IndustrialPlanet planet;

    @Override
    public void loadContent(){
        planet = new IndustrialPlanet("serpulo-industrielle");
        Intermediates.load();
        IndustrialTechTree.load(planet);
    }

    @Override
    public void init(){
        LaunchLogistics.init();
        Intermediates.init();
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
