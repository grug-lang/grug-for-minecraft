package net.grug.minecraft.core;

import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.Vec3;

/**
 * What a loader does with players, entities and dropped items for AE2 (#2439). A loader answers
 * {@link ModLoaderAdapter#entityAccess()} with one of these, and the host functions report a call
 * on a loader that has none. Entities, players, stacks and levels are the game's own objects.
 */
public interface GrugEntityAccess {
    /** Hurts a living entity as magic does, in half hearts. Anything else is left alone. */
    void damage(Object entity, double amount);

    /** The health in half hearts of a living entity, 0 for anything else or once dead. */
    double health(Object entity);

    void setOnFire(Object entity, int seconds);

    /** Whether the entity is burning. */
    default boolean isOnFire(Object entity) {
        return false;
    }

    /** Dyes a sheep to a wool damage value from 0 to 15. Anything else is left alone. */
    void setSheepColor(Object entity, int color);

    /** The stack of an item entity, itself rather than a copy. */
    Object entityStack(Object itemEntity);

    /** Puts a copy of the stack in the item entity. */
    void setEntityStack(Object itemEntity, Object stack);

    void discard(Object itemEntity);

    /** Keeps the item entity from despawning of old age. */
    void keepForever(Object itemEntity);

    /** A living entity other than a player touching the box around the point, or null. */
    default Object findMob(Object level, double x, double y, double z, double radius) {
        unimplemented("TestTickContext.find_mob");
        return null;
    }

    /** The player hits the entity with the stack in the hand, as a left click does. */
    default void attack(Object player, Object entity) {
        unimplemented("TestTickContext.attack_entity");
    }

    /** A sheep's fleece colour as a wool damage value, and -1 for anything else. */
    default int sheepColor(Object entity) {
        unimplemented("TestTickContext.sheep_color");
        return -1;
    }

    /** The player breaks the block with the stack in the hand, as in survival. */
    default void mineBlock(Object player, Object level, int x, int y, int z) {
        unimplemented("TestTickContext.mine_block");
    }

    static void unimplemented(String method) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, method + " is not implemented on this loader yet (#2439).");
    }

    String playerName(Object player);

    boolean isSneaking(Object player);

    /** Puts a line in this player's chat. False when this loader cannot. */
    default boolean sendMessage(Object player, String text) {
        return false;
    }

    /**
     * Right-clicks the air with the held stack of a grug item that exports {@code use}. False when
     * the held item has nothing to run.
     */
    default boolean useHeldItem(Object player) {
        return false;
    }

    /** Takes one item off the selected hotbar stack, leaving an empty hand for the last. */
    void takeHeldItem(Object player);

    void closeScreen(Object player);

    /** The nearest of the first block and living entity along the view, or null. */
    RayHit rayTrace(Object player, double reach);

    /** What a ray trace hit: a block and its face, or an entity and a face of -1. */
    final class RayHit {
        public final BlockPos block;
        public final Object entity;
        public final int face;
        public final Vec3 position;

        private RayHit(BlockPos block, Object entity, int face, Vec3 position) {
            this.block = block;
            this.entity = entity;
            this.face = face;
            this.position = position;
        }

        public static RayHit block(
                int x, int y, int z, int face, double hitX, double hitY, double hitZ) {
            return new RayHit(new BlockPos(x, y, z), null, face, new Vec3(hitX, hitY, hitZ));
        }

        public static RayHit entity(Object entity, double hitX, double hitY, double hitZ) {
            return new RayHit(null, entity, -1, new Vec3(hitX, hitY, hitZ));
        }
    }
}
