package net.grug.minecraft.forge1122;

import io.netty.buffer.Unpooled;

import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLEventChannel;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.concurrent.FutureTask;

/**
 * Makes a test's click apply before the next runner tick (#1094, #1393). The client sends the click
 * to the integrated server over netty, so a server tick can start before the packet arrives. A
 * marker is sent behind it on the same connection: once the marker is here, the click in front of
 * it is in the server's task queue, which is then run.
 */
@GrugGenerated("network plumbing between a real client and its integrated server")
public final class GrugClickBarrier1122 {

    private static final String CHANNEL = "grugclick";

    private static final Logger LOGGER = LogManager.getLogger("grug");

    private static final Object LOCK = new Object();

    private static FMLEventChannel channel;
    private static int sent;
    private static int arrived;
    private static int applied;

    private GrugClickBarrier1122() {}

    /** Registers the channel with FML, from the layer's start. */
    static void install() {
        channel = NetworkRegistry.INSTANCE.newEventDrivenChannel(CHANNEL);
        channel.register(new GrugClickBarrier1122());
    }

    /** Sends the marker, from the client thread, after the click it follows. */
    static void follow() {
        synchronized (LOCK) {
            sent++;
        }
        channel.sendToServer(
                new FMLProxyPacket(new PacketBuffer(Unpooled.buffer(1).writeByte(0)), CHANNEL));
    }

    /** Whether a click was sent that the server has not been made to apply yet. */
    static boolean pending() {
        synchronized (LOCK) {
            return sent > applied;
        }
    }

    /** Runs on the network thread, after the game has queued the click that came before. */
    @SubscribeEvent
    public void onServerPacket(FMLNetworkEvent.ServerCustomPacketEvent event) {
        synchronized (LOCK) {
            arrived++;
            LOCK.notifyAll();
        }
    }

    /**
     * From the server thread: waits for every marker sent, then runs what was queued. Answers false
     * when the wait was interrupted, so the runner must not tick: its click is not applied yet. A
     * marker that never comes crashes the game, since every later read would be of a world the
     * click has not reached.
     */
    static boolean apply() {
        synchronized (LOCK) {
            // A marker that has arrived may still have its click queued, so that is drained too.
            if (applied >= sent) return true;
            long deadline = System.currentTimeMillis() + 5000L;
            while (arrived < sent) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0) {
                    throw Grug.fatal("A test's click did not reach the server in 5 seconds.");
                }
                try {
                    LOCK.wait(left);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
            applied = sent;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        synchronized (server.futureTaskQueue) {
            while (!server.futureTaskQueue.isEmpty()) {
                FutureTask<?> task = server.futureTaskQueue.poll();
                Util.runTask(task, LOGGER);
            }
        }
        return true;
    }
}
