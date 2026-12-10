package industrial;

import arc.graphics.*;
import mindustry.content.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.environment.*;

import static mindustry.type.ItemStack.*;

/** J6: the rare ore of the far side, and the only drill that can mine it. */
public final class Iridium{
    private Iridium(){}

    public static Item item;
    public static Block ore;
    public static WearDrill drill;

    /** Before the planet: its regions refer to the ore. */
    public static void loadOre(){
        item = new Item("iridium", Color.valueOf("7fe0d0")){{
            //one more than the best native drill
            hardness = 6;
            cost = 2f;
        }};
        ore = new OreBlock("ore-iridium", item);
    }

    /** After the intermediate products. */
    public static void loadDrill(){
        drill = new WearDrill("iridium-drill"){{
            requirements(Category.production, with(Intermediates.motor, 40, Intermediates.hardAlloy, 60, Intermediates.advancedCircuit, 20, Items.thorium, 80));
            ore = Iridium.item;
            size = 3;
            tier = 6;
            //about 25 ores a minute on a full vein
            drillTime = 1000f;
            oresPerSet = 12;
            updateEffect = Fx.pulverizeMedium;
            drillEffect = Fx.mineBig;
            consumeItems(with(Intermediates.motor, 1, Intermediates.hardAlloy, 2));
            consumePower(3f);
            consumeLiquid(Liquids.water, 0.08f).boost();
        }};
    }
}
