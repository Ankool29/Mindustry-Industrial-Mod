package industrial;

import arc.graphics.*;
import arc.struct.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.production.*;
import mindustry.world.draw.*;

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

    /** J5: second tier. The furnace rejects residue and the etcher dirty water: both stop until it is taken away. */
    public static Item hardAlloy, motor, advancedCircuit, residue;
    public static Liquid dirtyWater;
    public static GenericCrafter alloyFurnace, etcher, recycler, purifier;

    /** Industrial building costs, by native block. */
    public static final ObjectMap<Block, ItemStack[]> costs = new ObjectMap<>();
    private static final ObjectMap<Block, LaunchLogistics.State> natives = new ObjectMap<>(), industrial = new ObjectMap<>();

    /** Call from loadContent, before the industrial tree is built. */
    public static void load(){
        gear = item("gear", "d6a060", 1f);
        cable = item("cable", "ff9678", 0.6f);
        circuit = item("circuit", "6cbe80", 1.4f);
        titaniumBeam = item("titanium-beam", "8da1e3", 1.8f);
        hardAlloy = item("hard-alloy", "d67868", 2f);
        motor = item("motor", "787e92", 2.5f);
        advancedCircuit = item("advanced-circuit", "6054a8", 2.5f);
        residue = item("residue", "807862", 0.5f);
        dirtyWater = new Liquid("dirty-water", Color.valueOf("a3935a")){{
            heatCapacity = 0.2f;
            viscosity = 0.6f;
            coolant = false;
        }};

        assembler = new Assembler("assembler"){{
            requirements(Category.crafting, with(Items.copper, 60, Items.lead, 40));
            size = 2;
            itemCapacity = 20;
            craftEffect = Fx.pulverizeMedium;
            //no power: the plains have neither coal nor silicon to produce any
            recipe(new ItemStack(gear, 1), 90f, with(Items.copper, 2));
            recipe(new ItemStack(cable, 2), 60f, with(Items.copper, 1, Items.lead, 1));
            recipe(new ItemStack(circuit, 1), 90f, with(Items.silicon, 1, cable, 2));
            recipe(new ItemStack(motor, 1), 150f, with(gear, 2, cable, 2, hardAlloy, 1));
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

        alloyFurnace = new GenericCrafter("alloy-furnace"){{
            requirements(Category.crafting, with(gear, 40, circuit, 25, titaniumBeam, 30, Items.graphite, 50));
            size = 3;
            itemCapacity = 20;
            craftEffect = Fx.smeltsmoke;
            craftTime = 120f;
            outputItems = with(hardAlloy, 2, residue, 1);
            consumeItems(with(Items.copper, 2, Items.titanium, 2, Items.coal, 1));
            consumePower(1f);
            drawer = new DrawMulti(new DrawDefault(), new DrawFlame(Color.valueOf("ffc099")));
        }};

        etcher = new GenericCrafter("etcher"){{
            requirements(Category.crafting, with(gear, 30, circuit, 40, hardAlloy, 30, Items.metaglass, 30));
            size = 3;
            itemCapacity = 20;
            liquidCapacity = 30f;
            craftEffect = Fx.smeltsmoke;
            craftTime = 120f;
            outputItem = new ItemStack(advancedCircuit, 1);
            outputLiquid = new LiquidStack(dirtyWater, 0.1f);
            consumeItems(with(circuit, 2, Items.silicon, 1, Items.metaglass, 1));
            consumeLiquid(Liquids.water, 0.1f);
            consumePower(1.5f);
        }};

        recycler = new GenericCrafter("residue-recycler"){{
            requirements(Category.crafting, with(gear, 20, cable, 20, Items.lead, 40));
            size = 2;
            itemCapacity = 20;
            craftEffect = Fx.pulverizeMedium;
            craftTime = 60f;
            outputItem = new ItemStack(Items.sand, 2);
            consumeItem(residue, 3);
            consumePower(0.5f);
            drawer = new DrawMulti(new DrawRegion("-bottom"), new DrawRegion("-spinner", 3, true), new DrawDefault());
        }};

        //one purifier for two etchers; gives back 90% of the water, and the rest as residue
        purifier = new GenericCrafter("water-purifier"){{
            requirements(Category.crafting, with(gear, 20, cable, 20, Items.metaglass, 30, Items.graphite, 20));
            size = 2;
            itemCapacity = 10;
            liquidCapacity = 40f;
            craftTime = 600f;
            outputItem = new ItemStack(residue, 1);
            outputLiquid = new LiquidStack(Liquids.water, 0.18f);
            consumeLiquid(dirtyWater, 0.2f);
            consumePower(0.5f);
            drawer = new DrawMulti(new DrawRegion("-bottom"), new DrawLiquidTile(dirtyWater), new DrawDefault());
        }};

        //drills and fast conveyors
        costs.put(Blocks.pneumaticDrill, with(gear, 10, Items.graphite, 10));
        costs.put(Blocks.laserDrill, with(gear, 25, Items.graphite, 30, circuit, 15, titaniumBeam, 10));
        costs.put(Blocks.blastDrill, with(motor, 20, advancedCircuit, 10, titaniumBeam, 25, Items.thorium, 75));
        costs.put(Blocks.titaniumConveyor, with(gear, 1, Items.lead, 1, Items.titanium, 1));
        //long range transport
        costs.put(Blocks.massDriver, with(hardAlloy, 50, motor, 15, advancedCircuit, 10, Items.thorium, 50));
        costs.put(Blocks.phaseConveyor, with(Items.phaseFabric, 5, circuit, 4, cable, 10, titaniumBeam, 4));
        //energy
        costs.put(Blocks.powerNodeLarge, with(cable, 10, titaniumBeam, 2, Items.silicon, 3));
        costs.put(Blocks.battery, with(cable, 15, Items.lead, 15));
        costs.put(Blocks.batteryLarge, with(cable, 40, circuit, 15, titaniumBeam, 10));
        costs.put(Blocks.steamGenerator, with(gear, 20, cable, 30, Items.graphite, 25, Items.silicon, 30));
        costs.put(Blocks.differentialGenerator, with(motor, 15, hardAlloy, 25, cable, 60, Items.metaglass, 50));
        costs.put(Blocks.thoriumReactor, with(hardAlloy, 120, advancedCircuit, 40, Items.thorium, 150, Items.metaglass, 50));
        //advanced factories
        costs.put(Blocks.multiPress, with(titaniumBeam, 45, circuit, 15, Items.lead, 100, Items.graphite, 50));
        costs.put(Blocks.plastaniumCompressor, with(titaniumBeam, 35, circuit, 40, Items.lead, 115, Items.graphite, 60));
        costs.put(Blocks.siliconCrucible, with(hardAlloy, 50, advancedCircuit, 15, Items.metaglass, 80, Items.plastanium, 35));
        costs.put(Blocks.phaseWeaver, with(advancedCircuit, 25, Items.lead, 120, Items.thorium, 75));
        costs.put(Blocks.surgeSmelter, with(hardAlloy, 40, advancedCircuit, 20, Items.lead, 80, Items.thorium, 70));
        //drones
        costs.put(Blocks.groundFactory, with(gear, 25, Items.lead, 120, circuit, 30));
        costs.put(Blocks.airFactory, with(gear, 25, Items.lead, 70, circuit, 25));
        costs.put(Blocks.additiveReconstructor, with(motor, 25, hardAlloy, 40, Items.lead, 120, circuit, 45));
        costs.put(Blocks.multiplicativeReconstructor, with(motor, 100, hardAlloy, 150, advancedCircuit, 60, Items.thorium, 650));
    }

    private static Item item(String name, String color, float cost){
        Item item = new Item(name, Color.valueOf(color));
        item.cost = cost;
        return item;
    }

    public static boolean is(Item item){
        return item == gear || item == cable || item == circuit || item == titaniumBeam || item == hardAlloy || item == motor || item == advancedCircuit || item == residue;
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
