package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemEntities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Hands an explosion's hit on a dropped grug item to its {@code entity_exploded} export (#2881).
 */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Redirect(
            method = "damageEntities",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/entity/Entity;takeDamage(Lnet/minecraft/entity/Entity;I)Z"))
    private boolean grug$itemExploded(Entity target, Entity source, int amount, World world) {
        if (target instanceof ItemEntity && !world.isMultiplayer) {
            ItemEntity item = (ItemEntity) target;
            // An item an earlier export of this blast used up is left alone.
            if (item.removed) return false;
            if (GrugItemEntities.run("entity_exploded", world, item, item.item)) return false;
        }
        return target.takeDamage(source, amount);
    }
}
