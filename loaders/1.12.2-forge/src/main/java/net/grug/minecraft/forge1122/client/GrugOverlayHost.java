package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugRunWindow;
import net.grug.minecraft.forge1122.Forge1122ClientAdapter;
import net.grug.minecraft.forge1122.GrugEmptyScreen1122;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugLegacyText;
import net.grug.minecraft.grug.GrugMetadata;
import net.grug.minecraft.grug.GrugOverlay;
import net.grug.minecraft.grug.GrugOverlayElement;
import net.grug.minecraft.grug.GrugOverlayGeometry;
import net.grug.minecraft.grug.GrugOverlayScripts;
import net.grug.minecraft.grug.GrugOwnedScreens;
import net.grug.minecraft.grug.GrugScreenBox;
import net.grug.minecraft.grug.GrugScreenFill;
import net.grug.minecraft.grug.GrugScreenItemDraw;
import net.grug.minecraft.grug.GrugScreenText;
import net.grug.minecraft.grug.GrugScreenTexture;
import net.grug.minecraft.grug.GrugScreenTooltip;
import net.grug.minecraft.grug.GrugTestState;
import net.grug.minecraft.grug.GrugTextureQuad;
import net.grug.minecraft.grug.GrugWorldKeys;
import net.grug.minecraft.grug.GrugWorldOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.translation.LanguageMap;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

/**
 * Asks the loaded overlays to draw on the player's container screens and to take their input on
 * 1.12.2.
 *
 * <p>1.12.2 posts no event for a screen's mouse or keys, so the frame is drawn from the tick
 * handler and the Forge render events, and input reaches an overlay only through the test calls.
 *
 * <p>Only {@link GuiContainer} is eligible, which covers the player's inventory, a chest and a
 * crafting table, and a grug mod's own {@link GrugScreen} is left out so its GUI goldens do not
 * change. The overlay's entity is created on the first eligible screen rather than at load, so its
 * member scope runs after every item is registered.
 */
public final class GrugOverlayHost {

    /** The highlight JEI draws over a hovered slot: white at half opacity. */
    private static final int HIGHLIGHT = 0x80FFFFFF;

    /** The item renderer, made once because the game draws every icon through it. */
    private static RenderItem renderItem = null;

    /** The mouse position of the last real event, which the render pass reports while it hovers. */
    private static int mouseX = 0;

    private static int mouseY = 0;

    @GrugGenerated("utility class: never instantiated")
    private GrugOverlayHost() {}

    /**
     * The overlay files to ask, by clean name, with the mod each belongs to, and the mark that this
     * loader draws overlays at all, which a test asks before it opens a screen.
     */
    public static void init(Map<String, Long> files, Map<String, String> mods) {
        GrugOverlayScripts.init(files, mods);
        installRuntimeHooks();
        GrugOverlay.noteSupported();
        GrugWorldOverlay.noteSupported();
        GrugWorldOverlay.noteTrianglesSupported();
    }

    /**
     * The overlays to ask: one entity per overlay file, made again when the engine compiles that
     * file anew, so an edited overlay script takes effect without a restart. See #881.
     */
    private static List<GrugOverlayScripts.Script> overlays() {
        return GrugOverlayScripts.scripts();
    }

    /**
     * Registers the overlay's passes with Forge: the world pass, the HUD pass, and the notice of a
     * screen or a world being replaced. 1.12.2 posts no event for a screen's mouse or keys, so a
     * vanilla screen's input reaches an overlay only through the test calls.
     */
    private static void installRuntimeHooks() {
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    /** The Forge events, on a class of their own so the bus finds instance methods. */
    public static final class Events {
        @SubscribeEvent
        public void onWorldPass(RenderWorldLastEvent event) {
            drawWorld(event.getPartialTicks());
        }

        @SubscribeEvent
        public void onHudPass(RenderGameOverlayEvent.Post event) {
            if (event.getType() == RenderGameOverlayEvent.ElementType.ALL) {
                drawHud();
            }
        }

        @SubscribeEvent
        public void onScreen(GuiScreenEvent.InitGuiEvent.Post event) {
            screenOpened(event.getGui());
        }

        /** The game posts this from its input loop, once an event, before the screen reads it. */
        @SubscribeEvent
        public void onMouseInput(GuiScreenEvent.MouseInputEvent.Pre event) {
            if (handleMouseEvent(event.getGui())) event.setCanceled(true);
        }

        @SubscribeEvent
        public void onKeyboardInput(GuiScreenEvent.KeyboardInputEvent.Pre event) {
            if (handleKeyEvent(event.getGui())) event.setCanceled(true);
        }

        @SubscribeEvent
        public void onWorldUnload(WorldEvent.Unload event) {
            if (!event.getWorld().isRemote) return;
            // Leaving closes the connection before the world unloads; a dimension change, which
            // keeps the screen, does not.
            NetHandlerPlayClient connection = Minecraft.getMinecraft().getConnection();
            if (connection == null || !connection.getNetworkManager().isChannelOpen()) {
                GrugOwnedScreens.worldUnloaded();
            }
        }
    }

    /**
     * Draws every overlay on top of the screen's own frame.
     *
     * <p>1.2.5's render tick ends immediately after {@code updateCameraAndRender}, which is where
     * {@link GrugClientHooks} calls this: the screen and its tooltip are already drawn, and the
     * frame has not been presented yet. Icons go down before the highlight, so a hovered slot's box
     * lies over its icon, as in the reference.
     */
    public static void renderCurrent(Minecraft minecraft) {
        GuiContainer container = eligible(minecraft.currentScreen);
        if (container == null) return;

        // The first frame is where the screen-open hook's clearing has to show: a joined client
        // draws frames between a server's open and its read, so the mark alone cannot tell a hook
        // that ran before this frame from one that ran after it (#1391).
        GrugOverlay.noteFrame(container);
        Forge1122ClientAdapter.applyForcedNormalization();

        readMouse(minecraft, container);

        if (renderItem == null) {
            renderItem = minecraft.getRenderItem();
        }

        String testMod = GrugTestState.currentTestMod;
        for (GrugOverlayScripts.Script overlay : overlays()) {
            GrugOverlayGeometry geometry =
                    GrugOverlay.render(
                            overlay.entityHandle,
                            overlay.renderFnId,
                            container.width,
                            container.height,
                            container.getGuiLeft(),
                            container.getGuiTop(),
                            container.getXSize(),
                            container.getYSize(),
                            mouseX,
                            mouseY);

            if (!geometry.textures().isEmpty()
                    || !geometry.items().isEmpty()
                    || !geometry.boxes().isEmpty()
                    || !geometry.texts().isEmpty()
                    || !geometry.tooltips().isEmpty()) {
                if (overlay.mod.equals(testMod)) {
                    GrugOverlay.noteDrawn();
                }
            }

            drawGeometry(minecraft, geometry);
        }
    }

    /**
     * Draws what one render pass recorded: the flat fills, textures, item icons, texts, highlight
     * boxes and tooltips, in the order it drew them. An overlay's pass and a mod screen's {@code
     * screen_render} both land here, so the two draws look the same and the tooltip stays over
     * everything else.
     */
    public static void drawGeometry(Minecraft minecraft, GrugOverlayGeometry geometry) {
        for (GrugOverlayElement element : geometry.elements()) {
            if (element instanceof GrugScreenFill) {
                GrugScreenFill rect = (GrugScreenFill) element;
                drawFill(rect.x1(), rect.y1(), rect.x2(), rect.y2(), rect.argb());
            } else if (element instanceof GrugScreenTexture) {
                drawTexture(minecraft, (GrugScreenTexture) element);
            } else if (element instanceof GrugScreenItemDraw) {
                drawItem(minecraft, (GrugScreenItemDraw) element);
            } else if (element instanceof GrugScreenText) {
                drawText(minecraft, (GrugScreenText) element);
            } else if (element instanceof GrugScreenBox) {
                GrugScreenBox box = (GrugScreenBox) element;
                drawFill(box.x1(), box.y1(), box.x2(), box.y2(), HIGHLIGHT);
            }
        }
        // The tooltips go after every element, in the order they were recorded, because the
        // reference's own tooltip draws above all of them.
        drawTooltips(minecraft, geometry.tooltips());
    }

    /**
     * Draws one recorded item icon, with the lighting and the state the icon needs.
     *
     * <p>The item draw scales its model by ten and shades it with the game's fixed-function lights,
     * so a normalizing capability the frame left on renders each icon's left face about 1.9 times
     * brighter. The game's slime renderer turns GL_NORMALIZE on and never turns it off again, so a
     * slime rendered earlier in the session decides it. That is what made the JEI item list capture
     * flake (#1137). Pin both capabilities off for the icon and put back what the frame had, so
     * this draw is the same whatever ran before.
     *
     * <p>The frame's state goes back in a finally, so a draw that throws cannot leave either
     * capability, or the lighting, off for the rest of the session (#1144). The lighting is turned
     * on inside the try that turns it off, so a throw from turning it on is put back the same way.
     */
    private static void drawItem(Minecraft minecraft, GrugScreenItemDraw item) {
        if (item.count() == 0) return;
        boolean normalized = GL11.glIsEnabled(GL11.GL_NORMALIZE);
        boolean rescaled = GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
        GL11.glDisable(GL11.GL_NORMALIZE);
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        try {
            try {
                // Inside the try whose finally turns it off, so a throw from turning it on is
                // put back too rather than leaving the GUI lighting off for the session.
                RenderHelper.enableGUIStandardItemLighting();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                // The item draw nests its own level, which a throw would otherwise leave at
                // 200 for the rest of the session.
                if (renderItem == null) {
                    renderItem = minecraft.getRenderItem();
                }
                renderItem.zLevel = 200.0F;
                try {
                    ItemStack stack = new ItemStack((Item) item.item(), item.count());
                    renderItem.renderItemAndEffectIntoGUI(stack, (int) item.x(), (int) item.y());
                    renderItem.renderItemOverlayIntoGUI(
                            minecraft.fontRenderer, stack, (int) item.x(), (int) item.y(), null);
                } finally {
                    renderItem.zLevel = 0.0F;
                }
            } finally {
                RenderHelper.disableStandardItemLighting();
            }
        } finally {
            if (normalized) GL11.glEnable(GL11.GL_NORMALIZE);
            if (rescaled) GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        }
    }

    /**
     * Draws one recorded rectangle.
     *
     * <p>The game's own fill draws in whatever depth state the frame left it, and the screen
     * underneath wrote depth: the inventory's player preview, and in this port an item icon drawn
     * earlier in the pass. A strip recorded over one of those then lost the pixels behind it, which
     * left the recipe screen's two header strips cut around the player preview's head and the item
     * list's page strip cut around an item (#2463). Pin the depth test and lighting off and the
     * colour white, as every other element draw does, so the pass draws in recorded order over
     * itself and the frame afterwards gets its own state back.
     */
    private static void drawFill(double x1, double y1, double x2, double y2, int argb) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            // Not Gui.drawRect: it sets the colour through GlStateManager, whose cached value
            // the pop below does not restore, so a second fill of the same colour drew white.
            GL11.glColor4f(
                    ((argb >>> 16) & 0xFF) / 255.0F,
                    ((argb >>> 8) & 0xFF) / 255.0F,
                    (argb & 0xFF) / 255.0F,
                    ((argb >>> 24) & 0xFF) / 255.0F);
            int left = Math.min((int) x1, (int) x2);
            int right = Math.max((int) x1, (int) x2);
            int top = Math.min((int) y1, (int) y2);
            int bottom = Math.max((int) y1, (int) y2);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex2i(left, bottom);
            GL11.glVertex2i(right, bottom);
            GL11.glVertex2i(right, top);
            GL11.glVertex2i(left, top);
            GL11.glEnd();
        } finally {
            GL11.glPopAttrib();
        }
    }

    /**
     * Draws one of the mod's own PNGs the pass recorded.
     *
     * <p>This version has no texture atlas for a mod's file and no blit that takes a fraction of a
     * pixel, so the image is uploaded once per file with {@code allocateAndSetupTexture}, as a mod
     * screen's own background is, and each quad is built with the Tessellator. The frame's
     * lighting, depth test, blending and colour go back afterwards, because the element recorded
     * after this one may need them.
     */
    private static void drawTexture(Minecraft minecraft, GrugScreenTexture texture) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            ResourceLocation textureId = textureId(texture.path());
            if (textureId == null) return;
            minecraft.getTextureManager().bindTexture(textureId);
            Tessellator tessellator = Tessellator.getInstance();
            BufferBuilder buffer = tessellator.getBuffer();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            for (GrugTextureQuad quad : texture.quads()) {
                double x1 = quad.x();
                double y1 = quad.y();
                double x2 = quad.x() + quad.width();
                double y2 = quad.y() + quad.height();
                buffer.pos(x1, y2, 0.0).tex(quad.u0(), quad.v1()).endVertex();
                buffer.pos(x2, y2, 0.0).tex(quad.u1(), quad.v1()).endVertex();
                buffer.pos(x2, y1, 0.0).tex(quad.u1(), quad.v0()).endVertex();
                buffer.pos(x1, y1, 0.0).tex(quad.u0(), quad.v0()).endVertex();
            }
            tessellator.draw();
        } finally {
            GL11.glPopAttrib();
        }
    }

    /**
     * The GL id of the mod's PNG at {@code path}, uploaded on first use. This version's texture
     * engine keeps an id of its own for a file it was handed and does not reload it with the
     * texture packs, so the id is kept for the session, as a mod screen keeps its background's.
     * Negative when the file is missing or is not a readable image, which the host has already
     * refused when the pass recorded the draw (#870).
     */
    private static ResourceLocation textureId(String path) {
        ResourceLocation cached = textureIds.get(path);
        if (cached != null) return cached;
        ResourceLocation textureId = null;
        try {
            File file = new File(GrugCore.getAdapter().getGrugModsDirectory(), path);
            if (file.isFile()) {
                BufferedImage image = ImageIO.read(file);
                if (image != null) {
                    textureId =
                            Minecraft.getMinecraft()
                                    .getTextureManager()
                                    .getDynamicTextureLocation(
                                            "grug_overlay", new DynamicTexture(image));
                }
            }
        } catch (Exception e) {
            GrugCore.getAdapter().logError("Failed to load overlay texture " + path + ": " + e);
        }
        textureIds.put(path, textureId);
        return textureId;
    }

    /**
     * Forgets the ids uploaded for the mod's overlay textures, and deletes them, because a hot
     * reload may have replaced every PNG they were read from (#2094). {@link #textureId} would
     * otherwise keep binding the image it uploaded for the old file for the rest of the session,
     * and each read allocates a new id, so dropping only the map would leak one GL texture per
     * reload.
     *
     * <p>The delete goes through {@code RenderEngine.deleteTexture} rather than {@code
     * GL11.glDeleteTextures}: the engine also holds the image it uploaded under this id, and its
     * own {@code refreshTextures} would upload that old image into the freed name again, where the
     * host has forgotten it and nothing would ever free it.
     */
    public static void reloadTextures() {
        Minecraft minecraft = Minecraft.getMinecraft();
        for (ResourceLocation id : textureIds.values()) {
            if (id != null) {
                minecraft.getTextureManager().deleteTexture(id);
            }
        }
        textureIds.clear();
    }

    /** The GL ids of the overlay textures already uploaded, by the path the script named. */
    private static final Map<String, ResourceLocation> textureIds = new java.util.HashMap<>();

    /**
     * Draws an overlay's tooltips the way this version's own item tooltip is drawn: a nine-rect
     * panel around the text, the border in one colour and the inner fill a vertical gradient, with
     * the line at the anchor moved 12 pixels right and 12 up. That is {@code
     * GuiContainer.drawScreen}'s own tooltip, copied because the game draws it inside a matrix the
     * overlay is not under.
     *
     * <p>The panel and the text need the same state the game's tooltip has: textures and blending
     * on, lighting and the depth test off, so a panel is not hidden by the item under it. The state
     * the frame had goes back afterwards.
     */
    private static void drawTooltips(Minecraft minecraft, List<GrugScreenTooltip> tooltips) {
        if (tooltips.isEmpty()) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        int shade = GL11.glGetInteger(GL11.GL_SHADE_MODEL);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (GrugScreenTooltip tooltip : tooltips) {
                drawTooltip(minecraft, tooltip);
            }
        } finally {
            GL11.glShadeModel(shade);
            GL11.glPopAttrib();
        }
    }

    /** One tooltip's panel and text, in the shape {@code GuiContainer.drawScreen} draws. */
    private static void drawTooltip(Minecraft minecraft, GrugScreenTooltip tooltip) {
        int x = (int) tooltip.x() + 12;
        int y = (int) tooltip.y() - 12;
        List<String> lines = tooltip.lines();
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, minecraft.fontRenderer.getStringWidth(line));
        }
        // GuiContainer.drawScreen: eight pixels for the first line, then two for the gap and ten
        // for each further line.
        int height = 8;
        if (lines.size() > 1) {
            height += 2 + (lines.size() - 1) * 10;
        }
        int border = 0xF0100010;
        int innerTop = 0x505000FF;
        int innerBottom = (innerTop & 0xFEFEFE) >> 1 | innerTop & 0xFF000000;
        gradientRect(x - 3, y - 4, x + width + 3, y - 3, border, border);
        gradientRect(x - 3, y + height + 3, x + width + 3, y + height + 4, border, border);
        gradientRect(x - 3, y - 3, x + width + 3, y + height + 3, border, border);
        gradientRect(x - 4, y - 3, x - 3, y + height + 3, border, border);
        gradientRect(x + width + 3, y - 3, x + width + 4, y + height + 3, border, border);
        gradientRect(x - 3, y - 2, x - 2, y + height + 2, innerTop, innerBottom);
        gradientRect(x + width + 2, y - 2, x + width + 3, y + height + 2, innerTop, innerBottom);
        gradientRect(x - 3, y - 3, x + width + 3, y - 2, innerTop, innerTop);
        gradientRect(
                x - 3, y + height + 2, x + width + 3, y + height + 3, innerBottom, innerBottom);
        int lineY = y;
        for (int index = 0; index < lines.size(); index++) {
            minecraft.fontRenderer.drawStringWithShadow(
                    GrugLegacyText.supported(lines.get(index), GrugLegacyText.COLOURS_AND_STYLES),
                    x,
                    lineY,
                    -1);
            // GuiContainer.drawScreen: two pixels of gap after the first line, ten per line after.
            lineY += index == 0 ? 12 : 10;
        }
    }

    /**
     * A rectangle between two colours, top to bottom, as {@code Gui.drawGradientRect} draws one.
     */
    private static void gradientRect(int x1, int y1, int x2, int y2, int color1, int color2) {
        float a1 = (color1 >> 24 & 0xFF) / 255.0F;
        float r1 = (color1 >> 16 & 0xFF) / 255.0F;
        float g1 = (color1 >> 8 & 0xFF) / 255.0F;
        float b1 = (color1 & 0xFF) / 255.0F;
        float a2 = (color2 >> 24 & 0xFF) / 255.0F;
        float r2 = (color2 >> 16 & 0xFF) / 255.0F;
        float g2 = (color2 >> 8 & 0xFF) / 255.0F;
        float b2 = (color2 & 0xFF) / 255.0F;
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        buffer.pos(x2, y1, 0.0D).color(r1, g1, b1, a1).endVertex();
        buffer.pos(x1, y1, 0.0D).color(r1, g1, b1, a1).endVertex();
        buffer.pos(x1, y2, 0.0D).color(r2, g2, b2, a2).endVertex();
        buffer.pos(x2, y2, 0.0D).color(r2, g2, b2, a2).endVertex();
        tessellator.draw();
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    /**
     * Draws one recorded text with the game's own font and shadow. The font draw needs textures,
     * blending and no lighting, which the frame's last element may have left otherwise, so the
     * state it pins is put back.
     */
    private static void drawText(Minecraft minecraft, GrugScreenText text) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            minecraft.fontRenderer.drawStringWithShadow(
                    GrugLegacyText.supported(text.text(), GrugLegacyText.COLOURS_AND_STYLES),
                    (int) text.x(),
                    (int) text.y(),
                    0xFF000000 | text.rgb());
        } finally {
            GL11.glPopAttrib();
        }
    }

    /**
     * Clears the drawn mark when a screen opens or closes, before the screen's first frame.
     *
     * <p>The patched {@code Minecraft.displayGuiScreen} calls this for every screen it assigns.
     * Clearing here rather than on the render tick means a test cannot read the previous screen's
     * mark while the new screen waits for its first frame.
     */
    public static void screenOpened(Object screen) {
        GrugOverlay.screenOpened();
    }

    /**
     * Routes one real mouse event through the overlays before the screen sees it.
     *
     * <p>{@code GuiScreen.handleInput} posts the event this answers after {@code Mouse.next()} has
     * selected the event and before the screen's own handler runs. A press an overlay takes is
     * consumed by returning true, with its release, so the vanilla slot under it never sees either.
     * Every other event, including a press no overlay took, returns false and is then handled by
     * the screen exactly as vanilla would have handled it: the wheel, the key state and every other
     * release stay in the game's input pass.
     */
    public static boolean handleMouseEvent(Object screenObj) {
        GuiScreen screen = (GuiScreen) screenObj;
        Minecraft minecraft = Minecraft.getMinecraft();
        // A taken press takes its release with it, on whichever screen is up by then.
        if (Mouse.getEventButtonState()) {
            GrugOverlay.notePress(Mouse.getEventButton(), false);
        } else if (GrugOverlay.takeRelease(Mouse.getEventButton())) {
            return true;
        }
        if (screen instanceof GrugOwnedScreenHost) {
            // A mod screen has no overlay over it: its own screen_click, screen_scroll and widgets
            // are what the mouse reaches. This version's screen has no wheel path at all, so the
            // wheel is taken here; a press or a release falls through to the screen's own handler,
            // which is where its mouseClicked and mouseMovedOrUp run.
            if (minecraft == null) return false;
            int wheel = Mouse.getEventDWheel();
            if (wheel == 0) return false;
            int x = Mouse.getEventX() * screen.width / minecraft.displayWidth;
            int y = screen.height - Mouse.getEventY() * screen.height / minecraft.displayHeight - 1;
            return ((GrugOwnedScreenHost) screen).scroll(x, y, wheel / WHEEL_NOTCH);
        }
        GuiContainer container = eligible(screen);
        if (container == null || minecraft == null) return false;

        int x = Mouse.getEventX() * container.width / minecraft.displayWidth;
        int y =
                container.height
                        - Mouse.getEventY() * container.height / minecraft.displayHeight
                        - 1;
        mouseX = x;
        mouseY = y;
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) return scroll(container, x, y, wheel / WHEEL_NOTCH);
        if (!Mouse.getEventButtonState()) return false;
        boolean taken = click(container, x, y, Mouse.getEventButton(), GuiScreen.isShiftKeyDown());
        GrugOverlay.notePress(Mouse.getEventButton(), taken);
        return taken;
    }

    /**
     * The key index this loader presses for the API's key code {@code code}, or {@link
     * Keyboard#KEY_NONE} when it has no such key: this loader's own numbering is looked up from the
     * name the code has here, so an API code never reaches a loader as an index of its own. LWJGL
     * 2's index for the letter L is not 76, which is the numpad's 5, and this is the one place in
     * this loader that difference is applied.
     */
    public static int keyIndex(int code) {
        return Keyboard.getKeyIndex(GrugOverlay.keyNameForCode(code));
    }

    /** LWJGL 2's wheel delta for one notch, which turns the delta into the API's notches. */
    private static final double WHEEL_NOTCH = 120.0;

    /**
     * Asks the overlays about one wheel movement and answers whether one took it, recording the
     * answer for {@code TestTickContext.scroll_screen}. The delta is in notches, positive up.
     */
    public static boolean scroll(GuiScreen screen, int x, int y, double delta) {
        GuiContainer container = eligible(screen);
        if (container == null) return false;

        for (GrugOverlayScripts.Script overlay : overlays()) {
            boolean taken =
                    GrugOverlay.scroll(
                            overlay.entityHandle,
                            overlay.scrollFnId,
                            container.width,
                            container.height,
                            container.getGuiLeft(),
                            container.getGuiTop(),
                            container.getXSize(),
                            container.getYSize(),
                            x,
                            y,
                            delta);
            if (taken) {
                GrugOverlay.noteTestPressTaken();
                return true;
            }
        }
        return false;
    }

    /**
     * Asks the overlays about one press and answers whether one took it, recording the answer for
     * {@code TestTickContext.click_screen}.
     */
    public static boolean click(GuiScreen screen, int x, int y, int button, boolean shift) {
        GuiContainer container = eligible(screen);
        if (container == null) return false;

        for (GrugOverlayScripts.Script overlay : overlays()) {
            boolean taken =
                    GrugOverlay.click(
                            overlay.entityHandle,
                            overlay.clickFnId,
                            container.width,
                            container.height,
                            container.getGuiLeft(),
                            container.getGuiTop(),
                            container.getXSize(),
                            container.getYSize(),
                            x,
                            y,
                            button,
                            shift);
            if (taken) {
                GrugOverlay.noteTestPressTaken();
                return true;
            }
        }
        return false;
    }

    /**
     * Routes one real key event through the overlays before the screen sees it.
     *
     * <p>{@code GuiScreen.handleInput} posts the event this answers after {@code Keyboard.next()}
     * has selected the event and before the screen's own handler runs. A key an overlay takes is
     * consumed by returning true, so the screen never sees it; every other event, a release
     * included, returns false and is handled as vanilla would. LWJGL 2.9.3 on Windows reports a
     * typed character as its own event with no key and the key state false, which {@link
     * GrugOverlay#keyEventDelivered} lets through so typed punctuation reaches the character pass
     * (#1790).
     */
    public static boolean handleKeyEvent(Object screenObj) {
        int key = Keyboard.getEventKey();
        char character = Keyboard.getEventCharacter();
        if (!GrugOverlay.keyEventDelivered(Keyboard.getEventKeyState(), key, (int) character)) {
            return false;
        }
        boolean ctrl =
                Keyboard.isKeyDown(Keyboard.KEY_LCONTROL)
                        || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL);
        boolean shift =
                Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        return key(
                (GuiScreen) screenObj,
                character,
                key,
                ctrl,
                shift,
                isAltDown(),
                Keyboard.isRepeatEvent());
    }

    /**
     * Asks the overlays about one key press or typed character and answers whether one took it,
     * recording the answer for {@code TestTickContext.press_screen_key}.
     *
     * <p>The key is the number {@code OverlayKeyContext.key} documents and the character is the one
     * the game produced, with shift applied, so a letter arrives as both and a punctuation key as a
     * character only. Shift is the event's own flag, which a text field extends its selection with.
     * A press the game reports again while its key is held is delivered with {@code
     * OverlayKeyContext.repeat} true, so a toggle flips once per press and a text field types its
     * character again.
     *
     * <p>An event that types a printable character is delivered as a control chord only when
     * control is held without alt: on Windows an AltGr press carries both bits, and the character
     * it types is the keyboard layout's own, which a text field types instead of leaving it to the
     * screen (#1741).
     */
    public static boolean key(
            GuiScreen screen,
            char character,
            int key,
            boolean ctrl,
            boolean shift,
            boolean alt,
            boolean repeat) {
        if (eligible(screen) == null) return false;
        int code = GrugOverlay.keyCodeForName(Keyboard.getKeyName(key));
        if (code < 0) code = 0;
        int typed = GrugOverlay.characterCode(character);
        if (code == 0 && typed == 0) return false;

        boolean chord = typed > 0 ? GrugOverlay.characterEventIsChord(ctrl, alt) : ctrl;
        for (GrugOverlayScripts.Script overlay : overlays()) {
            if (GrugOverlay.key(
                    overlay.entityHandle, overlay.keyFnId, code, typed, chord, shift, repeat)) {
                GrugOverlay.noteTestPressTaken();
                return true;
            }
        }
        return false;
    }

    /**
     * Whether alt is held, which with control on Windows is how an AltGr press is reported, as the
     * spurious left control it sends beside the right alt.
     */
    static boolean isAltDown() {
        return Keyboard.isKeyDown(Keyboard.KEY_LMENU) || Keyboard.isKeyDown(Keyboard.KEY_RMENU);
    }

    /** The key a test holds down with {@code release} false, or -1. */
    private static int testHeld = -1;

    /**
     * Test only: delivers one press of the key whose character code is {@code charCode} to the
     * overlays and answers whether one took it. The press types the character that number produces,
     * with shift applied, as a real press does, and a number below 128 that names no key is only a
     * character, while a number from 128 up is one of the keys with no character of its own and is
     * pressed as that key. Shift is held for the press when {@code shift} says so. A number held
     * with {@code release} false makes the next press of it a repeat, as the game reports one.
     *
     * <p>Unlike a mouse press, a key press is not put into LWJGL's queue: the keyboard state that
     * says whether control is held cannot be written, so the decoded event goes to {@link #key}
     * directly, the same call the input event makes.
     */
    public static boolean pressKey(
            GuiScreen screen,
            int charCode,
            boolean ctrl,
            boolean shift,
            boolean alt,
            boolean release) {
        return pressKey(
                "TestTickContext.press_screen_key", screen, charCode, ctrl, shift, alt, release);
    }

    private static boolean pressKey(
            String call,
            GuiScreen screen,
            int charCode,
            boolean ctrl,
            boolean shift,
            boolean alt,
            boolean release) {
        int key = keyIndex(charCode);
        int typed = ctrl && !alt ? 0 : GrugOverlay.typedCharacterFor(charCode, shift);
        if (key == Keyboard.KEY_NONE && typed == 0) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    call + ": The game has no key for character code " + charCode + ".");
            return false;
        }
        boolean repeat = charCode == testHeld;
        testHeld = release ? -1 : charCode;
        GrugOverlay.beginTestPress();
        if (screen instanceof GrugOwnedScreenHost) {
            // A mod screen's own key path: the focused field, then screen_key, then Escape. The
            // flags come from the test rather than from LWJGL's state, which a synthetic press
            // cannot write.
            ((GrugOwnedScreenHost) screen).pressKey((char) typed, key, ctrl, shift, alt, repeat);
        } else {
            key(screen, (char) typed, key, ctrl, shift, alt, repeat);
        }
        return GrugOverlay.testPressTaken();
    }

    /**
     * Test only: delivers one AltGr press of the character {@code charCode} types, with control and
     * alt held as Windows reports them, and answers whether the screen took it. The character is
     * the layout's own, so a field types it while a control chord is still left to the screen
     * (#1906).
     */
    public static boolean pressKeyAltgr(GuiScreen screen, int charCode) {
        return pressKey(
                "TestTickContext.press_screen_key_altgr",
                screen,
                charCode,
                true,
                false,
                true,
                false);
    }

    /**
     * Asks a mod screen's {@code screen_key} for one key or typed character and answers whether it
     * took it, recording the answer for {@code TestTickContext.press_screen_key}. The key and
     * character are decoded from this version's own numbering, the same way a real press is.
     */
    static boolean pressScreenKey(
            GrugOwnedScreenHost host,
            char character,
            int key,
            boolean ctrl,
            boolean shift,
            boolean alt,
            boolean repeat) {
        int code = GrugOverlay.keyCodeForName(Keyboard.getKeyName(key));
        if (code < 0) code = 0;
        int typed = GrugOverlay.characterCode(character);
        if (code == 0 && typed == 0) return false;
        boolean chord = typed > 0 ? GrugOverlay.characterEventIsChord(ctrl, alt) : ctrl;
        if (GrugOwnedScreens.keyScreen(host.model(), code, typed, chord, shift, repeat)) {
            GrugOverlay.noteTestPressTaken();
            return true;
        }
        return false;
    }

    /**
     * Delivers one Escape to the open screen: core asks its {@code screen_key} and then ends the
     * whole stack, so no host's copy of the screen decides which script hears the close. The typed
     * character is decoded from this version's numbering the way a real press is, and the flags are
     * the event's own so a held modifier still reaches the export.
     */
    static boolean escapeScreenKey(char character, boolean ctrl, boolean shift, boolean repeat) {
        int typed = GrugOverlay.characterCode(character);
        boolean chord = typed > 0 ? GrugOverlay.characterEventIsChord(ctrl, isAltDown()) : ctrl;
        return GrugOwnedScreens.escape(typed, chord, shift, repeat, GrugCore.getAdapter());
    }

    /**
     * Test only: puts one press into the game's own mouse queue and runs the screen's input loop.
     *
     * <p>This is the same loop a real press goes through, so it tests the input event as well as
     * the overlay: a press an overlay takes must be skipped by {@code handleMouseInput}, and a
     * press no overlay takes must still reach it.
     *
     * <p>A grug mod's own {@link GrugScreen} is not offered to the overlays, as {@link #eligible}
     * says, but a press on it still has to reach the screen: its container is the server's, so a
     * press is how a GUI test moves an item in it (#1094). The press is delivered and no overlay is
     * asked, which is the order a real press on that screen has too.
     */
    public static boolean clickThroughScreen(GuiScreen screen, int x, int y, int button) {
        GrugOverlay.beginTestPress();
        if (screen instanceof GrugOwnedScreenHost) {
            // The press and its release go into the game's own queue: the loop posts the
            // mouse hook, which leaves both to the screen, and the screen's mouseClicked reports
            // what it did. A release is what ends a slider drag, and a test's press is independent
            // of the one before it.
            appendMouseEvent(screen, x, y, button, true, 0);
            appendMouseEvent(screen, x, y, button, false, 0);
        } else {
            if (!(screen instanceof GuiContainer)) return false;
            forgetPreviousPress((GuiContainer) screen);
            appendMouseEvent(screen, x, y, button, true, 0);
            handleInput(screen);
            // A container sends a carried stack's click from the release. The release goes through
            // the mouse hook too, which takes the release of a press an overlay took.
            GuiScreen released = Minecraft.getMinecraft().currentScreen;
            if (released != null) {
                appendMouseEvent(released, x, y, button, false, 0);
                handleInput(released);
            }
            return GrugOverlay.testPressTaken();
        }
        handleInput(screen);
        return GrugOverlay.testPressTaken();
    }

    /**
     * Test only: releases one mouse button on a mod's own screen through the screen's own release
     * path, which is the method the game's input loop calls for a button it lets go of. The
     * version's own loop only reaches it for the left button, which is why a right release never
     * ends a drag here (#1909).
     */
    public static void releaseThroughScreen(GuiScreen screen, int x, int y, int button) {
        if (screen instanceof GrugOwnedScreenHost) {
            ((GrugOwnedScreenHost) screen).releaseMouse(x, y, button);
        }
    }

    /**
     * Test only: puts one wheel movement into the game's own mouse queue and runs the screen's
     * input loop, the same loop a real wheel goes through.
     */
    public static boolean scrollThroughScreen(GuiScreen screen, int x, int y, double delta) {
        if (eligible(screen) == null && !(screen instanceof GrugOwnedScreenHost)) return false;
        GrugOverlay.beginTestPress();
        appendMouseEvent(screen, x, y, -1, false, (int) Math.round(delta * WHEEL_NOTCH));
        handleInput(screen);
        return GrugOverlay.testPressTaken();
    }

    /**
     * A test's press is independent of the one before it, so it must not be read as the second half
     * of a double click, whose release gathers matching stacks instead of clicking (#1666). The
     * container's only long fields are times of earlier input, found by type so that no mapped name
     * is needed.
     */
    private static void forgetPreviousPress(GuiContainer container) {
        for (Field field : GuiContainer.class.getDeclaredFields()) {
            if (field.getType() != long.class || Modifier.isStatic(field.getModifiers())) continue;
            field.setAccessible(true);
            try {
                field.setLong(container, 0L);
            } catch (IllegalAccessException e) {
                throw Grug.fatal("a container's press time cannot be cleared: " + e);
            }
        }
    }

    /** The screen's own input loop, which reads the queued events. */
    private static void handleInput(GuiScreen screen) {
        try {
            screen.handleInput();
        } catch (IOException e) {
            throw Grug.fatal("the screen's input loop failed: " + e);
        }
    }

    /**
     * Appends one button event to LWJGL's read buffer, where the game's next input pass finds it.
     *
     * <p>LWJGL 2 has no public way to post a mouse event. The buffer is filled by {@code
     * Mouse.poll} and consumed by {@code Mouse.next}; adding an event at its limit before the
     * game's loop runs is the same bytes the native path would have written. The event has two
     * bytes, the absolute x and y, the wheel delta and the timestamp, because the screen has
     * ungrabbed the mouse.
     */
    private static void appendMouseEvent(
            GuiScreen screen, int x, int y, int button, boolean state, int wheel) {
        Minecraft minecraft = Minecraft.getMinecraft();
        // The screen maps the event back with the game's own integer division, so the window
        // coordinate is rounded up: an exact inverse puts the press on the pixel the test named
        // rather than the one to its left, which a one-pixel-wide widget needs (#2326).
        int rawX = rawPixel(x, screen.width, minecraft.displayWidth);
        int rawY = rawPixel(screen.height - y - 1, screen.height, minecraft.displayHeight);
        try {
            Field field = Mouse.class.getDeclaredField("readBuffer");
            field.setAccessible(true);
            ByteBuffer buffer = (ByteBuffer) field.get(null);
            if (Mouse.isGrabbed()) {
                throw new IllegalStateException(
                        "TestTickContext.click_screen: the mouse is grabbed, so a screen press"
                                + " cannot be synthesized.");
            }
            int start = buffer.limit();
            int readPosition = buffer.position();
            if (buffer.capacity() - start < Mouse.EVENT_SIZE) {
                throw new IllegalStateException(
                        "TestTickContext.click_screen: LWJGL's mouse event buffer is full.");
            }
            buffer.limit(buffer.capacity());
            buffer.position(start);
            buffer.put((byte) button);
            buffer.put((byte) (state ? 1 : 0));
            buffer.putInt(rawX);
            buffer.putInt(rawY);
            buffer.putInt(wheel);
            buffer.putLong(System.nanoTime());
            buffer.limit(buffer.position());
            buffer.position(readPosition);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(
                    "TestTickContext.click_screen: LWJGL's mouse event buffer cannot be reached.",
                    e);
        }
    }

    /**
     * The window coordinate whose division by the screen's own scale maps back to {@code pixel}
     * exactly, which is {@code pixel * displaySize / screenSize} rounded up because the screen
     * floors the reverse.
     */
    private static int rawPixel(int pixel, int screenSize, int displaySize) {
        return (pixel * displaySize + screenSize - 1) / screenSize;
    }

    /** The container screen an overlay may draw on, or null when this screen is not one. */
    private static GuiContainer eligible(GuiScreen screen) {
        if (!(screen instanceof GuiContainer)) return null;
        GuiContainer container = (GuiContainer) screen;
        if (container instanceof GrugScreen1122) return null;
        if (container.width <= 0 || container.height <= 0) return null;
        return container;
    }

    /**
     * The scaled mouse position, in the same pixels a screen's mouse handlers take. LWJGL counts y
     * from the bottom of the window, so it is flipped here the way {@code GuiScreen} flips it.
     *
     * <p>A test that parked the cursor for a capture is where the overlay must see the mouse; the
     * point is in window pixels and the screen's scaled size turns it into this one.
     */
    private static void readMouse(Minecraft minecraft, GuiScreen screen) {
        double[] parked =
                GrugRunWindow.parkedMousePosition(
                        minecraft.displayWidth,
                        minecraft.displayHeight,
                        screen.width,
                        screen.height);
        if (parked != null) {
            mouseX = (int) parked[0];
            mouseY = (int) parked[1];
            return;
        }
        mouseX = Mouse.getX() * screen.width / minecraft.displayWidth;
        mouseY = screen.height - Mouse.getY() * screen.height / minecraft.displayHeight - 1;
    }

    private static final GrugWorldKeys worldKeys = new GrugWorldKeys();

    /** One binding a mod declared, with the game binding registered for it. */
    private static final class DeclaredBinding {
        final String mod;
        final String id;
        final String label;
        final KeyBinding binding;

        DeclaredBinding(String mod, String id, String label, KeyBinding binding) {
            this.mod = mod;
            this.id = id;
            this.label = label;
            this.binding = binding;
        }
    }

    /**
     * One game binding per binding the mounted mods declare. Constructing it adds it to the game's
     * key list, so its press reaches {@link KeyBinding#isPressed()}; the class initializes after
     * every mod is mounted, so its member scope is known here.
     */
    private static final List<GrugMetadata.DeclaredKey> declaredKeys = GrugMetadata.declaredKeys();

    private static final List<DeclaredBinding> declaredBindings = new ArrayList<>();

    static {
        for (GrugMetadata.DeclaredKey declared : declaredKeys) {
            declaredBindings.add(
                    new DeclaredBinding(
                            declared.mod(),
                            declared.key().id(),
                            declared.label(),
                            new KeyBinding(
                                    declared.savedName(),
                                    // A binding with no default_key is registered with the
                                    // version's unbound key, which the Controls screen lists so
                                    // the player can bind it.
                                    declared.key().code() < 0
                                            ? Keyboard.KEY_NONE
                                            : keyIndex(declared.key().code()),
                                    "key.categories.misc")));
        }
    }

    private static boolean declaredKeysInstalled = false;

    /**
     * Appends the declared bindings to the game's own key list, which the Controls screen reads its
     * rows from and saves a rebind into, then reads the options file again so a key saved for one
     * of them is applied and the game's press lookup includes it. The vanilla array is built when
     * the game starts, after the mods load, so this waits for it and runs once.
     *
     * <p>The bindings are named by {@link GrugMetadata.DeclaredKey#savedName()}, which the Controls
     * screen would show as that name, so each is given its label as a translation before the screen
     * asks for it. The options file is migrated before it is read again: a rebind saved under the
     * label an older build registered gets a stable line here, which is the start-up that first
     * registers these bindings.
     */
    private static void installDeclaredKeys(Minecraft minecraft) {
        if (declaredKeysInstalled || minecraft.gameSettings == null) return;
        declaredKeysInstalled = true;
        List<KeyBinding> all = new ArrayList<>();
        for (KeyBinding binding : minecraft.gameSettings.keyBindings) all.add(binding);
        for (DeclaredBinding declared : declaredBindings) {
            if (!all.contains(declared.binding)) all.add(declared.binding);
            String line = declared.binding.getKeyDescription() + "=" + declared.label;
            LanguageMap.inject(new ByteArrayInputStream(line.getBytes(StandardCharsets.UTF_8)));
        }
        minecraft.gameSettings.keyBindings = all.toArray(new KeyBinding[all.size()]);
        GrugMetadata.migrateSavedKeys(new File(minecraft.gameDir, "options.txt"), declaredKeys);
        // GameSettings read the file when it was made, before these bindings were in its array, so
        // a rebind saved for one was skipped and the press lookup was rebuilt without it.
        minecraft.gameSettings.loadOptions();
    }

    /**
     * Whether the player has no screen open. A headless client is never the active window, so this
     * loader keeps a {@link GrugEmptyScreen} up instead of null (see its comment), and it counts as
     * no screen: the world is in view and the HUD is drawn under it.
     */
    private static boolean noScreen(Minecraft minecraft) {
        return minecraft.currentScreen == null
                || minecraft.currentScreen instanceof GrugEmptyScreen1122;
    }

    /**
     * Draws every overlay's HUD export after the game's own HUD, in the GUI's scaled pixels, while
     * no screen is open and F1 has not hidden the HUD. The patched {@code
     * GuiIngame.renderGameOverlay} calls it at each return, with the GUI's projection still set.
     */
    public static void drawHud() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.world == null || !noScreen(minecraft) || minecraft.gameSettings.hideGUI) {
            return;
        }
        ScaledResolution resolution = new ScaledResolution(minecraft);
        String testMod = GrugTestState.currentTestMod;
        // The game's HUD leaves lighting, the depth test and the blend state as its last element
        // wanted them, so the text pins what a glyph needs and puts the frame's state back.
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            for (GrugOverlayScripts.Script overlay : overlays()) {
                List<GrugWorldOverlay.Text> texts =
                        GrugWorldOverlay.hud(
                                overlay.entityHandle,
                                overlay.hudFnId,
                                resolution.getScaledWidth(),
                                resolution.getScaledHeight());
                for (GrugWorldOverlay.Text text : texts) {
                    minecraft.fontRenderer.drawStringWithShadow(
                            GrugLegacyText.supported(
                                    text.text(), GrugLegacyText.COLOURS_AND_STYLES),
                            (int) text.x(),
                            (int) text.y(),
                            0xFF000000 | text.rgb());
                }
                if (!texts.isEmpty() && overlay.mod.equals(testMod)) {
                    GrugWorldOverlay.noteDrawn();
                }
            }
        } finally {
            GL11.glPopAttrib();
        }
    }

    /**
     * Draws every overlay's world export as lines, depth-tested against the level. The patched
     * {@code EntityRenderer.renderRainSnow} calls it with the partial tick, after the level and its
     * entities and before the clouds and the hand, with the camera's model-view matrix set, so the
     * vertices are camera-relative.
     */
    public static void drawWorld(double partialTick) {
        Minecraft minecraft = Minecraft.getMinecraft();
        Entity view = minecraft.getRenderViewEntity();
        if (minecraft.world == null || view == null) return;
        double cameraX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTick;
        // The world is drawn about the view entity's feet, and its camera is an eye height above.
        double originY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTick;
        double cameraY = originY + view.getEyeHeight();
        double cameraZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTick;
        Entity feet = minecraft.player == null ? view : minecraft.player;
        double feetX = feet.posX;
        double feetY = feet.getEntityBoundingBox().minY;
        double feetZ = feet.posZ;
        String testMod = GrugTestState.currentTestMod;
        for (GrugOverlayScripts.Script overlay : overlays()) {
            List<GrugWorldOverlay.Line> lines =
                    GrugWorldOverlay.world(
                            overlay.entityHandle,
                            overlay.worldFnId,
                            partialTick,
                            cameraX,
                            cameraY,
                            cameraZ,
                            feetX,
                            feetY,
                            feetZ,
                            overlay.mod);
            List<GrugWorldOverlay.Triangle> triangles = GrugWorldOverlay.lastTriangles();
            if (lines.isEmpty() && triangles.isEmpty()) continue;
            if (overlay.mod.equals(testMod)) {
                GrugWorldOverlay.noteDrawn();
            }
            boolean texture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
            boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
            boolean fog = GL11.glIsEnabled(GL11.GL_FOG);
            boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
            boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
            boolean depthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
            boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
            int blendSrc = GL11.glGetInteger(GL11.GL_BLEND_SRC);
            int blendDst = GL11.glGetInteger(GL11.GL_BLEND_DST);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glLineWidth(2.0F);
            // The export's own depth test wraps the whole of its geometry, as the reference toggles
            // GL_DEPTH_TEST around a shape set's buffer; the game's value comes back in the
            // finally.
            if (GrugWorldOverlay.depthTest()) {
                GL11.glEnable(GL11.GL_DEPTH_TEST);
            } else {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
            }
            try {
                GL11.glBegin(GL11.GL_LINES);
                for (GrugWorldOverlay.Line line : lines) {
                    int rgb = line.rgb();
                    GL11.glColor4f(
                            ((rgb >> 16) & 0xFF) / 255.0F,
                            ((rgb >> 8) & 0xFF) / 255.0F,
                            (rgb & 0xFF) / 255.0F,
                            1.0F);
                    GL11.glVertex3f(
                            (float) (line.x1() - cameraX),
                            (float) (line.y1() - originY),
                            (float) (line.z1() - cameraZ));
                    GL11.glVertex3f(
                            (float) (line.x2() - cameraX),
                            (float) (line.y2() - originY),
                            (float) (line.z2() - cameraZ));
                }
                GL11.glEnd();
                drawTriangles(triangles, cameraX, originY, cameraZ);
            } finally {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glLineWidth(1.0F);
                GL11.glBlendFunc(blendSrc, blendDst);
                GL11.glDepthMask(depthMask);
                if (depthTest) {
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                } else {
                    GL11.glDisable(GL11.GL_DEPTH_TEST);
                }
                if (cull) GL11.glEnable(GL11.GL_CULL_FACE);
                if (blend) {
                    GL11.glEnable(GL11.GL_BLEND);
                } else {
                    GL11.glDisable(GL11.GL_BLEND);
                }
                if (fog) GL11.glEnable(GL11.GL_FOG);
                if (lighting) GL11.glEnable(GL11.GL_LIGHTING);
                if (texture) GL11.glEnable(GL11.GL_TEXTURE_2D);
            }
        }
    }

    /**
     * Draws the world pass's translucent triangles after its lines. Blending is on and the depth
     * mask is off, so the terrain in front still hides a triangle but two translucent shells do not
     * hide each other and their order does not matter, and culling is off so the inside of a closed
     * shape is drawn when the camera is in it.
     */
    private static void drawTriangles(
            List<GrugWorldOverlay.Triangle> triangles,
            double cameraX,
            double originY,
            double cameraZ) {
        if (triangles.isEmpty()) return;
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDepthMask(false);
        GL11.glBegin(GL11.GL_TRIANGLES);
        for (GrugWorldOverlay.Triangle triangle : triangles) {
            int argb = triangle.argb();
            GL11.glColor4f(
                    ((argb >> 16) & 0xFF) / 255.0F,
                    ((argb >> 8) & 0xFF) / 255.0F,
                    (argb & 0xFF) / 255.0F,
                    ((argb >>> 24) & 0xFF) / 255.0F);
            for (int corner = 0; corner < 3; corner++) {
                GL11.glVertex3f(
                        (float) (triangle.corner(corner, 0) - cameraX),
                        (float) (triangle.corner(corner, 1) - originY),
                        (float) (triangle.corner(corner, 2) - cameraZ));
            }
        }
        GL11.glEnd();
    }

    /**
     * Polls the letter and digit keys once per client tick and asks the overlays' world_key export
     * about each fresh press made with no screen open. A key held across ticks, or through a
     * screen, fires once at most.
     */
    public static void pollWorldKeys(Minecraft minecraft) {
        installDeclaredKeys(minecraft);
        // The state is recorded on every poll, with no world loaded too, so a key still held when a
        // world loads is not taken for a fresh press; only the delivery waits for a world.
        boolean open = noScreen(minecraft) && minecraft.world != null;
        for (int code = '0'; code <= 'Z'; code++) {
            if (!GrugWorldKeys.tracked(code)) continue;
            int key = Keyboard.getKeyIndex(String.valueOf((char) code));
            boolean down = key != Keyboard.KEY_NONE && Keyboard.isKeyDown(key);
            if (worldKeys.deliver(code, down, open)) {
                deliverWorldKey(
                        code,
                        Keyboard.isKeyDown(Keyboard.KEY_LCONTROL)
                                || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL));
            }
        }
        for (DeclaredBinding declared : declaredBindings) {
            // Drained even when no overlay answers, so a press is never left to fire later. An
            // unbound binding (KEY_NONE) is not held by any real key, so it is never asked for a
            // press and the Controls screen's unbound row cannot fire the mod.
            GrugWorldOverlay.queuedBinding(
                    GrugOverlayScripts.bindingScripts(declared.mod),
                    declared.mod,
                    declared.id,
                    () ->
                            declared.binding.getKeyCode() != Keyboard.KEY_NONE
                                    && declared.binding.isPressed(),
                    open);
        }
    }

    private static void deliverWorldKey(int code, boolean ctrl) {
        for (GrugOverlayScripts.Script overlay : overlays()) {
            GrugWorldOverlay.key(overlay.entityHandle, overlay.worldKeyFnId, code, ctrl);
        }
    }

    /**
     * Test only: delivers one press of the key whose character code is {@code code} to the running
     * test's mod alone, so a key another mod binds by default cannot change that mod's state
     * (#1873).
     */
    public static void pressWorldKey(int code, boolean ctrl) {
        GrugWorldOverlay.clearDrawn();
        GrugWorldOverlay.pressForTest(overlays(), GrugTestState.currentTestMod, code, ctrl);
    }
}
