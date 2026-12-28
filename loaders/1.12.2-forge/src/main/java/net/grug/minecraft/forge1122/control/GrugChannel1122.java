package net.grug.minecraft.forge1122.control;

import io.netty.buffer.ByteBufUtil;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.network.play.server.SPacketCustomPayload;

/**
 * Takes grug's custom payloads off a connection (#3168), as 1.7.10's does: the server's game thread
 * is frozen while a forwarded call waits, so the answers have to be read on the netty thread. A
 * handler in front of the game's {@code packet_handler} sees every payload there. One it may not
 * handle there is scheduled on the game thread, which runs tasks in the order the packets before it
 * were scheduled, so a click is still applied before the barrier the client sends after it.
 */
@GrugGenerated(
        "netty glue of a joined client's connection: only the multiplayer job runs it, and every"
                + " decision in it lives in core")
public final class GrugChannel1122 extends ChannelInboundHandlerAdapter {
    public static final String CONTROL = "grug|ctl";
    public static final String SCREEN = "grug|gui";

    /** Where a payload goes. */
    public interface Inbound {
        /** Handles a payload on the netty thread and answers true, or leaves it for the game. */
        boolean onRead(String channel, byte[] data);

        /** Schedules a payload {@link #onRead} left on the game thread. */
        void schedule(String channel, byte[] data);
    }

    private final Inbound inbound;

    private GrugChannel1122(Inbound inbound) {
        this.inbound = inbound;
    }

    public static void install(NetworkManager manager, Inbound inbound) {
        manager.channel()
                .pipeline()
                .addBefore("packet_handler", "grug_channel", new GrugChannel1122(inbound));
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
        String channel = null;
        PacketBuffer buffer = null;
        if (message instanceof CPacketCustomPayload) {
            channel = ((CPacketCustomPayload) message).getChannelName();
            buffer = ((CPacketCustomPayload) message).getBufferData();
        } else if (message instanceof SPacketCustomPayload) {
            channel = ((SPacketCustomPayload) message).getChannelName();
            buffer = ((SPacketCustomPayload) message).getBufferData();
        }
        if (!CONTROL.equals(channel) && !SCREEN.equals(channel)) {
            context.fireChannelRead(message);
            return;
        }
        byte[] data = ByteBufUtil.getBytes(buffer);
        // The packet goes no further, so nothing else releases its buffer.
        buffer.release();
        if (!inbound.onRead(channel, data)) {
            inbound.schedule(channel, data);
        }
    }
}
