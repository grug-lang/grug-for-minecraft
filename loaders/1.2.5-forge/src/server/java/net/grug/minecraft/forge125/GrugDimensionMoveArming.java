package net.grug.minecraft.forge125;

/**
 * The arm call a 1.2.5 test travel needs on the server's own move check (#2241).
 *
 * <p>{@code tools/PatchServer.java} adds this interface and its method to {@code NetServerHandler}
 * in the server jar. {@code Grug125ServerAdapter.setDimensionForTest} calls it immediately before
 * the game's {@code sendPlayerToOtherDimension}, so only a test travel arms the tolerance and a
 * portal travel reaches the vanilla check unchanged.
 */
public interface GrugDimensionMoveArming {

    /** Arms the move check for the dimension travel this call precedes. */
    void grugArmDimensionTravel();
}
