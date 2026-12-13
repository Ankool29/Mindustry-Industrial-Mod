package industrial;

import arc.*;
import arc.struct.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.content.TechTree.*;
import mindustry.ctype.*;
import mindustry.game.EventType.*;
import mindustry.type.*;

import static mindustry.Vars.*;

/**
 * Keeps two research profiles: the classic one, stored by the game in its native settings keys, and the industrial one,
 * stored under {@link #unlocksKey}. Only one profile is loaded in the content objects at a time.
 *
 * Safety rule: while the industrial profile is active, every native "-unlocked" key written by the game is
 * immediately restored to its classic value. The classic campaign therefore never sees industrial research,
 * even after a crash.
 */
public final class ResearchProfiles{
    private ResearchProfiles(){}

    public static final String unlocksKey = "industrial-unlocks-v1";

    static Planet planet;
    static boolean industrialActive;

    /** Industrial unlocks, by content name. */
    static final ObjectSet<String> industrialUnlocks = new ObjectSet<>();
    /** Classic unlock state of each content, captured when the industrial profile is loaded. */
    static final ObjectSet<String> classicUnlocks = new ObjectSet<>();
    /** Native tech tree lists and pointers, restored when the classic profile is loaded back. */
    static final Seq<TechNode> classicRoots = new Seq<>(), classicAll = new Seq<>();
    static final ObjectMap<UnlockableContent, TechNode> classicPointers = new ObjectMap<>();

    public static void init(Planet industrialPlanet){
        planet = industrialPlanet;
        loadIndustrialUnlocks();

        Events.on(UnlockEvent.class, e -> {
            if(industrialActive) capture(e.content);
        });

        Core.app.addListener(new ApplicationListener(){
            @Override
            public void update(){
                sync();
            }
        });
    }

    /** @return whether the industrial profile should be the one loaded right now. */
    public static boolean wantsIndustrial(){
        if(state.isCampaign()) return state.getPlanet() == planet;
        if(ui != null){
            if(ui.research != null && ui.research.isShown() && ui.research.lastNode == IndustrialTechTree.root) return true;
            if(ui.planet != null && ui.planet.isShown()) return ui.planet.state.planet == planet;
        }
        return false;
    }

    public static boolean industrialActive(){
        return industrialActive;
    }

    /** Switches profiles when needed. Cheap when nothing changes. */
    public static void sync(){
        boolean wanted = wantsIndustrial();
        if(wanted != industrialActive){
            if(wanted) activateIndustrial();
            else activateClassic();
        }
    }

    public static void activateIndustrial(){
        if(industrialActive) return;

        classicUnlocks.clear();
        classicPointers.clear();
        content.each(c -> {
            if(c instanceof UnlockableContent u){
                if(Core.settings.getBool(u.name + "-unlocked", false)) classicUnlocks.add(u.name);
                classicPointers.put(u, u.techNode);
                setUnlocked(u, industrialUnlocks.contains(u.name));
            }
        });

        //only the industrial tree is visible and automatically checked by the game
        classicRoots.set(TechTree.roots);
        classicAll.set(TechTree.all);
        TechTree.roots.set(Seq.with(IndustrialTechTree.root));
        TechTree.all.set(IndustrialTechTree.nodes);
        for(TechNode node : IndustrialTechTree.nodes){
            node.content.techNode = node;
        }

        LaunchLogistics.apply(true);
        Intermediates.apply(true);
        industrialActive = true;
        Kits.refresh();
        Log.info("[industrial] industrial research profile loaded (@ unlocks)", industrialUnlocks.size);
    }

    public static void activateClassic(){
        if(!industrialActive) return;

        //flush industrial progress, then catch any native key written outside unlock() (e.g. quietUnlock)
        for(TechNode node : IndustrialTechTree.nodes) node.save();
        content.each(c -> {
            if(c instanceof UnlockableContent u){
                boolean stored = Core.settings.getBool(u.name + "-unlocked", false);
                if(stored != classicUnlocks.contains(u.name)){
                    if(stored) industrialUnlocks.add(u.name);
                    restoreNative(u);
                }
            }
        });
        saveIndustrialUnlocks();

        TechTree.roots.set(classicRoots);
        TechTree.all.set(classicAll);
        for(var entry : classicPointers){
            entry.key.techNode = entry.value;
        }
        content.each(c -> {
            if(c instanceof UnlockableContent u){
                setUnlocked(u, Core.settings.getBool(u.name + "-unlocked", false));
            }
        });

        LaunchLogistics.apply(false);
        Intermediates.apply(false);
        industrialActive = false;
        Kits.refresh();
        Log.info("[industrial] classic research profile restored");
    }

    static void capture(UnlockableContent content){
        if(industrialUnlocks.add(content.name)) saveIndustrialUnlocks();
        restoreNative(content);
    }

    static void restoreNative(UnlockableContent content){
        String key = content.name + "-unlocked";
        if(classicUnlocks.contains(content.name)) Core.settings.put(key, true);
        else Core.settings.remove(key);
    }

    static void setUnlocked(UnlockableContent content, boolean value){
        Reflect.set(UnlockableContent.class, content, "unlocked", value);
    }

    static void loadIndustrialUnlocks(){
        industrialUnlocks.clear();
        String value = Core.settings.getString(unlocksKey, "");
        for(String name : value.split(",")){
            if(!name.isEmpty()) industrialUnlocks.add(name);
        }
    }

    static void saveIndustrialUnlocks(){
        Seq<String> names = industrialUnlocks.toSeq().sort();
        Core.settings.put(unlocksKey, names.toString(","));
    }
}
