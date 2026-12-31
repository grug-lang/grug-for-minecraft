package net.grug.minecraft.forge1710.client;

import net.grug.minecraft.grug.Grug;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The messages of a grug screen's own channel. A dedicated server loads this class, so what sends a
 * press is {@link GrugScreenPress1710}.
 */
public final class GrugScreenMessages1710 {
    /** A server's message opens a block's screen. */
    public static final int BLOCK = 0;

    /** A server's message opens an item's screen. */
    public static final int ITEM = 1;

    /** A server's message carries the rows of a screen's views. */
    public static final int VIEWS = 2;

    /** Presses made in singleplayer, which the integrated server's own thread has to run. */
    static final Queue<Runnable> PRESSES = new ConcurrentLinkedQueue<Runnable>();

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

    static void apply(EntityPlayerMP player, int windowId, String press, boolean shift) {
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
