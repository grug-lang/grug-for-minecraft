package net.grug.minecraft.ornithe.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugRunWindow;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.GrugItemViews;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.grug.minecraft.ornithe.item.GrugItem;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.inventory.menu.InventoryMenuSlot;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;

import org.lwjgl.opengl.GL11;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws what a grug item's {@code item_icon()} and {@code tooltip()} exports answer. Alpha has no
 * item tooltips of its own, so only a stack whose export adds something shows one. Client only.
 */
public final class GrugItemViewDraw {
    /** How long one answer is drawn from before the export is asked again: two ticks. */
    private static final long KEPT_NANOS = 100_000_000L;

    private static final class Answer {
        long at;
        int id;
        int damage;
        GrugItemViews.Icon icon;
        GrugItemViews.Tooltip tooltip;
    }

    /** An {@code ItemStack} has no {@code equals}, so each stack keeps its own answer. */
    private static final Map<ItemStack, Answer> ANSWERS = new WeakHashMap<>();

    private static final ItemRenderer RENDERER = new ItemRenderer();

    /** Whether a layer is being drawn, so that an item layer draws that item as the game does. */
    private static boolean drawingLayer = false;

    private GrugItemViewDraw() {}

    private static Answer answer(ItemStack stack) {
        if (stack == null
                || stack.id < 0
                || stack.id >= Item.BY_ID.length
                || !(Item.BY_ID[stack.id] instanceof GrugItem)) {
            return null;
        }
        Answer answer = ANSWERS.get(stack);
        long now = System.nanoTime();
        if (answer == null
                || now - answer.at > KEPT_NANOS
                || answer.id != stack.id
                || answer.damage != stack.metadata) {
            answer = new Answer();
            answer.at = now;
            answer.id = stack.id;
            answer.damage = stack.metadata;
            answer.icon = GrugItemViews.icon(stack);
            answer.tooltip = GrugItemViews.tooltip(stack);
            ANSWERS.put(stack, answer);
        }
        return answer;
    }

    /** Draws the stack's layers in a slot, answering false when it keeps the game's own icon. */
    public static boolean drawIcon(ItemStack stack, int x, int y) {
        if (drawingLayer) return false;
        Answer answer = answer(stack);
        if (answer == null || answer.icon.layers.isEmpty()) return false;
        drawingLayer = true;
        try {
            for (String layer : answer.icon.layers) {
                drawLayer(layer, x, y);
            }
        } finally {
            drawingLayer = false;
            // The shared item renderer mixin may have marked the GUI draw this one replaces.
            GrugModelRenderer.drawingGuiItem = false;
        }
        return true;
    }

    /**
     * One line of {@link GrugItemViews.Icon}: {@code texture.png#rrggbb}, {@code item#damage}, or
     * {@code item#damage box} followed by the box's two corners.
     */
    private static void drawLayer(String layer, int x, int y) {
        int hash = layer.indexOf('#');
        String name = layer.substring(0, hash);
        String[] rest = layer.substring(hash + 1).split(" ");
        if (name.endsWith(".png")) {
            drawTexture(name, Integer.parseInt(rest[0], 16), x, y);
            return;
        }
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        for (int index = 0; index < adapter.listedItemCount(); index++) {
            Object item = adapter.listedItemByIndex(index);
            if (!name.equals(adapter.itemName(item))) continue;
            ItemStack drawn = new ItemStack((Item) item, 1);
            drawn.metadata = Integer.parseInt(rest[0]);
            Block block = drawn.id < Block.BY_ID.length ? Block.BY_ID[drawn.id] : null;
            if (rest.length == 1 || block == null) {
                drawItem(drawn, x, y);
                return;
            }
            try {
                block.setShape(
                        Float.parseFloat(rest[2]),
                        Float.parseFloat(rest[3]),
                        Float.parseFloat(rest[4]),
                        Float.parseFloat(rest[5]),
                        Float.parseFloat(rest[6]),
                        Float.parseFloat(rest[7]));
                drawItem(drawn, x, y);
            } finally {
                block.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
            }
            return;
        }
    }

    private static void drawItem(ItemStack stack, int x, int y) {
        Minecraft minecraft = MinecraftInstance.get();
        RENDERER.renderGuiItem(minecraft.textRenderer, minecraft.textureManager, stack, x, y);
    }

    private static void drawTexture(String path, int rgb, int x, int y) {
        int id = GrugOverlayHost.textureId(relativeToMods(path));
        if (id < 0) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(
                    (rgb >> 16 & 255) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F, 1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2d(0, 1);
            GL11.glVertex2d(x, y + 16);
            GL11.glTexCoord2d(1, 1);
            GL11.glVertex2d(x + 16, y + 16);
            GL11.glTexCoord2d(1, 0);
            GL11.glVertex2d(x + 16, y);
            GL11.glTexCoord2d(0, 0);
            GL11.glVertex2d(x, y);
            GL11.glEnd();
        } finally {
            GL11.glPopAttrib();
        }
    }

    /** The path under the mods directory of a texture a script named, as the host resolves it. */
    private static String relativeToMods(String texture) {
        File mods = GrugCore.getAdapter().getGrugModsDirectory();
        File file = GrugResourceIndex.assetsPath(mods, texture);
        return mods.toPath().relativize(file.toPath()).toString();
    }

    /** Draws the bar a tooltip set, where the game draws a tool's damage. */
    public static void drawBar(ItemStack stack, int x, int y) {
        Answer answer = answer(stack);
        if (answer == null || answer.tooltip.bar < 0) return;
        int width = (int) Math.round(answer.tooltip.bar * 13);
        int colour = (int) Math.round(answer.tooltip.bar * 255);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            drawRect(x + 2, y + 13, 13, 2, 0x000000);
            drawRect(x + 2, y + 13, width, 1, (255 - colour) << 16 | colour << 8);
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static void drawRect(int x, int y, int width, int height, int rgb) {
        GL11.glColor4f(
                (rgb >> 16 & 255) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F, 1);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glVertex2d(x, y);
        GL11.glVertex2d(x, y + height);
        GL11.glVertex2d(x + width, y + height);
        GL11.glVertex2d(x + width, y);
        GL11.glEnd();
    }

    /**
     * Draws the tooltip of the slot under the pointer, unless the player is carrying a stack. The
     * screen passes its own slots and its panel's corner.
     */
    public static void drawTooltip(
            List<?> slots, int left, int top, int mouseX, int mouseY, int width, int height) {
        Minecraft minecraft = MinecraftInstance.get();
        if (minecraft.player == null || minecraft.player.inventory.cursorItem != null) return;
        double[] parked =
                GrugRunWindow.parkedMousePosition(minecraft.width, minecraft.height, width, height);
        if (parked != null) {
            mouseX = (int) parked[0];
            mouseY = (int) parked[1];
        }
        for (Object entry : slots) {
            InventoryMenuSlot slot = (InventoryMenuSlot) entry;
            if (mouseX < left + slot.x
                    || mouseX >= left + slot.x + 16
                    || mouseY < top + slot.y
                    || mouseY >= top + slot.y + 16) {
                continue;
            }
            List<String> lines = lines(slot.getItem());
            if (lines != null) drawLines(minecraft, lines, mouseX, mouseY);
            return;
        }
    }

    /** The name and lines the stack's tooltip shows, or null when it adds nothing. */
    private static List<String> lines(ItemStack stack) {
        Answer answer = answer(stack);
        if (answer == null
                || answer.tooltip.lines.isEmpty() && answer.tooltip.nameSuffix.length() == 0) {
            return null;
        }
        String name = GrugCore.getAdapter().itemDisplayName(Item.BY_ID[stack.id]);
        List<String> lines = new ArrayList<>();
        lines.add((name == null ? "" : name) + answer.tooltip.nameSuffix);
        lines.addAll(answer.tooltip.lines);
        return lines;
    }

    private static void drawLines(Minecraft minecraft, List<String> lines, int x, int y) {
        int width = 0;
        for (String line : lines) {
            width = Math.max(width, minecraft.textRenderer.getWidth(line));
        }
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            drawRect(x + 9, y - 15, width + 6, lines.size() * 10 + 4, 0x100010);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            for (int line = 0; line < lines.size(); line++) {
                minecraft.textRenderer.drawWithShadow(
                        lines.get(line), x + 12, y - 12 + line * 10, 0xFFFFFF);
            }
        } finally {
            GL11.glPopAttrib();
        }
    }
}
