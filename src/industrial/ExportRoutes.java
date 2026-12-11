package industrial;

import arc.*;
import arc.struct.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.gen.*;
import mindustry.type.*;
import mindustry.world.blocks.campaign.*;
import mindustry.world.meta.*;

import static mindustry.Vars.*;

/**
 * Who receives what. Native Mindustry sends every export of a sector to its single {@code info.destination}; here each
 * launch pad has its own destination ({@link RoutedPad}), so one item may leave a sector for several others.
 * Native export statistics (the total per item) are kept, and split between destinations according to what the pads
 * really sent. The split is stored under {@code industrial-share-<sector>}, so it still applies when the sector is closed.
 * The routes per item of J2.2 ({@code industrial-route-<sector>-<item>}) only serve until the pads have taken them over.
 */
public final class ExportRoutes{
    private ExportRoutes(){}

    public static final String prefix = "industrial-route-";
    public static final String sharePrefix = "industrial-share-";
    static final String filledPrefix = "industrial-filled-destination-";
    public static final String landingPrefix = "industrial-landing-";
    static Planet planet;

    /** Parsed splits, by sector id; reparsed when the stored text changes. */
    private static final IntMap<Shares> cache = new IntMap<>();
    private static final Interval timer = new Interval();

    public static void init(Planet industrialPlanet){
        planet = industrialPlanet;
        LaunchPad pad = (LaunchPad)Blocks.advancedLaunchPad;
        LandingPad landing = (LandingPad)Blocks.landingPad;
        pad.buildType = () -> new RoutedPad(pad);
        landing.buildType = () -> new RoutedPad.Landing(landing);

        Core.app.addListener(new arc.ApplicationListener(){
            @Override
            public void update(){
                if(active() && state.isPlaying() && timer.get(60f)){
                    updateShares();
                    updateLandings();
                }
                //cheap; a native refresh left in place would reset the landing pads' arrival timers
                apply();
            }
        });
        //native rates are recomputed at each turn: overwrite them at once
        Events.on(mindustry.game.EventType.TurnEvent.class, e -> apply());
    }

    /** @return whether the played sector is on the industrial planet. */
    public static boolean active(){
        return planet != null && state.isCampaign() && state.rules.sector != null && state.rules.sector.planet == planet && !net.client();
    }

    /**
     * The game only counts the exports of a sector that has a destination. When the player never chose one for the
     * whole sector, one is filled in and remembered as such, so pads without a choice do not start using it.
     */
    static void ensureExportsCounted(Sector from, Sector to){
        if(from.info.destination != null && from.info.destination != from) return;
        from.info.destination = to;
        Core.settings.put(filledPrefix + from.id, to.id);
    }

    /** @return the destination the player chose for the whole sector, or null. */
    public static Sector defaultDestination(Sector from){
        Sector to = from.info.destination;
        return to == null || to == from || Core.settings.getInt(filledPrefix + from.id, -1) == to.id ? null : to;
    }

    /** Launch pads of the played sector. */
    public static Seq<RoutedPad> pads(){
        Seq<RoutedPad> out = new Seq<>();
        for(Building b : indexer.getFlagged(state.rules.defaultTeam, BlockFlag.launchPad)){
            if(b instanceof RoutedPad p && p.isValid()) out.add(p);
        }
        return out.sort(p -> p.pos());
    }

    /** Stores how the played sector splits each item between destinations, in percents: {@code coal:12=60,-1=40;...} */
    public static void updateShares(){
        if(!active()) return;
        ObjectMap<Item, IntFloatMap> sent = new ObjectMap<>();
        ObjectSet<Item> used = new ObjectSet<>();
        Seq<RoutedPad> pads = pads();
        for(RoutedPad p : pads){
            if(p.item() != null) used.add(p.item());
        }
        //an item no pad sends any more must not keep arriving: its native statistic decays slowly, and freezes once the sector is closed
        if(!pads.isEmpty()){
            Seq<Item> stale = state.rules.sector.info.export.keys().toSeq().select(i -> !used.contains(i));
            for(Item item : stale) state.rules.sector.info.export.remove(item);
        }
        for(RoutedPad p : pads){
            if(p.sentItem() != null && p.rate() > 0f) sent.get(p.sentItem(), IntFloatMap::new).increment(p.destinationId(), 0f, p.rate());
        }
        StringBuilder text = new StringBuilder();
        for(Item item : content.items()){
            IntFloatMap rates = sent.get(item);
            if(rates == null) continue;
            float total = 0f;
            for(var e : rates) total += e.value;
            if(text.length() > 0) text.append(';');
            text.append(item.name).append(':');
            boolean first = true;
            for(int id : rates.keys().toArray().toArray()){
                if(!first) text.append(',');
                first = false;
                text.append(id).append('=').append(Math.round(rates.get(id, 0f) / total * 100f));
            }
        }
        String key = sharePrefix + state.rules.sector.id, value = text.toString();
        if(value.isEmpty()) return; //nothing sent yet: keep the last known split
        if(!value.equals(Core.settings.getString(key, ""))) Core.settings.put(key, value);
    }

    /** Stores the items that the landing pads of the played sector receive, so that other sectors can be warned. */
    public static void updateLandings(){
        if(!active()) return;
        Seq<String> names = new Seq<>();
        for(Building b : state.rules.defaultTeam.data().getBuildings(Blocks.landingPad)){
            if(b instanceof LandingPad.LandingPadBuild pad && pad.config != null) names.addUnique(pad.config.name);
        }
        String key = landingPrefix + state.rules.sector.id, value = names.sort().toString(",");
        if(!Core.settings.has(key) || !value.equals(Core.settings.getString(key, ""))) Core.settings.put(key, value);
    }

    /** @return false only when the sector is known to have no landing pad for this item. */
    public static boolean mayLand(Sector sector, Item item){
        String key = landingPrefix + sector.id;
        return !Core.settings.has(key) || Structs.contains(Core.settings.getString(key, "").split(","), item.name);
    }

    /** @return the part (0-1) of the exports of this item that {@code from} sends to {@code to}. */
    public static float share(Sector from, Item item, Sector to){
        String text = Core.settings.getString(sharePrefix + from.id, "");
        Shares shares = cache.get(from.id);
        if(shares == null || !shares.text.equals(text)) cache.put(from.id, shares = new Shares(text));
        IntFloatMap split = shares.byItem.get(item.name);
        //the pads of this sector are known and none sends this item: it is only a leftover statistic
        if(split == null) return shares.byItem.isEmpty() && destination(from, item) == to ? 1f : 0f;
        float result = split.get(to.id, 0f);
        if(from.info.destination == to) result += split.get(-1, 0f);
        return result;
    }

    /** Panel text of a landing pad: every sector sending this item here, with its rate. */
    public static String sourcesText(Sector target, Item item){
        StringBuilder out = new StringBuilder();
        for(Sector from : target.planet.sectors){
            if(from == target || !from.hasBase()) continue;
            float amount = from.info.hasExport(item) ? from.info.export.get(item).mean * share(from, item, target) : 0f;
            if(amount > 0f) out.append("\n[accent]").append(from.name()).append("[] ").append(item.emoji()).append(Math.round(amount * 60f)).append("[lightgray]/min[]");
        }
        return Core.bundle.format("landing.sources", out.length() == 0 ? Core.bundle.get("none") : out);
    }

    private static final class Shares{
        final String text;
        final ObjectMap<String, IntFloatMap> byItem = new ObjectMap<>();

        Shares(String text){
            this.text = text;
            for(String part : text.split(";")){
                int colon = part.indexOf(':');
                if(colon <= 0) continue;
                IntFloatMap split = new IntFloatMap();
                float total = 0f;
                for(String entry : part.substring(colon + 1).split(",")){
                    String[] pair = entry.split("=");
                    if(pair.length != 2) continue;
                    float value = Strings.parseFloat(pair[1], 0f);
                    split.put(Strings.parseInt(pair[0], -1), value);
                    total += value;
                }
                if(total <= 0f) continue;
                for(int id : split.keys().toArray().toArray()) split.put(id, split.get(id, 0f) / total);
                byItem.put(part.substring(0, colon), split);
            }
        }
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
                rates[item.id] += stat.mean * share(from, item, target);
            });
        }
        return out;
    }

    /** Rewrites the import rates of the played industrial sector, read by its landing pads. */
    public static void apply(){
        if(!active()) return;
        Sector current = state.rules.sector;
        current.info.importRateCache = importRates(planet, current, current.info.importRateCache);
    }
}
