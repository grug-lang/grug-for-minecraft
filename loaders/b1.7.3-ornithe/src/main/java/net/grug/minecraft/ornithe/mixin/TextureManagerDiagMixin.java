package net.grug.minecraft.ornithe.mixin;

import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.resource.pack.TexturePacks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;

/**
 * DIAGNOSTIC ONLY (#2114): prints where the game's textures come from and which id each path got.
 * This class never merges.
 */
@Mixin(TextureManager.class)
public class TextureManagerDiagMixin {
    @Shadow private HashMap textureIds;

    @Shadow private TexturePacks texturePacks;

    @Inject(method = "load(Ljava/lang/String;)I", at = @At("HEAD"))
    private void grug$diagWhere(String path, CallbackInfoReturnable<Integer> info) {
        try {
            boolean cached = this.textureIds.containsKey(path);
            if (cached && !path.contains("char")) {
                return;
            }
            String pack =
                    this.texturePacks.selected == null
                            ? "null"
                            : this.texturePacks.selected.getClass().getName();
            String resource;
            try {
                resource =
                        this.texturePacks.selected.getResource(path) == null ? "absent" : "present";
            } catch (Throwable failure) {
                resource = "threw " + failure;
            }
            System.out.println(
                    "[TEX DIAG] head path="
                            + path
                            + " cached="
                            + cached
                            + " pack="
                            + pack
                            + " resource="
                            + resource);
        } catch (Throwable failure) {
            System.out.println("[TEX DIAG] probe failed: " + failure);
        }
    }

    @Inject(method = "load(Ljava/lang/String;)I", at = @At("RETURN"))
    private void grug$diagId(String path, CallbackInfoReturnable<Integer> info) {
        if (!path.contains("char")) {
            return;
        }
        System.out.println("[TEX DIAG] id path=" + path + " id=" + info.getReturnValue());
    }
}
