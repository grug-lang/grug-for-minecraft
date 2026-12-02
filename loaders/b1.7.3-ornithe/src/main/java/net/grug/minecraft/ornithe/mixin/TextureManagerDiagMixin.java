package net.grug.minecraft.ornithe.mixin;

import net.minecraft.client.render.texture.HttpImageProcessor;
import net.minecraft.client.render.texture.HttpTexture;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.resource.pack.TexturePacks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * DIAGNOSTIC ONLY (#2114): prints where the game's textures come from and which id each path got.
 * This class never merges.
 */
@Mixin(TextureManager.class)
public class TextureManagerDiagMixin {
    @Shadow private HashMap textureIds;

    @Shadow private TexturePacks texturePacks;

    @Shadow private Map httpTextures;

    private static int grug$diagHttpCalls;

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

    @Inject(method = "loadHttpTexture", at = @At("HEAD"))
    private void grug$diagHttp(String skin, String backup, CallbackInfoReturnable<Integer> info) {
        if (grug$diagHttpCalls++ >= 4) {
            return;
        }
        try {
            System.out.println(
                    "[HTTP DIAG] skin=" + skin + " backup=" + backup + " " + grug$dump());
        } catch (Throwable failure) {
            System.out.println("[HTTP DIAG] probe failed: " + failure);
        }
    }

    @Inject(method = "addHttpTexture", at = @At("RETURN"))
    private void grug$diagAdded(
            String url, HttpImageProcessor processor, CallbackInfoReturnable<HttpTexture> info) {
        try {
            StringBuilder stack = new StringBuilder();
            StackTraceElement[] frames = new Throwable().getStackTrace();
            for (int i = 1; i < frames.length && i < 8; i++) {
                stack.append(" <- ")
                        .append(frames[i].getClassName())
                        .append('.')
                        .append(frames[i].getMethodName())
                        .append(':')
                        .append(frames[i].getLineNumber());
            }
            System.out.println(
                    "[HTTP DIAG] added url="
                            + url
                            + " processor="
                            + (processor == null ? "null" : processor.getClass().getName())
                            + " existing="
                            + this.httpTextures.containsKey(url)
                            + stack);
        } catch (Throwable failure) {
            System.out.println("[HTTP DIAG] add probe failed: " + failure);
        }
    }

    private String grug$dump() {
        StringBuilder out = new StringBuilder("http={");
        boolean first = true;
        for (Object entry : this.httpTextures.entrySet()) {
            Map.Entry pair = (Map.Entry) entry;
            HttpTexture texture = (HttpTexture) pair.getValue();
            if (!first) {
                out.append("; ");
            }
            first = false;
            out.append(pair.getKey())
                    .append(" id=")
                    .append(texture.id)
                    .append(" count=")
                    .append(texture.count)
                    .append(" uploaded=")
                    .append(texture.uploaded)
                    .append(" image=")
                    .append(
                            texture.image == null
                                    ? "null"
                                    : texture.image.getWidth() + "x" + texture.image.getHeight());
        }
        out.append("} ids={");
        List<String> ids = new ArrayList<String>();
        for (Object entry : this.textureIds.entrySet()) {
            Map.Entry pair = (Map.Entry) entry;
            ids.add(pair.getValue() + "=" + pair.getKey());
        }
        java.util.Collections.sort(ids);
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                out.append(", ");
            }
            out.append(ids.get(i));
        }
        return out.append('}').toString();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void grug$diagTick(CallbackInfo info) {
        if (grug$diagHttpCalls == 0 || grug$diagHttpCalls > 5) {
            return;
        }
        try {
            for (Object entry : this.httpTextures.entrySet()) {
                Map.Entry pair = (Map.Entry) entry;
                HttpTexture texture = (HttpTexture) pair.getValue();
                if (texture.uploaded || texture.image != null) {
                    System.out.println(
                            "[HTTP DIAG] tick url="
                                    + pair.getKey()
                                    + " id="
                                    + texture.id
                                    + " count="
                                    + texture.count
                                    + " uploaded="
                                    + texture.uploaded
                                    + " image="
                                    + (texture.image == null
                                            ? "null"
                                            : texture.image.getWidth()
                                                    + "x"
                                                    + texture.image.getHeight()));
                }
            }
        } catch (Throwable failure) {
            System.out.println("[HTTP DIAG] tick probe failed: " + failure);
        }
    }
}
