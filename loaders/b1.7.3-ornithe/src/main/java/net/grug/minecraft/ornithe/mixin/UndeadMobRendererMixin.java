package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.client.GrugModelRenderer;
import net.minecraft.block.Block;
import net.minecraft.client.render.entity.UndeadMobRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Places a sprite item model in a zombie's or skeleton's hand where the game puts a flat item,
 * rather than where it puts a block.
 *
 * <p>This is the undead counterpart of {@link PlayerRendererMixin}: {@code renderMore} picks the
 * arm transform from whether the item is a shape, and the item itself is then drawn by {@link
 * ItemInHandRendererMixin}. The two have to agree, or the flat icon would be scaled and turned as
 * if it were a cube. See {@link GrugModelRenderer#itemRenderType(Block)}.
 */
@GrugGenerated(
        "a mixin into the game's undead renderer: the game runs the copied method, not this class,"
                + " and a dedicated server applies no client mixin")
@Mixin(UndeadMobRenderer.class)
public class UndeadMobRendererMixin {

    @Redirect(
            method = "renderMore(Lnet/minecraft/entity/mob/MobEntity;F)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;getRenderType()I"))
    private int grug$flatSpriteInUndeadHand(Block block) {
        return GrugModelRenderer.itemRenderType(block);
    }
}
