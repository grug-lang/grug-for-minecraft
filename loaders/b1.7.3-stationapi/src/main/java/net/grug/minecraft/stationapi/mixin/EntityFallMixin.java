package net.grug.minecraft.stationapi.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.stationapi.GrugEntityFallAccess;
import net.minecraft.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Lets the server hold clear a joined player's fall distance, which Beta keeps {@code protected}.
 *
 * <p>A joined client at the test speed falls ten times as far while a test clears and rebuilds the
 * room, and the server applies those moves and their fall distance before the next hold can reach
 * the player (#2395). The 1.2.5 server's hold clears the same accumulation; this exposes the one
 * field to the stationapi hold so it can do the same.
 */
@GrugGenerated(
        "a mixin merged into the game's own entity, which the server hold calls through its "
                + "interface; no test reads the field")
@Mixin(Entity.class)
public abstract class EntityFallMixin implements GrugEntityFallAccess {
    @Shadow protected float fallDistance;

    @Override
    public void grug$resetFallDistance() {
        this.fallDistance = 0.0F;
    }
}
