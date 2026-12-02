package net.grug.minecraft.ornithe;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugLevelKey;
import net.minecraft.client.world.MultiplayerWorld;

/**
 * The address the join this client is in the middle of dialled, which Alpha and b1.7.3 keep nowhere
 * a mod can read: {@code Minecraft.startupServerAddress} holds only the launch's {@code --server}
 * address and never a later join, while the last-server field beside it can be stale. The mixin on
 * {@code ConnectScreen}'s constructor records the host and port it was given, and the client
 * adapter reads the address back for the world that join produces.
 *
 * <p>Both the launch path and the multiplayer screen construct that screen, so one record covers
 * every join and a later one replaces the earlier, rather than an old launch address outranking it.
 * The field is static because the game builds the screen once per join and the adapter asks later,
 * from the world that join produced.
 *
 * <p>Excluded from coverage because only a CI client joined to another server reaches the record: a
 * run's client is in singleplayer, so its level is not a {@link MultiplayerWorld} and this class
 * answers empty.
 */
@GrugGenerated("only a client joined to another server reaches the join record")
public final class GrugDialledAddress {

    private static volatile String dialled = "";

    private GrugDialledAddress() {}

    /** Records the join the game is starting, so the world that join produces can name it. */
    public static void remember(String host, int port) {
        dialled = GrugLevelKey.address(host, port);
    }

    /** The address of the join this client last started, for a level that join produced. */
    public static String of(Object levelObj) {
        return levelObj instanceof MultiplayerWorld ? dialled : "";
    }
}
