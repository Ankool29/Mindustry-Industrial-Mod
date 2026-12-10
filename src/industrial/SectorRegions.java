package industrial;

import arc.*;
import arc.math.*;
import arc.struct.*;
import arc.util.*;
import arc.util.noise.*;
import mindustry.content.*;
import mindustry.game.EventType.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.environment.*;

/**
 * J1: each sector of the industrial planet belongs to one region, which decides its ores.
 * No region is self-sufficient: advanced factories need several sectors linked by launch pads.
 * J6: the regions also depend on the distance to the start sector, so that the far side is worth the trip.
 */
public class SectorRegions{
    /** Every ore the Serpulo generator can place, in a fixed order (used to remap disallowed ores). */
    public static final Seq<Block> allOres = Seq.with(Blocks.oreCopper, Blocks.oreLead, Blocks.oreCoal, Blocks.oreTitanium, Blocks.oreThorium, Blocks.oreScrap);

    /** No copper, lead, sand or coal deposit from this distance; no thorium before it. */
    public static final int farDistance = 5;
    /** Iridium craters start here. */
    public static final int craterDistance = 9;

    public enum Region{
        plains("Plaines", Seq.with(Blocks.oreCopper, Blocks.oreLead)),
        coal("Bassin houiller", Seq.with(Blocks.oreCoal)),
        mountains("Montagnes", Seq.with(Blocks.oreTitanium)),
        spores("Terres de spores", Seq.with()),
        rift("Faille profonde", Seq.with(Blocks.oreThorium)),
        wreck("Épaves", Seq.with(Blocks.oreScrap)),
        crater("Cratère d'impact", Seq.with(Iridium.ore)){
            /** Iridium only takes the place of copper: the other veins disappear, so it stays rare. */
            @Override
            public Block remap(Block ore){
                return ore == Blocks.oreCopper || ore == Iridium.ore ? Iridium.ore : Blocks.air;
            }
        };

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
        Region.crater.floors.putAll(Blocks.sand, Blocks.stone, Blocks.darksand, Blocks.craters, Blocks.salt, Blocks.stone,
            Blocks.grass, Blocks.charr, Blocks.dirt, Blocks.craters, Blocks.sandWater, Blocks.water, Blocks.darksandWater, Blocks.water);
    }

    /** Regions of the sectors already visited before J6, "id=region,...". Its presence means they were recorded. */
    public static final String keptKey = "industrial-kept-regions";
    private static final IntMap<Region> kept = new IntMap<>();

    /** Call once the planet is initialised. */
    public static void init(Planet planet){
        //saves are only known once the client has finished loading
        Events.on(ClientLoadEvent.class, e -> keepOldRegions(planet));
        readKept();
    }

    /** First start with J6: sectors where the player already has a base (or a map) keep their old region for good. */
    public static void keepOldRegions(Planet planet){
        if(!Core.settings.has(keptKey)){
            StringBuilder out = new StringBuilder();
            for(Sector s : planet.sectors){
                if(!s.info.hasCore && s.save == null) continue;
                if(out.length() > 0) out.append(',');
                out.append(s.id).append('=').append(natural(s, true).name());
            }
            Core.settings.put(keptKey, out.toString());
        }
        readKept();
        for(Sector s : planet.sectors) name(s);
    }

    private static void readKept(){
        kept.clear();
        for(String entry : Core.settings.getString(keptKey, "").split(",")){
            String[] parts = entry.split("=");
            if(parts.length != 2) continue;
            for(Region r : Region.values()){
                if(r.name().equals(parts[1])) kept.put(Integer.parseInt(parts[0]), r);
            }
        }
    }

    private static Planet distancePlanet;
    private static int[] distances;

    /** Number of sectors to cross from the start sector (0 for itself). */
    public static int distance(Sector sector){
        if(distancePlanet != sector.planet){
            Planet planet = sector.planet;
            int[] found = new int[planet.sectors.size];
            java.util.Arrays.fill(found, -1);
            found[planet.startSector] = 0;
            Seq<Sector> queue = Seq.with(planet.sectors.get(planet.startSector));
            for(int i = 0; i < queue.size; i++){
                Sector from = queue.get(i);
                from.near(next -> {
                    if(found[next.id] >= 0) return;
                    found[next.id] = found[from.id] + 1;
                    queue.add(next);
                });
            }
            distances = found;
            distancePlanet = planet;
        }
        return distances[sector.id];
    }

    /** Deterministic: depends only on the sector's position and id, except for the sectors kept from before J6. */
    public static Region of(Sector sector){
        Region old = kept.get(sector.id);
        if(old != null) return old;

        int distance = distance(sector);
        Region region = natural(sector, distance >= farDistance);
        if(distance < farDistance || (region != Region.plains && region != Region.coal)) return region;

        //far plains and coal basins become something that depends on deliveries
        float roll = Mathf.randomSeed(sector.id * 17L + 3);
        if(distance >= craterDistance && roll < 0.5f) return Region.crater;
        if(roll < (distance >= craterDistance ? 0.55f : 0.2f)) return Region.rift;
        return region == Region.plains ? Region.mountains : Region.spores;
    }

    /** The J1 rule, without distance. */
    static Region natural(Sector sector, boolean rifts){
        if(sector.id == sector.planet.startSector) return Region.plains;
        var v = sector.tile.v;
        float poles = Math.abs(v.y);
        float rift = Simplex.noise3d(71, 2, 0.5, 1.4, v.x, v.y, v.z);
        float wet = Simplex.noise3d(37, 2, 0.5, 1.1, v.x, v.y, v.z);

        if(rifts && rift > 0.74f) return Region.rift;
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
            if(name.startsWith(r.label + " ") && Strings.canParseInt(name.substring(r.label.length() + 1))) return true;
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
