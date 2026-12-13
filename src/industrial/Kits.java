package industrial;

import arc.*;
import arc.graphics.*;
import arc.struct.*;
import mindustry.content.*;
import mindustry.game.EventType.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.campaign.*;
import mindustry.world.blocks.storage.*;
import mindustry.world.meta.*;

import static mindustry.Vars.*;
import static mindustry.type.ItemStack.*;

/**
 * Construction kits: outside the start sector, once a kit is researched, the buildings of its tier cost kits
 * (plus half of their local materials) instead of every basic material. Each kit contains the one below,
 * so the advanced buildings ask for long production chains.
 * The tier follows the materials a building already costs, which follow the tree.
 */
public final class Kits{
    private Kits(){}

    public static Item[] kits = new Item[3];
    public static Assembler workshop;

    /** What the kits replace; any other material stays, at half the amount. */
    public static ObjectSet<Item> replaced;
    /** Tier (0-2) and kit state of every converted building. */
    static final ObjectIntMap<Block> tiers = new ObjectIntMap<>();
    static final ObjectMap<Block, LaunchLogistics.State> kitStates = new ObjectMap<>(), natives = new ObjectMap<>();

    /** After the intermediate products. */
    public static void load(){
        String[] colors = {"c8a070", "70a8c8", "b070c8"};
        for(int i = 0; i < 3; i++) kits[i] = new Item("kit-" + (i + 1), Color.valueOf(colors[i]));
        var gear = Intermediates.gear;
        var cable = Intermediates.cable;
        workshop = new Assembler("kit-workshop"){{
            requirements(Category.crafting, with(gear, 30, cable, 30, Items.copper, 80, Items.lead, 60));
            size = 3;
            itemCapacity = 20;
            craftEffect = Fx.pulverizeMedium;
            consumePower(1f);
            recipe(new ItemStack(kits[0], 4), 60f, with(Items.copper, 2, Items.lead, 1, Items.graphite, 1));
            recipe(new ItemStack(kits[1], 2), 120f, with(kits[0], 2, gear, 1, cable, 2, Intermediates.circuit, 1, Intermediates.titaniumBeam, 1));
            recipe(new ItemStack(kits[2], 2), 180f, with(kits[1], 2, Intermediates.motor, 1, Intermediates.hardAlloy, 1, Intermediates.advancedCircuit, 1, Items.thorium, 2));
        }};
        //a kit is worth what it contains
        for(var r : workshop.recipes){
            float value = 0f;
            for(ItemStack s : r.inputs) value += s.item.cost * s.amount;
            r.output.item.cost = value / r.output.amount;
        }
    }

    public static int tierOf(Item item){
        if(item == Intermediates.motor || item == Intermediates.hardAlloy || item == Intermediates.advancedCircuit || item == Items.thorium
            || item == Items.plastanium || item == Items.phaseFabric || item == Items.surgeAlloy || item == Iridium.item) return 2;
        if(item == Intermediates.gear || item == Intermediates.cable || item == Intermediates.circuit || item == Intermediates.titaniumBeam
            || item == Items.titanium || item == Items.silicon || item == Items.metaglass) return 1;
        return 0;
    }

    static boolean exempt(Block b){
        return b == workshop || !b.isOnPlanet(IndustrialMod.planet) || b instanceof LaunchPad || b instanceof LandingPad || b instanceof CoreBlock
            || b.requirements.length == 0 || b.buildVisibility == BuildVisibility.hidden || b.category == null;
    }

    /** Once all content and the industrial costs exist, before any profile is applied. */
    public static void init(){
        replaced = ObjectSet.with(Items.copper, Items.lead, Items.graphite, Intermediates.gear, Intermediates.cable, Intermediates.circuit,
            Intermediates.titaniumBeam, Intermediates.motor, Intermediates.hardAlloy, Intermediates.advancedCircuit, Items.thorium);
        for(Block b : content.blocks()){
            if(exempt(b)) continue;
            ItemStack[] base = Intermediates.costs.containsKey(b) ? Intermediates.costs.get(b) : b.requirements;
            int tier = 0;
            float value = 0f;
            Seq<ItemStack> cost = new Seq<>();
            for(ItemStack s : base){
                tier = Math.max(tier, tierOf(s.item));
                if(replaced.contains(s.item)) value += s.item.cost * s.amount;
                else cost.add(new ItemStack(s.item, (s.amount + 1) / 2));
            }
            if(value <= 0f) continue;
            cost.insert(0, new ItemStack(kits[tier], Math.max(1, Math.round(value / kits[tier].cost))));
            natives.put(b, LaunchLogistics.State.of(b, 0f));
            LaunchLogistics.State state = LaunchLogistics.State.of(b, 0f).cost(cost.toArray(ItemStack.class));
            state.buildTime *= b.buildCostMultiplier;
            kitStates.put(b, state);
            tiers.put(b, tier);
        }

        Events.on(WorldLoadEvent.class, e -> refresh());
        Events.on(UnlockEvent.class, e -> {
            if(e.content instanceof Item i && is(i)) refresh();
        });
    }

    public static boolean is(Item item){
        return item == kits[0] || item == kits[1] || item == kits[2];
    }

    /** Whether the played sector builds with kits (they still have to be researched, tier by tier). */
    public static boolean active(){
        return ResearchProfiles.industrialActive() && state.isCampaign() && state.rules.sector != null
            && state.rules.sector.planet == IndustrialMod.planet && state.rules.sector.id != state.rules.sector.planet.startSector;
    }

    /** Puts the right costs on the converted buildings: kits, industrial or native. */
    public static void refresh(){
        boolean on = active(), industrial = ResearchProfiles.industrialActive();
        for(var entry : kitStates){
            Block b = entry.key;
            if(on && kits[tiers.get(b)].unlocked()) entry.value.applyTo(b);
            else if(industrial && Intermediates.industrial.containsKey(b)) Intermediates.industrial.get(b).applyTo(b);
            else (Intermediates.natives.containsKey(b) ? Intermediates.natives.get(b) : natives.get(b)).applyTo(b);
        }
    }
}
