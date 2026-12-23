package net.grug.minecraft.forge1710;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.network.NetworkManager;
import net.minecraft.network.NetworkSystem;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Runs the game's own network tick over a connection that has been listed but has no channel yet,
 * which is the moment a server tick can land in while a client connects (#3162).
 */
class GrugLocalJoin1710Test {

    @SuppressWarnings("unchecked")
    private static List<Object> connections(NetworkSystem system) throws Exception {
        Field field = NetworkSystem.class.getDeclaredField("networkManagers");
        field.setAccessible(true);
        return (List<Object>) field.get(system);
    }

    @Test
    void theTickKeepsAConnectionThatHasNoChannelYet() throws Exception {
        NetworkSystem system = new NetworkSystem(null);
        connections(system).add(new NetworkManager(false));
        GrugLocalJoin1710.install(system);
        // A second world load installs nothing further.
        GrugLocalJoin1710.install(system);
        connections(system).add(new NetworkManager(false));

        system.networkTick();

        assertEquals(2, connections(system).size());
    }
}
