package net.grug.minecraft.forge.mixin;

import net.grug.minecraft.core.GrugChestSkin;
import net.grug.minecraft.forge.GrugModLoader;
import net.minecraft.client.renderer.blockentity.ChestRenderer;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Draws chests with their ordinary textures while a run owns the client. From 24 to 26 December the
 * game draws them as gifts, so every capture with a chest in it would miss its golden on those days
 * (#3190). The decision is {@link GrugChestSkin}'s. The ender chest has one texture all year.
 */
@Mixin(ChestRenderer.class)
public abstract class ChestRendererMixin {

    @Shadow private boolean xmasTextures;

    @Redirect(
            method = "getMaterial",
            at =
                    @At(
                            value = "FIELD",
                            target =
                                    "Lnet/minecraft/client/renderer/blockentity/ChestRenderer;xmasTextures:Z",
                            opcode = Opcodes.GETFIELD))
    private boolean grug$ordinaryChestsInARun(ChestRenderer<?> renderer) {
        return GrugChestSkin.christmas(
                this.xmasTextures, System::getenv, GrugModLoader.isTestRunActive());
    }
}
