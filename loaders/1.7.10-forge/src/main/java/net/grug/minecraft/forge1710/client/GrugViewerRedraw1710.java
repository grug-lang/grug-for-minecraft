package net.grug.minecraft.forge1710.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.grug.GrugStore;
import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Redraws the blocks whose render asked who is looking once that player's hotbar stacks or their
 * data change.
 */
public final class GrugViewerRedraw1710 {
    private static final Set<List<Integer>> ASKED = new HashSet<List<Integer>>();

    private static String drawnFor = "";

    private GrugViewerRedraw1710() {}

    static void asked(int x, int y, int z) {
        ASKED.add(Arrays.asList(x, y, z));
    }

    public static void tick(Minecraft minecraft) {
        if (ASKED.isEmpty() || minecraft.theWorld == null || minecraft.thePlayer == null) {
            return;
        }
        String hotbar = hotbar(minecraft);
        if (hotbar.equals(drawnFor)) {
            return;
        }
        drawnFor = hotbar;
        for (List<Integer> at : new ArrayList<List<Integer>>(ASKED)) {
            minecraft.theWorld.markBlockForUpdate(at.get(0), at.get(1), at.get(2));
        }
    }

    private static String hotbar(Minecraft minecraft) {
        GrugStacks stacks = GrugCore.getAdapter().stacks();
        StringBuilder text = new StringBuilder();
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = minecraft.thePlayer.inventory.mainInventory[slot];
            if (stack != null) {
                text.append(slot).append(':').append(Item.getIdFromItem(stack.getItem()));
                text.append(',').append(stack.stackSize);
                text.append(',').append(stack.getMetadata()).append(',');
                text.append(GrugStore.signature(stacks.dataId(stack)));
            }
            text.append('|');
        }
        return text.toString();
    }
}
