package net.grug.minecraft.grug;

/**
 * Prints the first {@link net.grug.minecraft.core.ModLoaderAdapter#levelName} answer a client
 * joined to another server gives, so a CI leg can assert it from the client's own log (#2134).
 *
 * <p>{@code Level.name} is not a forwarded call: a test on the dedicated server cannot read the
 * joined client's answer, and that client runs with {@code GRUG_CI_CONNECT} set and {@code GRUG_CI}
 * unset, so it runs no tests of its own. The only record of the answer is therefore a line the
 * client writes, which {@code .github/scripts/run-multiplayer.sh} greps. The first answer is the
 * one that matters: a world published before the join is marked remote must not name the server's
 * shared copy of the world.
 *
 * <p>The three-argument overload holds the whole decision and takes the {@code GRUG_CI_CONNECT}
 * value and the join's address themselves, the way {@link GrugReference} takes a property's
 * default, so a unit test forces every combination of the join and the CI variable without changing
 * the environment. The two-argument overload the client adapters call only reads the process's own
 * environment. The address is empty for a world the join did not produce, so a singleplayer world
 * cannot print.
 */
public final class GrugJoinedLevel {

    private static boolean observed;

    private GrugJoinedLevel() {}

    /**
     * Records the first answer of a client joined to another server when this process is a CI run,
     * and nothing on a local world or any other client.
     */
    public static void observe(String name, String address) {
        observe(name, address, System.getenv("GRUG_CI_CONNECT"));
    }

    static void observe(String name, String address, String ciConnect) {
        if (ciConnect == null
                || ciConnect.isEmpty()
                || address == null
                || address.isEmpty()
                || observed) {
            return;
        }
        observed = true;
        System.out.println("[GRUG MULTIPLAYER] the joined client's first level name is " + name);
    }
}
