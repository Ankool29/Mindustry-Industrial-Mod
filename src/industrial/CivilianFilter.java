package industrial;

import mindustry.ctype.*;
import mindustry.type.*;
import mindustry.world.*;
import mindustry.world.blocks.defense.*;
import mindustry.world.blocks.defense.turrets.*;
import mindustry.world.blocks.payloads.*;
import mindustry.world.blocks.units.*;
import mindustry.world.meta.*;

import static mindustry.Vars.*;

/** Decides which native content belongs to the peaceful industrial campaign. Never modifies content. */
public final class CivilianFilter{
    private CivilianFilter(){}

    public static boolean civilian(UnlockableContent value){
        if(value instanceof SectorPreset || value instanceof Planet) return false;

        if(value instanceof UnitType unit){
            return unit.buildSpeed > 0f || (unit.mineTier >= 0 && unit.mineSpeed > 0f) || unit.payloadCapacity >= tilesize * tilesize;
        }

        if(!(value instanceof Block block)) return true;

        if(block instanceof Turret || block.category == Category.turret || block.category == Category.defense
            || block instanceof ForceProjector || block instanceof BaseShield || block instanceof ShockMine || block instanceof ShockwaveTower){
            return false;
        }
        if(block instanceof UnitFactory factory) return factory.plans.contains(p -> civilian(p.unit));
        if(block instanceof Reconstructor reconstructor) return reconstructor.upgrades.contains(p -> civilian(p[1]));
        if(block instanceof UnitAssembler || block instanceof UnitAssemblerModule) return false;
        if(block.category == Category.units){
            //payload transport and repair also serve civilian infrastructure
            return block instanceof PayloadBlock || block instanceof PayloadConveyor || block instanceof RepairTurret || block instanceof RepairTower
                || block instanceof UnitCargoLoader || block instanceof UnitCargoUnloadPoint;
        }
        return true;
    }
}
