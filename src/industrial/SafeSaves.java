package industrial;

import arc.*;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.io.*;
import mindustry.type.*;

import static mindustry.Vars.*;

/**
 * A sector's save file and its info (core stock, "has a core") are written to two places: the .msav file and the
 * settings. The game flushes the settings only on a clean exit, so killing the app on a phone could keep a fresh save
 * with stale info: a new colony then reloads as "no core" and is regenerated with an empty core.
 * On the industrial planet, the settings are flushed right after each landing, periodically, and when the app goes
 * to the background (the last moment before Android may kill it).
 */
public final class SafeSaves{
    private SafeSaves(){}

    static Planet planet;
    static final Interval timer = new Interval();
    static final float flushPeriod = 30f * 60f;

    public static void init(Planet industrialPlanet){
        planet = industrialPlanet;

        Events.on(SectorLaunchEvent.class, e -> {
            if(e.sector.planet == planet) flush();
        });

        Core.app.addListener(new ApplicationListener(){
            @Override
            public void update(){
                if(playing() && timer.get(flushPeriod) && Core.settings.modified()) flush();
            }

            @Override
            public void pause(){
                if(!playing() || headless) return;
                try{
                    if(control.saves.getCurrent() != null && !state.gameOver) SaveIO.save(control.saves.getCurrent().file);
                    flush();
                    Log.info("[industrial] saved on pause");
                }catch(Throwable t){
                    Log.err(t);
                }
            }
        });
    }

    static boolean playing(){
        return planet != null && state.isCampaign() && state.getPlanet() == planet && !net.client();
    }

    /** Writes the settings (sector info, research) to disk now. */
    public static void flush(){
        Core.settings.forceSave();
    }
}
