package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.minecraft.item.MapItem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** A map counts the blocks of an area by id, so its counts hold 12-bit ids (#3196). */
@Mixin(MapItem.class)
public class MapItemExtendedIdsMixin {

    @ModifyConstant(method = "update", constant = @Constant(intValue = 256), require = 2)
    private int grug$counts(int size) {
        return GrugExtendedIds.CAPACITY;
    }
}
