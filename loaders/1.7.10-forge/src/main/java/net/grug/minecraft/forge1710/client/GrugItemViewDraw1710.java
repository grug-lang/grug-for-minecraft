package net.grug.minecraft.forge1710.client;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.forge1710.item.GrugStackViews1710;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;

import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/** Draws a grug stack's {@code item_icon()} layers in a slot and adds its tooltip (#2439). */
@GrugGenerated("draws into the item renderer, so it is coupled to the renderer")
public final class GrugItemViewDraw1710 implements IItemRenderer {
    private final RenderItem items = new RenderItem();
    private final RenderBlocks blocks = new RenderBlocks();
    private final Map<String, ResourceLocation> textures = new HashMap<String, ResourceLocation>();

    /** Set while a layer is drawn, so that an item layer draws that item as the game does. */
    private boolean drawingLayer = false;

    @Override
    public boolean handleRenderType(ItemStack stack, ItemRenderType type) {
        if (drawingLayer || type != ItemRenderType.INVENTORY) return false;
        GrugStackViews1710.Answer answer = GrugStackViews1710.answer(stack);
        return answer != null && !answer.icon.layers.isEmpty();
    }

    @Override
    public boolean shouldUseRenderHelper(
            ItemRenderType type, ItemStack stack, ItemRendererHelper helper) {
        return false;
    }

    @Override
    public void renderItem(ItemRenderType type, ItemStack stack, Object... data) {
        drawingLayer = true;
        try {
            for (String layer : GrugStackViews1710.answer(stack).icon.layers) {
                drawLayer(layer);
            }
        } finally {
            drawingLayer = false;
        }
    }

    /**
     * One line of an icon: {@code texture.png#rrggbb}, {@code item#damage}, or {@code item#damage
     * box} followed by the box's two corners.
     */
    private void drawLayer(String layer) {
        int hash = layer.indexOf('#');
        String name = layer.substring(0, hash);
        String[] rest = layer.substring(hash + 1).split(" ");
        if (name.endsWith(".png")) {
            drawTexture(name, Integer.parseInt(rest[0], 16));
            return;
        }
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        for (int index = 0; index < adapter.listedItemCount(); index++) {
            Object listed = adapter.listedItemByIndex(index);
            if (!name.equals(adapter.itemName(listed))) continue;
            Item item =
                    listed instanceof Block ? Item.getItemFromBlock((Block) listed) : (Item) listed;
            ItemStack drawn = new ItemStack(item, 1, Integer.parseInt(rest[0]));
            Block block = Block.getBlockFromItem(item);
            if (rest.length == 1 || block == null) {
                Minecraft minecraft = Minecraft.getMinecraft();
                items.renderItemIntoGUI(
                        minecraft.fontRendererObj, minecraft.getTextureManager(), drawn, 0, 0);
            } else {
                drawBox(block, drawn.getMetadata(), rest);
            }
            return;
        }
    }

    /** Draws the block in the slot with the box's bounds, as the game draws a block's item. */
    private void drawBox(Block block, int metadata, String[] box) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        GL11.glPushMatrix();
        GL11.glTranslatef(-2.0F, 3.0F, -3.0F);
        GL11.glScalef(10.0F, 10.0F, 10.0F);
        GL11.glTranslatef(1.0F, 0.5F, 1.0F);
        GL11.glScalef(1.0F, 1.0F, -1.0F);
        GL11.glRotatef(210.0F, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
        blocks.useInventoryTint = true;
        blocks.overrideBlockBounds(
                Double.parseDouble(box[2]),
                Double.parseDouble(box[3]),
                Double.parseDouble(box[4]),
                Double.parseDouble(box[5]),
                Double.parseDouble(box[6]),
                Double.parseDouble(box[7]));
        try {
            blocks.renderBlockAsItem(block, metadata, 1.0F);
        } finally {
            blocks.unlockBlockBounds();
            GL11.glPopMatrix();
        }
    }

    private void drawTexture(String path, int rgb) {
        ResourceLocation id = texture(path);
        if (id == null) return;
        Minecraft.getMinecraft().getTextureManager().bindTexture(id);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(
                    (rgb >> 16 & 255) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F, 1);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2d(0, 1);
            GL11.glVertex2d(0, 16);
            GL11.glTexCoord2d(1, 1);
            GL11.glVertex2d(16, 16);
            GL11.glTexCoord2d(1, 0);
            GL11.glVertex2d(16, 0);
            GL11.glTexCoord2d(0, 0);
            GL11.glVertex2d(0, 0);
            GL11.glEnd();
        } finally {
            GL11.glPopAttrib();
        }
    }

    private ResourceLocation texture(String path) {
        if (textures.containsKey(path)) return textures.get(path);
        ResourceLocation id = null;
        File file =
                GrugResourceIndex.assetsPath(GrugCore.getAdapter().getGrugModsDirectory(), path);
        try {
            BufferedImage image = file.isFile() ? ImageIO.read(file) : null;
            if (image != null) {
                id =
                        Minecraft.getMinecraft()
                                .getTextureManager()
                                .getDynamicTextureLocation("grug_icon", new DynamicTexture(image));
            }
        } catch (IOException e) {
            GrugCore.getAdapter().logError("Failed to load icon texture " + path + ": " + e);
        }
        textures.put(path, id);
        return id;
    }

    /** Appends what the stack's {@code tooltip()} added to the game's own tooltip. */
    @SubscribeEvent
    @SuppressWarnings("unchecked")
    public void onTooltip(ItemTooltipEvent event) {
        GrugStackViews1710.Answer answer = GrugStackViews1710.answer(event.itemStack);
        if (answer == null) return;
        List<String> lines = event.toolTip;
        if (!lines.isEmpty()) {
            lines.set(0, lines.get(0) + answer.tooltip.nameSuffix);
        }
        lines.addAll(answer.tooltip.lines);
    }
}
