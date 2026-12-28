package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemEntities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs a dropped grug item's {@code entity_tick} export (#2625). */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin extends Entity {
    private ItemEntityMixin(World world) {
        super(world);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void grug$itemTick(CallbackInfo info) {
        ItemEntity self = (ItemEntity) (Object) this;
        if (world.isMultiplayer || removed || self.item == null) return;
        GrugItemEntities.run("entity_tick", world, self, self.item);
    }
}
