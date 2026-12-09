package industrial;

import arc.*;
import mindustry.type.*;

import static mindustry.Vars.*;

/**
 * J2.2: one destination per exported item. Native Mindustry sends every export of a sector to its single
 * {@code info.destination}; here an item may be routed elsewhere, and falls back to that destination otherwise.
 * Native export statistics are kept: only "who receives what" (the import rates of the played sector) is recomputed.
 * Routes are stored under {@code industrial-route-<sector>-<item>}, never in native keys.
 */
public final class ExportRoutes{
    private ExportRoutes(){}

    public static final String prefix = "industrial-route-";
    static Planet planet;

    public static void init(Planet industrialPlanet){
        planet = industrialPlanet;
        Core.app.addListener(new arc.ApplicationListener(){
            @Override
            public void update(){
                //cheap; a native refresh left in place would reset the landing pads' arrival timers
                apply();
            }
        });
        //native rates are recomputed at each turn: overwrite them at once
        Events.on(mindustry.game.EventType.TurnEvent.class, e -> apply());
    }

    static String key(Sector from, Item item){
        return prefix + from.id + "-" + item.name;
    }

    /** @return the sector receiving this item from {@code from}, or its default destination. */
    public static Sector destination(Sector from, Item item){
        int id = Core.settings.getInt(key(from, item), -1);
        if(id >= 0 && id < from.planet.sectors.size) return from.planet.sectors.get(id);
        return from.info.destination;
    }

    /** @return whether this item has its own route (not the default destination). */
    public static boolean routed(Sector from, Item item){
        return Core.settings.getInt(key(from, item), -1) >= 0;
    }

    /** Routes an item to a sector; {@code null} goes back to the default destination. */
    public static void set(Sector from, Item item, Sector to){
        if(to == null || to == from) Core.settings.remove(key(from, item));
        else Core.settings.put(key(from, item), to.id);
        apply();
    }

    /** Import rates (items/second) of {@code target}, following per-item routes. */
    public static float[] importRates(Planet p, Sector target, float[] out){
        if(out == null || out.length != content.items().size) out = new float[content.items().size];
        java.util.Arrays.fill(out, 0f);
        for(Sector from : p.sectors){
            if(from == target || !from.hasBase() || !from.info.anyExports()) continue;
            float[] rates = out;
            from.info.export.each((item, stat) -> {
                if(destination(from, item) == target) rates[item.id] += stat.mean;
            });
        }
        return out;
    }

    /** Rewrites the import rates of the played industrial sector, read by its landing pads. */
    public static void apply(){
        if(planet == null || !state.isCampaign() || state.getPlanet() != planet || state.rules.sector == null) return;
        Sector current = state.rules.sector;
        current.info.importRateCache = importRates(planet, current, current.info.importRateCache);
    }
}
