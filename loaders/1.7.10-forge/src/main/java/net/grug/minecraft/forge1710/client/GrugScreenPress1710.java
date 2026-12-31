package net.grug.minecraft.forge1710.client;

import io.netty.buffer.Unpooled;

import net.grug.minecraft.forge1710.control.GrugChannel1710;
import net.grug.minecraft.grug.Grug;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.client.C17PacketCustomPayload;
import net.minecraft.server.MinecraftServer;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** The client's half of a screen's presses. */
final class GrugScreenPress1710 {
    private GrugScreenPress1710() {}

    /**
     * Presses on the screen's container on the server: queued for the integrated server in
     * singleplayer, and sent in a message to a dedicated server.
     */
    static void press(int windowId, String press, boolean shift) {
        Minecraft minecraft = Minecraft.getMinecraft();
        MinecraftServer server = minecraft.getIntegratedServer();
        if (server != null) {
            String name = minecraft.thePlayer.getCommandSenderName();
            GrugScreenMessages1710.PRESSES.add(
                    () -> {
                        EntityPlayerMP player =
                                server.getConfigurationManager().getPlayerByUsername(name);
                        if (player != null)
                            GrugScreenMessages1710.apply(player, windowId, press, shift);
                    });
            return;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(windowId);
            out.writeBoolean(shift);
            out.writeUTF(press);
        } catch (IOException e) {
            throw Grug.fatal("cannot write a screen press", e);
        }
        minecraft.thePlayer.sendQueue.addToSendQueue(
                new C17PacketCustomPayload(
                        GrugChannel1710.SCREEN, Unpooled.wrappedBuffer(bytes.toByteArray())));
    }
}
