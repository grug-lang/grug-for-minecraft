package net.grug.minecraft.ornithe.mixin;

import net.minecraft.network.Connection;
import net.minecraft.network.packet.Packet;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * What a connection has queued and its write thread has not written, which is what core's {@code
 * GrugSendBuffer} paces a dedicated server's world on (#1802).
 *
 * <p>The count is private, and it is the game's own: the write thread subtracts from it as it
 * writes, and the game closes the player once it passes 1 MiB, so pacing on a second count of the
 * connection's queues could disagree with the check that drops the player.
 *
 * <p>{@code sendQueueSize} is the name this layer compiles against, and the mixin's refmap maps it
 * to the intermediary name the installed jar runs, as {@code GrugFillInvoker}'s invoker is: the
 * dedicated server's classes are named in that namespace. See #1802.
 */
@Mixin(Connection.class)
public interface ConnectionAccess {
    @Accessor("sendQueueSize")
    int grug$sendQueueSize();

    /** The packets read and not yet handled, of which one {@code tick} handles at most 101. */
    @Accessor("readQueue")
    List<Packet> grug$readQueue();
}
