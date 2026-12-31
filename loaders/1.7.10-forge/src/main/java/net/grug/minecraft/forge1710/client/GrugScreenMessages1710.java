package net.grug.minecraft.forge1710.client;

import io.netty.buffer.Unpooled;

import net.grug.minecraft.forge1710.control.GrugChannel1710;
import net.grug.minecraft.grug.Grug;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.client.C17PacketCustomPayload;
import net.minecraft.server.MinecraftServer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/** The messages of a grug screen's own channel. */
public final class GrugScreenMessages1710 {
    /** A server's message opens a block's screen. */
    public static final int BLOCK = 0;

    /** A server's message opens an item's screen. */
    public static final int ITEM = 1;

    /** A server's message carries the rows of a screen's views. */
    public static final int VIEWS = 2;

    /** Presses made in singleplayer, which the integrated server's own thread has to run. */
    private static final Queue<Runnable> PRESSES = new ConcurrentLinkedQueue<Runnable>();

    /** A server's message carries the rows one stack's data id holds. */
    public static final int BAG = 3;

    private GrugScreenMessages1710() {}

    /** Runs the queued presses, on the integrated server's thread. */
    public static void runPresses() {
        Runnable press;
        while ((press = PRESSES.poll()) != null) {
            press.run();
        }
    }

    /**
     * Presses on the screen's container on the server: queued for the integrated server in
     * singleplayer, and sent in a message to a dedicated server.
     */
    static void press(int windowId, String press, boolean shift) {
        Minecraft minecraft = Minecraft.getMinecraft();
        MinecraftServer server = minecraft.getIntegratedServer();
        if (server != null) {
            String name = minecraft.thePlayer.getCommandSenderName();
            PRESSES.add(
                    () -> {
                        EntityPlayerMP player =
                                server.getConfigurationManager().getPlayerByUsername(name);
                        if (player != null) apply(player, windowId, press, shift);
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

    /** Takes a joined client's press on the server. */
    public static void pressed(EntityPlayerMP player, byte[] data) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            int windowId = in.readInt();
            boolean shift = in.readBoolean();
            apply(player, windowId, in.readUTF(), shift);
        } catch (IOException e) {
            throw Grug.fatal("cannot read a screen press", e);
        }
    }

    private static void apply(EntityPlayerMP player, int windowId, String press, boolean shift) {
        if (player.openContainer instanceof GrugContainer1710
                && player.openContainer.windowId == windowId) {
            ((GrugContainer1710) player.openContainer).press(press, shift);
        }
    }

    /** Takes the view rows a server sent, when they are for the screen still open. */
    public static void readViews(EntityPlayer player, int windowId, DataInputStream in)
            throws IOException {
        if (player.openContainer instanceof GrugContainer1710
                && player.openContainer.windowId == windowId) {
            ((GrugContainer1710) player.openContainer).readViews(in);
        }
    }
}
