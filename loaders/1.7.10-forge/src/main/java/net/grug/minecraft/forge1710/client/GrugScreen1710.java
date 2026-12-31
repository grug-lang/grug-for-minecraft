package net.grug.minecraft.forge1710.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugItemView;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.gui.GrugGuiWidgets;
import net.grug.minecraft.gui.GrugShiftKey;
import net.grug.minecraft.gui.GrugTextField;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/**
 * Client-only: renders a grug GUI definition over a {@link GrugContainer}.
 *
 * <p>A grug GUI texture lives next to the mod rather than in a resource pack, so the background is
 * read from disk and uploaded directly.
 */
public class GrugScreen1710 extends GuiContainer {
    private final GrugGuiBuilder layout;
    private boolean textureLoaded = false;
    private ResourceLocation textureId = null;
    private final Map<String, ResourceLocation> sheetIds = new HashMap<String, ResourceLocation>();

    private static final ResourceLocation WIDGETS =
            new ResourceLocation("textures/gui/widgets.png");

    public GrugScreen1710(GrugContainer1710 container, GrugGuiBuilder layout) {
        super(container);
        this.layout = layout;
        this.xSize = layout.width;
        this.ySize = layout.height;
        for (GrugItemView view : layout.widgets.views) {
            view.visibleRows = layout.widgets.fitRows;
        }
        container.refreshViews();
    }

    /** Opens the screen for the local singleplayer client. */
    public static void open(
            EntityPlayer player,
            IInventory inventory,
            GrugGuiBuilder layout,
            int x,
            int y,
            int z,
            int windowId) {
        if (!(player instanceof EntityPlayerSP)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "GUI.open: Opening a GUI for a player other than the local one is not"
                            + " supported yet.");
            return;
        }

        show(player, inventory, layout, x, y, z, windowId, false);
    }

    /** Opens an item's own screen, which has no block entity behind it. */
    public static void openItem(
            EntityPlayer player, GrugGuiBuilder layout, int windowId, boolean sent) {
        show(player, new InventoryBasic("Item", false, 0), layout, 0, 0, 0, windowId, sent);
    }

    private static void show(
            EntityPlayer player,
            IInventory inventory,
            GrugGuiBuilder layout,
            int x,
            int y,
            int z,
            int windowId,
            boolean itemScreenSent) {
        fit(layout);
        GuiScreen old = Minecraft.getMinecraft().currentScreen;
        if (old instanceof GrugScreen1710) {
            // A redraw keeps how far each view was scrolled, and the keyboard.
            keepFocus((GrugScreen1710) old, layout);
            keepScroll((GrugScreen1710) old, layout);
        }
        // The screen being replaced would otherwise drop the carried stack.
        ItemStack carried = player.inventory.getItemStack();
        player.inventory.setItemStack(null);
        GrugContainer1710 container =
                new GrugContainer1710(player, inventory, layout, player.worldObj, x, y, z);
        container.itemScreenSent = itemScreenSent;
        container.windowId = windowId;
        Minecraft.getMinecraft().displayGuiScreen(new GrugScreen1710(container, layout));
        player.openContainer = container;
        player.inventory.setItemStack(carried);
    }

    private static void keepScroll(GrugScreen1710 old, GrugGuiBuilder layout) {
        for (GrugItemView view : layout.widgets.views) {
            for (GrugItemView before : old.layout.widgets.views) {
                if (before.list.equals(view.list)) {
                    view.scroll = before.scroll;
                }
            }
        }
    }

    private static void keepFocus(GrugScreen1710 old, GrugGuiBuilder layout) {
        if (layout.widgets.textField != null) {
            layout.widgets.textField.keepFocus(old.layout.widgets.textField);
        }
    }

    /** Fits a terminal's panel to the window the screen opens on. */
    private static void fit(GrugGuiBuilder layout) {
        GrugGuiWidgets widgets = layout.widgets;
        if (!widgets.fit) {
            return;
        }
        Minecraft client = Minecraft.getMinecraft();
        widgets.fitRows =
                GrugGuiWidgets.rows(
                        new ScaledResolution(client, client.displayWidth, client.displayHeight)
                                .getScaledHeight(),
                        widgets.fitBase,
                        widgets.fitReserved,
                        widgets.fitMaxRows);
        layout.height = widgets.fitBase + widgets.fitRows * 18 + widgets.fitReserved;
        layout.resolveBottomEdge();
    }

    /** The rows a fitted panel got, 0 for a screen that is not fitted. */
    public int terminalRows() {
        return layout.widgets.fitRows;
    }

    /** The screen's views, read again where this client holds their data. */
    public List<GrugItemView> itemViews() {
        ((GrugContainer1710) this.inventorySlots).refreshViews();
        return layout.widgets.views;
    }

    /**
     * Installs the client's half of {@link GrugScreenPacket}, which is how a server opens a GUI for
     * this player (#1098). Called by {@code mod_Grug.load} on a client.
     */
    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        if (!textureLoaded) {
            textureLoaded = true;
            textureId = loadTexture(layout.texturePath);
        }
        if (textureId == null) {
            drawWidgets();
            return;
        }

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager().bindTexture(this.textureId);
        this.drawTexturedModalRect(this.guiLeft, this.guiTop, 0, 0, this.xSize, this.ySize);
        for (GrugGuiBuilder.RectDef rect : layout.rects) {
            drawRect(
                    this.guiLeft + rect.x(),
                    this.guiTop + rect.y(),
                    this.guiLeft + rect.x() + rect.width(),
                    this.guiTop + rect.y() + rect.height(),
                    rect.color());
        }
        // A fill leaves its color set, so the panel texture draws tinted without this.
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.mc.getTextureManager().bindTexture(this.textureId);
        for (GrugGuiBuilder.ProgressBarDef bar : layout.progressBars) {
            int rows =
                    Math.min(
                            (int)
                                    GrugSavedNumbers.get(
                                            ((GrugContainer1710) this.inventorySlots)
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
        IInventory blockInventory = ((GrugContainer1710) this.inventorySlots).blockInventory();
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
        drawWidgets();
    }

    private void drawWidgets() {
        drawIcons(this.guiLeft, this.guiTop);
        drawViews(this.guiLeft, this.guiTop);
        drawLayoutScrollbar(this.guiLeft, this.guiTop);
        drawButtons(this.guiLeft, this.guiTop);
        drawSheets(this.guiLeft, this.guiTop);
        drawField(this.guiLeft, this.guiTop);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private int fromBottom(int y) {
        return y < 0 ? y + layout.height : y;
    }

    private void drawSheets(int left, int top) {
        for (GrugGuiWidgets.Sheet sheet : layout.widgets.sheets) {
            if (!sheetIds.containsKey(sheet.path)) {
                sheetIds.put(sheet.path, loadTexture(sheet.path));
            }
            ResourceLocation id = sheetIds.get(sheet.path);
            if (id == null) continue;
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            this.mc.getTextureManager().bindTexture(id);
            drawTexturedModalRect(
                    left + sheet.x,
                    top + fromBottom(sheet.y),
                    sheet.u,
                    sheet.v,
                    sheet.width,
                    sheet.height);
        }
    }

    private void drawField(int left, int top) {
        GrugTextField field = layout.widgets.textField;
        if (field == null) return;
        String shown = field.focused ? field.text + "_" : field.text;
        fontRendererObj.drawStringWithShadow(
                shown, left + field.x, top + fromBottom(field.y), 0xFFFFFF);
    }

    /** Draws each view's visible records as a slot draws its stack, and the views' scrollbars. */
    private void drawViews(int left, int top) {
        for (GrugItemView view : layout.widgets.views) {
            int viewTop = top + fromBottom(view.y);
            for (int cell = 0; cell < view.visibleRows * view.columns; cell++) {
                GrugItemView.Row row = view.rowAt(cell);
                Object item = row == null ? null : itemNamed(row.itemName);
                if (item == null) continue;
                int x = left + view.x + cell % view.columns * 18;
                int y = viewTop + cell / view.columns * 18;
                int count = (int) Math.max(1, Math.min(row.count, Integer.MAX_VALUE));
                drawStack((Item) item, count, row.damage, x, y);
                if (row.count <= 0) {
                    GL11.glDisable(GL11.GL_DEPTH_TEST);
                    fontRendererObj.drawStringWithShadow("Craft", x, y + 9, 0xFFFFFF);
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                }
            }
            drawScrollbar(left + view.x + view.columns * 18, viewTop, view);
        }
    }

    private void drawStack(Item item, int count, int damage, int x, int y) {
        ItemStack stack = new ItemStack(item, count, damage);
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        itemRender.zLevel = 100.0F;
        itemRender.renderItemAndEffectIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        itemRender.renderItemOverlayIntoGUI(fontRendererObj, mc.getTextureManager(), stack, x, y);
        itemRender.zLevel = 0.0F;
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        RenderHelper.disableStandardItemLighting();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawScrollbar(int x, int y, GrugItemView view) {
        int height = view.visibleRows * 18 - 2;
        int max = view.maxScroll();
        int handle = max == 0 ? 0 : (height - 15) * view.scroll / max;
        drawRect(x, y, x + 12, y + height, 0xFF8B8B8B);
        drawRect(x, y + handle, x + 12, y + handle + 15, max == 0 ? 0xFF6E6E6E : 0xFFC6C6C6);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawLayoutScrollbar(int left, int top) {
        GrugGuiWidgets.Scrollbar bar = layout.widgets.scrollbar;
        if (bar == null) return;
        int x = left + bar.x;
        int y = top + fromBottom(bar.y);
        int handle = y + bar.handle();
        drawRect(x, y, x + 12, y + bar.height, 0xFF8B8B8B);
        drawRect(x, handle, x + 12, handle + 15, bar.last == 0 ? 0xFF6E6E6E : 0xFFC6C6C6);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Draws the slotless item icons; a client finds each by the name the server sent. */
    private void drawIcons(int left, int top) {
        for (GrugGuiWidgets.Icon icon : layout.widgets.icons) {
            Object item = icon.item != null ? icon.item : itemNamed(icon.itemName);
            if (item instanceof Block) item = Item.getItemFromBlock((Block) item);
            if (item != null) {
                drawStack((Item) item, 1, 0, left + icon.x, top + fromBottom(icon.y));
            }
        }
    }

    private static Object itemNamed(String name) {
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        int count = adapter.listedItemCount();
        for (int index = 0; index < count; index++) {
            Object item = adapter.listedItemByIndex(index);
            if (name.equals(adapter.itemName(item))) {
                return item instanceof Block ? Item.getItemFromBlock((Block) item) : item;
            }
        }
        return null;
    }

    /** The tooltip of the icon under the pointer, one line per {@code |}. */
    private void drawIconTooltip(int mouseX, int mouseY) {
        for (GrugGuiWidgets.Icon icon : layout.widgets.icons) {
            int x = this.guiLeft + icon.x;
            int y = this.guiTop + fromBottom(icon.y);
            if (icon.tooltip.length() == 0
                    || mouseX < x
                    || mouseX >= x + 16
                    || mouseY < y
                    || mouseY >= y + 16) {
                continue;
            }
            String[] lines = icon.tooltip.split("\\|");
            for (int line = 0; line < lines.length; line++) {
                int textY = mouseY - 12 + line * 10;
                drawRect(
                        mouseX + 9,
                        textY - 2,
                        mouseX + 15 + fontRendererObj.getStringWidth(lines[line]),
                        textY + 9,
                        0xC0000000);
                fontRendererObj.drawStringWithShadow(lines[line], mouseX + 12, textY, 0xFFFFFF);
            }
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        super.drawScreen(mouseX, mouseY, partialTicks);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        drawIconTooltip(mouseX, mouseY);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    /** Draws the buttons as the game's own, from its GUI sheet, with their labels. */
    private void drawButtons(int left, int top) {
        for (GrugGuiWidgets.Button button : layout.widgets.buttons) {
            if (button.area) {
                continue;
            }
            int x = left + button.x;
            int y = top + (button.y < 0 && !button.top ? button.y + layout.height : button.y);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            this.mc.getTextureManager().bindTexture(WIDGETS);
            int half = button.width / 2;
            drawTexturedModalRect(x, y, 0, 66, half, button.height);
            drawTexturedModalRect(
                    x + half,
                    y,
                    200 - (button.width - half),
                    66,
                    button.width - half,
                    button.height);
            drawCenteredString(
                    fontRendererObj, button.label, x + half, y + (button.height - 8) / 2, 0xE0E0E0);
        }
    }

    /** Scrolls what is under the pointer, answering whether something was there. */
    public boolean wheel(int mouseX, int mouseY, int notches) {
        int left = this.guiLeft;
        int top = this.guiTop;
        for (int i = 0; i < layout.widgets.views.size(); i++) {
            GrugItemView view = layout.widgets.views.get(i);
            if (view.cellAt(mouseX - left - view.x, mouseY - top - fromBottom(view.y)) < 0) {
                continue;
            }
            if (mc.getIntegratedServer() != null) {
                // The server's container holds this same layout.
                view.scrollBy(notches);
            } else {
                press(GrugItemView.wheelPress(i, notches, view.visibleRows));
            }
            return true;
        }
        boolean outside =
                mouseX < left
                        || mouseY < top
                        || mouseX >= left + this.xSize
                        || mouseY >= top + this.ySize;
        String scrolled = outside ? null : layout.widgets.wheelScrollbar(notches);
        if (scrolled != null) {
            press(scrolled);
            return true;
        }
        return false;
    }

    private static boolean shiftDown() {
        return Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
    }

    /** Sends one press to what owns the screen. */
    private void press(String press) {
        GrugScreenMessages1710.press(
                this.inventorySlots.windowId, press, shiftDown() || GrugShiftKey.heldByTest);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        GrugTextField field = layout.widgets.textField;
        if (field != null) {
            String said =
                    field.press(mouseX - this.guiLeft, mouseY - this.guiTop, button, this.ySize);
            if (said != null) {
                if (said.length() > 0) press(said);
                return;
            }
        }
        String press =
                layout.widgets.pressAt(
                        mouseX - this.guiLeft, mouseY - this.guiTop, button, this.ySize);
        if (press != null) {
            press(press);
            return;
        }
        super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void handleMouseClick(Slot slot, int slotId, int button, int mode) {
        if (shiftDown() || GrugShiftKey.heldByTest) {
            String press = ((GrugContainer1710) this.inventorySlots).shiftPress(slot);
            if (press != null) {
                press(press);
                return;
            }
        }
        super.handleMouseClick(slot, slotId, button, mode);
    }

    /**
     * A focused text field takes every key that types or erases, so the game's own handler, which
     * closes the screen on the inventory key, sees only the others.
     */
    @Override
    protected void keyTyped(char character, int key) {
        GrugTextField field = layout.widgets.textField;
        if (field == null || !field.focused || key == Keyboard.KEY_ESCAPE) {
            super.keyTyped(character, key);
            return;
        }
        String said = field.type(character, key == Keyboard.KEY_BACK);
        if (said != null) press(said);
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
        IIcon icon = stillIcon(liquid);
        if (icon == null) {
            return;
        }
        this.mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        int left = Math.min(rows, gauge.height());
        int drawn = 0;
        while (left > 0) {
            int band = Math.min(16, left);
            this.drawTexturedModelRectFromIcon(
                    this.guiLeft + gauge.x(),
                    this.guiTop + gauge.y() + gauge.height() - drawn - band,
                    icon,
                    16,
                    band);
            drawn += band;
            left -= band;
        }
    }

    private static IIcon stillIcon(String liquid) {
        if ("minecraft:water".equals(liquid)) return Blocks.water.getIcon(1, 0);
        if ("minecraft:lava".equals(liquid)) return Blocks.lava.getIcon(1, 0);
        return null;
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        // The game leaves GL_LIGHTING enabled from the item render that precedes this, so a
        // declared
        // (64, 64, 64) reaches the framebuffer as (86, 86, 86). The reference's GuiAutoCrafting and
        // vanilla's own container labels draw through that light without a shadow, so the port
        // does the same rather than restoring the declared colour.
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        for (GrugGuiBuilder.RectDef rect : layout.widgets.overlayRects) {
            int y = fromBottom(rect.y());
            drawRect(rect.x(), y, rect.x() + rect.width(), y + rect.height(), rect.color());
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        for (GrugGuiBuilder.TextDef text : layout.texts) {
            this.fontRendererObj.drawString(text.text(), text.x(), text.y(), text.color());
        }
        for (GrugGuiBuilder.LabelDef label : layout.labels) {
            String shown = label.shown(fontRendererObj::getStringWidth);
            GL11.glPushMatrix();
            GL11.glTranslatef(label.left(fontRendererObj.getStringWidth(shown)), label.y(), 0.0F);
            GL11.glScalef(label.scale(), label.scale(), 1.0F);
            fontRendererObj.drawString(shown, 0, 0, label.color());
            GL11.glPopMatrix();
        }
    }

    private ResourceLocation loadTexture(String path) {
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
        for (ResourceLocation id : sheetIds.values()) {
            if (id != null) this.mc.getTextureManager().deleteTexture(id);
        }
        sheetIds.clear();
    }
}
