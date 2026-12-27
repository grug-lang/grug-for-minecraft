package net.grug.minecraft.ornithe;

import net.grug.minecraft.grug.GrugBlockEvents;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.minecraft.entity.PrimedTntEntity;
import net.minecraft.world.World;

/**
 * A grug block's primed block (#2439): the game's primed TNT, so it is drawn and saved like one,
 * but whose fuse runs the block's exports instead of exploding.
 */
@GrugGenerated("needs a grug block script, which only a game run has")
public final class GrugPrimedEntity extends PrimedTntEntity {
    public final GrugBlock block;
    boolean spawned;
    boolean discarded;

    GrugPrimedEntity(World world, GrugBlock block, double x, double y, double z, int fuse) {
        super(world, (float) x, (float) y, (float) z);
        this.block = block;
        this.fuseTimer = fuse;
        // PrimedBlock's box is 0.55 on every side, not the 0.98 of the game's primed TNT, and the
        // position stays its middle.
        setSize(0.55F, 0.55F);
        eyeHeight = height / 2.0F;
        setPosition(x, y, z);
    }

    World level() {
        return world;
    }

    @Override
    public void tick() {
        lastX = x;
        lastY = y;
        lastZ = z;
        velocityY -= 0.04F;
        move(velocityX, velocityY, velocityZ);
        velocityX *= 0.98F;
        velocityY *= 0.98F;
        velocityZ *= 0.98F;
        if (onGround) {
            velocityX *= 0.7F;
            velocityZ *= 0.7F;
            velocityY *= -0.5;
        }
        GrugBlockEvents.primedTick(block.blockFileId, world, this);
        if (removed) return;
        if (fuseTimer-- <= 0) {
            remove();
            GrugBlockEvents.primedExpired(block.blockFileId, world, this);
        } else {
            world.addParticle("smoke", x, y + 0.5, z, 0.0, 0.0, 0.0);
        }
    }
}
