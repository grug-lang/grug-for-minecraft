package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.model.pipeline.LightUtil;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

/** Draws the quads of a {@link GrugFlatItemModel1122} with the game's item lighting off. */
@GrugGenerated("draws an item, so it is coupled to the renderer rather than to grug")
final class GrugFlatItemRenderer1122 extends TileEntityItemStackRenderer {

    private final IBakedModel model;

    GrugFlatItemRenderer1122(IBakedModel model) {
        this.model = model;
    }

    @Override
    public void renderByItem(ItemStack stack, float partialTicks) {
        List<BakedQuad> quads = new ArrayList<BakedQuad>(model.getQuads(null, null, 0L));
        for (EnumFacing side : EnumFacing.values()) {
            quads.addAll(model.getQuads(null, side, 0L));
        }
        boolean lit = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GlStateManager.disableLighting();
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
        for (BakedQuad quad : quads) {
            LightUtil.renderQuadColor(buffer, quad, -1);
        }
        tessellator.draw();
        if (lit) GlStateManager.enableLighting();
    }
}
