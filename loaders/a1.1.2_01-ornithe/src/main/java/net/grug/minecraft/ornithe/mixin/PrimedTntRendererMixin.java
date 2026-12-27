package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.ornithe.GrugPrimedEntity;
import net.minecraft.block.Block;
import net.minecraft.client.render.entity.PrimedTntRenderer;
import net.minecraft.entity.PrimedTntEntity;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Draws a grug primed block as its own block rather than as TNT (#2439). */
@Mixin(PrimedTntRenderer.class)
public class PrimedTntRendererMixin {
    @Redirect(
            method = "render(Lnet/minecraft/entity/PrimedTntEntity;DDDFF)V",
            at =
                    @At(
                            value = "FIELD",
                            target = "Lnet/minecraft/block/Block;TNT:Lnet/minecraft/block/Block;",
                            opcode = Opcodes.GETSTATIC))
    private Block grug$primedBlock(
            PrimedTntEntity entity, double x, double y, double z, float yaw, float tickDelta) {
        return entity instanceof GrugPrimedEntity ? ((GrugPrimedEntity) entity).block : Block.TNT;
    }
}
