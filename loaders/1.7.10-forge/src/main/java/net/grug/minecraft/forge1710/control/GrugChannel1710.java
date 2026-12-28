package net.grug.minecraft.forge1710.control;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.network.INetHandler;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.C17PacketCustomPayload;
import net.minecraft.network.play.server.S3FPacketCustomPayload;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Takes grug's custom payloads off a connection (#2438). FML 1.7.10 delivers a mod channel on the
 * game thread only, and the server's game thread is frozen while a forwarded call waits, so the
 * answers have to be read on the netty thread. A handler in front of the game's {@code
 * packet_handler} sees every payload there. One it may not handle there goes on as a packet of its
 * own, which the game queues behind the packets that came before it, so a click is still applied
 * before the barrier the client sends after it.
 */
@GrugGenerated(
        "netty glue of a joined client's connection: only the multiplayer job runs it, and every"
                + " decision in it lives in core")
public final class GrugChannel1710 extends ChannelInboundHandlerAdapter {
    public static final String CONTROL = "grug|ctl";
    public static final String SCREEN = "grug|gui";

    /** Where a payload goes. */
    public interface Inbound {
        /** Handles a payload on the netty thread and answers true, or leaves it for the game. */
        boolean onRead(String channel, byte[] data);

        /** Handles a payload {@link #onRead} left, on the game thread. */
        void onGameThread(String channel, byte[] data);
    }

    private final Inbound inbound;

    private GrugChannel1710(Inbound inbound) {
        this.inbound = inbound;
    }

    public static void install(NetworkManager manager, Inbound inbound) {
        channelOf(manager)
                .pipeline()
                .addBefore("packet_handler", "grug_channel", new GrugChannel1710(inbound));
    }

    /** 1.7.10 has no getter, and the field's runtime name is obfuscated, so its type names it. */
    private static Channel channelOf(NetworkManager manager) {
        for (Field field : NetworkManager.class.getDeclaredFields()) {
            if (field.getType() == Channel.class && !Modifier.isStatic(field.getModifiers())) {
                field.setAccessible(true);
                try {
                    return (Channel) field.get(manager);
                } catch (IllegalAccessException e) {
                    throw Grug.fatal("cannot read the connection's channel", e);
                }
            }
        }
        throw Grug.fatal("NetworkManager holds no netty channel");
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
        String channel = null;
        byte[] data = null;
        if (message instanceof C17PacketCustomPayload) {
            channel = ((C17PacketCustomPayload) message).getChannel();
            data = ((C17PacketCustomPayload) message).getData();
        } else if (message instanceof S3FPacketCustomPayload) {
            channel = ((S3FPacketCustomPayload) message).func_149169_c();
            data = ((S3FPacketCustomPayload) message).func_149168_d();
        }
        if (!CONTROL.equals(channel) && !SCREEN.equals(channel)) {
            context.fireChannelRead(message);
            return;
        }
        if (!inbound.onRead(channel, data)) {
            context.fireChannelRead(new GameThreadPayload(inbound, channel, data));
        }
    }

    /** A payload waiting its turn on the game thread. It is never written to a connection. */
    private static final class GameThreadPayload extends Packet {
        private final Inbound inbound;
        private final String channel;
        private final byte[] data;

        GameThreadPayload(Inbound inbound, String channel, byte[] data) {
            this.inbound = inbound;
            this.channel = channel;
            this.data = data;
        }

        @Override
        public void readPacketData(PacketBuffer buffer) {}

        @Override
        public void writePacketData(PacketBuffer buffer) {}

        @Override
        public void processPacket(INetHandler handler) {
            inbound.onGameThread(channel, data);
        }
    }
}
