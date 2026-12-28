package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

/**
 * Client-only: renders a grug GUI definition over a {@link GrugContainer}.
 *
 * <p>A grug GUI texture lives next to the mod rather than in a resource pack, so the background is
 * read from disk and uploaded directly.
 */
public class GrugScreen1122 extends GuiContainer {
    private final GrugGuiBuilder layout;
    private boolean textureLoaded = false;
    private ResourceLocation textureId = null;

    public GrugScreen1122(GrugContainer1122 container, GrugGuiBuilder layout) {
        super(container);
        this.layout = layout;
        this.xSize = 176;
        this.ySize = 166;
    }

    /** Opens the screen for the local singleplayer client. */
    public static void open(
            EntityPlayer player, IInventory inventory, GrugGuiBuilder layout, int x, int y, int z) {
        if (!(player instanceof EntityPlayerSP)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "GUI.open: Opening a GUI for a player other than the local one is not"
                            + " supported yet.");
            return;
        }

        GrugContainer1122 container =
                new GrugContainer1122(player, inventory, layout, player.world, x, y, z);
        player.openContainer = container;
        Minecraft.getMinecraft().displayGuiScreen(new GrugScreen1122(container, layout));
    }

    /**
     * Installs the client's half of {@link GrugScreenPacket}, which is how a server opens a GUI for
     * this player (#1098). Called by {@code mod_Grug.load} on a client.
     */
    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        if (!textureLoaded) {
            textureLoaded = true;
            textureId = loadTexture();
        }
        if (textureId == null) {
            return;
        }

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager().bindTexture(this.textureId);
        this.drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, this.xSize, this.ySize);
        for (GrugGuiBuilder.ProgressBarDef bar : layout.progressBars) {
            int rows =
                    Math.min(
                            (int)
                                    GrugSavedNumbers.get(
                                            ((GrugContainer1122) this.inventorySlots)
                                                    .blockInventory(),
                                            bar.savedNumber()),
                            bar.height());
            if (rows <= 0) {
                continue;
            }
            this.drawTexturedModalRect(
                    this.guiLeft + bar.x(),
                    this.guiTop + bar.y() + bar.height() - rows,
                    bar.u(),
                    bar.v() + bar.height() - rows,
                    bar.width(),
                    rows);
        }
        IInventory blockInventory = ((GrugContainer1122) this.inventorySlots).blockInventory();
        for (GrugGuiBuilder.LiquidGaugeDef gauge : layout.liquidGauges) {
            int rows =
                    Math.min(
                            (int) GrugSavedNumbers.get(blockInventory, gauge.savedNumber()),
                            gauge.height());
            drawLiquidGauge(gauge, rows, GrugSavedStrings.get(blockInventory, gauge.savedLiquid()));
        }
        // The gauges bind the terrain atlas to draw their liquid, so the panel texture is bound
        // again before the images, which the reference draws over the gauges from the panel.
        this.mc.getTextureManager().bindTexture(this.textureId);
        for (GrugGuiBuilder.ImageDef image : layout.images) {
            this.drawTexturedModalRect(
                    this.guiLeft + image.x(),
                    this.guiTop + image.y(),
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
     * stretched. A liquid this version has no still block for draws nothing.
     */
    private void drawLiquidGauge(GrugGuiBuilder.LiquidGaugeDef gauge, int rows, String liquid) {
        if (rows <= 0) {
            return;
        }
        TextureAtlasSprite icon = stillIcon(liquid);
        if (icon == null) {
            return;
        }
        this.mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        int left = Math.min(rows, gauge.height());
        int drawn = 0;
        while (left > 0) {
            int band = Math.min(16, left);
            this.drawTexturedModalRect(
                    this.guiLeft + gauge.x(),
                    this.guiTop + gauge.y() + gauge.height() - drawn - band,
                    icon,
                    16,
                    band);
            drawn += band;
            left -= band;
        }
    }

    private static TextureAtlasSprite stillIcon(String liquid) {
        String name = null;
        if ("minecraft:water".equals(liquid)) name = "minecraft:blocks/water_still";
        if ("minecraft:lava".equals(liquid)) name = "minecraft:blocks/lava_still";
        return name == null
                ? null
                : Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(name);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        // The game leaves GL_LIGHTING enabled from the item render that precedes this, so a
        // declared
        // (64, 64, 64) reaches the framebuffer as (86, 86, 86). The reference's GuiAutoCrafting and
        // vanilla's own container labels draw through that light without a shadow, so the port
        // does the same rather than restoring the declared colour.
        for (GrugGuiBuilder.TextDef text : layout.texts) {
            this.fontRenderer.drawString(text.text(), text.x(), text.y(), text.color());
        }
    }

    private ResourceLocation loadTexture() {
        String path = layout.texturePath;
        if (path == null || path.isEmpty()) {
            return null;
        }

        try {
            // The resource names its mod first, and the file it resolves to has to stay inside
            // that mod's assets tree, so a link that points out of it is refused as well as a
            // path that climbs out.
            File file =
                    GrugResourceIndex.assetsPath(
                            GrugCore.getAdapter().getGrugModsDirectory(), path);
            if (file == null || !file.isFile()) {
                GrugCore.getAdapter().logError("GUI texture not found: " + path);
                return null;
            }
            BufferedImage image = ImageIO.read(file);
            if (image == null) {
                GrugCore.getAdapter().logError("GUI texture is not a readable image: " + file);
                return null;
            }
            return this.mc
                    .getTextureManager()
                    .getDynamicTextureLocation("grug_gui", new DynamicTexture(image));
        } catch (Exception e) {
            GrugCore.getAdapter().logError("Failed to load GUI texture " + path + ": " + e);
            return null;
        }
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        if (textureId != null) {
            this.mc.getTextureManager().deleteTexture(textureId);
        }
        textureId = null;
        textureLoaded = false;
    }
}
