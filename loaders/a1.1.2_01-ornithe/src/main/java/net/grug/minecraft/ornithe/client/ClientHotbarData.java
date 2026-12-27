package net.grug.minecraft.ornithe.client;

import net.grug.minecraft.core.GrugControlClient;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.GrugStackData;
import net.grug.minecraft.ornithe.gui.GrugHotbarDataPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;

/**
 * Puts the hotbar stack data a server sent on this client's own stacks (#2439). The server's next
 * inventory packet replaces those stacks with ones without data, so it is put back every tick.
 */
@GrugGenerated("client glue: only a joined client receives the packet")
public final class ClientHotbarData {
    private static volatile Sent sent = null;

    private ClientHotbarData() {}

    public static void install() {
        GrugHotbarDataPacket.clientHandler =
                (itemIds, dataIds, bags) -> sent = new Sent(itemIds, dataIds, bags);
    }

    /** Called once a client tick, on the thread that draws. */
    public static void apply(Minecraft minecraft) {
        Sent latest = sent;
        if (latest == null || minecraft.player == null || !GrugControlClient.runActiveHere()) {
            return;
        }
        if (!latest.loaded) {
            latest.loaded = true;
            for (int slot = 0; slot < GrugHotbarDataPacket.SLOTS; slot++) {
                if (latest.dataIds[slot] != null) {
                    GrugHotbarDataPacket.load(latest.dataIds[slot], latest.bags[slot]);
                }
            }
        }
        for (int slot = 0; slot < GrugHotbarDataPacket.SLOTS; slot++) {
            ItemStack stack = minecraft.player.inventory.items[slot];
            if (stack != null) {
                boolean same = latest.dataIds[slot] != null && latest.itemIds[slot] == stack.id;
                GrugStackData.of(stack).grug$setDataId(same ? latest.dataIds[slot] : null);
            }
        }
    }

    @GrugGenerated("client glue: only a joined client receives the packet")
    private static final class Sent {
        final int[] itemIds;
        final String[] dataIds;
        final byte[][] bags;
        boolean loaded;

        Sent(int[] itemIds, String[] dataIds, byte[][] bags) {
            this.itemIds = itemIds;
            this.dataIds = dataIds;
            this.bags = bags;
        }
    }
}
