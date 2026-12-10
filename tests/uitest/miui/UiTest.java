package miui;

import arc.*;
import arc.util.*;
import industrial.*;
import mindustry.content.*;
import mindustry.game.EventType.*;
import mindustry.mod.*;
import mindustry.type.*;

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
                var tile = world.tile(core.tile.x + 7, core.tile.y);
                tile.setNet(mindustry.content.Blocks.advancedLaunchPad, player.team(), 0);
                core.items.add(mindustry.content.Items.coal, 50);
                control.input.config.showConfig(tile.build);
            });
            step(35, "ROUTES", () -> {
                arc.scene.ui.layout.Table t = Reflect.get(control.input.config, "table");
                Log.info("UIMARK routes button=@", t.find("industrial-routes") != null);
                control.input.config.hideConfig();
                RoutesUI.show();
            });
            step(39, "ROUTES_CLOSED", () -> Reflect.<arc.scene.ui.Dialog>get(RoutesUI.class, "dialog").hide());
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
                control.input.block = Blocks.pneumaticDrill;
                control.input.config.showConfig(world.build(core.tile.x, core.tile.y + 5));
            });
            step(101, "ASSEMBLER_RESEARCH", () -> {
                control.input.config.hideConfig();
                ui.research.show();
            });
            step(107, "ASSEMBLER_INFO", () -> {
                ui.research.hide();
                ui.content.show(Intermediates.assembler);
            });
            step(113, "DONE", () -> Log.info("UIMARK profile=@", ResearchProfiles.industrialActive()));
            Time.runTask(117f * 60f, () -> Core.app.exit());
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
