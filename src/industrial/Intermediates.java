package industrial;

import arc.graphics.*;
import arc.struct.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.production.*;

import static mindustry.type.ItemStack.*;

/**
 * J3: first intermediate products, the machines that make them, and the mid-game buildings that cost them.
 * Costs are swapped with the research profile (like {@link LaunchLogistics}): the classic campaign keeps the native ones.
 * Rule: nothing needed to make a product may cost that product (smelter, kiln, presses and launch pads stay native).
 */
public final class Intermediates{
    private Intermediates(){}

    public static Item gear, cable, circuit, titaniumBeam;
    public static Assembler assembler;
    public static GenericCrafter beamPress;

    /** Industrial building costs, by native block. */
    public static final ObjectMap<Block, ItemStack[]> costs = new ObjectMap<>();
    private static final ObjectMap<Block, LaunchLogistics.State> natives = new ObjectMap<>(), industrial = new ObjectMap<>();

    /** Call from loadContent, before the industrial tree is built. */
    public static void load(){
        gear = item("gear", "d6a060", 1f);
        cable = item("cable", "ff9678", 0.6f);
        circuit = item("circuit", "6cbe80", 1.4f);
        titaniumBeam = item("titanium-beam", "8da1e3", 1.8f);

        assembler = new Assembler("assembler"){{
            requirements(Category.crafting, with(Items.copper, 60, Items.lead, 40));
            size = 2;
            itemCapacity = 20;
            craftEffect = Fx.pulverizeMedium;
            //no power: the plains have neither coal nor silicon to produce any
            recipe(new ItemStack(gear, 1), 90f, with(Items.copper, 2));
            recipe(new ItemStack(cable, 2), 60f, with(Items.copper, 1, Items.lead, 1));
            recipe(new ItemStack(circuit, 1), 90f, with(Items.silicon, 1, cable, 2));
        }};

        beamPress = new GenericCrafter("beam-press"){{
            requirements(Category.crafting, with(Items.copper, 75, Items.lead, 50, Items.graphite, 30, gear, 20));
            size = 2;
            itemCapacity = 20;
            craftEffect = Fx.pulverizeMedium;
            craftTime = 90f;
            outputItem = new ItemStack(titaniumBeam, 1);
            consumeItems(with(Items.titanium, 2, Items.graphite, 1));
            consumePower(0.5f);
        }};

        //drills and fast conveyors
        costs.put(Blocks.pneumaticDrill, with(gear, 10, Items.graphite, 10));
        costs.put(Blocks.laserDrill, with(gear, 25, Items.graphite, 30, circuit, 15, titaniumBeam, 10));
        costs.put(Blocks.blastDrill, with(gear, 50, circuit, 30, titaniumBeam, 25, Items.thorium, 75));
        costs.put(Blocks.titaniumConveyor, with(gear, 1, Items.lead, 1, Items.titanium, 1));
        //long range transport
        costs.put(Blocks.massDriver, with(titaniumBeam, 60, circuit, 40, Items.lead, 125, Items.thorium, 50));
        costs.put(Blocks.phaseConveyor, with(Items.phaseFabric, 5, circuit, 4, cable, 10, titaniumBeam, 4));
        //energy
        costs.put(Blocks.powerNodeLarge, with(cable, 10, titaniumBeam, 2, Items.silicon, 3));
        costs.put(Blocks.battery, with(cable, 15, Items.lead, 15));
        costs.put(Blocks.batteryLarge, with(cable, 40, circuit, 15, titaniumBeam, 10));
        costs.put(Blocks.steamGenerator, with(gear, 20, cable, 30, Items.graphite, 25, Items.silicon, 30));
        //advanced factories
        costs.put(Blocks.multiPress, with(titaniumBeam, 45, circuit, 15, Items.lead, 100, Items.graphite, 50));
        costs.put(Blocks.plastaniumCompressor, with(titaniumBeam, 35, circuit, 40, Items.lead, 115, Items.graphite, 60));
        costs.put(Blocks.siliconCrucible, with(titaniumBeam, 50, circuit, 30, Items.metaglass, 80, Items.plastanium, 35));
        costs.put(Blocks.phaseWeaver, with(circuit, 65, Items.lead, 120, Items.thorium, 75));
        costs.put(Blocks.surgeSmelter, with(circuit, 40, Items.lead, 80, Items.thorium, 70));
        //drones
        costs.put(Blocks.groundFactory, with(gear, 25, Items.lead, 120, circuit, 30));
        costs.put(Blocks.airFactory, with(gear, 25, Items.lead, 70, circuit, 25));
        costs.put(Blocks.additiveReconstructor, with(gear, 80, Items.lead, 120, circuit, 45));
    }

    private static Item item(String name, String color, float cost){
        Item item = new Item(name, Color.valueOf(color));
        item.cost = cost;
        return item;
    }

    public static boolean is(Item item){
        return item == gear || item == cable || item == circuit || item == titaniumBeam;
    }

    /** Call once all content is initialised. */
    public static void init(){
        for(var entry : costs){
            Block block = entry.key;
            java.util.Arrays.sort(entry.value, Structs.comparingInt(s -> s.item.id));
            natives.put(block, LaunchLogistics.State.of(block, 0f));
            LaunchLogistics.State state = LaunchLogistics.State.of(block, 0f).cost(entry.value);
            state.buildTime *= block.buildCostMultiplier;
            industrial.put(block, state);
        }
    }

    public static void apply(boolean industrialProfile){
        for(var entry : (industrialProfile ? industrial : natives)){
            entry.value.applyTo(entry.key);
        }
    }
}
