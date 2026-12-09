package industrial;

import mindustry.maps.planet.*;
import mindustry.type.*;
import mindustry.world.*;

/** Serpulo's generator, then the sector's region rewrites its ores and floors (J1). Nothing simulated off-screen. */
public class IndustrialGenerator extends SerpuloPlanetGenerator{

    @Override
    public void generateSector(Sector sector){
        super.generateSector(sector);
        SectorRegions.name(sector);
    }

    /** Any sector with a core can launch to its neighbours: no Foundation core needed (silicon is out of reach in plains). */
    @Override
    public boolean allowNumberedLaunch(Sector s){
        return s.hasBase() && !s.isAttacked();
    }

    @Override
    public void postGenerate(Tiles tiles){
        super.postGenerate(tiles);
        SectorRegions.apply(sector, tiles);
    }
}
