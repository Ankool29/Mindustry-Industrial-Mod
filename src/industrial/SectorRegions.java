package industrial;

import arc.math.*;
import arc.struct.*;
import arc.util.noise.*;
import mindustry.content.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.environment.*;

/**
 * J1: each sector of the industrial planet belongs to one region, which decides its ores.
 * No region is self-sufficient: advanced factories need several sectors linked by launch pads.
 */
public class SectorRegions{
    /** Every ore the Serpulo generator can place, in a fixed order (used to remap disallowed ores). */
    public static final Seq<Block> allOres = Seq.with(Blocks.oreCopper, Blocks.oreLead, Blocks.oreCoal, Blocks.oreTitanium, Blocks.oreThorium, Blocks.oreScrap);

    public enum Region{
        plains("Plaines", Seq.with(Blocks.oreCopper, Blocks.oreLead)),
        coal("Bassin houiller", Seq.with(Blocks.oreCoal)),
        mountains("Montagnes", Seq.with(Blocks.oreTitanium)),
        spores("Terres de spores", Seq.with()),
        rift("Faille profonde", Seq.with(Blocks.oreThorium)),
        wreck("Épaves", Seq.with(Blocks.oreScrap));

        public final String label;
        public final Seq<Block> ores;
        /** Floor replacements, applied before ores. Only plains keep plain sand. */
        public final ObjectMap<Block, Block> floors = new ObjectMap<>();

        Region(String label, Seq<Block> ores){
            this.label = label;
            this.ores = ores;
        }

        /** The ore that replaces {@code ore} here, or air when the region has none. */
        public Block remap(Block ore){
            if(ores.contains(ore)) return ore;
            if(ores.isEmpty()) return Blocks.air;
            return ores.get(Math.max(allOres.indexOf(ore), 0) % ores.size);
        }
    }

    static{
        Region.coal.floors.putAll(Blocks.sand, Blocks.darksand, Blocks.sandWater, Blocks.darksandWater);
        Region.mountains.floors.putAll(Blocks.sand, Blocks.snow, Blocks.darksand, Blocks.snow, Blocks.salt, Blocks.ice,
            Blocks.sandWater, Blocks.water, Blocks.darksandWater, Blocks.water, Blocks.grass, Blocks.snow);
        Region.spores.floors.putAll(Blocks.sand, Blocks.shale, Blocks.darksand, Blocks.shale, Blocks.salt, Blocks.shale,
            Blocks.grass, Blocks.sporeMoss, Blocks.dirt, Blocks.moss, Blocks.stone, Blocks.moss,
            Blocks.sandWater, Blocks.taintedWater, Blocks.darksandWater, Blocks.darksandTaintedWater, Blocks.water, Blocks.taintedWater);
        Region.rift.floors.putAll(Blocks.sand, Blocks.basalt, Blocks.darksand, Blocks.basalt, Blocks.salt, Blocks.basalt,
            Blocks.grass, Blocks.charr, Blocks.sandWater, Blocks.water, Blocks.darksandWater, Blocks.water);
        Region.wreck.floors.putAll(Blocks.sand, Blocks.dirt, Blocks.darksand, Blocks.dirt, Blocks.salt, Blocks.dirt,
            Blocks.sandWater, Blocks.water, Blocks.darksandWater, Blocks.water);
    }

    /** Deterministic: depends only on the sector's position and id. */
    public static Region of(Sector sector){
        if(sector.id == sector.planet.startSector) return Region.plains;
        var v = sector.tile.v;
        float poles = Math.abs(v.y);
        float rift = Simplex.noise3d(71, 2, 0.5, 1.4, v.x, v.y, v.z);
        float wet = Simplex.noise3d(37, 2, 0.5, 1.1, v.x, v.y, v.z);

        if(rift > 0.74f) return Region.rift;
        if(Mathf.randomSeed(sector.id * 31L + 7) < 0.08f) return Region.wreck;
        if(poles > 0.72f) return Region.mountains;
        if(wet < 0.38f) return Region.spores;
        if(wet > 0.55f) return Region.coal;
        return Region.plains;
    }

    /** Shown on the planet (hover, sector dialog). A name chosen by the player is kept. */
    public static void name(Sector sector){
        String name = sector.info.name;
        if(name == null || isRegionName(name)){
            sector.info.name = of(sector).label + " " + sector.id;
        }
    }

    public static boolean isRegionName(String name){
        for(Region r : Region.values()){
            if(name.startsWith(r.label + " ")) return true;
        }
        return false;
    }

    /** Rewrites floors then ores of freshly generated tiles to match the sector's region. */
    public static void apply(Sector sector, Tiles tiles){
        Region region = of(sector);
        for(Tile tile : tiles){
            Block floor = region.floors.get(tile.floor());
            if(floor instanceof Floor f) tile.setFloor(f);

            Block ore = tile.overlay();
            if(allOres.contains(ore)){
                Block next = region.remap(ore);
                if(next != ore) tile.setOverlay(next);
            }
        }
    }
}
