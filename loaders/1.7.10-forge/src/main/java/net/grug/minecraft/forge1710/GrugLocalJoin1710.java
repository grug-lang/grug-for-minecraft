package net.grug.minecraft.forge1710;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

import net.grug.minecraft.core.GrugPendingList;
import net.grug.minecraft.grug.Grug;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.NetworkSystem;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.world.WorldEvent;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Keeps 1.7.10's server from losing a connection that is still being set up (#3162).
 *
 * <p>The server's channel initializer adds a connection's {@code NetworkManager} to {@code
 * NetworkSystem.networkManagers} on a Netty thread before the manager has its channel, which
 * arrives with {@code channelActive}. A server tick between the two sees a closed channel and
 * removes the manager without a word. The handshake is still answered on the Netty thread, but the
 * login packet then waits in a queue nothing drains: the client sits on the title screen for ever
 * and the server logs neither a login nor a login timeout. Minecraft 1.8 fixed this by skipping a
 * manager that has no channel yet, which is what the list put in place here does.
 */
public class GrugLocalJoin1710 {

    /**
     * An integrated server is created long after the mods are, and its world loads on the server
     * thread before its client is let connect, so the list is in place before the first connection.
     * A dedicated server already exists when the mods load and gets the list there, before it opens
     * its port.
     */
    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        if (!event.world.isRemote) {
            install(MinecraftServer.getServer().getNetworkSystem());
        }
    }

    /** Swaps the system's connection list for one that hides the managers with no channel yet. */
    static void install(NetworkSystem system) {
        Field field = field(NetworkSystem.class, "networkManagers", "field_151272_f");
        Field channel = field(NetworkManager.class, "channel", "field_150746_k");
        try {
            List<?> connections = (List<?>) field.get(system);
            if (connections instanceof GrugPendingList) {
                return;
            }
            // A manager has no channel until channelActive has run.
            GrugPendingList<Object> replacement =
                    new GrugPendingList<Object>(manager -> value(channel, manager) == null);
            synchronized (connections) {
                replacement.addAll(connections);
                field.set(system, replacement);
            }
        } catch (IllegalAccessException e) {
            throw Grug.fatal("NetworkSystem's connection list could not be replaced", e);
        }
    }

    private static Object value(Field field, Object owner) {
        try {
            return field.get(owner);
        } catch (IllegalAccessException e) {
            throw Grug.fatal("The field " + field.getName() + " could not be read", e);
        }
    }

    /** The field, under the name this class compiled against or the one the launched game has. */
    private static Field field(Class<?> owner, String name, String srgName) {
        for (Field field : owner.getDeclaredFields()) {
            if (field.getName().equals(name) || field.getName().equals(srgName)) {
                field.setAccessible(true);
                return field;
            }
        }
        throw Grug.fatal(owner.getSimpleName() + " has no field " + name);
    }
}
