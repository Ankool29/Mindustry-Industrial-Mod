package miui;

import arc.*;
import arc.math.*;
import arc.struct.*;
import arc.util.*;
import industrial.*;
import mindustry.content.*;
import mindustry.game.EventType.*;
import mindustry.mod.*;
import mindustry.type.*;
import mindustry.world.*;

import static mindustry.Vars.*;

/** Drives the UI; screenshots are taken from outside at the logged markers. */
public class UiTest extends Mod{
    @Override
    public void init(){
        Events.on(ClientLoadEvent.class, e -> {
            Core.graphics.setWindowSize(600, 1000);
            Core.graphics.setWindowPosition(0, 0);
            Core.settings.put("campaignselect", true);
            Planet ind = IndustrialMod.planet;
            step(3, "PLANET_INDUSTRIAL", () -> {
                ui.planet.show();
                Reflect.invoke(ui.planet, "viewPlanet", new Object[]{ind, false}, Planet.class, boolean.class);
            });
            step(9, "RESEARCH_INDUSTRIAL", () -> ui.research.show());
            step(15, "LANDING", () -> {
                ui.research.hide();
                ui.planet.hide();
                control.playSector(ind.sectors.get(ind.startSector));
            });
            step(28, "INGAME", () -> {
                Log.info("UIMARK rules waves=@ attack=@ enemies=@ profile=@", state.rules.waves, state.rules.attackMode, state.enemies, ResearchProfiles.industrialActive());
            });
            step(31, "PAD_CONFIG", () -> {
                var core = player.team().core();
                Sector colonyA = ind.sectors.get(ind.startSector).near().first();
                colonyA.info.hasCore = true;
                try{
                    var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
                    f.setAccessible(true);
                    colonyA.save = (mindustry.game.Saves.SaveSlot)((sun.misc.Unsafe)f.get(null)).allocateInstance(mindustry.game.Saves.SaveSlot.class);
                }catch(Exception ex){
                    throw new RuntimeException(ex);
                }
                for(int i = 0; i < 2; i++){
                    var other = world.tile(core.tile.x - 4 + i * 5, core.tile.y - 7);
                    other.setNet(Blocks.advancedLaunchPad, player.team(), 0);
                    ((RoutedPad)other.build).setFilter(Items.copper);
                }
                var tile = world.tile(core.tile.x + 1, core.tile.y + 6);
                tile.setNet(Blocks.advancedLaunchPad, player.team(), 0);
                core.items.add(Items.coal, 50);
                for(Item it : new Item[]{Items.copper, Items.lead, Items.sand, Items.coal, Intermediates.gear}) it.unlock();
                ((RoutedPad)tile.build).setFilter(Items.coal);
                ((RoutedPad)tile.build).setDestination(colonyA);
                control.input.config.showConfig(tile.build);
                player.unit().set(tile.worldx(), tile.worldy());
            });
            step(37, "ROUTES", () -> {
                control.input.config.hideConfig();
                RoutesUI.show();
            });
            step(41, "ROUTES_CLOSED", () -> {
                Reflect.<arc.scene.ui.Dialog>get(RoutesUI.class, "dialog").hide();
                Sector colonyA = ind.sectors.get(ind.startSector).near().first();
                colonyA.save = null;
                colonyA.info.hasCore = false;
            });
            step(42, "INGAME_RESEARCH", () -> ui.research.show());
            step(48, "MENU", () -> {
                ui.research.hide();
                logic.reset();
                state.set(mindustry.core.GameState.State.menu);
            });
            step(52, "PLANET_SERPULO", () -> {
                ui.planet.show();
                Reflect.invoke(ui.planet, "viewPlanet", new Object[]{Planets.serpulo, false}, Planet.class, boolean.class);
            });
            step(58, "RESEARCH_SERPULO", () -> ui.research.show());
            Sector[] colony = {null};
            step(62, "COLONY_LAUNCH", () -> {
                ui.research.hide();
                ui.planet.hide();
                Sector start = ind.sectors.get(ind.startSector);
                colony[0] = start.near().find(n -> !n.hasBase());
                Log.info("UIMARK colony start items=@", start.items());
                ItemSeq res = new ItemSeq();
                res.add(Items.copper, 500);
                res.add(Items.sand, 200);
                universe.updateLoadout((mindustry.world.blocks.storage.CoreBlock)Blocks.coreShard);
                universe.updateLaunchResources(res);
                control.playSector(start, colony[0]);
            });
            step(70, "COLONY_LANDED", () -> {
                var core = player.team().core();
                Log.info("UIMARK colony landed sector=@ copper=@", state.rules.sector, core == null ? -1 : core.items.get(Items.copper));
                if(core != null) core.items.add(Items.lead, 333);
            });
            step(74, "COLONY_LEAVE", () -> {
                //quit to the menu, as when closing the app
                control.saves.getCurrent().save();
                logic.reset();
                state.set(mindustry.core.GameState.State.menu);
            });
            step(82, "COLONY_BACK", () -> {
                //simulate a restart: sector info is read back from the settings
                for(Sector s2 : ind.sectors) s2.loadInfo();
                Log.info("UIMARK colony info items=@ hasCore=@ save=@", colony[0].info.items.toString().replace("\n", " "), colony[0].info.hasCore, colony[0].save != null);
                control.playSector(colony[0]);
            });
            step(90, "COLONY_CHECK", () -> {
                var core = player.team().core();
                Log.info("UIMARK colony back sector=@ copper=@ lead=@", state.rules.sector, core == null ? -1 : core.items.get(Items.copper), core == null ? -1 : core.items.get(Items.lead));
            });
            step(95, "ASSEMBLER", () -> {
                for(var c : new mindustry.ctype.UnlockableContent[]{Intermediates.assembler, Intermediates.gear, Intermediates.cable, Intermediates.circuit, Intermediates.beamPress, Intermediates.titaniumBeam, Blocks.mechanicalDrill, Blocks.graphitePress, Blocks.pneumaticDrill}) c.unlock();
                var core = player.team().core();
                for(Item i : new Item[]{Intermediates.gear, Intermediates.cable, Intermediates.circuit, Intermediates.titaniumBeam}) core.items.add(i, 40);
                Item[] out = {Intermediates.gear, Intermediates.cable, Intermediates.circuit};
                for(int i = 0; i < 3; i++){
                    var tile = world.tile(core.tile.x - 3 + i * 3, core.tile.y + 5);
                    tile.setNet(Intermediates.assembler, player.team(), 0);
                    tile.build.configureAny(out[i]);
                }
                world.tile(core.tile.x + 6, core.tile.y + 5).setNet(Intermediates.beamPress, player.team(), 0);
                for(var c : new mindustry.ctype.UnlockableContent[]{Intermediates.alloyFurnace, Intermediates.etcher, Intermediates.recycler, Intermediates.purifier, Intermediates.hardAlloy, Intermediates.motor, Intermediates.advancedCircuit, Intermediates.residue, Intermediates.dirtyWater}) c.unlock();
                Block[] tier2 = {Intermediates.alloyFurnace, Intermediates.etcher, Intermediates.purifier, Intermediates.recycler};
                for(int i = 0; i < 4; i++) world.tile(core.tile.x - 5 + i * 4, core.tile.y - 5).setNet(tier2[i], player.team(), 0);
                world.build(core.tile.x + 3, core.tile.y - 5).liquids.add(Intermediates.dirtyWater, 30f);
                for(Item i : new Item[]{Intermediates.hardAlloy, Intermediates.motor, Intermediates.advancedCircuit, Intermediates.residue}) core.items.add(i, 40);
                //J6: iridium vein and its drill
                for(var c : new mindustry.ctype.UnlockableContent[]{Iridium.drill, Iridium.item}) c.unlock();
                for(int x = 5; x < 13; x++) for(int y = -2; y < 3; y++){
                    var o = world.tile(core.tile.x + x, core.tile.y + y);
                    o.setBlock(Blocks.air);
                    o.setFloor(Blocks.craters.asFloor());
                    o.setOverlay(Iridium.ore);
                }
                world.tile(core.tile.x + 7, core.tile.y).setNet(Iridium.drill, player.team(), 0);
                control.input.block = Iridium.drill;
                control.input.config.showConfig(world.build(core.tile.x, core.tile.y + 5));
            });
            step(101, "ASSEMBLER_RESEARCH", () -> {
                control.input.config.hideConfig();
                ui.research.show();
            });
            step(107, "ASSEMBLER_INFO", () -> {
                ui.research.hide();
                for(var c : Kits.kits) c.unlock(); Kits.workshop.unlock(); ui.content.show(Kits.workshop);
            });
            step(113, "MAP_PLANET", () -> {
                ui.content.hide();
                ui.planet.show();
                Reflect.invoke(ui.planet, "viewPlanet", new Object[]{ind, false}, Planet.class, boolean.class);
            });
            step(119, "MAP", () -> {
                Log.info("UIMARK map button=@", ui.planet.buttons.find("industrial-logistics") != null);
                ui.planet.hide();
                state.set(mindustry.core.GameState.State.paused);
                // a large fake network around the played sector
                Sector home = state.rules.sector;
                Seq<Sector> net = Seq.with(home);
                for(int i = 0; i < net.size && net.size < 16; i++){
                    for(Sector n : net.get(i).near()) if(!net.contains(n) && Mathf.randomSeed(n.id) < 0.6f && net.size < 16) net.add(n);
                }
                Item[] goods = {Items.copper, Items.coal, Items.titanium, Items.lead, Items.graphite, Intermediates.gear, Intermediates.circuit};
                for(int i = 0; i < net.size; i++){
                    Sector sec = net.get(i);
                    if(sec != home && !sec.hasBase()){
                        try{
                            var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
                            f.setAccessible(true);
                            sec.save = (mindustry.game.Saves.SaveSlot)((sun.misc.Unsafe)f.get(null)).allocateInstance(mindustry.game.Saves.SaveSlot.class);
                        }catch(Exception ex){
                            throw new RuntimeException(ex);
                        }
                        sec.info.hasCore = true;
                        sec.info.items.add(Items.copper, 1500 + i * 300);
                        sec.info.items.add(Items.titanium, i * 120);
                    }
                }
                StringBuilder share;
                for(int i = 1; i < net.size; i++){
                    Sector sec = net.get(i);
                    share = new StringBuilder();
                    for(int k = 0; k < 2 + i % 2; k++){
                        Item good = goods[(i + k * 3) % goods.length];
                        sec.info.handleItemExport(good, 0);
                        sec.info.export.get(good).mean = 1f + i * 0.4f;
                        if(share.length() > 0) share.append(';');
                        share.append(good.name).append(':').append(k == 0 ? home.id : net.get((i * 5 + k) % net.size).id).append("=60,").append(net.get((i + 3) % net.size).id).append("=40");
                    }
                    Core.settings.put(ExportRoutes.sharePrefix + sec.id, share.toString());
                }
                Core.settings.put(ExportRoutes.landingPrefix + net.get(4).id, "sand");
                Core.settings.put(ExportRoutes.landingPrefix + home.id, "copper,coal,titanium,lead,graphite," + Intermediates.gear.name + "," + Intermediates.circuit.name);
                Core.settings.put(RoutedPad.prefix + net.get(6).id + "-1", "-1|lead||0");
                LogisticsMap.show();
            });
            step(125, "MAP_SECTOR", () -> Reflect.invoke(LogisticsMap.class, "select", new Object[]{state.rules.sector}, Sector.class));
            step(131, "MAP_ITEM", () -> {
                Reflect.set(LogisticsMap.class, "filter", Items.coal);
                Reflect.invoke(LogisticsMap.class, "select", new Object[]{null}, Sector.class);
            });
            step(137, "MAP_WIDE", () -> {
                Core.graphics.setWindowSize(1000, 600);
                Reflect.invoke(LogisticsMap.class, "select", new Object[]{state.rules.sector}, Sector.class);
            });
            step(143, "DONE", () -> Log.info("UIMARK profile=@", ResearchProfiles.industrialActive()));
            Time.runTask(147f * 60f, () -> Core.app.exit());
        });
    }

    void step(float seconds, String name, Runnable run){
        Time.runTask(seconds * 60f, () -> {
            try{
                run.run();
                Log.info("UIMARK @ ok", name);
            }catch(Throwable t){
                Log.err("UIMARK @ failed", name);
                Log.err(t);
            }
        });
    }
}
