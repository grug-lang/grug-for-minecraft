package net.grug.minecraft.forge125.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.forge125.GrugScreenPacket;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.minecraft.src.Block;
import net.minecraft.src.EntityPlayer;
import net.minecraft.src.EntityPlayerSP;
import net.minecraft.src.GuiContainer;
import net.minecraft.src.IInventory;
import net.minecraft.src.InventoryBasic;
import net.minecraft.src.ModLoader;
import net.minecraft.src.TileEntity;
import net.minecraft.src.World;

import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

/**
 * Client-only: renders a grug GUI definition over a {@link GrugContainer}.
 *
 * <p>1.2.5 has no resource-pack layer the loader can hook, and its {@code RenderEngine} only reads
 * textures from the selected texture pack. A grug GUI texture lives next to the mod instead, so the
 * background is read from disk and uploaded directly.
 */
public class GrugScreen extends GuiContainer {
    private final GrugGuiBuilder layout;
    private boolean textureLoaded = false;
    private int textureId = -1;

    public GrugScreen(GrugContainer container, GrugGuiBuilder layout) {
        super(container);
        this.layout = layout;
        this.xSize = layout.width;
        this.ySize = layout.height;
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

        ModLoader.getMinecraftInstance()
                .displayGuiScreen(
                        new GrugScreen(
                                new GrugContainer(
                                        player, inventory, layout, player.worldObj, x, y, z),
                                layout));
    }

    /**
     * Installs the client's half of {@link GrugScreenPacket}, which is how a server opens a GUI for
     * this player (#1098). Called by {@code mod_Grug.load} on a client.
     */
    public static void installServerScreens() {
        GrugScreenPacket.clientHandler =
                new GrugScreenPacket.Handler() {
                    @Override
                    public void openScreen(
                            int x, int y, int z, int windowId, GrugGuiBuilder layout) {
                        openFromServer(x, y, z, windowId, layout);
                    }
                };
    }

    /**
     * Shows the GUI a server opened: the same {@link GrugContainer} the server built, from the same
     * layout, on this client's copy of the block entity's inventory. Installing the container as
     * the player's open one is what makes a click send the window id the server's container has, so
     * the click lands in the server's slots rather than in the player's own inventory.
     */
    private static void openFromServer(int x, int y, int z, int windowId, GrugGuiBuilder layout) {
        EntityPlayerSP player = ModLoader.getMinecraftInstance().thePlayer;
        if (player == null) {
            // The block entity's chunk, and this screen with it, can only arrive in a world the
            // player is in, so a packet without one is a screen nothing could show.
            return;
        }

        GrugContainer container =
                new GrugContainer(
                        player,
                        blockInventory(player.worldObj, x, y, z, layout),
                        layout,
                        player.worldObj,
                        x,
                        y,
                        z);
        container.windowId = windowId;
        player.craftingInventory = container;
        ModLoader.getMinecraftInstance().displayGuiScreen(new GrugScreen(container, layout));
    }

    /**
     * The inventory the client's container reads: this client's copy of the block entity, or a
     * placeholder of the size the layout's grid needs when that copy has not arrived yet, which a
     * block placed and used in one server tick does (#425). The contents come from the server's
     * window packets either way.
     */
    private static IInventory blockInventory(
            World world, int x, int y, int z, GrugGuiBuilder layout) {
        if (world != null) {
            TileEntity blockEntity = world.getBlockTileEntity(x, y, z);
            if (blockEntity instanceof IInventory) {
                return (IInventory) blockEntity;
            }
        }
        int size = 0;
        for (GrugGuiBuilder.CraftingGridDef grid : layout.craftingGrids) {
            size = Math.max(size, grid.startSlot() + 9);
        }
        for (GrugGuiBuilder.SlotDef slot : layout.slots) {
            size = Math.max(size, slot.slot() + 1);
        }
        return new InventoryBasic("Grug Inventory", size);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        if (!textureLoaded) {
            textureLoaded = true;
            textureId = loadTexture();
        }
        if (textureId < 0) {
            return;
        }

        GlBridge.color4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.renderEngine.bindTexture(this.textureId);
        this.drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, this.xSize, this.ySize);
        for (GrugGuiBuilder.RectDef rect : layout.rects) {
            drawRect(
                    this.guiLeft + rect.x(),
                    this.guiTop + rect.y(),
                    this.guiLeft + rect.x() + rect.width(),
                    this.guiTop + rect.y() + rect.height(),
                    rect.color());
        }
        // A rectangle leaves its color set, so the panel texture draws tinted without this.
        GlBridge.color4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.renderEngine.bindTexture(this.textureId);
        for (GrugGuiBuilder.ProgressBarDef bar : layout.progressBars) {
            int rows =
                    Math.min(
                            (int)
                                    GrugSavedNumbers.get(
                                            ((GrugContainer) this.inventorySlots).blockInventory(),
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
        IInventory blockInventory = ((GrugContainer) this.inventorySlots).blockInventory();
        for (GrugGuiBuilder.LiquidGaugeDef gauge : layout.liquidGauges) {
            int rows =
                    Math.min(
                            (int) GrugSavedNumbers.get(blockInventory, gauge.savedNumber()),
                            gauge.height());
            drawLiquidGauge(gauge, rows, GrugSavedStrings.get(blockInventory, gauge.savedLiquid()));
        }
        // The gauges bind the terrain atlas to draw their liquid, so the panel texture is bound
        // again before the images, which the reference draws over the gauges from the panel.
        this.mc.renderEngine.bindTexture(this.textureId);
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
        int icon = stillIcon(liquid);
        if (icon < 0) {
            return;
        }
        this.mc.renderEngine.bindTexture(this.mc.renderEngine.getTexture("/terrain.png"));
        int left = Math.min(rows, gauge.height());
        int drawn = 0;
        while (left > 0) {
            int band = Math.min(16, left);
            this.drawTexturedModalRect(
                    this.guiLeft + gauge.x(),
                    this.guiTop + gauge.y() + gauge.height() - drawn - band,
                    icon % 16 * 16,
                    icon / 16 * 16,
                    16,
                    band);
            drawn += band;
            left -= band;
        }
    }

    private static int stillIcon(String liquid) {
        if ("minecraft:water".equals(liquid)) return Block.waterStill.blockIndexInTexture;
        if ("minecraft:lava".equals(liquid)) return Block.lavaStill.blockIndexInTexture;
        return -1;
    }

    @Override
    protected void drawGuiContainerForegroundLayer() {
        // 1.2.5 leaves GL_LIGHTING enabled from the item render that precedes this, so a declared
        // (64, 64, 64) reaches the framebuffer as (86, 86, 86). The reference's GuiAutoCrafting and
        // vanilla's own container labels draw through that light without a shadow, so the port
        // does the same rather than restoring the declared colour.
        for (GrugGuiBuilder.TextDef text : layout.texts) {
            this.fontRenderer.drawString(text.text(), text.x(), text.y(), text.color());
        }
        for (GrugGuiBuilder.LabelDef label : layout.labels) {
            String shown = label.shown(this.fontRenderer::getStringWidth);
            float left = label.left(this.fontRenderer.getStringWidth(shown));
            GlBridge.call("glPushMatrix");
            GlBridge.call("glTranslatef", left, label.y(), 0);
            GlBridge.call("glScalef", label.scale(), label.scale(), 1);
            this.fontRenderer.drawString(shown, 0, 0, label.color());
            GlBridge.call("glPopMatrix");
        }
    }

    private int loadTexture() {
        String path = layout.texturePath;
        if (path == null || path.isEmpty()) {
            return -1;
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
                return -1;
            }
            BufferedImage image = ImageIO.read(file);
            if (image == null) {
                GrugCore.getAdapter().logError("GUI texture is not a readable image: " + file);
                return -1;
            }
            return this.mc.renderEngine.allocateAndSetupTexture(image);
        } catch (Exception e) {
            GrugCore.getAdapter().logError("Failed to load GUI texture " + path + ": " + e);
            return -1;
        }
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        // 1.2.5's RenderEngine keeps a texture cache and has no release call, so just drop the id.
        textureId = -1;
    }
}
