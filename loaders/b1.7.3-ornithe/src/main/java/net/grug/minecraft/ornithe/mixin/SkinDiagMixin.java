package net.grug.minecraft.ornithe.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.ItemInHandRenderer;
import net.minecraft.client.render.texture.TextureManager;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.nio.ByteBuffer;

/**
 * DIAGNOSTIC ONLY (#2114): prints which texture the first-person hand is drawn with, what that
 * texture holds and which GL state the draw uses. This class never merges.
 */
@Mixin(ItemInHandRenderer.class)
public class SkinDiagMixin {
    @Shadow private Minecraft minecraft;

    private static int grug$diagCount;

    @Redirect(
            method = "renderHand",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/render/texture/TextureManager;loadHttpTexture(Ljava/lang/String;Ljava/lang/String;)I"))
    private int grug$diagHandTexture(TextureManager manager, String skin, String backup) {
        boolean report = grug$diagCount < 4;
        grug$diagCount++;
        int previous = -2;
        if (report) {
            try {
                previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            } catch (Throwable failure) {
                System.out.println("[SKIN DIAG] probe failed to read the binding: " + failure);
            }
        }
        int id = manager.loadHttpTexture(skin, backup);
        if (!report) {
            return id;
        }
        try {
            String state =
                    " texture2d="
                            + GL11.glIsEnabled(GL11.GL_TEXTURE_2D)
                            + " alphaTest="
                            + GL11.glIsEnabled(GL11.GL_ALPHA_TEST)
                            + " lighting="
                            + GL11.glIsEnabled(GL11.GL_LIGHTING)
                            + " blend="
                            + GL11.glIsEnabled(GL11.GL_BLEND)
                            + " textureEnv="
                            + GL11.glGetInteger(GL11.GL_TEXTURE_ENV_MODE);
            String before = grug$describe(previous);
            String after = grug$describe(id);
            int charId = manager.load("/mob/char.png");
            String character = grug$describe(charId);
            System.out.println(
                    "[SKIN DIAG] call="
                            + grug$diagCount
                            + " playerTexture="
                            + this.minecraft.player.getTexture()
                            + " backup="
                            + backup
                            + " skin="
                            + skin
                            + state
                            + " bound={id="
                            + previous
                            + before
                            + "}"
                            + " returned={id="
                            + id
                            + after
                            + "}"
                            + " charId="
                            + charId
                            + "{id="
                            + charId
                            + character
                            + "}");
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        } catch (Throwable failure) {
            System.out.println("[SKIN DIAG] probe failed: " + failure);
        }
        return id;
    }

    private static String grug$describe(int id) {
        if (id < 0) {
            return " invalid";
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (width <= 0 || height <= 0 || width > 512 || height > 512) {
            return " size=" + width + "x" + height;
        }
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        long red = 0;
        long green = 0;
        long blue = 0;
        long alpha = 0;
        int count = width * height;
        for (int pixel = 0; pixel < count; pixel++) {
            red += pixels.get(pixel * 4) & 0xFF;
            green += pixels.get(pixel * 4 + 1) & 0xFF;
            blue += pixels.get(pixel * 4 + 2) & 0xFF;
            alpha += pixels.get(pixel * 4 + 3) & 0xFF;
        }
        String cornerText = "";
        if (width > 48 && height > 24) {
            int corner = ((20 * width) + 48) * 4;
            cornerText =
                    " texel48,20="
                            + (pixels.get(corner) & 0xFF)
                            + ","
                            + (pixels.get(corner + 1) & 0xFF)
                            + ","
                            + (pixels.get(corner + 2) & 0xFF)
                            + ","
                            + (pixels.get(corner + 3) & 0xFF);
        }
        return " size="
                + width
                + "x"
                + height
                + " mean="
                + (red / count)
                + ","
                + (green / count)
                + ","
                + (blue / count)
                + ","
                + (alpha / count)
                + cornerText;
    }
}
