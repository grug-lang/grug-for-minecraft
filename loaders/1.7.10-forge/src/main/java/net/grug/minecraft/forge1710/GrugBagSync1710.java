package net.grug.minecraft.forge1710;

import io.netty.buffer.Unpooled;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.forge1710.client.GrugScreenMessages1710;
import net.grug.minecraft.forge1710.control.GrugChannel1710;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugStore;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S3FPacketCustomPayload;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Sends a joined client the rows of the stack data it draws from (#2439): the stacks of its
 * player's inventory and of the open container, whenever their rows change.
 */
@GrugGenerated("only the multiplayer job joins a server, and the gate does not count it")
final class GrugBagSync1710 {
    private static final Map<EntityPlayerMP, Map<String, byte[]>> SENT =
            new WeakHashMap<EntityPlayerMP, Map<String, byte[]>>();

    private GrugBagSync1710() {}

    static void tick(EntityPlayerMP player) {
        for (ItemStack stack : player.inventory.mainInventory) {
            send(player, stack);
        }
        for (Object slot : player.openContainer.inventorySlots) {
            send(player, ((Slot) slot).getStack());
        }
    }

    private static void send(EntityPlayerMP player, ItemStack stack) {
        if (stack == null) return;
        String id = GrugCore.getAdapter().stacks().dataId(stack);
        if (id == null || id.length() == 0) return;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(GrugScreenMessages1710.BAG);
            out.writeUTF(id);
            GrugStore.writeBag(id, out);
        } catch (IOException e) {
            throw Grug.fatal("cannot write a stack's data", e);
        }
        Map<String, byte[]> sent = SENT.get(player);
        if (sent == null) {
            sent = new HashMap<String, byte[]>();
            SENT.put(player, sent);
        }
        byte[] message = bytes.toByteArray();
        if (Arrays.equals(message, sent.get(id))) return;
        sent.put(id, message);
        player.playerNetServerHandler.sendPacket(
                new S3FPacketCustomPayload(
                        GrugChannel1710.SCREEN, Unpooled.wrappedBuffer(message)));
    }
}
