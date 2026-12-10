package industrial;

import arc.*;
import arc.math.*;
import arc.util.io.*;
import mindustry.graphics.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.world.*;
import mindustry.world.blocks.environment.*;
import mindustry.world.blocks.production.*;
import mindustry.world.meta.*;

/** J6: a drill for a single ore that wears out its tools: it uses one set of its item consumers every {@link #oresPerSet} ores. */
public class WearDrill extends Drill{
    public Item ore;
    public int oresPerSet = 12;

    public WearDrill(String name){
        super(name);
        hasPower = true;
    }

    @Override
    public boolean canMine(Tile tile){
        return super.canMine(tile) && getDrop(tile) == ore;
    }

    @Override
    public void setStats(){
        super.setStats();
        //the native list shows every ore up to the drill's tier
        stats.remove(Stat.drillTier);
        stats.add(Stat.drillTier, StatValues.drillables(drillTime, hardnessDrillMultiplier, size * size, drillMultipliers, b -> b instanceof Floor f && f.itemDrop == ore));
    }

    @Override
    public void setBars(){
        super.setBars();
        addBar("tools", (WearDrillBuild b) -> new Bar(() -> Core.bundle.get("industrial.drill.tools"), () -> Pal.accent, () -> 1f - (float)b.mined / oresPerSet));
    }

    public class WearDrillBuild extends DrillBuild{
        /** Ores mined with the current set. */
        public int mined;

        /** The native drill counts every item, tools included: here only the ore fills it. */
        @Override
        public boolean shouldConsume(){
            return enabled && dominantItem != null && items.get(ore) < itemCapacity;
        }

        @Override
        public void updateTile(){
            //never dump the tools
            if(timer(timerDump, dumpTime / timeScale) && items.has(ore)) dump(ore);
            if(dominantItem == null) return;

            timeDrilled += warmup * delta();
            if(items.get(ore) >= itemCapacity || efficiency <= 0f){
                lastDrillSpeed = 0f;
                warmup = Mathf.approachDelta(warmup, 0f, warmupSpeed);
                return;
            }

            float delay = getDrillTime(ore);
            float speed = Mathf.lerp(1f, liquidBoostIntensity, optionalEfficiency) * efficiency;
            lastDrillSpeed = speed * dominantItems * warmup / delay;
            warmup = Mathf.approachDelta(warmup, speed, warmupSpeed);
            progress += delta() * dominantItems * speed * warmup;
            if(Mathf.chanceDelta(updateEffectChance * warmup)) updateEffect.at(x + Mathf.range(size * 2f), y + Mathf.range(size * 2f));

            if(progress >= delay){
                progress %= delay;
                offload(ore);
                if(++mined >= oresPerSet){
                    mined = 0;
                    consume();
                }
                if(wasVisible) drillEffect.at(x + Mathf.range(drillEffectRnd), y + Mathf.range(drillEffectRnd), ore.color);
            }
        }

        @Override
        public byte version(){
            return 2;
        }

        @Override
        public void write(Writes write){
            super.write(write);
            write.s(mined);
        }

        @Override
        public void read(Reads read, byte revision){
            super.read(read, revision);
            if(revision >= 2) mined = read.s();
        }
    }
}
