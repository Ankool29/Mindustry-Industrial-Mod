package industrial;

import arc.struct.*;
import mindustry.content.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.campaign.*;
import mindustry.world.consumers.*;

/**
 * J2: native launch pads made reachable early on the industrial planet.
 * The plains have no silicon, titanium, oil or water, so the industrial profile swaps in its own costs
 * (copper, lead, graphite), drops the oil and water needs and lowers the power use.
 * Values are swapped with the research profile, so the classic campaign always sees the native blocks.
 */
public final class LaunchLogistics{
    private LaunchLogistics(){}

    public static final ItemStack[] padCost = ItemStack.with(Items.copper, 250, Items.lead, 150, Items.graphite, 80);
    public static final ItemStack[] landingCost = ItemStack.with(Items.copper, 200, Items.lead, 150);
    public static final ItemStack[] padResearch = ItemStack.with(Items.copper, 600, Items.lead, 400, Items.graphite, 150);
    public static final ItemStack[] landingResearch = ItemStack.with(Items.copper, 500, Items.lead, 400);
    public static final float padPower = 2f;

    private static final ObjectMap<Block, State> natives = new ObjectMap<>(), industrial = new ObjectMap<>();

    /** Call once all content is initialised (consumers built). */
    public static void init(){
        LaunchPad pad = (LaunchPad)Blocks.advancedLaunchPad;
        LandingPad landing = (LandingPad)Blocks.landingPad;

        natives.put(pad, State.of(pad, 0f));
        natives.put(landing, State.of(landing, landing.consumeLiquidAmount));

        industrial.put(pad, State.of(pad, 0f).cost(padCost).withoutLiquids().power(padPower));
        industrial.put(landing, State.of(landing, 0f).cost(landingCost).withoutLiquids());
    }

    public static void apply(boolean industrialProfile){
        if(natives.isEmpty()) return;
        for(var entry : (industrialProfile ? industrial : natives)){
            entry.value.applyTo(entry.key);
        }
    }

    /** Snapshot of the swappable values of a block. */
    static final class State{
        ItemStack[] requirements;
        Consume[] consumers, optional, nonOptional, update;
        boolean hasConsumers;
        boolean[] liquidFilter;
        float liquidAmount, power = -1f, buildTime;

        static State of(Block block, float liquidAmount){
            State s = new State();
            s.requirements = block.requirements;
            s.buildTime = block.buildTime;
            s.consumers = block.consumers;
            s.optional = block.optionalConsumers;
            s.nonOptional = block.nonOptionalConsumers;
            s.update = block.updateConsumers;
            s.hasConsumers = block.hasConsumers;
            s.liquidFilter = block.liquidFilter;
            s.liquidAmount = liquidAmount;
            if(block.consPower != null) s.power = block.consPower.usage;
            return s;
        }

        State cost(ItemStack[] value){
            requirements = value;
            buildTime = 0f;
            for(ItemStack stack : value) buildTime += stack.amount * stack.item.cost;
            return this;
        }

        State withoutLiquids(){
            consumers = strip(consumers);
            optional = strip(optional);
            nonOptional = strip(nonOptional);
            update = strip(update);
            hasConsumers = consumers.length > 0;
            liquidFilter = new boolean[liquidFilter.length];
            return this;
        }

        State power(float value){
            power = value;
            return this;
        }

        void applyTo(Block block){
            block.requirements = requirements;
            block.buildTime = buildTime;
            block.consumers = consumers;
            block.optionalConsumers = optional;
            block.nonOptionalConsumers = nonOptional;
            block.updateConsumers = update;
            block.hasConsumers = hasConsumers;
            block.liquidFilter = liquidFilter;
            if(block instanceof LandingPad l) l.consumeLiquidAmount = liquidAmount;
            if(block.consPower != null && power >= 0f) block.consPower.usage = power;
        }

        static Consume[] strip(Consume[] list){
            return Seq.with(list).removeAll(c -> c instanceof ConsumeLiquidBase || c instanceof ConsumeLiquids).toArray(Consume.class);
        }
    }
}
