package net.grug.minecraft.forge1122.control;

import io.netty.buffer.Unpooled;

import net.grug.minecraft.core.GrugControlFaults;
import net.grug.minecraft.core.GrugControlServer;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugLinkArms;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Util;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.FutureTask;

/**
 * The dedicated server's end of the test control channel (#1040, #3168). A connection is the sender
 * core knows: its player is looked up each time, since a respawn gives a connection a new player.
 */
@GrugGenerated(
        "the server end of a joined client's channel: only the multiplayer job runs it, and every"
                + " decision in it lives in core's GrugControlServer")
public final class GrugControl1122 {
    /** Under the client's 30 s read timeout, since a frozen server sends nothing. */
    static final long DEFAULT_TIMEOUT_MILLIS = 20_000;

    private static final Map<NetworkManager, NetHandlerPlayServer> CONNECTIONS =
            new ConcurrentHashMap<NetworkManager, NetHandlerPlayServer>();

    private static final Queue<Runnable> TASKS = new ConcurrentLinkedQueue<Runnable>();

    private static GrugControlServer server;

    private static final Logger LOGGER = LogManager.getLogger("grug");

    private GrugControl1122() {}

    public static void install() {
        MinecraftForge.EVENT_BUS.register(new GrugControl1122());
    }

    public static synchronized GrugControlServer server() {
        if (server == null) {
            server =
                    new GrugControlServer(
                            new ForgeLink(),
                            GrugControlFaults.intFromEnv(
                                    "GRUG_CI_CONTROL_TIMEOUT_MILLIS",
                                    (int) DEFAULT_TIMEOUT_MILLIS));
        }
        return server;
    }

    /** The player of a connection that is still open, or null. */
    public static EntityPlayerMP playerOf(Object sender) {
        if (sender == null) {
            return null;
        }
        NetworkManager manager = (NetworkManager) sender;
        NetHandlerPlayServer handler = CONNECTIONS.get(manager);
        return handler == null || !manager.isChannelOpen() ? null : handler.player;
    }

    public static EntityPlayerMP starterPlayer() {
        return playerOf(server().starter());
    }

    /** Runs what the channel asked to run on the server thread. */
    public static void runTasks() {
        Runnable task;
        while ((task = TASKS.poll()) != null) {
            task.run();
        }
    }

    /** Sends the clients what the server's world holds now: its own tick does not run in a call. */
    public static void flushWorld() {
        MinecraftServer minecraft = FMLCommonHandler.instance().getMinecraftServerInstance();
        for (WorldServer world : minecraft.worlds) {
            world.getPlayerChunkMap().tick();
            world.getEntityTracker().tick();
        }
        for (EntityPlayerMP player : minecraft.getPlayerList().getPlayers()) {
            player.inventoryContainer.detectAndSendChanges();
            player.openContainer.detectAndSendChanges();
        }
        GrugSavedDataSync.flush();
    }

    /** Runs the packets the game has queued for its own thread, the joined client's among them. */
    private static void runQueuedPackets() {
        MinecraftServer minecraft = FMLCommonHandler.instance().getMinecraftServerInstance();
        synchronized (minecraft.futureTaskQueue) {
            while (!minecraft.futureTaskQueue.isEmpty()) {
                FutureTask<?> task = minecraft.futureTaskQueue.poll();
                Util.runTask(task, LOGGER);
            }
        }
    }

    @SubscribeEvent
    public void onConnect(FMLNetworkEvent.ServerConnectionFromClientEvent event) {
        if (event.isLocal()) {
            return;
        }
        final NetworkManager manager = event.getManager();
        CONNECTIONS.put(manager, (NetHandlerPlayServer) event.getHandler());
        GrugChannel1122.install(
                manager,
                new GrugChannel1122.Inbound() {
                    @Override
                    public boolean onRead(String channel, byte[] data) {
                        return server().onRead(manager, data);
                    }

                    @Override
                    public void schedule(String channel, byte[] data) {
                        FMLCommonHandler.instance()
                                .getMinecraftServerInstance()
                                .addScheduledTask(() -> server().onMessage(manager, data));
                    }
                });
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ServerDisconnectionFromClientEvent event) {
        server().onDisconnect(event.getManager());
        CONNECTIONS.remove(event.getManager());
    }

    private static final class ForgeLink implements GrugControlServer.Link {
        @Override
        public boolean sendToStarter(Object starter, byte[] message) {
            EntityPlayerMP player = playerOf(starter);
            if (player == null) {
                return false;
            }
            player.connection.sendPacket(
                    new SPacketCustomPayload(
                            GrugChannel1122.CONTROL,
                            new PacketBuffer(Unpooled.wrappedBuffer(message))));
            return true;
        }

        @Override
        public void flushWorld() {
            GrugControl1122.flushWorld();
        }

        @Override
        public void applyClientWork() {
            if (server().starter() != null) {
                runQueuedPackets();
            }
        }

        @Override
        public boolean mayStartRun(Object sender) {
            return playerOf(sender) != null;
        }

        @Override
        public boolean givesToSender() {
            return true;
        }

        @Override
        public Object playerOfSender(Object sender) {
            return playerOf(sender);
        }

        @Override
        public void tell(Object sender, String message) {
            GrugLinkArms.deliver(
                    playerOf(sender),
                    player -> player.sendMessage(new TextComponentString("\u00a7c" + message)));
        }

        @Override
        public void runOnServerThread(Runnable task) {
            TASKS.add(task);
        }

        @Override
        public void onRunStarted(Object starter) {
            GrugLinkArms.runIfCi(
                    System::getenv,
                    () ->
                            GrugLinkArms.deliver(
                                    playerOf(starter),
                                    player -> GrugCore.getAdapter().makeOperator(player)));
        }
    }
}
