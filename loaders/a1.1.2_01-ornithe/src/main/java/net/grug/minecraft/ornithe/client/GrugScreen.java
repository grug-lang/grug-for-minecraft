package net.grug.minecraft.ornithe.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugItemView;
import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.grug.minecraft.grug.GrugScreenItemDraw;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.gui.GrugGuiWidgets;
import net.grug.minecraft.gui.GrugShiftKey;
import net.grug.minecraft.gui.GrugTextField;
import net.grug.minecraft.ornithe.GrugAlphaMenu;
import net.grug.minecraft.ornithe.control.GrugControlAlphaClient;
import net.grug.minecraft.ornithe.gui.GrugScreenClickPacket;
import net.grug.minecraft.ornithe.gui.GrugScreenClosePacket;
import net.grug.minecraft.ornithe.gui.GrugScreenContentPacket;
import net.grug.minecraft.ornithe.gui.GrugScreenPressPacket;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.entity.mob.player.LocalClientPlayerEntity;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen;
import net.minecraft.client.gui.screen.inventory.menu.InventoryMenuSlot;
import net.minecraft.client.render.Window;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Connection;
import net.minecraft.world.World;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;
import net.ornithemc.osl.resource.loader.api.resource.manager.ResourceManager;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/** Client-only. Never reference this class from code that runs on a dedicated server. */
public class GrugScreen extends InventoryMenuScreen {
    private final GrugGuiBuilder layout;
    private final GrugAlphaMenu menu;
    private final String texturePath;
    private boolean textureLoaded;
    private int textureId = -1;
    private final Map<String, Integer> sheetIds = new HashMap<>();

    /** The game ticks since the ticker last pressed. */
    private int tickerAge;

    /**
     * The window id a server installed the menu under, or -1 for a screen the client opened itself.
     * A server-held screen sends its clicks to the server and never applies one to its own copy.
     */
    private final int windowId;

    /** Set when a new screen replaces this one for the same item. */
    private boolean redrawn;

    /** A GUI the client opens itself, in singleplayer, where it also owns the slots. */
    /** Whether the screen now showing is over this inventory, for a lid that rises for it. */
    public static boolean isOpenOver(Object inventory) {
        Object screen = MinecraftInstance.get().screen;
        return screen instanceof GrugScreen
                && ((GrugScreen) screen).menu.blockInventory == inventory;
    }

    public GrugScreen(
            PlayerInventory playerInventory,
            Inventory blockInventory,
            GrugGuiBuilder layout,
            World world,
            int x,
            int y,
            int z) {
        this(GrugAlphaMenu.build(playerInventory, blockInventory, layout, world, x, y, z), layout);
    }

    private GrugScreen(GrugAlphaMenu menu, GrugGuiBuilder layout) {
        super();
        this.menu = menu;
        this.layout = layout;
        this.backgroundWidth = layout.width;
        this.backgroundHeight = layout.height;
        this.windowId = menu.windowId;
        this.texturePath = toResourcePath(layout.texturePath);
        for (GrugItemView view : layout.widgets.views) {
            view.visibleRows = layout.widgets.fitRows;
        }
        if (windowId < 0) {
            menu.refreshViews();
        }

        for (GrugAlphaMenu.Slot slot : menu.slots) {
            if (slot.result) {
                this.menuSlots.add(
                        new InventoryMenuSlot(this, slot.inventory, slot.index, slot.x, slot.y) {
                            @Override
                            public boolean isItemAllowed(ItemStack stack) {
                                return false;
                            }

                            @Override
                            public void onItemRemoved() {
                                super.onItemRemoved();
                                // A server-held screen's click is the server's, so only a local
                                // screen tells the block entity: Alpha does not say which stack was
                                // taken, so the amount is unknown.
                                if (windowId < 0 && menu.blockEntity != null) {
                                    menu.blockEntity.notifyOutputTaken(0);
                                }
                            }
                        });
            } else {
                this.menuSlots.add(
                        new InventoryMenuSlot(this, slot.inventory, slot.index, slot.x, slot.y));
            }
        }
    }

    /**
     * Shows the GUI a server opened for this client (#1098): the same slot table the server built,
     * from the layout it sent, over this client's copy of the block entity or over a placeholder
     * that arrived no block entity yet (#425). The contents arrive in the content packet that
     * follows the open, which the client tick applies after this.
     */
    public static GrugScreen openFromServer(
            int x, int y, int z, int windowId, GrugGuiBuilder layout) {
        ClientPlayerEntity player = MinecraftInstance.get().player;
        if (player == null) {
            // Only a client in a world can show this, and the packet came over that world's
            // connection, so a packet without a player is one no screen could be drawn for.
            return null;
        }
        // The menu carries its position, so a bar reads the block entity the client holds now
        // rather than the placeholder this screen opened on (#3037).
        fit(layout);
        if (MinecraftInstance.get().screen instanceof GrugScreen) {
            keepFocus((GrugScreen) MinecraftInstance.get().screen, layout);
        }
        GrugAlphaMenu menu =
                GrugAlphaMenu.build(
                        player.inventory,
                        GrugAlphaMenu.clientInventory(
                                MinecraftInstance.get().world, x, y, z, layout),
                        layout,
                        MinecraftInstance.get().world,
                        x,
                        y,
                        z);
        menu.windowId = windowId;
        GrugScreen screen = new GrugScreen(menu, layout);
        MinecraftInstance.get().openScreen(screen);
        ClientGrugScreens.opened(screen);
        return screen;
    }

    /**
     * Applies the slot contents and the carried stack a server sent for this screen. A packet for a
     * menu it has already replaced is dropped: its window id is not this screen's.
     */
    public void applyContents(
            int windowId,
            ItemStack cursor,
            ItemStack[] contents,
            List<GrugScreenContentPacket.ViewContents> views) {
        if (this.windowId != windowId) {
            return;
        }
        for (int i = 0; i < views.size() && i < layout.widgets.views.size(); i++) {
            layout.widgets.views.get(i).scroll = views.get(i).scroll;
            layout.widgets.views.get(i).rows = views.get(i).rows;
        }
        GrugAlphaMenu.applyContents(menu, contents);
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.inventory.cursorItem = cursor;
        }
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
     * Opens the screen for a singleplayer client. Alpha singleplayer has no server, so `Block.use`
     * runs on the client and no packets are needed.
     */
    public static void open(PlayerEntity player, Inventory inventory, GrugGuiBuilder layout) {
        if (player instanceof LocalClientPlayerEntity) {
            // A joined client runs the same use export its server does, so this client's player
            // reaches this method on every real open; the server owns that open and its packet
            // draws the screen, so answering here would report a failure the player never sees.
            return;
        }
        if (!(player instanceof ClientPlayerEntity)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "GUI.open: Opening a GUI for a player that is not this client's is not"
                            + " supported yet.");
            return;
        }

        fit(layout);
        Screen old = MinecraftInstance.get().screen;
        if (old instanceof GrugScreen) {
            // A redraw keeps how far each view was scrolled, and the keyboard.
            keepFocus((GrugScreen) old, layout);
            keepScroll((GrugScreen) old, layout);
        }
        BlockEntity blockEntity = (BlockEntity) inventory;
        // A redraw over the same block entity keeps the carried stack, which the closing screen
        // would otherwise drop.
        ItemStack carried = null;
        if (isOpenOver(inventory)) {
            carried = player.inventory.cursorItem;
            player.inventory.cursorItem = null;
        }
        MinecraftInstance.get()
                .openScreen(
                        new GrugScreen(
                                player.inventory,
                                inventory,
                                layout,
                                MinecraftInstance.get().world,
                                blockEntity.x,
                                blockEntity.y,
                                blockEntity.z));
        if (carried != null) {
            player.inventory.cursorItem = carried;
        }
    }

    /**
     * Opens an item's own screen for a singleplayer client, which has no block entity and so no
     * inventory of its own.
     */
    public static void openItem(PlayerEntity player, GrugGuiBuilder layout) {
        if (!(player instanceof ClientPlayerEntity) || player instanceof LocalClientPlayerEntity) {
            return;
        }
        fit(layout);
        Screen old = MinecraftInstance.get().screen;
        ItemStack carried = null;
        if (old instanceof GrugScreen && ((GrugScreen) old).menu.itemScreen()) {
            // A redraw keeps the scroll, the keyboard and the carried stack, and the item does not
            // hear that its screen closed.
            ((GrugScreen) old).redrawn = true;
            keepFocus((GrugScreen) old, layout);
            keepScroll((GrugScreen) old, layout);
            carried = player.inventory.cursorItem;
            player.inventory.cursorItem = null;
        }
        MinecraftInstance.get()
                .openScreen(
                        new GrugScreen(
                                player.inventory,
                                new GrugAlphaMenu.PlaceholderInventory(0),
                                layout,
                                MinecraftInstance.get().world,
                                0,
                                0,
                                0));
        if (carried != null) {
            player.inventory.cursorItem = carried;
        }
    }

    private static void keepScroll(GrugScreen old, GrugGuiBuilder layout) {
        for (GrugItemView view : layout.widgets.views) {
            for (GrugItemView before : old.layout.widgets.views) {
                if (before.list.equals(view.list)) {
                    view.scroll = before.scroll;
                }
            }
        }
    }

    private static void keepFocus(GrugScreen old, GrugGuiBuilder layout) {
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
        Minecraft client = MinecraftInstance.get();
        widgets.fitRows =
                GrugGuiWidgets.rows(
                        new Window(client.width, client.height).getHeight(),
                        widgets.fitBase,
                        widgets.fitReserved,
                        widgets.fitMaxRows);
        layout.height = widgets.fitBase + widgets.fitRows * 18 + widgets.fitReserved;
        layout.resolveBottomEdge();
    }

    /**
     * A click on a server-held screen is the server's: this sends which slot was pressed and never
     * touches the client's copy, which the server's content packet then replaces. A singleplayer
     * screen keeps the game's own click path.
     *
     * <p>The overlay is asked first, exactly as the shared screen mixin asks it at the head of the
     * game's own handler, which this override replaces for a server-held screen.
     */
    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        GrugTextField field = layout.widgets.textField;
        if (field != null) {
            String said =
                    field.press(
                            mouseX - (width - backgroundWidth) / 2,
                            mouseY - (height - backgroundHeight) / 2,
                            button,
                            backgroundHeight);
            if (said != null) {
                if (!said.isEmpty()) press(said);
                return;
            }
        }
        String press =
                layout.widgets.pressAt(
                        mouseX - (width - backgroundWidth) / 2,
                        mouseY - (height - backgroundHeight) / 2,
                        button,
                        backgroundHeight);
        if (press != null) {
            press(press);
            return;
        }
        if (windowId < 0) {
            if (shiftClicked(slotAt(mouseX, mouseY))) {
                return;
            }
            if (menu.itemScreen()
                    || !layout.boundSlots.isEmpty()
                    || layout.widgets.restrictsSlots()) {
                clickOwnSlots(mouseX, mouseY, button);
                return;
            }
            super.mouseClicked(mouseX, mouseY, button);
            return;
        }
        if (button != 0 && button != 1) {
            return;
        }
        boolean shift =
                Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        if (GrugOverlayHost.click(this, mouseX, mouseY, button, shift)) {
            return;
        }
        int slot = slotAt(mouseX, mouseY);
        if (slot == GrugScreenClickPacket.OUTSIDE && !outsidePanel(mouseX, mouseY)) {
            // The game's own handler drops the cursor only for a click outside the panel; one on
            // the panel's background but on no slot does nothing, so this sends nothing either.
            return;
        }
        Connection connection = GrugControlAlphaClient.clientConnectionForScreens();
        if (connection != null) {
            connection.send(new GrugScreenClickPacket(windowId, slot, button, shiftDown()));
        }
    }

    /**
     * A focused text field takes every key that types or erases, so the game's own handler, which
     * closes the screen on the inventory key, sees only the others.
     */
    @Override
    protected void keyPressed(char character, int key) {
        GrugTextField field = layout.widgets.textField;
        if (field == null || !field.focused || key == Keyboard.KEY_ESCAPE) {
            super.keyPressed(character, key);
            return;
        }
        if (GrugOverlayHost.key(this, character, key)) return;
        String said = field.type(character, key == Keyboard.KEY_BACK);
        if (said != null) press(said);
    }

    private static boolean shiftDown() {
        return Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
    }

    /** Sends one press to the block that owns the screen. */
    private void press(String press) {
        if (windowId < 0) {
            menu.press(minecraft.player, press, shiftDown() || GrugShiftKey.heldByTest);
            return;
        }
        Connection connection = GrugControlAlphaClient.clientConnectionForScreens();
        if (connection != null) {
            connection.send(new GrugScreenPressPacket(windowId, press, shiftDown()));
        }
    }

    /**
     * Whether a singleplayer shift press on a player slot holding a stack was a button's instead of
     * the game's move. A server-held screen's is decided by the server.
     */
    private boolean shiftClicked(int slot) {
        if (!(shiftDown() || GrugShiftKey.heldByTest)) {
            return false;
        }
        String press = menu.shiftPress(slot);
        if (press == null) {
            return false;
        }
        press(press);
        return true;
    }

    /**
     * A singleplayer click on a screen with filtered or limited slots, which the game's own handler
     * does not know about, so the menu applies it with the game's own cursor.
     */
    private void clickOwnSlots(int mouseX, int mouseY, int button) {
        if (GrugOverlayHost.click(this, mouseX, mouseY, button, shiftDown())) {
            return;
        }
        int slot = slotAt(mouseX, mouseY);
        if (slot == GrugScreenClickPacket.OUTSIDE && !outsidePanel(mouseX, mouseY)) {
            return;
        }
        menu.cursor = minecraft.player.inventory.cursorItem;
        menu.click(minecraft.player, slot, button);
        minecraft.player.inventory.cursorItem = menu.cursor;
    }

    /** Whether a server installed this screen's menu under {@code id}. */
    boolean isWindow(int id) {
        return windowId == id;
    }

    @Override
    public void tick() {
        super.tick();
        GrugGuiWidgets widgets = layout.widgets;
        if (windowId < 0) {
            menu.refreshViews();
        }
        // A server-held screen's ticker is pressed by the server, on its own ticks.
        if (windowId < 0 && !widgets.tickerName.isEmpty() && ++tickerAge >= widgets.tickerTicks) {
            tickerAge = 0;
            press(widgets.tickerName + ":");
        }
    }

    /** The index of the slot under the point in the menu's own order, or -1 for none. */
    private int slotAt(int mouseX, int mouseY) {
        for (int i = 0; i < menuSlots.size(); i++) {
            if (((InventoryMenuSlot) menuSlots.get(i)).mouseClicked(mouseX, mouseY)) {
                return i;
            }
        }
        return GrugScreenClickPacket.OUTSIDE;
    }

    /**
     * The game's own test for a click outside the panel, which uses the panel's width for the
     * bottom edge as Alpha does. A drop that only happened where the game drops one keeps the
     * server's carried stack in the same cases the client's screen would have kept it.
     */
    private boolean outsidePanel(int mouseX, int mouseY) {
        int guiLeft = (width - backgroundWidth) / 2;
        int guiTop = (height - backgroundHeight) / 2;
        return mouseX < guiLeft
                || mouseY < guiTop
                || mouseX >= guiLeft + backgroundWidth
                || mouseY >= guiTop + backgroundHeight;
    }

    /**
     * Alpha has no texture pack layer, so TextureManager.load(String) cannot see the mod directory.
     * Read the image through OSL's resource manager instead.
     *
     * <p>The path comes from the script's own {@code gui(...)} call, so a texture it cannot find is
     * the script's err rather than the host's: {@code GUI.open} reports it and the screen opens
     * without a background instead of the mod being broken by a path it never named.
     */
    private int loadTexture(String texturePath) {
        try (InputStream is = ResourceManager.client().getResource(texturePath)) {
            BufferedImage image = ImageIO.read(is);
            if (image == null) {
                Grug.hostFunctionErrorHappened(
                        Grug.statePtr,
                        "GUI.open: The texture " + texturePath + " is not an image.");
                return -1;
            }
            return minecraft.textureManager.load(image);
        } catch (java.io.FileNotFoundException missing) {
            // The resource manager reports a texture no mod ships by throwing rather than by
            // returning nothing, so this is where a script naming one it does not have lands.
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "GUI.open: There is no texture at " + texturePath + ".");
            return -1;
        } catch (java.io.IOException e) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "GUI.open: Failed to read the texture at " + texturePath + ".");
            return -1;
        }
    }

    @Override
    protected void renderMenuBackground(float tickDelta) {
        if (!textureLoaded) {
            textureLoaded = true;
            textureId = loadTexture(texturePath);
        }
        if (textureId < 0) {
            return;
        }

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        minecraft.textureManager.bind(textureId);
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
        minecraft.textureManager.bind(textureId);
        for (GrugGuiBuilder.ProgressBarDef bar : layout.progressBars) {
            int rows =
                    Math.min(
                            (int) GrugSavedNumbers.get(menu.blockInventory(), bar.savedNumber()),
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
                            (int) GrugSavedNumbers.get(menu.blockInventory, gauge.savedNumber()),
                            gauge.height());
            drawLiquidGauge(
                    x,
                    y,
                    gauge,
                    rows,
                    GrugSavedStrings.get(menu.blockInventory, gauge.savedLiquid()));
        }
        // A gauge binds the terrain atlas to draw its liquid, so the panel texture is bound again
        // before the images, which the reference draws over the gauges from the panel.
        minecraft.textureManager.bind(textureId);
        for (GrugGuiBuilder.ImageDef image : layout.images) {
            drawTexture(
                    x + image.x(),
                    y + image.y(),
                    image.u(),
                    image.v(),
                    image.width(),
                    image.height());
        }
        drawIcons(x, y);
        drawViews(x, y);
        drawLayoutScrollbar(x, y);
        drawButtons(x, y);
        drawSheets(x, y);
        drawField(x, y);
    }

    private void drawSheets(int left, int top) {
        for (GrugGuiWidgets.Sheet sheet : layout.widgets.sheets) {
            Integer id = sheetIds.get(sheet.path);
            if (id == null) {
                id = loadTexture(toResourcePath(sheet.path));
                sheetIds.put(sheet.path, id);
            }
            if (id < 0) continue;
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            minecraft.textureManager.bind(id);
            int y = sheet.y < 0 ? sheet.y + layout.height : sheet.y;
            drawTexture(left + sheet.x, top + y, sheet.u, sheet.v, sheet.width, sheet.height);
        }
    }

    private void drawField(int left, int top) {
        GrugTextField field = layout.widgets.textField;
        if (field == null) return;
        int y = field.y < 0 ? field.y + layout.height : field.y;
        String shown = field.focused ? field.text + "_" : field.text;
        textRenderer.drawWithShadow(shown, left + field.x, top + y, 0xFFFFFF);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Draws each view's visible records as a slot draws its stack, and the views' scrollbars. */
    private void drawViews(int left, int top) {
        for (GrugItemView view : layout.widgets.views) {
            int viewTop = top + (view.y < 0 ? view.y + layout.height : view.y);
            for (int cell = 0; cell < view.visibleRows * view.columns; cell++) {
                GrugItemView.Row row = view.rowAt(cell);
                Object item = row == null ? null : itemNamed(row.itemName);
                if (item == null) continue;
                int x = left + view.x + cell % view.columns * 18;
                int y = viewTop + cell / view.columns * 18;
                int count = (int) Math.max(1, Math.min(row.count, Integer.MAX_VALUE));
                GrugOverlayHost.drawItem(
                        minecraft, new GrugScreenItemDraw(item, count, row.damage, x, y));
                if (row.count <= 0) {
                    GL11.glDisable(GL11.GL_DEPTH_TEST);
                    textRenderer.drawWithShadow("Craft", x, y + 9, 0xFFFFFF);
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                }
            }
            drawScrollbar(left + view.x + view.columns * 18, viewTop, view);
        }
    }

    private void drawScrollbar(int x, int y, GrugItemView view) {
        int height = view.visibleRows * 18 - 2;
        int max = view.maxScroll();
        int handle = max == 0 ? 0 : (height - 15) * view.scroll / max;
        fill(x, y, x + 12, y + height, 0xFF8B8B8B);
        fill(x, y + handle, x + 12, y + handle + 15, max == 0 ? 0xFF6E6E6E : 0xFFC6C6C6);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawLayoutScrollbar(int left, int top) {
        GrugGuiWidgets.Scrollbar bar = layout.widgets.scrollbar;
        if (bar == null) return;
        int x = left + bar.x;
        int y = top + (bar.y < 0 ? bar.y + layout.height : bar.y);
        int handle = y + bar.handle();
        fill(x, y, x + 12, y + bar.height, 0xFF8B8B8B);
        fill(x, handle, x + 12, handle + 15, bar.last == 0 ? 0xFF6E6E6E : 0xFFC6C6C6);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Scrolls the view under the pointer, answering whether one was there. */
    public boolean wheel(int mouseX, int mouseY, int notches) {
        int left = (width - backgroundWidth) / 2;
        int top = (height - backgroundHeight) / 2;
        for (int i = 0; i < layout.widgets.views.size(); i++) {
            GrugItemView view = layout.widgets.views.get(i);
            int viewTop = view.y < 0 ? view.y + layout.height : view.y;
            if (view.cellAt(mouseX - left - view.x, mouseY - top - viewTop) < 0) {
                continue;
            }
            if (windowId < 0) {
                view.scrollBy(notches);
            } else {
                Connection connection = GrugControlAlphaClient.clientConnectionForScreens();
                if (connection != null) {
                    String press = GrugItemView.wheelPress(i, notches, view.visibleRows);
                    connection.send(new GrugScreenPressPacket(windowId, press, false));
                }
            }
            return true;
        }
        String scrolled =
                outsidePanel(mouseX, mouseY) ? null : layout.widgets.wheelScrollbar(notches);
        if (scrolled != null) {
            press(scrolled);
            return true;
        }
        return false;
    }

    /** The rows a fitted panel got, 0 for a screen that is not fitted. */
    public int terminalRows() {
        return layout.widgets.fitRows;
    }

    public List<GrugItemView> itemViews() {
        // A test reads right after a press, before the tick that would read the lists again.
        if (windowId < 0) {
            menu.refreshViews();
        }
        return layout.widgets.views;
    }

    /** Draws the slotless item icons; a client finds each by the name the server sent. */
    private void drawIcons(int left, int top) {
        for (GrugGuiWidgets.Icon icon : layout.widgets.icons) {
            Object item = icon.item != null ? icon.item : itemNamed(icon.itemName);
            if (item != null) {
                int y = icon.y < 0 ? icon.y + layout.height : icon.y;
                GrugOverlayHost.drawItem(
                        minecraft, new GrugScreenItemDraw(item, 1, left + icon.x, top + y));
            }
        }
    }

    private static Object itemNamed(String name) {
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        int count = adapter.listedItemCount();
        for (int index = 0; index < count; index++) {
            Object item = adapter.listedItemByIndex(index);
            if (name.equals(adapter.itemName(item))) {
                return item;
            }
        }
        return null;
    }

    /** The tooltip of the icon under the pointer, one line per {@code |}. */
    private void drawIconTooltip(int mouseX, int mouseY) {
        int left = (width - backgroundWidth) / 2;
        int top = (height - backgroundHeight) / 2;
        for (GrugGuiWidgets.Icon icon : layout.widgets.icons) {
            int y = icon.y < 0 ? icon.y + layout.height : icon.y;
            if (icon.tooltip.isEmpty()
                    || mouseX < left + icon.x
                    || mouseX >= left + icon.x + 16
                    || mouseY < top + y
                    || mouseY >= top + y + 16) {
                continue;
            }
            String[] lines = icon.tooltip.split("\\|");
            for (int line = 0; line < lines.length; line++) {
                int textY = mouseY - 12 + line * 10;
                fill(
                        mouseX + 9,
                        textY - 2,
                        mouseX + 15 + textRenderer.getWidth(lines[line]),
                        textY + 9,
                        0xC0000000);
                textRenderer.drawWithShadow(lines[line], mouseX + 12, textY, 0xFFFFFF);
            }
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        super.render(mouseX, mouseY, tickDelta);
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
            minecraft.textureManager.bind(minecraft.textureManager.load("/gui/gui.png"));
            int half = button.width / 2;
            drawTexture(x, y, 0, 66, half, button.height);
            drawTexture(
                    x + half,
                    y,
                    200 - (button.width - half),
                    66,
                    button.width - half,
                    button.height);
            drawCenteredString(
                    textRenderer, button.label, x + half, y + (button.height - 8) / 2, 0xE0E0E0);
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
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        for (GrugGuiBuilder.RectDef rect : layout.widgets.overlayRects) {
            int y = rect.y() < 0 ? rect.y() + layout.height : rect.y();
            fill(rect.x(), y, rect.x() + rect.width(), y + rect.height(), rect.color());
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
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

    @Override
    public void removed() {
        if (windowId < 0 && !redrawn && minecraft != null && minecraft.player != null) {
            menu.closed(minecraft.player);
        }
        if (windowId >= 0) {
            // The carried stack belongs to the server's menu, so this only tells the server the
            // screen is gone and lets it drop the stack as the game's own close does. Clearing the
            // client's copy first keeps the game's handler below from dropping a second one into
            // this client's world, where nothing would ever be simulated.
            if (minecraft != null && minecraft.player != null) {
                minecraft.player.inventory.cursorItem = null;
            }
            Connection connection = GrugControlAlphaClient.clientConnectionForScreens();
            if (connection != null) {
                connection.send(new GrugScreenClosePacket(windowId));
            }
            ClientGrugScreens.closed(this);
        }
        // The base class drops the cursor through this.minecraft.player, and a kick or a lost
        // connection nulls the player before the DisconnectedScreen replaces this one, so the
        // game's own removal is skipped when there is no player to read. The cursor this client
        // held belongs to the server's menu and is cleared above either way.
        if (minecraft != null && minecraft.player != null) {
            super.removed();
        }
        if (minecraft != null && textureId >= 0) {
            minecraft.textureManager.release(textureId);
            textureId = -1;
        }
        for (Integer id : sheetIds.values()) {
            if (minecraft != null && id >= 0) minecraft.textureManager.release(id);
        }
        sheetIds.clear();
    }
}
