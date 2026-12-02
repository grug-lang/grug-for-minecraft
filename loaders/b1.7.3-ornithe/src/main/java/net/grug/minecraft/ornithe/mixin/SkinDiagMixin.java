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
 * DIAGNOSTIC ONLY (#2114): prints which texture the first-person hand is drawn with, and what that
 * texture holds. This class never merges.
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
        if (grug$diagCount++ >= 4) {
            return manager.loadHttpTexture(skin, backup);
        }
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        String before = grug$describe(previous);
        int id = manager.loadHttpTexture(skin, backup);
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
                        + " boundBefore{"
                        + before
                        + "}"
                        + " returned{"
                        + after
                        + "}"
                        + " charId="
                        + charId
                        + "{"
                        + character
                        + "}");
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
        return id;
    }

    private static String grug$describe(int id) {
        if (id < 0) {
            return "id=" + id + " invalid";
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        int width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        if (width <= 0 || height <= 0 || width > 512 || height > 512) {
            return "id=" + id + " size=" + width + "x" + height;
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
        if (width > 40 && height > 16) {
            int corner = ((16 * width) + 40) * 4;
            cornerText =
                    " texel40,16="
                            + (pixels.get(corner) & 0xFF)
                            + ","
                            + (pixels.get(corner + 1) & 0xFF)
                            + ","
                            + (pixels.get(corner + 2) & 0xFF)
                            + ","
                            + (pixels.get(corner + 3) & 0xFF);
        }
        return "id="
                + id
                + " size="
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
