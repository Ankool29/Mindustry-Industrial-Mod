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
            step(34, "INGAME_RESEARCH", () -> ui.research.show());
            step(40, "MENU", () -> {
                ui.research.hide();
                logic.reset();
                state.set(mindustry.core.GameState.State.menu);
            });
            step(44, "PLANET_SERPULO", () -> {
                ui.planet.show();
                Reflect.invoke(ui.planet, "viewPlanet", new Object[]{Planets.serpulo, false}, Planet.class, boolean.class);
            });
            step(50, "RESEARCH_SERPULO", () -> ui.research.show());
            step(56, "DONE", () -> Log.info("UIMARK profile=@", ResearchProfiles.industrialActive()));
            Time.runTask(60f * 60f, () -> Core.app.exit());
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
