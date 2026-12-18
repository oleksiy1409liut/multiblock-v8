package multiblock;

import mindustry.world.Block;
import mindustry.world.meta.BuildVisibility;

/**
 * Takes the place of RectPollutionCrafter when the Pollution mod is missing or turned off, so that JSON mods
 * still load. It cannot be built, has no building and is removed from any world that contains it.
 */
public class DisabledPollutionCrafter extends Block{
    public DisabledPollutionCrafter(String name){
        super(name);
        buildVisibility = BuildVisibility.hidden;
        hideDatabase = true;
    }

    @Override
    public boolean isHidden(){
        return true;
    }
}
