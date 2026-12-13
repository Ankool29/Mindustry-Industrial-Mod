package industrial;

import arc.*;
import arc.struct.*;
import mindustry.content.*;
import mindustry.content.TechTree.*;
import mindustry.ctype.*;
import mindustry.game.Objectives.*;
import mindustry.type.*;

/**
 * Builds the industrial research tree from the native Serpulo tree, keeping only civilian content.
 * Its nodes are detached: they are not in {@link TechTree#all}/{@link TechTree#roots} and do not replace
 * {@link UnlockableContent#techNode}, except while the industrial profile is active (see {@link ResearchProfiles}).
 */
public final class IndustrialTechTree{
    private IndustrialTechTree(){}

    public static final String rootName = "industrial";

    public static TechNode root;
    /** Every node of the industrial tree, root included. */
    public static final Seq<TechNode> nodes = new Seq<>();
    /** Industrial node of each content of the tree. */
    public static final ObjectMap<UnlockableContent, TechNode> byContent = new ObjectMap<>();

    public static void load(Planet planet){
        TechNode source = Planets.serpulo.techTree;
        if(source == null) throw new IllegalStateException("Serpulo tech tree must be loaded before the industrial tree.");

        //the constructor registers nodes in the global lists and content pointers: snapshot and restore them
        Seq<TechNode> allBefore = new Seq<>(TechTree.all);
        ObjectMap<UnlockableContent, TechNode> pointers = new ObjectMap<>();
        source.each(n -> pointers.put(n.content, n.content.techNode));

        root = new IndustrialNode(null, source.content, source.requirements);
        root.name = rootName;
        root.planet = planet;
        register(root);
        for(TechNode child : source.children){
            mirror(child, root);
        }

        Seq<TechNode> added = intermediates();

        TechTree.all.clear();
        TechTree.all.addAll(allBefore);
        for(UnlockableContent content : pointers.keys()){
            content.techNode = pointers.get(content);
            content.techNodes.remove(byContent.get(content));
        }

        //mod content belongs to no tree in the classic profile
        for(TechNode node : added){
            node.content.techNode = null;
            node.content.techNodes.remove(node);
        }

        //J2: launch pads researched with what the plains and coal basins produce
        setResearch(Blocks.advancedLaunchPad, LaunchLogistics.padResearch);
        setResearch(Blocks.landingPad, LaunchLogistics.landingResearch);

        planet.techTree = root;
        root.addPlanet(planet);
    }

    private static void mirror(TechNode original, TechNode parent){
        TechNode next = parent;

        if(CivilianFilter.civilian(original.content) && !byContent.containsKey(original.content)){
            next = new IndustrialNode(parent, original.content, original.requirements);
            //keep native objectives that still make sense on the industrial planet
            for(var objective : original.objectives){
                if(objective instanceof Research research && CivilianFilter.civilian(research.content) && !next.objectives.contains(o -> o instanceof Research r && r.content == research.content)){
                    next.objectives.add(new Research(research.content));
                }else if(objective instanceof Produce produce && CivilianFilter.civilian(produce.content)){
                    next.objectives.add(new Produce(produce.content));
                }
            }
            //a military dependency would make the node impossible to research
            next.objectives.removeAll(o -> o instanceof Research r && !CivilianFilter.civilian(r.content));
            register(next);
        }

        //children of excluded content are attached to the nearest kept ancestor
        for(TechNode child : original.children){
            mirror(child, next);
        }
    }

    /** J3: nodes of the intermediate products, required by the buildings that cost them. */
    private static Seq<TechNode> intermediates(){
        Seq<TechNode> added = new Seq<>();
        TechNode assembler = add(added, byContent.get(Blocks.mechanicalDrill), Intermediates.assembler, ItemStack.with(Items.copper, 200, Items.lead, 120));
        //no cost: both recipes come with the assembler
        add(added, assembler, Intermediates.gear);
        TechNode cable = add(added, assembler, Intermediates.cable);
        TechNode circuit = add(added, cable, Intermediates.circuit, ItemStack.with(Items.silicon, 50, Intermediates.cable, 100));
        TechNode press = add(added, assembler, Intermediates.beamPress, ItemStack.with(Items.titanium, 100, Items.graphite, 100, Intermediates.gear, 100));
        add(added, press, Intermediates.titaniumBeam);

        //J5: second tier; by-products come with the factory that makes them
        TechNode furnace = add(added, press, Intermediates.alloyFurnace, ItemStack.with(Intermediates.titaniumBeam, 80, Intermediates.circuit, 50, Items.coal, 100));
        TechNode alloy = add(added, furnace, Intermediates.hardAlloy);
        TechNode residue = add(added, furnace, Intermediates.residue);
        add(added, residue, Intermediates.recycler, ItemStack.with(Intermediates.residue, 30, Intermediates.gear, 50));
        add(added, alloy, Intermediates.motor, ItemStack.with(Intermediates.hardAlloy, 50, Intermediates.gear, 100, Intermediates.cable, 100));
        TechNode etcher = add(added, circuit, Intermediates.etcher, ItemStack.with(Intermediates.hardAlloy, 50, Intermediates.circuit, 100, Items.metaglass, 50));
        add(added, etcher, Intermediates.advancedCircuit);
        TechNode dirtyWater = add(added, etcher, Intermediates.dirtyWater);
        add(added, dirtyWater, Intermediates.purifier, ItemStack.with(Intermediates.gear, 100, Items.metaglass, 80));

        //construction kits: researching one makes the buildings of its tier cost it, outside the start sector
        TechNode workshop = add(added, byContent.get(Intermediates.assembler), Kits.workshop, ItemStack.with(Intermediates.gear, 60, Intermediates.cable, 60, Items.copper, 200));
        TechNode kit1 = add(added, workshop, Kits.kits[0], ItemStack.with(Items.copper, 500, Items.lead, 500, Items.graphite, 200));
        TechNode kit2 = add(added, kit1, Kits.kits[1], ItemStack.with(Intermediates.gear, 300, Intermediates.circuit, 150, Intermediates.titaniumBeam, 100));
        add(added, kit2, Kits.kits[2], ItemStack.with(Intermediates.motor, 100, Intermediates.hardAlloy, 150, Intermediates.advancedCircuit, 80));

        //J6: the drill comes first, iridium is discovered by mining it
        add(added, byContent.get(Blocks.laserDrill), Iridium.drill, ItemStack.with(Intermediates.motor, 100, Intermediates.hardAlloy, 150, Intermediates.advancedCircuit, 50, Items.thorium, 200));
        add(added, byContent.get(Items.thorium), Iridium.item).objectives.add(new Produce(Iridium.item));

        for(var entry : Intermediates.costs){
            TechNode node = byContent.get(entry.key);
            if(node == null) continue;
            for(ItemStack stack : entry.value){
                if(Intermediates.is(stack.item)) node.objectives.add(new Research(stack.item));
            }
        }
        return added;
    }

    private static TechNode add(Seq<TechNode> added, TechNode parent, UnlockableContent content, ItemStack... cost){
        TechNode node = new IndustrialNode(parent, content, cost);
        for(ItemStack stack : cost){
            if(!node.objectives.contains(o -> o instanceof Research r && r.content == stack.item)) node.objectives.add(new Research(stack.item));
        }
        register(node);
        added.add(node);
        return node;
    }

    private static void setResearch(UnlockableContent content, ItemStack[] cost){
        TechNode node = byContent.get(content);
        if(node == null) return;
        node.setupRequirements(ItemStack.copy(cost));
        //the native costs added "research titanium/silicon" objectives: keep only the items of the new cost
        node.objectives.removeAll(o -> o instanceof Research r && r.content instanceof Item);
        for(ItemStack stack : cost) node.objectives.add(new Research(stack.item));
    }

    private static void register(TechNode node){
        nodes.add(node);
        byContent.put(node.content, node);
    }

    /** Research progress stored under its own keys, never the native "req-" keys of the classic campaign. */
    public static class IndustrialNode extends TechNode{
        public static final String prefix = "industrial-req-";

        public IndustrialNode(TechNode parent, UnlockableContent content, ItemStack[] requirements){
            super(parent, content, ItemStack.copy(requirements));
        }

        @Override
        public void setupRequirements(ItemStack[] requirements){
            this.requirements = requirements;
            this.finishedRequirements = new ItemStack[requirements.length];
            for(int i = 0; i < requirements.length; i++){
                finishedRequirements[i] = new ItemStack(requirements[i].item, Core.settings == null ? 0 : Core.settings.getInt(key(requirements[i].item)));
            }
        }

        @Override
        public void save(){
            for(ItemStack stack : finishedRequirements){
                String key = key(stack.item);
                if(Core.settings.getInt(key, 0) != stack.amount) Core.settings.put(key, stack.amount);
            }
        }

        private String key(Item item){
            return prefix + content.name + "-" + item.name;
        }
    }
}
