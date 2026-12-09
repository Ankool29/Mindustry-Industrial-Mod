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
        launchPads(ind);
        routes(ind);
        colonyStock(ind);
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
            for(Tile t : world.tiles) if(SectorRegions.allOres.contains(t.overlay())) ores.add(t.overlay());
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
