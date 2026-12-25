package net.grug.minecraft.ornithe.client;

import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.ornithe.gui.GrugMenu;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.entity.mob.player.LocalClientPlayerEntity;
import net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.world.World;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;

import org.lwjgl.opengl.GL11;

/** Client-only. Never reference this class from code that runs on a dedicated server. */
public class GrugScreen extends InventoryMenuScreen {
    private final GrugGuiBuilder layout;
    private final String texturePath;

    public GrugScreen(GrugMenu menu, GrugGuiBuilder layout) {
        super(menu);
        this.layout = layout;
        this.backgroundWidth = layout.width;
        this.backgroundHeight = layout.height;
        this.texturePath = toResourcePath(layout.texturePath);
    }

    /**
     * Grug gives paths like "buildcraft/assets/grug/textures/gui/crafting.png". GrugResourcePack
     * resolves paths relative to a mod dir, so drop the mod name.
     */
    private static String toResourcePath(String path) {
        int assetsIdx = path.indexOf("/assets/");
        return assetsIdx == -1 ? path : path.substring(assetsIdx + 1);
    }

    /**
     * Opens the screen for a singleplayer client. Beta 1.7.3 singleplayer has no server, so
     * `Block.use` runs on the client and no packets are needed.
     */
    public static void open(
            PlayerEntity player, Inventory inventory, GrugGuiBuilder layout, int x, int y, int z) {
        if (!(player instanceof ClientPlayerEntity) || player instanceof LocalClientPlayerEntity) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "GUI.open: Opening a GUI in multiplayer is not supported yet.");
            return;
        }

        Minecraft minecraft = MinecraftInstance.get();
        minecraft.openScreen(
                new GrugScreen(
                        new GrugMenu(player, inventory, layout, player.world, x, y, z), layout));
    }

    /**
     * Shows the GUI a server opened for this client (#1098): the same {@link GrugMenu} the server
     * built, from the same layout, on this client's copy of the block entity's inventory. The
     * server has already installed it as the player's open menu, and {@link
     * InventoryMenuScreen#init} installs this client's copy as the player's, so a click carries the
     * network id the server's menu has and lands in the server's slots rather than in the player's
     * own inventory.
     */
    public static void openFromServer(int x, int y, int z, int windowId, GrugGuiBuilder layout) {
        Minecraft minecraft = MinecraftInstance.get();
        ClientPlayerEntity player = minecraft.player;
        if (player == null) {
            // The block entity's chunk, and this screen with it, can only arrive in a world the
            // player is in, so a packet without one is a screen nothing could show.
            return;
        }

        // The menu carries its position, so a bar reads the block entity the client holds now
        // rather than the placeholder this screen opened on (#3037).
        GrugMenu menu =
                new GrugMenu(
                        player,
                        blockInventory(player.world, x, y, z, layout),
                        layout,
                        player.world,
                        x,
                        y,
                        z);
        menu.networkId = windowId;
        minecraft.openScreen(new GrugScreen(menu, layout));
    }

    /**
     * The inventory the client's menu reads: this client's copy of the block entity, or a
     * placeholder of the size the layout's grid needs when that copy has not arrived yet, which a
     * block placed and used in one server tick does (#425). The contents come from the server's
     * window packets either way.
     */
    private static Inventory blockInventory(
            World world, int x, int y, int z, GrugGuiBuilder layout) {
        if (world != null) {
            BlockEntity blockEntity = world.getBlockEntity(x, y, z);
            if (blockEntity instanceof Inventory) {
                return (Inventory) blockEntity;
            }
        }
        int size = 0;
        for (GrugGuiBuilder.CraftingGridDef grid : layout.craftingGrids) {
            size = Math.max(size, grid.startSlot() + 9);
        }
        for (GrugGuiBuilder.SlotDef slot : layout.slots) {
            size = Math.max(size, slot.slot() + 1);
        }
        return new SimpleInventory("Grug Inventory", size);
    }

    @Override
    protected void renderMenuBackground(float tickDelta) {
        int texture = minecraft.textureManager.load(texturePath);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        minecraft.textureManager.bind(texture);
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
        minecraft.textureManager.bind(texture);
        for (GrugGuiBuilder.ProgressBarDef bar : layout.progressBars) {
            int rows =
                    Math.min(
                            (int)
                                    GrugSavedNumbers.get(
                                            ((GrugMenu) this.menu).blockInventory(),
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
        GrugMenu grugMenu = (GrugMenu) this.menu;
        for (GrugGuiBuilder.LiquidGaugeDef gauge : layout.liquidGauges) {
            int rows =
                    Math.min(
                            (int)
                                    GrugSavedNumbers.get(
                                            grugMenu.blockInventory(), gauge.savedNumber()),
                            gauge.height());
            drawLiquidGauge(
                    x,
                    y,
                    gauge,
                    rows,
                    GrugSavedStrings.get(grugMenu.blockInventory(), gauge.savedLiquid()));
        }
        // A gauge binds the terrain atlas to draw its liquid, so the panel texture is bound again
        // before the images, which the reference draws over the gauges from the panel.
        minecraft.textureManager.bind(texture);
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
     * stretched. A liquid this version has no still block for draws nothing.
     */
    private void drawLiquidGauge(
            int x, int y, GrugGuiBuilder.LiquidGaugeDef gauge, int rows, String liquid) {
        if (rows <= 0) {
            return;
        }
        int sprite = stillSprite(liquid);
        if (sprite < 0) {
            return;
        }
        minecraft.textureManager.bind(minecraft.textureManager.load("/terrain.png"));
        int left = Math.min(rows, gauge.height());
        int drawn = 0;
        while (left > 0) {
            int band = Math.min(16, left);
            drawTexture(
                    x + gauge.x(),
                    y + gauge.y() + gauge.height() - drawn - band,
                    sprite % 16 * 16,
                    sprite / 16 * 16,
                    16,
                    band);
            drawn += band;
            left -= band;
        }
    }

    private static int stillSprite(String liquid) {
        if ("minecraft:water".equals(liquid)) return Block.WATER.sprite;
        if ("minecraft:lava".equals(liquid)) return Block.LAVA.sprite;
        return -1;
    }

    @Override
    protected void renderLabels() {
        for (GrugGuiBuilder.TextDef text : layout.texts) {
            textRenderer.draw(text.text(), text.x(), text.y(), text.color());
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
