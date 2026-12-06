package net.grug.minecraft.forge125;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.src.NetworkManager;

import java.lang.reflect.Field;
import java.util.Objects;
import java.util.Optional;

/**
 * What the joined client's connection still holds unwritten, which is what core's {@code
 * GrugSendBuffer} paces the world on (#2317).
 *
 * <p>1.2.5 keeps the count in a private int of {@code NetworkManager}, read by reflection rather
 * than recomputed from the queues the connection holds, because the game's own count is the one its
 * overflow check compares against 1 MiB and closes the player on. This is a loader class and stays
 * in the loader's own package, because a class in the game's package would be reobfuscated to the
 * jar root.
 *
 * <p>The pinned snapshot calls that field {@code sendQueueByteLength} in the development names and
 * {@code x} in the server's, and the launched server carries the second: a reobfuscated jar holds
 * no MCP name. Both are looked up, as {@code GrugHandAccess} looks up the hand's fields, and the
 * pair is pinned by {@code verifyServerGameFieldNames} in build.gradle, because a string holds no
 * reference for reobfuscation to follow.
 */
public final class GrugSendQueue {

    @GrugGenerated("utility class: never instantiated")
    private GrugSendQueue() {}

    /** What {@code connection} holds unwritten in bytes. */
    public static int queued(NetworkManager connection) {
        return read(field(), connection);
    }

    /**
     * The private field by its development name or by the name the pinned snapshot's server srg
     * gives it.
     *
     * <p>The lookup runs on every read and holds no branch, for the coverage gate, as {@code
     * GrugHandAccess} does. This class is first used after the run starts, and a cached field would
     * be resolved once in whichever test ran first: a class initializer that ran in a dropped
     * segment is credited for itself and for nothing it calls, and a cached lookup would run
     * outside the counted segments. Here the launched server takes the miss and the hit of {@link
     * #lookup} in every counted test that asks, with no branch between them.
     */
    private static Field field() {
        Field byMcpName = lookup("sendQueueByteLength");
        Field bySrgName = lookup("x");
        return Objects.requireNonNull(
                Optional.ofNullable(byMcpName).orElse(bySrgName),
                "NetworkManager carries neither sendQueueByteLength nor x");
    }

    /** The accessible field of that name, or null when the class carries none. */
    private static Field lookup(String name) {
        try {
            Field field = NetworkManager.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException missing) {
            return null;
        }
    }

    @GrugGenerated("reflection: lookup() makes the field accessible, so the catch cannot fire")
    private static int read(Field field, NetworkManager connection) {
        try {
            return field.getInt(connection);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("cannot read 1.2.5's send queue length", e);
        }
    }
}
