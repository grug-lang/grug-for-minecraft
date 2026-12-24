package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugExtendedIds;
import net.minecraft.client.ClientPlayerInteractionManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** The block breaking event packs the metadata above a 12-bit id (#3196). */
@Mixin(ClientPlayerInteractionManager.class)
public class ClientPlayerInteractionManagerExtendedIdsMixin {

    @ModifyConstant(method = "finishMiningBlock", constant = @Constant(intValue = 256))
    private int grug$metadataShift(int shift) {
        return GrugExtendedIds.CAPACITY;
    }
}
