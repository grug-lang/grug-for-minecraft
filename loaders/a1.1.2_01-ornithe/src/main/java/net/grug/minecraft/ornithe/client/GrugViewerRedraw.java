package net.grug.minecraft.ornithe.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.grug.GrugStore;
import net.grug.minecraft.ornithe.OrnitheAdapter;
import net.minecraft.client.Minecraft;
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
public final class GrugViewerRedraw {
    private static final Set<List<Integer>> ASKED = new HashSet<>();

    private static String drawnFor = "";

    private GrugViewerRedraw() {}

    public static void asked(int x, int y, int z) {
        ASKED.add(Arrays.asList(x, y, z));
    }

    public static void tick(Minecraft minecraft) {
        if (ASKED.isEmpty() || minecraft.world == null || minecraft.player == null) {
            return;
        }
        String hotbar = hotbar(minecraft);
        if (hotbar.equals(drawnFor)) {
            return;
        }
        drawnFor = hotbar;
        // A capture waits for the chunks these rebuild.
        ((OrnitheAdapter) GrugCore.getAdapter()).noteRenderBusy();
        for (List<Integer> at : new ArrayList<>(ASKED)) {
            minecraft.world.notifyBlockChanged(at.get(0), at.get(1), at.get(2));
        }
    }

    private static String hotbar(Minecraft minecraft) {
        GrugStacks stacks = GrugCore.getAdapter().stacks();
        StringBuilder text = new StringBuilder();
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = minecraft.player.inventory.items[slot];
            if (stack != null) {
                text.append(slot).append(':').append(stack.id).append(',').append(stack.size);
                text.append(',').append(stack.metadata).append(',');
                text.append(GrugStore.signature(stacks.dataId(stack)));
            }
            text.append('|');
        }
        return text.toString();
    }
}
