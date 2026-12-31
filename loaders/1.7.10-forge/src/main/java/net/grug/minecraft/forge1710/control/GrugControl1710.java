package net.grug.minecraft.forge1710.control;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;

import net.grug.minecraft.core.GrugControlFaults;
import net.grug.minecraft.core.GrugControlServer;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugLinkArms;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge1710.client.GrugScreenMessages1710;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S3FPacketCustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.WorldServer;

import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The dedicated server's end of the test control channel (#1040, #2438). A connection is the sender
 * core knows: its player is looked up each time, since a respawn gives a connection a new player.
 */
@GrugGenerated(
        "the server end of a joined client's channel: only the multiplayer job runs it, and every"
                + " decision in it lives in core's GrugControlServer")
public final class GrugControl1710 {
    /** Under the client's 30 s read timeout, since a frozen server sends nothing. */
    static final long DEFAULT_TIMEOUT_MILLIS = 20_000;

    private static final Map<NetworkManager, NetHandlerPlayServer> CONNECTIONS =
            new ConcurrentHashMap<NetworkManager, NetHandlerPlayServer>();

    private static final Queue<Runnable> TASKS = new ConcurrentLinkedQueue<Runnable>();

    private static GrugControlServer server;

    private GrugControl1710() {}

    public static void install() {
        FMLCommonHandler.instance().bus().register(new GrugControl1710());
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
        return handler == null || !manager.isChannelOpen() ? null : handler.playerEntity;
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
        MinecraftServer minecraft = MinecraftServer.getServer();
        for (WorldServer world : minecraft.worldServers) {
            world.getPlayerManager().updatePlayerInstances();
            world.getEntityTracker().updateTrackedEntities();
        }
        for (Object one : minecraft.getConfigurationManager().playerEntityList) {
            EntityPlayerMP player = (EntityPlayerMP) one;
            player.inventoryContainer.detectAndSendChanges();
            player.openContainer.detectAndSendChanges();
        }
        GrugSavedDataSync.flush();
    }

    @SubscribeEvent
    public void onConnect(FMLNetworkEvent.ServerConnectionFromClientEvent event) {
        if (event.isLocal) {
            return;
        }
        final NetworkManager manager = event.manager;
        CONNECTIONS.put(manager, (NetHandlerPlayServer) event.handler);
        GrugChannel1710.install(
                manager,
                new GrugChannel1710.Inbound() {
                    @Override
                    public boolean onRead(String channel, byte[] data) {
                        return !GrugChannel1710.SCREEN.equals(channel)
                                && server().onRead(manager, data);
                    }

                    @Override
                    public void onGameThread(String channel, byte[] data) {
                        if (GrugChannel1710.SCREEN.equals(channel)) {
                            GrugScreenMessages1710.pressed(
                                    ((NetHandlerPlayServer) event.handler).playerEntity, data);
                        } else {
                            server().onMessage(manager, data);
                        }
                    }
                });
    }

    @SubscribeEvent
    public void onDisconnect(FMLNetworkEvent.ServerDisconnectionFromClientEvent event) {
        server().onDisconnect(event.manager);
        CONNECTIONS.remove(event.manager);
    }

    private static final class ForgeLink implements GrugControlServer.Link {
        @Override
        public boolean sendToStarter(Object starter, byte[] message) {
            EntityPlayerMP player = playerOf(starter);
            if (player == null) {
                return false;
            }
            player.playerNetServerHandler.sendPacket(
                    new S3FPacketCustomPayload(GrugChannel1710.CONTROL, message));
            return true;
        }

        @Override
        public void flushWorld() {
            GrugControl1710.flushWorld();
        }

        @Override
        public void applyClientWork() {
            Object starter = server().starter();
            if (starter != null) {
                ((NetworkManager) starter).processReceivedPackets();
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
                    player -> player.addChatMessage(new ChatComponentText("\u00a7c" + message)));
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
