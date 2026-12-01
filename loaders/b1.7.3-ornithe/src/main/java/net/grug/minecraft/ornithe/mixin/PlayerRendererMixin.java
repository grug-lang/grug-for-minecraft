package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.client.GrugModelRenderer;
import net.minecraft.block.Block;
import net.minecraft.client.render.entity.PlayerRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Places a sprite item model in a rendered player's hand where the game puts a flat item, rather
 * than where it puts a block.
 *
 * <p>{@code renderMore} picks the arm transform from whether the item is a shape, and draws the
 * item afterwards through {@link ItemInHandRendererMixin}, which draws the icon itself. The two
 * have to agree, or the flat icon would be scaled and turned as if it were a cube. See {@link
 * GrugModelRenderer#itemRenderType(Block)}. The method also asks on behalf of a helmet, which no
 * grug block item can be.
 */
@GrugGenerated(
        "a mixin into the game's third-person renderer: the game runs the copied method, not this"
                + " class, and a dedicated server applies no client mixin")
@Mixin(PlayerRenderer.class)
public class PlayerRendererMixin {

    @Redirect(
            method = "renderMore(Lnet/minecraft/entity/mob/player/PlayerEntity;F)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;getRenderType()I"))
    private int grug$flatSpriteInThirdPerson(Block block) {
        return GrugModelRenderer.itemRenderType(block);
    }
}
