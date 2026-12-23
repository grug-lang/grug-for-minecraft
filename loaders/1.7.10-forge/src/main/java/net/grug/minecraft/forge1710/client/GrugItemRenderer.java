package net.grug.minecraft.forge1710.client;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;

import org.lwjgl.opengl.GL11;

/**
 * Draws a custom-rendered grug block's item form from its item model, through Forge's item renderer
 * hook. An item model that is a flat sprite is left to the game, which draws it as the block's own
 * icon (#3085).
 */
@GrugGenerated("draws into the item renderer, so it is coupled to the renderer")
public final class GrugItemRenderer implements IItemRenderer {

    @Override
    public boolean handleRenderType(ItemStack item, ItemRenderType type) {
        if (type == ItemRenderType.FIRST_PERSON_MAP) return false;
        return !GrugModelRenderer.itemIsFlatSprite(Block.getBlockFromItem(item.getItem()));
    }

    @Override
    public boolean shouldUseRenderHelper(
            ItemRenderType type, ItemStack item, ItemRendererHelper helper) {
        return helper == ItemRendererHelper.INVENTORY_BLOCK
                || helper == ItemRendererHelper.EQUIPPED_BLOCK
                || helper == ItemRendererHelper.BLOCK_3D
                || helper == ItemRendererHelper.ENTITY_ROTATION
                || helper == ItemRendererHelper.ENTITY_BOBBING;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack item, Object... data) {
        GL11.glPushMatrix();
        if (type == ItemRenderType.EQUIPPED || type == ItemRenderType.EQUIPPED_FIRST_PERSON) {
            // Forge has moved the origin to the cube's corner for the hand already.
            GL11.glTranslatef(0.5F, 0.5F, 0.5F);
        }
        GrugModelRenderer.drawItemForm(Block.getBlockFromItem(item.getItem()));
        GL11.glPopMatrix();
    }
}
