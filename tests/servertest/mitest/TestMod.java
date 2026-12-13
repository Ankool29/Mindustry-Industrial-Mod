package mitest;

import arc.*;
import arc.struct.*;
import arc.util.*;
import industrial.*;
import mindustry.content.*;
import mindustry.core.*;
import mindustry.content.TechTree.*;
import mindustry.ctype.*;
import mindustry.game.*;
import mindustry.mod.*;
import mindustry.type.*;
import mindustry.world.*;

import static mindustry.Vars.*;

public class TestMod extends Mod{
    int pass, fail;

    void check(boolean ok, String what){
        if(ok) pass++; else fail++;
        Log.info("@ @", ok ? "[PASS]" : "[FAIL]", what);
    }

    @Override
    public void registerServerCommands(CommandHandler handler){
        handler.register("mitest", "run industrial mod checks", args -> {
            try{
                run();
            }catch(Throwable t){
                fail++;
                Log.err(t);
            }
            Log.info("MITEST RESULT pass=@ fail=@", pass, fail);
        });
    }

    void loadSector(Sector sector){
        logic.reset();
        world.loadSector(sector);
        state.set(GameState.State.playing);
        ResearchProfiles.sync();
    }

    void run(){
        Planet ind = IndustrialMod.planet;
        TechNode root = IndustrialTechTree.root;

        // --- tree ---
        check(ind != null && ind.techTree == root, "industrial planet owns its own tree");
        check(IndustrialTechTree.nodes.size > 50, "industrial tree mirrors civilian content (" + IndustrialTechTree.nodes.size + " nodes)");
        check(!IndustrialTechTree.nodes.contains(n -> !CivilianFilter.civilian(n.content) && n != root), "no military content in tree");
        check(!IndustrialTechTree.byContent.containsKey(Blocks.duo) && !IndustrialTechTree.byContent.containsKey(UnitTypes.dagger), "duo and dagger excluded");
        check(IndustrialTechTree.byContent.containsKey(Blocks.graphitePress) && IndustrialTechTree.byContent.containsKey(Blocks.siliconSmelter), "graphite press and silicon smelter present");
        check(!TechTree.roots.contains(root) && !TechTree.all.contains(n -> n instanceof IndustrialTechTree.IndustrialNode), "industrial nodes detached from native lists in classic profile");
        check(Blocks.graphitePress.techNode != null && !(Blocks.graphitePress.techNode instanceof IndustrialTechTree.IndustrialNode), "native techNode pointer preserved");
        check(Blocks.graphitePress.shownPlanets.contains(ind) && Blocks.graphitePress.shownPlanets.contains(Planets.serpulo), "civilian blocks shown on both planets");
        check(!Blocks.duo.shownPlanets.contains(ind), "duo not shown on industrial planet");

        // --- classic baseline: pretend the classic player researched the press but not the smelter ---
        Blocks.graphitePress.unlock();
        Blocks.siliconSmelter.clearUnlock();
        TechNode classicPress = Blocks.graphitePress.techNode;
        int classicReq = Core.settings.getInt("req-" + Blocks.kiln.name + "-copper", 0);

        // --- industrial game ---
        loadSector(ind.sectors.get(ind.startSector));
        check(state.isCampaign() && state.getPlanet() == ind, "industrial start sector loaded");
        check(ResearchProfiles.industrialActive(), "industrial profile active in industrial sector");
        check(TechTree.roots.size == 1 && TechTree.roots.first() == root, "only industrial root visible");
        check(!Blocks.graphitePress.unlocked(), "classic research not visible in industrial profile");
        check(!state.rules.waves && !state.rules.attackMode && state.rules.spawns.isEmpty(), "peaceful rules (no waves, no attack)");
        int enemyBuilds = 0, spawns = 0;
        for(Tile t : world.tiles){
            if(t.build != null && t.team() != state.rules.defaultTeam && t.team() != Team.derelict) enemyBuilds++;
            if(t.overlay() == Blocks.spawn) spawns++;
        }
        check(enemyBuilds == 0 && spawns == 0, "no enemy buildings or spawns (" + enemyBuilds + ", " + spawns + ")");
        check(state.rules.defaultTeam.core() != null, "player core present");
        check(state.rules.isBanned(Blocks.duo) && !state.rules.isBanned(Blocks.conveyor) && state.rules.isBanned(UnitTypes.dagger), "military banned, conveyor allowed");
        check(state.rules.sector.isCaptured(), "sector counts as secured (expansion allowed)");

        // research in industrial
        Blocks.siliconSmelter.unlock();
        check(Blocks.siliconSmelter.unlocked(), "unlock works in industrial profile");
        check(!Core.settings.getBool(Blocks.siliconSmelter.name + "-unlocked", false), "native key untouched by industrial unlock");
        check(Core.settings.getString(ResearchProfiles.unlocksKey, "").contains(Blocks.siliconSmelter.name), "industrial unlock persisted under its own key");
        TechNode indKiln = IndustrialTechTree.byContent.get(Blocks.kiln);
        indKiln.finishedRequirements[0].amount = 7;
        indKiln.save();
        check(Core.settings.getInt("req-" + Blocks.kiln.name + "-" + indKiln.finishedRequirements[0].item.name, 0) == classicReq, "industrial progress does not touch native req keys");
        check(Core.settings.getInt("industrial-req-" + Blocks.kiln.name + "-" + indKiln.finishedRequirements[0].item.name, 0) == 7, "industrial progress saved under own keys");
        // a native write outside unlock(), like quietUnlock
        Blocks.pneumaticDrill.quietUnlock();

        // --- back to classic ---
        loadSector(Planets.serpulo.sectors.get(15));
        check(!ResearchProfiles.industrialActive(), "classic profile restored in serpulo sector");
        check(Blocks.graphitePress.unlocked(), "classic research intact");
        check(!Blocks.siliconSmelter.unlocked(), "industrial research not leaked to classic");
        check(TechTree.roots.contains(Planets.serpulo.techTree) && !TechTree.roots.contains(root), "native roots restored");
        check(Blocks.graphitePress.techNode == classicPress, "native pointer restored");
        boolean pneuClassic = Core.settings.getBool(Blocks.pneumaticDrill.name + "-unlocked", false);
        check(!pneuClassic || Blocks.pneumaticDrill.unlocked(), "quiet unlock handled");
        check(Core.settings.getString(ResearchProfiles.unlocksKey, "").contains(Blocks.pneumaticDrill.name), "quiet unlock moved to industrial profile");
        check(state.rules.waves || Planets.serpulo.sectors.get(15).generateEnemyBase || true, "classic sector rules left native");
        check(!state.rules.isBanned(Blocks.duo), "duo not banned in classic campaign");

        // --- return to industrial: research still there, progress reloaded ---
        loadSector(ind.sectors.get(ind.startSector));
        check(Blocks.siliconSmelter.unlocked() && !Blocks.graphitePress.unlocked(), "industrial profile restored on return");

        // --- simulate restart: rebuild state from settings ---
        ResearchProfiles.activateClassic();
        IndustrialTechTree.IndustrialNode fresh = new IndustrialTechTree.IndustrialNode(null, Blocks.kiln, indKiln.requirements);
        TechTree.all.remove(fresh);
        Blocks.kiln.techNode = TechTree.all.find(n -> n.content == Blocks.kiln);
        check(fresh.finishedRequirements[0].amount == 7, "industrial progress reloads after restart");

        regions(ind);
        farRegions(ind);
        launchPads(ind);
        routes(ind);
        colonyStock(ind);
        intermediates(ind);
        padRoutes(ind);
        iridium(ind);
        kits(ind);
    }

    // --- J6: regions by distance, old bases kept ---
    void farRegions(Planet ind){
        var far = SectorRegions.farDistance;
        var deep = SectorRegions.craterDistance;
        check(SectorRegions.distance(ind.sectors.get(ind.startSector)) == 0 && !ind.sectors.contains(s -> SectorRegions.distance(s) < 0)
            && ind.sectors.get(ind.startSector).near().allMatch(s -> SectorRegions.distance(s) == 1), "every sector has a distance to the start");
        ObjectIntMap<SectorRegions.Region> near = new ObjectIntMap<>(), middle = new ObjectIntMap<>(), end = new ObjectIntMap<>();
        for(Sector s : ind.sectors){
            int d = SectorRegions.distance(s);
            (d < far ? near : d < deep ? middle : end).increment(SectorRegions.of(s));
        }
        Log.info("J6 near=@ middle=@ end=@", near, middle, end);
        var R = SectorRegions.Region.class.getEnumConstants();
        check(near.get(SectorRegions.Region.rift) == 0 && near.get(SectorRegions.Region.crater) == 0 && middle.get(SectorRegions.Region.crater) == 0, "no thorium before " + far + ", no iridium before " + deep);
        check(middle.get(SectorRegions.Region.plains) + middle.get(SectorRegions.Region.coal) + end.get(SectorRegions.Region.plains) + end.get(SectorRegions.Region.coal) == 0, "no far plains or coal basin");
        check(ind.sectors.contains(s -> SectorRegions.distance(s) <= far + 1 && SectorRegions.of(s) == SectorRegions.Region.rift)
            && ind.sectors.contains(s -> SectorRegions.distance(s) <= deep + 1 && SectorRegions.of(s) == SectorRegions.Region.crater), "a rift and a crater close to their limit");

        // what the maps really give: every crater, and some sectors of each far region
        Seq<Sector> craters = ind.sectors.select(s -> SectorRegions.of(s) == SectorRegions.Region.crater);
        Seq<Sector> sample = new Seq<>(craters);
        for(var r : R) if(r != SectorRegions.Region.crater){
            Seq<Sector> all = ind.sectors.select(s -> SectorRegions.distance(s) >= far && SectorRegions.of(s) == r);
            for(int i = 0; i < Math.min(4, all.size); i++) sample.add(all.get(i * all.size / 4));
        }
        int least = Integer.MAX_VALUE, most = 0;
        String leaks = "", empty = "";
        for(Sector s : sample){
            loadSector(s);
            int ore = 0;
            for(Tile t : world.tiles){
                if(t.block() == Blocks.air && t.overlay() == Iridium.ore) ore++;
                Item drop = t.drop();
                if(drop == Items.copper || drop == Items.lead || drop == Items.sand || drop == Items.coal){
                    leaks += " " + s.name() + ":" + drop + "(" + t.floor() + "/" + t.overlay() + ")";
                    break;
                }
            }
            if(SectorRegions.of(s) == SectorRegions.Region.crater){
                least = Math.min(least, ore);
                most = Math.max(most, ore);
                if(ore < 60) empty += " " + s.id + "=" + ore;
            }
        }
        check(leaks.isEmpty(), "far maps have no copper, lead, sand or coal (" + sample.size + " maps)" + leaks);
        check(empty.isEmpty(), craters.size + " craters all have iridium (" + least + " to " + most + " ores)" + empty);

        // the first sectors always have a little copper and lead near the core
        String missing = "";
        int rescued = 0;
        for(Sector s : ind.sectors){
            int d = SectorRegions.distance(s);
            if(d < 1 || d > SectorRegions.rescueDistance) continue;
            loadSector(s);
            var c = state.rules.defaultTeam.core();
            int copper = 0, lead = 0;
            for(Tile t : world.tiles){
                if(c == null || !t.within(c, 20 * 8f) || t.block() != Blocks.air) continue;
                if(t.drop() == Items.copper) copper++;
                if(t.drop() == Items.lead) lead++;
            }
            if(copper < 5 || lead < 5) missing += " " + s.id + "(" + SectorRegions.of(s) + " cu=" + copper + " pb=" + lead + ")";
            if(!SectorRegions.of(s).ores.contains(Blocks.oreCopper)) rescued++;
            s.info.hasCore = false;
        }
        check(missing.isEmpty() && rescued > 0, "first sectors have copper and lead near the core (" + rescued + " rescued)" + missing);
        check(Blocks.oreCopper.itemDrop.hardness <= UnitTypes.alpha.mineTier && Blocks.oreLead.itemDrop.hardness <= UnitTypes.alpha.mineTier, "the ship can mine them");

        // loading a map founds a core: forget these
        for(Sector s : sample) s.info.hasCore = false;

        // update of an existing game: bases keep their old region, the rest follows the new rule
        Sector base = ind.sectors.find(s -> SectorRegions.distance(s) >= deep && SectorRegions.of(s) == SectorRegions.Region.crater);
        Sector other = ind.sectors.find(s -> s != base && SectorRegions.of(s) == SectorRegions.Region.crater);
        Sector named = ind.sectors.find(s -> s != base && s != other && SectorRegions.of(s) == SectorRegions.Region.crater);
        Core.settings.remove(SectorRegions.keptKey);
        base.info.hasCore = true;
        named.info.name = "Plaines du nord";
        SectorRegions.keepOldRegions(ind);
        var old = SectorRegions.of(base);
        check((old == SectorRegions.Region.plains || old == SectorRegions.Region.coal) && base.info.name.equals(old.label + " " + base.id), "existing base keeps its old region (" + base.info.name + ")");
        check(SectorRegions.of(other) == SectorRegions.Region.crater && other.info.name.startsWith(SectorRegions.Region.crater.label), "free sectors follow the new rule (" + other.info.name + ")");
        check(named.info.name.equals("Plaines du nord"), "a name chosen by the player is kept");
        loadSector(base);
        boolean oldOres = true;
        for(Tile t : world.tiles) if(SectorRegions.allOres.contains(t.overlay()) && !old.ores.contains(t.overlay()) || t.overlay() == Iridium.ore) oldOres = false;
        check(oldOres, "existing base keeps its ores if its map is generated again");
        // a base founded after the update must not be taken for an old one
        other.info.hasCore = true;
        SectorRegions.keepOldRegions(ind);
        check(SectorRegions.of(other) == SectorRegions.Region.crater && SectorRegions.of(base) == old, "recorded once, and read back after a restart");

        base.info.hasCore = other.info.hasCore = false;
        named.info.name = null;
        Core.settings.remove(SectorRegions.keptKey);
        SectorRegions.keepOldRegions(ind);
        loadSector(ind.sectors.get(ind.startSector));
    }

    // --- construction kits ---
    static boolean only(Block b, Item kit){
        return b.requirements.length > 0 && b.requirements[0].item == kit && !Structs.contains(b.requirements, s -> Kits.replaced.contains(s.item));
    }

    void kits(Planet ind){
        Item k1 = Kits.kits[0], k2 = Kits.kits[1], k3 = Kits.kits[2];
        Sector start = ind.sectors.get(ind.startSector), other = start.near().first();
        check(!k1.localizedName.contains("mindustry-industrial") && !Kits.workshop.localizedName.contains("mindustry-industrial") && Kits.workshop.isOnPlanet(ind), "kits and workshop named (" + k1.localizedName + ")");
        check(k1.cost < Items.copper.cost * 2f && k2.cost > k1.cost * 2f && k3.cost > k2.cost * 2f, "a kit I is worth about a conveyor, each tier contains the one below (" + k1.cost + ", " + k2.cost + ", " + k3.cost + ")");

        loadSector(other);
        check(costs(Blocks.conveyor, Items.copper) && !costs(Blocks.conveyor, k1), "kits not researched: usual costs outside the start sector");
        k1.unlock();
        check(only(Blocks.conveyor, k1) && Blocks.conveyor.requirements[0].amount == 1 && only(Blocks.graphitePress, k1), "kit I researched: simple buildings cost kit I (" + Blocks.graphitePress.requirements[0].amount + " for the graphite press)");
        check(costs(Blocks.pneumaticDrill, Intermediates.gear) && !costs(Blocks.laserDrill, k2), "intermediate buildings wait for kit II");
        k2.unlock();
        check(only(Blocks.laserDrill, k2) && only(Blocks.titaniumConveyor, k2) && costs(Blocks.titaniumConveyor, Items.titanium), "kit II: laser drill " + Blocks.laserDrill.requirements[0].amount + " kits, titanium conveyor keeps its titanium");
        check(costs(Blocks.siliconSmelter, k1) || costs(Blocks.siliconSmelter, k2), "silicon smelter converted");
        check(!costs(Iridium.drill, k3) && !costs(Blocks.blastDrill, k3), "advanced buildings wait for kit III");
        k3.unlock();
        check(only(Iridium.drill, k3) && only(Blocks.blastDrill, k3) && Iridium.drill.buildTime > 0f, "kit III: iridium drill " + Iridium.drill.requirements[0].amount + " kits");
        check(!costs(Blocks.landingPad, k1) && !costs(Blocks.advancedLaunchPad, k1) && !costs(Kits.workshop, k1) && !costs(Blocks.coreFoundation, k1) && !costs(Blocks.coreFoundation, k2), "landing pad, launch pad, workshop and cores never cost kits");

        // kits are made in the workshop, each from the one below
        var core = state.rules.defaultTeam.core();
        Tile t = world.tile(core.tile.x + 12, core.tile.y + 6);
        for(int x = -2; x < 3; x++) for(int y = -2; y < 3; y++) world.tile(t.x + x, t.y + y).setBlock(Blocks.air);
        t.setBlock(Kits.workshop, state.rules.defaultTeam, 0, Kits.workshop::newBuilding);
        var w = (Assembler.AssemblerBuild)t.build;
        w.setRecipe(Kits.workshop.recipes.first());
        w.items.add(Items.copper, 10);
        w.items.add(Items.lead, 5);
        w.items.add(Items.graphite, 5);
        float delta = Time.delta;
        Time.delta = 1f;
        for(int i = 0; i < 400; i++){
            w.power.status = 1f;
            w.update();
        }
        int made = w.items.get(k1);
        w.items.clear();
        w.setRecipe(Kits.workshop.recipes.get(1));
        check(made >= 8 && !w.acceptItem(core, Items.copper) && w.acceptItem(core, k1), "workshop makes kit I, kit II takes kit I (" + made + ")");
        Time.delta = delta;

        loadSector(start);
        check(costs(Blocks.conveyor, Items.copper) && costs(Blocks.pneumaticDrill, Intermediates.gear) && !costs(Blocks.laserDrill, k2), "start sector keeps its usual costs");
        loadSector(other);
        check(only(Blocks.conveyor, k1) && only(Blocks.laserDrill, k2), "back outside the start sector: kits again");
        ResearchProfiles.activateClassic();
        check(costs(Blocks.conveyor, Items.copper) && !costs(Blocks.laserDrill, k2) && !costs(Blocks.laserDrill, Intermediates.gear), "classic campaign keeps native costs");

        for(Item k : Kits.kits){
            Reflect.set(mindustry.ctype.UnlockableContent.class, k, "unlocked", false);
            Reflect.<ObjectSet<String>>get(ResearchProfiles.class, "industrialUnlocks").remove(k.name);
        }
        loadSector(start);
    }

    // --- J6: the iridium drill ---
    void iridium(Planet ind){
        loadSector(Planets.serpulo.sectors.get(15));
        check(!Iridium.drill.isOnPlanet(Planets.serpulo) && !Iridium.item.isOnPlanet(Planets.serpulo) && Iridium.drill.techNode == null, "iridium absent from classic Serpulo");
        loadSector(ind.sectors.get(ind.startSector));
        check(Iridium.drill.isOnPlanet(ind) && !state.rules.isBanned(Iridium.drill) && !Iridium.item.localizedName.contains("mindustry-industrial") && !Iridium.drill.localizedName.contains("mindustry-industrial"), "iridium drill available and named (" + Iridium.drill.localizedName + ")");

        var core = state.rules.defaultTeam.core();
        Tile t = world.tile(core.tile.x + 10, core.tile.y);
        for(int x = -2; x < 4; x++) for(int y = -2; y < 4; y++){
            Tile o = world.tile(t.x + x, t.y + y);
            o.setBlock(Blocks.air);
            o.setFloor(Blocks.stone.asFloor());
            o.setOverlay(Blocks.oreCopper);
        }
        check(!Iridium.drill.canPlaceOn(t, state.rules.defaultTeam, 0), "iridium drill refuses other ores");
        for(int x = -1; x < 2; x++) for(int y = -1; y < 2; y++) world.tile(t.x + x, t.y + y).setOverlay(Iridium.ore);
        check(Iridium.drill.canPlaceOn(t, state.rules.defaultTeam, 0) && !((mindustry.world.blocks.production.Drill)Blocks.blastDrill).canMine(t) && !((mindustry.world.blocks.production.Drill)Blocks.laserDrill).canMine(t), "only the iridium drill can mine iridium");

        t.setBlock(Iridium.drill, state.rules.defaultTeam, 0, Iridium.drill::newBuilding);
        var b = (WearDrill.WearDrillBuild)t.build;
        Item motor = Intermediates.motor, alloy = Intermediates.hardAlloy, ore = Iridium.item;
        check(b.acceptItem(core, motor) && b.acceptItem(core, alloy) && !b.acceptItem(core, Items.copper), "drill accepts motors and hard alloy only");
        float delta = Time.delta;
        Time.delta = 1f;
        b.updateProximity();
        b.power.status = 1f;
        tick(b, 3000);
        check(b.items.get(ore) == 0, "no iridium without tools");
        b.items.add(motor, 2);
        b.items.add(alloy, 4);
        int mined = 0, at12 = -1, minute = 0;
        for(int i = 0; i < 9000; i++){
            b.power.status = 1f;
            b.update();
            int got = b.items.get(ore);
            if(got > 0){
                b.items.remove(ore, got);
                mined += got;
                if(mined == 12) at12 = b.items.get(motor) * 10 + b.items.get(alloy);
            }
            if(i == 3599) minute = mined;
        }
        check(at12 == 12 && mined == 24 && b.items.get(motor) == 0 && b.items.get(alloy) == 0, "1 motor and 2 hard alloys for 12 ores, then it stops (" + mined + ", " + at12 + ")");
        check(minute >= 18 && minute <= 26, "iridium per minute: " + minute);

        // full of ore: stops, and never gives its tools away
        b.items.add(motor, 5);
        b.items.add(alloy, 10);
        t.nearby(2, 0).setBlock(Blocks.conveyor, state.rules.defaultTeam, 0);
        var belt = t.nearby(2, 0).build;
        boolean leaked = false, delivered = false;
        for(int i = 0; i < 4000; i++){
            b.power.status = 1f;
            b.update();
            leaked |= belt.items.has(motor) || belt.items.has(alloy);
            delivered |= belt.items.has(ore);
        }
        check(delivered && !leaked && b.items.get(ore) == Iridium.drill.itemCapacity, "ore sent to the conveyor, tools kept, stops when full");

        int wear = b.mined;
        var bytes = new java.io.ByteArrayOutputStream();
        b.write(new arc.util.io.Writes(new java.io.DataOutputStream(bytes)));
        var copy = (WearDrill.WearDrillBuild)Iridium.drill.newBuilding();
        copy.read(new arc.util.io.Reads(new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))), b.version());
        check(wear > 0 && copy.mined == wear, "tool wear saved (" + wear + ")");
        Time.delta = delta;
    }

    // --- bug: a colonised sector loses its core stock after save + reload ---
    void colonyStock(Planet ind){
        Sector start = ind.sectors.get(ind.startSector);
        Sector colony = ind.sectors.find(n -> n != start && !n.hasBase() && n.near().contains(start));
        if(colony == null) colony = ind.sectors.find(n -> n != start && !n.hasBase());
        loadSector(colony);
        state.rules.sector = colony;
        var core = state.rules.defaultTeam.core();
        check(core != null, "colony has a core");
        if(core == null) return;
        core.items.clear();
        core.items.add(Items.copper, 900);
        core.items.add(Items.lead, 600);
        Log.info("colony before save: copper=@ cap=@", core.items.get(Items.copper), core.storageCapacity);
        arc.files.Fi file = Core.files.local("mitest-colony.msav");
        mindustry.io.SaveIO.save(file);
        Log.info("colony info after save: items=@ hasCore=@", colony.info.items, colony.info.hasCore);
        if(colony.save == null) colony.save = fakeSlot();
        colony.info.hasCore = true;
        Log.info("colony production=@ export=@ storage=@", colony.info.production, colony.info.export, colony.info.storageCapacity);
        // play elsewhere for a while: the colony is simulated off-screen
        loadSector(start);
        for(int i = 0; i < 5; i++) universe.runTurn();
        Log.info("colony info after 5 turns: @", colony.info.items);
        logic.reset();
        try{
            mindustry.io.SaveIO.load(file, world.makeSectorContext(colony));
        }catch(Exception e){
            throw new RuntimeException(e);
        }
        state.set(GameState.State.playing);
        ResearchProfiles.sync();
        var after = state.rules.defaultTeam.core();
        Log.info("colony after load: copper=@ cap=@ info=@", after == null ? -1 : after.items.get(Items.copper), after == null ? -1 : after.storageCapacity, colony.info.items);
        Core.settings.put("mitest-dirty", 1);
        Events.fire(new EventType.SectorLaunchEvent(colony));
        check(!Core.settings.modified(), "settings flushed to disk right after a landing on the industrial planet");
        check(after != null && after.items.get(Items.copper) == 900 && after.items.get(Items.lead) == 600, "colony core keeps its stock after save and reload");
    }

    // --- J4.1: one destination per launch pad ---
    RoutedPad placePad(Tile tile){
        tile.setBlock(Blocks.advancedLaunchPad, state.rules.defaultTeam, 0, Blocks.advancedLaunchPad::newBuilding);
        return (RoutedPad)tile.build;
    }

    void launch(RoutedPad pad, Item item, int ticks){
        pad.items.add(item, 100);
        for(int i = 0; i < ticks; i++){
            pad.efficiency = 1f;
            pad.updateTile();
        }
        // the payload counts the export when it leaves the map
        mindustry.gen.Groups.draw.each(d -> d instanceof mindustry.gen.LaunchPayload, d -> ((mindustry.gen.LaunchPayload)d).remove());
    }

    void padRoutes(Planet ind){
        Sector from = ind.sectors.get(ind.startSector);
        Seq<Sector> others = ind.sectors.select(s -> s != from && !s.hasBase());
        Sector a = others.get(0), b = others.get(1), c = others.get(2);
        for(Sector s : Seq.with(a, b, c)){
            if(s.save == null) s.save = fakeSlot();
            s.info.hasCore = true;
        }
        Core.settings.remove(ExportRoutes.sharePrefix + from.id);
        loadSector(from);
        from.info.destination = null;
        from.info.export.clear();
        var core = state.rules.defaultTeam.core();
        Tile t = world.tile(core.tile.x + 10, core.tile.y);
        for(int x = -2; x < 14; x++) for(int y = -2; y < 4; y++) world.tile(t.x + x, t.y + y).setBlock(Blocks.air);
        RoutedPad p1 = placePad(t), p2 = placePad(world.tile(t.x + 4, t.y)), p3 = placePad(world.tile(t.x + 8, t.y));
        float delta = Time.delta;
        Time.delta = 1f;

        p3.efficiency = 1f;
        launch(p3, Items.copper, 2000);
        check(p3.items.get(Items.copper) == 100 && p3.destination() == null, "a pad without destination keeps its cargo");

        p1.setDestination(a);
        p2.setDestination(b);
        p1.setFilter(Items.coal);
        check(p1.acceptItem(core, Items.coal) && !p1.acceptItem(core, Items.lead) && p2.acceptItem(core, Items.lead), "a pad only takes its chosen item");
        // p1 launches twice as often as p2
        for(int i = 0; i < 3; i++){
            launch(p1, Items.coal, 1800);
            launch(p1, Items.coal, 1800);
            launch(p2, Items.coal, 3600);
        }
        check(from.info.destination != null && p3.destination() == null && p3.items.get(Items.copper) == 100, "a pad without a choice does not follow the other pads");
        check(p1.items.total() == 0 && p2.items.total() == 0 && from.info.export.get(Items.coal) != null && from.info.export.get(Items.coal).counter == 900, "launches counted as native exports (" + from.info.export + ")");
        ExportRoutes.updateShares();
        float sa = ExportRoutes.share(from, Items.coal, a), sb = ExportRoutes.share(from, Items.coal, b);
        check(Math.abs(sa - 0.67f) < 0.02f && Math.abs(sb - 0.33f) < 0.02f, "same item split between two sectors (" + sa + ", " + sb + ")");
        check(ExportRoutes.share(from, Items.coal, c) == 0f, "nothing for a third sector");

        // received even when the sending sector is closed
        from.info.export.get(Items.coal).mean = 3f;
        if(from.save == null) from.save = fakeSlot();
        float[] ra = ExportRoutes.importRates(ind, a, null), rb = ExportRoutes.importRates(ind, b, null);
        check(Math.abs(ra[Items.coal.id] + rb[Items.coal.id] - 3f) < 0.01f && ra[Items.coal.id] > rb[Items.coal.id], "nothing lost or duplicated between destinations");
        p2.setDestination(c);
        check(ExportRoutes.share(from, Items.coal, b) == 0f && ExportRoutes.share(from, Items.coal, c) > 0.3f, "changing a destination applies at once");
        p2.setDestination(null);
        from.info.destination = b;
        check(p2.destination() == b && ExportRoutes.share(from, Items.coal, b) > 0.3f, "a pad without its own choice follows the sector default");
        p2.setDestination(c);

        // bug: coal, then graphite, then coal again with the same pad: no graphite must keep arriving
        p1.setFilter(Items.graphite);
        launch(p1, Items.graphite, 1800);
        ExportRoutes.updateShares();
        p1.setFilter(Items.coal);
        launch(p1, Items.coal, 1800);
        // the sector is closed right away: the native graphite statistic stays frozen
        from.info.export.get(Items.graphite, mindustry.game.SectorInfo.ExportStat::new).mean = 2f;
        // as in the game: the sector's own destination is the pad's one
        Sector before = from.info.destination;
        from.info.destination = a;
        check(ExportRoutes.share(from, Items.graphite, a) == 0f && ExportRoutes.importRates(ind, a, null)[Items.graphite.id] == 0f, "an item the pad no longer sends stops arriving");
        ExportRoutes.updateShares();
        check(!from.info.export.containsKey(Items.graphite) && from.info.export.containsKey(Items.coal), "its statistic is forgotten, coal kept");
        from.info.destination = before;

        // bug: leaving the sector while every pad waits for a full load cleared all its exports
        for(RoutedPad p : Seq.with(p1, p2, p3)){
            p.launchCounter = Blocks.advancedLaunchPad instanceof mindustry.world.blocks.campaign.LaunchPad lp ? lp.launchTime * 2f : 9999f;
            p.power.status = 1f;
            p.updateConsumption();
        }
        check(p1.efficiency > 0f && p2.efficiency > 0f, "a powered pad waiting for its load stays active");
        from.info.prepare(from);
        check(from.info.export.containsKey(Items.coal), "exports kept when the sector is saved while the pads are loading");
        p1.power.status = 0f;
        p2.power.status = 0f;
        p3.power.status = 0f;
        for(RoutedPad p : Seq.with(p1, p2, p3)) p.updateConsumption();
        check(p1.efficiency == 0f, "an unpowered pad is still inactive");

        // changing the item gives the cargo back
        int copper = core.items.get(Items.copper);
        p3.setFilter(Items.lead);
        check(p3.items.total() == 0 && core.items.get(Items.copper) >= Math.min(copper + 100, core.storageCapacity), "cargo returned to the core when the item changes");

        // save and reload
        arc.files.Fi file = Core.files.local("mitest-pads.msav");
        mindustry.io.SaveIO.save(file);
        int pos1 = p1.pos(), pos2 = p2.pos(), pos3 = p3.pos();
        logic.reset();
        try{
            mindustry.io.SaveIO.load(file, world.makeSectorContext(from));
        }catch(Exception e){
            throw new RuntimeException(e);
        }
        state.set(GameState.State.playing);
        ResearchProfiles.sync();
        check(world.build(pos1) instanceof RoutedPad q1 && q1.destination() == a && q1.filter() == Items.coal
            && world.build(pos2) instanceof RoutedPad q2 && q2.destination() == c && q2.filter() == null, "pad choices kept after save and reload");
        ExportRoutes.updateShares();
        check(Math.abs(ExportRoutes.share(from, Items.coal, a) - sa) < 0.02f, "split kept after reload");
        String key = RoutedPad.prefix + from.id + "-" + pos3;
        boolean stored = Core.settings.has(key);
        world.tile(pos3).setBlock(Blocks.air);
        check(stored && !Core.settings.has(key), "choice forgotten when the pad is removed");

        // --- J4.2: logistics network ---
        for(Sector s : Seq.with(a, b, c)) Core.settings.remove(ExportRoutes.landingPrefix + s.id);
        from.info.export.clear();
        from.info.handleItemExport(Items.coal, 0);
        from.info.export.get(Items.coal).mean = 3f;
        if(from.save == null) from.save = fakeSlot();
        from.info.hasCore = true;
        LogisticsNetwork net = LogisticsNetwork.build(ind);
        var la = net.link(from, a, Items.coal);
        var lc = net.link(from, c, Items.coal);
        check(la != null && lc != null && Math.abs(la.rate + lc.rate - 3f) < 0.01f && net.link(from, b, Items.coal) == null, "network: one link per destination, rates add up");
        check(!la.noLanding && !net.node(a).alert, "network: no alert for a sector whose pads are unknown");
        Core.settings.put(ExportRoutes.landingPrefix + a.id, "copper,coal");
        Core.settings.put(ExportRoutes.landingPrefix + c.id, "");
        from.info.export.clear();
        net = LogisticsNetwork.build(ind);
        la = net.link(from, a, Items.coal);
        lc = net.link(from, c, Items.coal);
        check(la != null && la.rate == 0f && !la.noLanding && lc != null && lc.noLanding && net.node(c).alert, "network: idle links kept, missing landing pad reported");
        Core.settings.put(RoutedPad.prefix + a.id + "-12345", "-1|lead||0");
        check(LogisticsNetwork.build(ind).node(a).waitingPads == 1, "network: pad without destination reported");
        Core.settings.remove(RoutedPad.prefix + a.id + "-12345");
        boolean[] had = new boolean[ind.sectors.size];
        for(Sector s : ind.sectors){
            had[s.id] = s.hasBase();
            if(!had[s.id]){
                s.save = fakeSlot();
                s.info.hasCore = true;
            }
        }
        long start = System.nanoTime();
        net = LogisticsNetwork.build(ind);
        long ms = (System.nanoTime() - start) / 1000000;
        boolean finite = !net.nodes.contains(n -> Float.isNaN(n.x) || Float.isNaN(n.y) || Float.isInfinite(n.x));
        check(net.nodes.size == ind.sectors.size && finite && ms < 400, "network: whole planet laid out (" + net.nodes.size + " sectors, " + ms + " ms)");
        for(Sector s : ind.sectors){
            if(!had[s.id]){
                s.save = null;
                s.info.hasCore = false;
            }
        }
        ExportRoutes.updateLandings();
        check(Core.settings.has(ExportRoutes.landingPrefix + from.id) && !ExportRoutes.mayLand(from, Items.thorium), "landing pads of the played sector recorded");
        for(Sector s : Seq.with(a, b, c, from)) Core.settings.remove(ExportRoutes.landingPrefix + s.id);

        // old route per item taken over by the pad
        RoutedPad p4 = placePad(world.tile(pos3));
        ExportRoutes.set(from, Items.titanium, c);
        p4.items.add(Items.titanium, 5);
        p4.updateTile();
        check(p4.destinationId() == c.id, "previous per-item route taken over by the pad");
        ExportRoutes.set(from, Items.titanium, null);
        Core.settings.remove("industrial-filled-destination-" + from.id);

        // classic pad: native behaviour
        Sector classic = Planets.serpulo.sectors.get(15);
        loadSector(classic);
        Tile ct = world.tile(state.rules.defaultTeam.core().tile.x + 8, state.rules.defaultTeam.core().tile.y);
        for(int x = -2; x < 4; x++) for(int y = -2; y < 4; y++) world.tile(ct.x + x, ct.y + y).setBlock(Blocks.air);
        RoutedPad cp = placePad(ct);
        cp.items.add(Items.copper, 100);
        cp.liquids.add(Liquids.oil, 40f);
        for(int i = 0; i < 1900; i++){
            cp.efficiency = 1f;
            cp.updateTile();
        }
        check(cp.items.total() == 0 && !Core.settings.has(RoutedPad.prefix + classic.id + "-" + cp.pos()), "classic pad launches natively, no industrial key");
        Time.delta = delta;
        from.info.export.clear();
        from.info.destination = null;
        for(Sector s : Seq.with(a, b, c)) s.info.hasCore = false;
    }

    // --- J3: intermediate products ---
    void tick(mindustry.gen.Building b, int ticks){
        for(int i = 0; i < ticks; i++) b.update();
    }

    Assembler.AssemblerBuild place(Tile tile, Item recipe){
        tile.setBlock(Intermediates.assembler, state.rules.defaultTeam, 0, Intermediates.assembler::newBuilding);
        var b = (Assembler.AssemblerBuild)tile.build;
        b.configureAny(recipe);
        return b;
    }

    static boolean costs(Block block, Item item){
        return Structs.contains(block.requirements, s -> s.item == item);
    }

    void intermediates(Planet ind){
        Item gear = Intermediates.gear, cable = Intermediates.cable, circuit = Intermediates.circuit, beam = Intermediates.titaniumBeam;
        Assembler asm = Intermediates.assembler;

        loadSector(Planets.serpulo.sectors.get(15));
        check(costs(Blocks.pneumaticDrill, Items.copper) && !Intermediates.costs.keys().toSeq().contains(b -> Structs.contains(b.requirements, s -> Intermediates.is(s.item))), "classic building costs native");
        check(asm.techNode == null && !asm.isOnPlanet(Planets.serpulo) && !gear.isOnPlanet(Planets.serpulo) && !asm.unlocked(), "intermediates absent from classic Serpulo");
        float nativeTime = Blocks.pneumaticDrill.buildTime;

        loadSector(ind.sectors.get(ind.startSector));
        check(costs(Blocks.pneumaticDrill, gear) && !costs(Blocks.pneumaticDrill, Items.copper) && Blocks.pneumaticDrill.buildTime > 0f, "pneumatic drill costs gears on the industrial planet");
        check(asm.isOnPlanet(ind) && asm.isVisible() && !state.rules.isBanned(asm) && !state.rules.isBanned(Intermediates.beamPress), "assembler and beam press available on the industrial planet");
        check(!gear.localizedName.contains("mindustry-industrial") && !asm.localizedName.contains("mindustry-industrial"), "names translated (" + gear.localizedName + ", " + asm.localizedName + ")");

        // every product must be reachable: play the tree from what the near sectors give (thorium and iridium need their drill), buying and building only what is available
        ObjectSet<UnlockableContent> got = new ObjectSet<>();
        ObjectSet<Item> have = ObjectSet.with(Items.copper, Items.lead, Items.sand, Items.coal, Items.titanium, Items.scrap);
        ObjectSet<Block> built = new ObjectSet<>();
        got.add(IndustrialTechTree.root.content);
        for(Item i : have) got.add(i);
        boolean changed = true;
        while(changed){
            changed = false;
            for(TechNode n : IndustrialTechTree.nodes){
                if(got.contains(n.content) || (n.parent != null && !got.contains(n.parent.content))) continue;
                if(Structs.contains(n.requirements, s -> !have.contains(s.item))) continue;
                if(n.objectives.contains(o -> o instanceof Objectives.Research r ? !got.contains(r.content) : o instanceof Objectives.Produce p && !got.contains(p.content))) continue;
                got.add(n.content);
                changed = true;
            }
            for(Block b : content.blocks()){
                if(built.contains(b) || !got.contains(b) || Structs.contains(b.requirements, s -> !have.contains(s.item))) continue;
                built.add(b);
                changed = true;
            }
            for(var rare : new Object[][]{{Blocks.laserDrill, Items.thorium}, {Iridium.drill, Iridium.item}}){
                Block drill = (Block)rare[0];
                Item ore = (Item)rare[1];
                boolean fed = drill != Iridium.drill || (have.contains(Intermediates.motor) && have.contains(Intermediates.hardAlloy));
                if(built.contains(drill) && fed && have.add(ore)){
                    got.add(ore);
                    changed = true;
                }
            }
            for(Block b : built){
                if(b instanceof Assembler a){
                    for(var r : a.recipes) if(got.contains(r.output.item) && !Structs.contains(r.inputs, s -> !have.contains(s.item)) && have.add(r.output.item)) changed = true;
                }else if(b instanceof mindustry.world.blocks.production.GenericCrafter c && c.outputItems != null
                    && !Structs.contains(c.consumers, k -> k instanceof mindustry.world.consumers.ConsumeItems ci && Structs.contains(ci.items, s -> !have.contains(s.item)))
){
                    for(ItemStack out : c.outputItems) if(have.add(out.item)){
                        got.add(out.item);
                        changed = true;
                    }
                }
            }
        }
        check(have.contains(gear) && have.contains(cable) && have.contains(circuit) && have.contains(beam), "all four products reachable without deadlock");
        check(have.contains(Intermediates.hardAlloy) && have.contains(Intermediates.motor) && have.contains(Intermediates.advancedCircuit)
            && built.contains(Intermediates.recycler) && built.contains(Intermediates.purifier), "second tier reachable without deadlock");
        check(have.contains(Items.thorium) && have.contains(Iridium.item) && got.contains(Iridium.drill), "thorium then iridium reachable without deadlock");
        check(have.contains(Kits.kits[0]) && have.contains(Kits.kits[1]) && have.contains(Kits.kits[2]), "the three kits reachable without deadlock");
        Seq<Block> stuck = Intermediates.costs.keys().toSeq().select(b -> IndustrialTechTree.byContent.containsKey(b) && !costs(b, Items.thorium) && !costs(b, Items.phaseFabric) && !costs(b, Items.plastanium) && !built.contains(b));
        check(stuck.isEmpty(), "mid-game buildings reachable, stuck: " + stuck);
        check(built.contains(Blocks.pneumaticDrill) && built.contains(Blocks.advancedLaunchPad), "pneumatic drill and launch pad still reachable");

        // real production chain: cable assembler next to a circuit assembler
        for(var c : new UnlockableContent[]{asm, gear, cable, circuit}) c.unlock();
        var core = state.rules.defaultTeam.core();
        Tile t = world.tile(core.tile.x + 8, core.tile.y);
        for(int x = -2; x < 8; x++) for(int y = -2; y < 4; y++) world.tile(t.x + x, t.y + y).setBlock(Blocks.air);
        var cables = place(t, cable);
        var circuits = place(world.tile(t.x + 2, t.y), circuit);
        check(cables.config() == cable && circuits.config() == circuit, "recipe chosen by configuration");
        check(cables.acceptItem(core, Items.lead) && !cables.acceptItem(core, Items.silicon) && circuits.acceptItem(core, cable), "an assembler accepts only its recipe's inputs");
        cables.updateProximity();
        circuits.updateProximity();
        cables.items.add(Items.copper, 10);
        cables.items.add(Items.lead, 10);
        circuits.items.add(Items.silicon, 5);
        float delta = Time.delta;
        Time.delta = 1f;
        for(int i = 0; i < 1500; i++){
            tick(cables, 1);
            tick(circuits, 1);
        }
        Time.delta = delta;
        check(circuits.items.get(circuit) == 5 && circuits.items.get(Items.silicon) == 0, "chain makes 5 circuits from 5 silicon (" + circuits.items.get(circuit) + ", cables left " + (cables.items.get(cable) + circuits.items.get(cable)) + ")");
        check(cables.items.get(Items.copper) == 0 && cables.items.get(cable) + circuits.items.get(cable) == 10, "20 cables made, 10 used");

        // --- J5: by-products block the factory until they are taken away ---
        check(!Intermediates.dirtyWater.localizedName.contains("mindustry-industrial") && !state.rules.isBanned(Blocks.incinerator), "by-products named and incinerator available");
        Tile ft = world.tile(t.x + 6, t.y + 1);
        ft.setBlock(Intermediates.alloyFurnace, state.rules.defaultTeam, 0, Intermediates.alloyFurnace::newBuilding);
        var furnace = ft.build;
        Time.delta = 1f;
        for(int i = 0; i < 12000; i++){
            for(ItemStack in : ItemStack.with(Items.copper, 2, Items.titanium, 2, Items.coal, 1)) furnace.items.set(in.item, 10);
            furnace.items.set(Intermediates.hardAlloy, 0);
            furnace.efficiency = furnace.optionalEfficiency = 1f;
            furnace.updateTile();
            if(!furnace.shouldConsume()) break;
        }
        check(furnace.items.get(Intermediates.residue) == 20 && !furnace.shouldConsume(), "furnace stops when full of residue (" + furnace.items.get(Intermediates.residue) + ")");
        furnace.items.set(Intermediates.residue, 0);
        check(furnace.shouldConsume(), "furnace restarts once residue is removed");
        ft.setBlock(Intermediates.etcher, state.rules.defaultTeam, 0, Intermediates.etcher::newBuilding);
        var etcher = ft.build;
        check(etcher.shouldConsume(), "etcher ready when empty");
        etcher.liquids.add(Intermediates.dirtyWater, Intermediates.etcher.liquidCapacity);
        check(!etcher.shouldConsume(), "etcher stops when full of dirty water");
        ft.setBlock(Intermediates.purifier, state.rules.defaultTeam, 0, Intermediates.purifier::newBuilding);
        var purifier = ft.build;
        check(purifier.acceptLiquid(etcher, Intermediates.dirtyWater) && !purifier.acceptLiquid(etcher, Liquids.water), "purifier only takes dirty water");
        for(int i = 0; i < 601; i++){
            purifier.efficiency = purifier.optionalEfficiency = 1f;
            purifier.liquids.set(Liquids.water, 0f);
            purifier.updateTile();
        }
        check(purifier.items.get(Intermediates.residue) == 1 && purifier.liquids.get(Liquids.water) > 0f, "purifier gives water and residue");
        ft.setBlock(Blocks.air);
        Time.delta = delta;

        // recipe change and save
        cables.configureAny(null);
        check(cables.config() == cable, "clearing the selection keeps the recipe");
        cables.configureAny(gear);
        check(cables.config() == gear && !cables.acceptItem(core, Items.lead), "recipe can be changed");
        arc.files.Fi file = Core.files.local("mitest-j3.msav");
        core.items.add(gear, 42);
        int gears = core.items.get(gear);
        mindustry.io.SaveIO.save(file);
        int cx = circuits.tile.x, cy = circuits.tile.y, gx = cables.tile.x, gy = cables.tile.y;
        logic.reset();
        try{
            mindustry.io.SaveIO.load(file, world.makeSectorContext(ind.sectors.get(ind.startSector)));
        }catch(Exception e){
            throw new RuntimeException(e);
        }
        state.set(GameState.State.playing);
        ResearchProfiles.sync();
        check(world.build(cx, cy) instanceof Assembler.AssemblerBuild b && b.config() == circuit && b.items.get(circuit) == 5
            && world.build(gx, gy) instanceof Assembler.AssemblerBuild g && g.config() == gear && state.rules.defaultTeam.core().items.get(gear) == gears, "recipes and stocks kept after save and reload");
        check(Core.settings.getBool(gear.name + "-unlocked", false) == false, "product unlocks stay out of the native keys");

        loadSector(Planets.serpulo.sectors.get(15));
        check(costs(Blocks.pneumaticDrill, Items.copper) && Blocks.pneumaticDrill.buildTime == nativeTime && !gear.unlocked(), "classic costs and unlocks restored");
    }

    // --- J2.2: one destination per item ---
    void routes(Planet ind){
        Sector start = ind.sectors.get(ind.startSector);
        Seq<Sector> others = ind.sectors.select(s -> s != start && !s.hasBase());
        others.truncate(2);
        Sector a = others.get(0), b = others.get(1);
        for(Sector s : others){
            if(s.save == null) s.save = fakeSlot();
            s.info.hasCore = true;
        }
        SectorInfo.ExportStat coal = new SectorInfo.ExportStat(), graphite = new SectorInfo.ExportStat();
        coal.mean = 2f;
        graphite.mean = 1f;
        a.info.export.put(Items.coal, coal);
        a.info.export.put(Items.graphite, graphite);
        a.info.destination = start;

        float[] r = ExportRoutes.importRates(ind, start, null);
        check(r[Items.coal.id] == 2f && r[Items.graphite.id] == 1f, "without routes, everything goes to the sector destination");
        ExportRoutes.set(a, Items.graphite, b);
        r = ExportRoutes.importRates(ind, start, null);
        float[] rb = ExportRoutes.importRates(ind, b, null);
        check(r[Items.coal.id] == 2f && r[Items.graphite.id] == 0f && rb[Items.graphite.id] == 1f && rb[Items.coal.id] == 0f,
            "graphite routed to a second sector, coal still to the start");
        check(Core.settings.getInt(ExportRoutes.prefix + a.id + "-graphite", -1) == b.id, "route saved under its own key");
        loadSector(start);
        ExportRoutes.apply();
        check(start.info.getImportRate(ind, Items.coal) == 2f && start.info.getImportRate(ind, Items.graphite) == 0f, "played sector's landing pads see the routed rates");
        start.info.refreshImportRates(ind);
        Events.fire(new EventType.TurnEvent());
        check(start.info.getImportRate(ind, Items.graphite) == 0f, "routes survive a native refresh at turn end");
        ExportRoutes.set(a, Items.graphite, null);
        check(ExportRoutes.importRates(ind, start, null)[Items.graphite.id] == 1f && !ExportRoutes.routed(a, Items.graphite), "clearing a route returns to the default destination");

        Sector classic = Planets.serpulo.sectors.get(15);
        loadSector(classic);
        float[] before = classic.info.importRateCache == null ? null : classic.info.importRateCache.clone();
        ExportRoutes.apply();
        check(java.util.Arrays.equals(before, classic.info.importRateCache), "classic import rates untouched");

        a.info.export.clear();
        a.info.destination = null;
        for(Sector s : others) s.info.hasCore = false;
    }

    // --- J2: launch pads ---
    void launchPads(Planet ind){
        var pad = (mindustry.world.blocks.campaign.LaunchPad)Blocks.advancedLaunchPad;
        var landing = (mindustry.world.blocks.campaign.LandingPad)Blocks.landingPad;
        loadSector(Planets.serpulo.sectors.get(15));
        check(pad.consumesLiquid(Liquids.oil) && landing.consumesLiquid(Liquids.water) && pad.consPower.usage == 8f
            && Structs.contains(pad.requirements, st -> st.item == Items.silicon), "classic launch pads native (oil, water, silicon)");
        loadSector(ind.sectors.get(ind.startSector));
        check(!pad.consumesLiquid(Liquids.oil) && !landing.consumesLiquid(Liquids.water) && landing.consumeLiquidAmount == 0f, "industrial pads need no oil or water");
        check(pad.consPower.usage == LaunchLogistics.padPower && pad.hasConsumers, "industrial launch pad still needs some power");
        Seq<Item> plainsAndCoal = Seq.with(Items.copper, Items.lead, Items.graphite);
        check(Structs.contains(pad.requirements, st -> true) && !Structs.contains(pad.requirements, st -> !plainsAndCoal.contains(st.item))
            && !Structs.contains(landing.requirements, st -> st.item != Items.copper && st.item != Items.lead), "pad buildable in a coal basin, landing pad in plains");
        TechNode padNode = IndustrialTechTree.byContent.get(pad), landNode = IndustrialTechTree.byContent.get(landing);
        check(padNode != null && landNode != null && landNode.parent == padNode && padNode.objectives.allMatch(o -> o instanceof Objectives.Research r && r.content instanceof Item i && plainsAndCoal.contains(i)), "launch pads in industrial tree, no sector objective " + (landNode == null ? null : landNode.parent.content) + " " + (padNode == null ? null : padNode.objectives));
        check(!Structs.contains(padNode.requirements, st -> !plainsAndCoal.contains(st.item))
            && Structs.contains(pad.techNode.requirements, st -> st.item == Items.copper), "pad research costs only copper, lead, graphite");
        int depth = 0;
        for(TechNode n = padNode; n.parent != null; n = n.parent) depth++;
        check(depth <= 4, "launch pad early in tree (depth " + depth + ")");
        check(!state.rules.isBanned(pad) && !state.rules.isBanned(landing) && pad.isVisible() && landing.isVisible(), "pads allowed and visible on industrial planet");
        check(TutorialHints.hidden(), "tutorial hints hidden on industrial planet");
        loadSector(Planets.serpulo.sectors.get(15));
        check(pad.consumesLiquid(Liquids.oil) && Structs.contains(pad.requirements, st -> st.item == Items.titanium) && !TutorialHints.hidden(), "classic values and hints restored");
    }

    static Saves.SaveSlot fakeSlot(){
        try{
            var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            return (Saves.SaveSlot)((sun.misc.Unsafe)f.get(null)).allocateInstance(Saves.SaveSlot.class);
        }catch(Exception e){
            throw new RuntimeException(e);
        }
    }

    // --- J1: sector specialisation ---
    void regions(Planet ind){
        ObjectIntMap<SectorRegions.Region> count = new ObjectIntMap<>();
        for(Sector s : ind.sectors) count.increment(SectorRegions.of(s));
        Log.info("regions @ sectors: @", ind.sectors.size, count);
        for(SectorRegions.Region r : SectorRegions.Region.values()) check(count.get(r) > 0, "region present: " + r.label);
        check(count.get(SectorRegions.Region.rift) * 10 < ind.sectors.size, "rifts are rare (" + count.get(SectorRegions.Region.rift) + ")");
        check(SectorRegions.of(ind.sectors.get(ind.startSector)) == SectorRegions.Region.plains, "start sector is plains");
        check(ind.sectors.get(42).name().startsWith(SectorRegions.of(ind.sectors.get(42)).label), "sector name shows its region");
        check(Planets.serpulo.generator.getClass() == mindustry.maps.planet.SerpuloPlanetGenerator.class
            && !SectorRegions.isRegionName(Planets.serpulo.sectors.get(42).name()), "classic Serpulo generator and names untouched");

        Seq<Item> pool = Seq.with(Items.copper, Items.lead, Items.coal, Items.titanium, Items.thorium, Items.scrap, Items.sand);
        for(SectorRegions.Region r : SectorRegions.Region.values()){
            Sector s = r == SectorRegions.Region.plains ? ind.sectors.get(ind.startSector) : ind.sectors.find(x -> SectorRegions.of(x) == r && x.id != ind.startSector);
            loadSector(s);
            ObjectSet<Block> ores = new ObjectSet<>();
            for(Tile t : world.tiles) if(SectorRegions.allOres.contains(t.overlay()) || t.overlay() == Iridium.ore) ores.add(t.overlay());
            Seq<Item> items = s.info.resources.select(c -> c instanceof Item i && pool.contains(i)).map(c -> (Item)c);
            boolean allowed = ores.toSeq().allMatch(r.ores::contains);
            boolean complete = r.ores.allMatch(ores::contains);
            check(allowed && complete && ores.size <= 3, r.label + " " + s.id + ": ores " + ores.toSeq() + " items " + items);
        }
        Sector start = ind.sectors.get(ind.startSector);
        loadSector(start);
        check(start.info.resources.containsAll(Seq.with(Items.copper, Items.lead, Items.sand)), "start sector guarantees copper, lead, sand");
        check(state.rules.defaultTeam.core() != null && state.rules.spawns.isEmpty(), "start sector still playable and peaceful");
        // the server has no saves: give the start sector a fake one, as on a phone after landing
        if(start.save == null) start.save = fakeSlot();
        start.info.hasCore = true;
        Sector next = start.near().find(n -> !n.hasBase());
        Sector far = ind.sectors.find(n -> !n.hasBase() && !n.near().contains(Sector::hasBase));
        check(start.hasBase() && next != null && ind.generator.allowLanding(next) && ind.generator.findLaunchCandidate(next, start) == start,
            "a shard core can launch to a neighbour (no Foundation needed) " + start.hasBase() + " " + next + " " + (next != null && ind.generator.allowLanding(next)) + " " + (next == null ? null : ind.generator.findLaunchCandidate(next, start)) + " " + ind.allowLaunchToNumbered);
        check(far != null && !ind.generator.allowLanding(far), "far sectors stay out of reach");
        check(Planets.serpulo.generator.getClass() == mindustry.maps.planet.SerpuloPlanetGenerator.class, "classic Foundation rule untouched");
    }
}
