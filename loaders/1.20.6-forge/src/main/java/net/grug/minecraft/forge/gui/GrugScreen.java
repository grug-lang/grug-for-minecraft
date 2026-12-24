package net.grug.minecraft.forge.gui;

import net.grug.minecraft.forge.GrugModLoader;
import net.grug.minecraft.forge.block.entity.GrugBlockEntity;
import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class GrugScreen extends AbstractContainerScreen<GrugMenu> {
    private final GrugGuiBuilder layout;
    private final ResourceLocation backgroundTexture;

    public GrugScreen(
            GrugMenu menu, Inventory playerInventory, Component title, GrugGuiBuilder layout) {
        super(menu, playerInventory, title);
        this.layout = layout;
        this.imageWidth = layout.width;
        this.imageHeight = layout.height;

        String path = layout.texturePath;
        if (path != null) {
            // Convert disk paths like "buildcraft/assets/grug/textures/gui/crafting.png"
            // into valid ResourceLocations like "grug:textures/gui/crafting.png"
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

        this.backgroundTexture = new ResourceLocation(path);
    }

    @Override
    protected void init() {
        super.init();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // A captured frame must not depend on where the cursor happens to be: the game highlights
        // the
        // slot under the mouse and tooltips follow it. During a test run, render as if the mouse is
        // outside the GUI, so a screenshot is deterministic regardless of the real cursor's
        // position
        // or how quickly moving it away takes effect.
        if (GrugModLoader.isTestRunActive()) {
            mouseX = -1_000_000;
            mouseY = -1_000_000;
        }
        this.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        guiGraphics.blit(this.backgroundTexture, x, y, 0, 0, this.imageWidth, this.imageHeight);
        for (GrugGuiBuilder.RectDef rect : layout.rects) {
            guiGraphics.fill(
                    x + rect.x(),
                    y + rect.y(),
                    x + rect.x() + rect.width(),
                    y + rect.y() + rect.height(),
                    rect.color());
        }
        for (GrugGuiBuilder.ProgressBarDef bar : layout.progressBars) {
            int rows =
                    Math.min(
                            (int) GrugSavedNumbers.get(menu.blockContainer(), bar.savedNumber()),
                            bar.height());
            if (rows <= 0) {
                continue;
            }
            guiGraphics.blit(
                    this.backgroundTexture,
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
                            (int) GrugSavedNumbers.get(menu.blockContainer(), gauge.savedNumber()),
                            gauge.height());
            String liquid = GrugSavedStrings.get(menu.blockContainer(), gauge.savedLiquid());
            // This version's still water is a grey sprite that the game tints with the biome's
            // water colour, while the older loaders' still texture is already blue, so the gauge
            // tints water the way the frame pass's tank does and leaves every other liquid alone.
            int color = 0xFFFFFF;
            if ("minecraft:water".equals(liquid)
                    && menu.blockContainer() instanceof GrugBlockEntity blockEntity
                    && blockEntity.getLevel() != null) {
                color =
                        BiomeColors.getAverageWaterColor(
                                blockEntity.getLevel(), blockEntity.getBlockPos());
            }
            drawLiquidGauge(
                    guiGraphics, x + gauge.x(), y + gauge.y(), gauge.height(), rows, liquid, color);
        }
        for (GrugGuiBuilder.ImageDef image : layout.images) {
            guiGraphics.blit(
                    this.backgroundTexture,
                    x + image.x(),
                    y + image.y(),
                    image.u(),
                    image.v(),
                    image.width(),
                    image.height());
        }
    }

    /**
     * Draws the rows of a gauge's liquid from the bottom up, in the reference's 16-pixel bands.
     *
     * <p>GuiCombustionEngine's displayGauge tiles the liquid's still tile up the gauge from the
     * bottom, in bands of up to 16 rows, and the topmost band shows the tile's own top rows rather
     * than a squashed tile, so each band crops the sprite instead of stretching it. A liquid this
     * version has no still tile for draws nothing, as the frame pass's own liquid drawing does. The
     * colour tints the sprite, which is how this version's grey water tile becomes the blue the
     * older loaders and the reference draw.
     */
    private static void drawLiquidGauge(
            GuiGraphics guiGraphics, int x, int y, int height, int rows, String liquid, int color) {
        if (rows <= 0) {
            return;
        }
        TextureAtlasSprite sprite = liquidSprite(liquid);
        if (sprite == null) {
            return;
        }
        // The sprite's normalized bounds say where it sits in the stitched atlas, whose own size is
        // the sprite's pixel size divided by that normalized width, so the blit's pixel offsets are
        // recovered from the sprite rather than assuming a fixed atlas size.
        int spriteWidth = sprite.contents().width();
        int spriteHeight = sprite.contents().height();
        int atlasWidth = Math.round(spriteWidth / (sprite.getU1() - sprite.getU0()));
        int atlasHeight = Math.round(spriteHeight / (sprite.getV1() - sprite.getV0()));
        guiGraphics.setColor(
                ((color >> 16) & 0xFF) / 255.0F,
                ((color >> 8) & 0xFF) / 255.0F,
                (color & 0xFF) / 255.0F,
                1.0F);
        int left = Math.min(rows, height);
        int drawn = 0;
        while (left > 0) {
            int band = Math.min(16, left);
            guiGraphics.blit(
                    TextureAtlas.LOCATION_BLOCKS,
                    x,
                    y + height - drawn - band,
                    0,
                    sprite.getU0() * atlasWidth,
                    sprite.getV0() * atlasHeight,
                    spriteWidth,
                    band,
                    atlasWidth,
                    atlasHeight);
            drawn += band;
            left -= band;
        }
        guiGraphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** The block atlas sprite of a still liquid, or null for a liquid this version has none for. */
    private static TextureAtlasSprite liquidSprite(String liquid) {
        String path;
        if ("minecraft:water".equals(liquid)) {
            path = "block/water_still";
        } else if ("minecraft:lava".equals(liquid)) {
            path = "block/lava_still";
        } else {
            return null;
        }
        return Minecraft.getInstance()
                .getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(ResourceLocation.withDefaultNamespace(path));
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (layout != null && layout.texts != null) {
            for (GrugGuiBuilder.TextDef textDef : layout.texts) {
                guiGraphics.drawString(
                        this.font,
                        textDef.text(),
                        textDef.x(),
                        textDef.y(),
                        textDef.color(),
                        false);
            }
            for (GrugGuiBuilder.LabelDef label : layout.labels) {
                String shown = label.shown(this.font::width);
                guiGraphics.pose().pushPose();
                guiGraphics.pose().translate(label.left(this.font.width(shown)), label.y(), 0);
                guiGraphics.pose().scale(label.scale(), label.scale(), 1);
                guiGraphics.drawString(this.font, shown, 0, 0, label.color(), false);
                guiGraphics.pose().popPose();
            }
        }
    }
}
