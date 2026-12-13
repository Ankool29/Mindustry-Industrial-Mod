package industrial;

import arc.*;
import arc.graphics.g2d.*;
import arc.math.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import mindustry.ctype.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.logic.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.world.blocks.*;
import mindustry.world.blocks.production.*;
import mindustry.world.consumers.*;
import mindustry.world.meta.*;

import static mindustry.Vars.*;

/** J3: a crafter whose recipe is chosen by tapping it, like a Factorio assembler. The configuration is the produced item. */
public class Assembler extends GenericCrafter{
    public final Seq<Recipe> recipes = new Seq<>();

    public Assembler(String name){
        super(name);
        configurable = true;
        saveConfig = true;

        config(Item.class, (AssemblerBuild b, Item item) -> b.setRecipe(recipes.find(r -> r.output.item == item)));
        consume(new ConsumeItemDynamic((AssemblerBuild b) -> b.recipe == null ? ItemStack.empty : b.recipe.inputs));
    }

    public void recipe(ItemStack output, float time, ItemStack... inputs){
        recipes.add(new Recipe(output, time, inputs));
    }

    @Override
    public boolean outputsItems(){
        return true;
    }

    @Override
    public void setStats(){
        super.setStats();
        stats.remove(Stat.productionTime);
        stats.add(Stat.output, table -> {
            table.row();
            for(Recipe r : recipes){
                table.table(Styles.grayPanel, t -> {
                    t.left();
                    for(ItemStack in : r.inputs) t.add(StatValues.displayItem(in.item, in.amount, r.time, true)).pad(5f).left().row();
                    t.image(Icon.downSmall).color(Pal.accent).pad(2f).left().row();
                    t.add(StatValues.displayItem(r.output.item, r.output.amount, r.time, true)).pad(5f).left();
                }).growX().pad(5f).row();
            }
        });
    }

    @Override
    public void setBars(){
        super.setBars();
        addBar("progress", (AssemblerBuild b) -> new Bar(
            () -> b.recipe == null ? Core.bundle.get("none") : b.recipe.output.item.localizedName,
            () -> Pal.ammo, b::progress));
    }

    @Override
    public void getPlanConfigs(Seq<UnlockableContent> options){
        for(Recipe r : recipes) options.add(r.output.item);
    }

    public static class Recipe{
        public final ItemStack output;
        public final float time;
        public final ItemStack[] inputs;

        public Recipe(ItemStack output, float time, ItemStack[] inputs){
            this.output = output;
            this.time = time;
            this.inputs = inputs;
        }

        public boolean uses(Item item){
            return Structs.contains(inputs, s -> s.item == item);
        }
    }

    public class AssemblerBuild extends GenericCrafterBuild{
        public @Nullable Recipe recipe;

        public void setRecipe(@Nullable Recipe next){
            if(next == null || next == recipe) return;
            recipe = next;
            progress = 0f;
        }

        @Override
        public void created(){
            super.created();
            if(recipe == null) recipe = recipes.find(r -> r.output.item.unlockedNow());
        }

        @Override
        public Object config(){
            return recipe == null ? null : recipe.output.item;
        }

        @Override
        public void buildConfiguration(Table table){
            ItemSelection.buildTable(block, table, recipes.map(r -> r.output.item), () -> (Item)config(), item -> {
                //tapping the current recipe again keeps it
                if(item != null) configure(item);
            });
        }

        @Override
        public boolean acceptItem(Building source, Item item){
            return recipe != null && recipe.uses(item) && items.get(item) < itemCapacity;
        }

        @Override
        public boolean shouldConsume(){
            return enabled && recipe != null && items.get(recipe.output.item) + recipe.output.amount <= itemCapacity;
        }

        @Override
        public float getProgressIncrease(float baseTime){
            return super.getProgressIncrease(recipe == null ? baseTime : recipe.time);
        }

        @Override
        public void craft(){
            progress %= 1f;
            if(recipe == null) return;
            consume();
            for(int i = 0; i < recipe.output.amount; i++) offload(recipe.output.item);
            if(wasVisible) craftEffect.at(x, y);
        }

        @Override
        public void dumpOutputs(){
            if(!timer(timerDump, dumpTime / timeScale)) return;
            if(recipe == null) return;
            for(int i = 0; i < recipe.output.amount; i++){
                if(!dump(recipe.output.item)) break;
            }
            //after a recipe change, evacuate what the new recipe does not use
            for(Recipe other : recipes){
                evacuate(other.output.item);
                for(ItemStack in : other.inputs) evacuate(in.item);
            }
        }

        private void evacuate(Item item){
            if(item != recipe.output.item && !recipe.uses(item) && items.has(item)) dump(item);
        }

        @Override
        public void draw(){
            super.draw();
            if(recipe == null) return;
            Draw.alpha(0.6f + 0.4f * Mathf.clamp(warmup));
            Draw.rect(recipe.output.item.fullIcon, x, y, 6f, 6f);
            Draw.color();
        }

        @Override
        public Object senseObject(LAccess sensor){
            return sensor == LAccess.config ? config() : super.senseObject(sensor);
        }

        @Override
        public void write(Writes write){
            super.write(write);
            write.s(recipe == null ? -1 : recipe.output.item.id);
        }

        @Override
        public void read(Reads read, byte revision){
            super.read(read, revision);
            Item item = content.item(read.s());
            Recipe saved = item == null ? null : recipes.find(r -> r.output.item == item);
            if(saved != null) recipe = saved;
        }
    }
}
