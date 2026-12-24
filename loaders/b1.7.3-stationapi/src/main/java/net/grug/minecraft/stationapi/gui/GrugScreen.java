package net.grug.minecraft.stationapi.gui;

import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.minecraft.block.Block;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.render.Tessellator;
import net.modificationstation.stationapi.api.client.StationRenderAPI;
import net.modificationstation.stationapi.api.client.texture.Sprite;
import net.modificationstation.stationapi.api.client.texture.SpriteAtlasTexture;
import net.modificationstation.stationapi.api.client.texture.atlas.Atlases;

import org.lwjgl.opengl.GL11;

public class GrugScreen extends HandledScreen {
    private final GrugGuiBuilder layout;

    public GrugScreen(GrugScreenHandler handler, GrugGuiBuilder layout) {
        super(handler);
        this.layout = layout;
        this.backgroundWidth = layout.width;
        this.backgroundHeight = layout.height;
    }

    @Override
    protected void drawBackground(float tickDelta) {
        String path = layout.texturePath;
        if (path != null) {
            // Convert disk paths like "buildcraft/assets/grug/textures/gui/crafting.png"
            // into valid Identifiers like "grug:textures/gui/crafting.png"
            int assetsIdx = path.indexOf("/assets/");
            if (assetsIdx != -1) {
                String afterAssets = path.substring(assetsIdx + 8);
                int slashIdx = afterAssets.indexOf('/');
                if (slashIdx != -1) {
                    path =
                            afterAssets.substring(0, slashIdx)
                                    + ":"
                                    + afterAssets.substring(slashIdx + 1);
                }
            }
        }

        int bgTextureId = minecraft.textureManager.getTextureId(path);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        minecraft.textureManager.bindTexture(bgTextureId);
        int x = (width - backgroundWidth) / 2;
        int y = (height - backgroundHeight) / 2;
        drawTexture(x, y, 0, 0, backgroundWidth, backgroundHeight);
        for (GrugGuiBuilder.RectDef rect : layout.rects) {
            fill(
                    x + rect.x(),
                    y + rect.y(),
                    x + rect.x() + rect.width(),
                    y + rect.y() + rect.height(),
                    rect.color());
        }
        // A fill leaves its color set, so the panel texture draws tinted without this.
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        minecraft.textureManager.bindTexture(bgTextureId);
        for (GrugGuiBuilder.ProgressBarDef bar : layout.progressBars) {
            int rows =
                    Math.min(
                            (int)
                                    GrugSavedNumbers.get(
                                            ((GrugScreenHandler) this.handler).blockInventory(),
                                            bar.savedNumber()),
                            bar.height());
            if (rows <= 0) {
                continue;
            }
            drawTexture(
                    x + bar.x(),
                    y + bar.y() + bar.height() - rows,
                    bar.u(),
                    bar.v() + bar.height() - rows,
                    bar.width(),
                    rows);
        }
        for (GrugGuiBuilder.LiquidGaugeDef gauge : layout.liquidGauges) {
            int rows =
                    Math.min(
                            (int)
                                    GrugSavedNumbers.get(
                                            ((GrugScreenHandler) this.handler).blockInventory(),
                                            gauge.savedNumber()),
                            gauge.height());
            drawLiquidGauge(
                    x,
                    y,
                    gauge,
                    rows,
                    GrugSavedStrings.get(
                            ((GrugScreenHandler) this.handler).blockInventory(),
                            gauge.savedLiquid()));
        }
        // A gauge binds the terrain atlas to draw its liquid, so the panel texture is bound again
        // before the images, which the reference draws over the gauges from the panel.
        minecraft.textureManager.bindTexture(bgTextureId);
        for (GrugGuiBuilder.ImageDef image : layout.images) {
            drawTexture(
                    x + image.x(),
                    y + image.y(),
                    image.u(),
                    image.v(),
                    image.width(),
                    image.height());
        }
    }

    /**
     * Draws a gauge's liquid from the bottom up in the reference's 16-pixel bands.
     *
     * <p>GuiCombustionEngine's displayGauge reads the liquid's still tile out of the terrain atlas
     * and draws the tile's own top rows once per band, so the topmost band is cropped rather than
     * stretched. The tile's own bounds are read from the stitched atlas, whose layout is not the
     * fixed 16-column grid the old drawTexture call assumes. A liquid this version has no still
     * block for draws nothing.
     */
    private void drawLiquidGauge(
            int x, int y, GrugGuiBuilder.LiquidGaugeDef gauge, int rows, String liquid) {
        if (rows <= 0) {
            return;
        }
        int index = stillTexture(liquid);
        if (index < 0) {
            return;
        }
        SpriteAtlasTexture atlas =
                StationRenderAPI.getBakedModelManager().getAtlas(Atlases.GAME_ATLAS_TEXTURE);
        atlas.bindTexture();
        Sprite sprite = atlas.getSprite(Atlases.getTerrain().getTexture(index).getId());
        int left = Math.min(rows, gauge.height());
        int drawn = 0;
        while (left > 0) {
            int band = Math.min(16, left);
            drawSpriteBand(
                    x + gauge.x(), y + gauge.y() + gauge.height() - drawn - band, 16, band, sprite);
            drawn += band;
            left -= band;
        }
    }

    /** Draws the sprite's own top {@code height} rows at (x, y), cropped rather than scaled. */
    private static void drawSpriteBand(int x, int y, int width, int height, Sprite sprite) {
        float u0 = sprite.getMinU();
        float u1 = sprite.getMaxU();
        float v0 = sprite.getMinV();
        float v1 = v0 + (sprite.getMaxV() - v0) * (height / 16.0F);
        Tessellator tessellator = Tessellator.INSTANCE;
        tessellator.startQuads();
        tessellator.vertex(x, y + height, 0, u0, v1);
        tessellator.vertex(x + width, y + height, 0, u1, v1);
        tessellator.vertex(x + width, y, 0, u1, v0);
        tessellator.vertex(x, y, 0, u0, v0);
        tessellator.draw();
    }

    private static int stillTexture(String liquid) {
        if ("minecraft:water".equals(liquid)) return Block.WATER.textureId;
        if ("minecraft:lava".equals(liquid)) return Block.LAVA.textureId;
        return -1;
    }

    @Override
    protected void drawForeground() {
        for (GrugGuiBuilder.TextDef textDef : layout.texts) {
            textRenderer.draw(textDef.text(), textDef.x(), textDef.y(), textDef.color());
        }
        for (GrugGuiBuilder.LabelDef label : layout.labels) {
            String shown = label.shown(textRenderer::getWidth);
            GL11.glPushMatrix();
            GL11.glTranslatef(label.left(textRenderer.getWidth(shown)), label.y(), 0);
            GL11.glScalef(label.scale(), label.scale(), 1);
            textRenderer.draw(shown, 0, 0, label.color());
            GL11.glPopMatrix();
        }
    }
}
