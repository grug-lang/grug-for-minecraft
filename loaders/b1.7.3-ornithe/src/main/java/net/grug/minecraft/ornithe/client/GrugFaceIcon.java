package net.grug.minecraft.ornithe.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.item.ItemStack;

/** This version's own slot drawing of a stack, which the shared frame renderer lays on a face. */
final class GrugFaceIcon {
    private static final ItemRenderer RENDERER = new ItemRenderer();

    private GrugFaceIcon() {}

    static void draw(Minecraft minecraft, ItemStack stack, int x, int y) {
        RENDERER.renderGuiItemWithEnchantmentGlint(
                minecraft.textRenderer, minecraft.textureManager, stack, x, y);
    }
}
