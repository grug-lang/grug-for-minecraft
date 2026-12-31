package net.grug.minecraft.forge1710;

import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.grug.GrugBlockEvents;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.world.World;

/**
 * A grug block's primed block (#2439): the game's primed TNT, so it is drawn and saved like one,
 * but whose fuse runs the block's exports instead of exploding.
 */
@GrugGenerated("an entity of a real world: only a game ticks it")
public final class GrugPrimedEntity1710 extends EntityTNTPrimed {
    public final GrugBlock block;
    boolean spawned;
    boolean discarded;

    GrugPrimedEntity1710(World world, GrugBlock block, double x, double y, double z, int fuse) {
        super(world, x, y, z, null);
        this.block = block;
        this.fuse = fuse;
        // PrimedBlock's box is 0.55 on every side, not the 0.98 of the game's primed TNT, and the
        // position stays its middle.
        setSize(0.55F, 0.55F);
        yOffset = height / 2.0F;
        setPosition(x, y, z);
    }

    @Override
    public void onUpdate() {
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        motionY -= 0.04F;
        moveEntity(motionX, motionY, motionZ);
        motionX *= 0.98F;
        motionY *= 0.98F;
        motionZ *= 0.98F;
        if (onGround) {
            motionX *= 0.7F;
            motionZ *= 0.7F;
            motionY *= -0.5;
        }
        GrugBlockEvents.primedTick(block.blockFileId, worldObj, this);
        if (isDead) return;
        if (fuse-- <= 0) {
            setDead();
            GrugBlockEvents.primedExpired(block.blockFileId, worldObj, this);
        } else {
            worldObj.spawnParticle("smoke", posX, posY + 0.5, posZ, 0.0, 0.0, 0.0);
        }
    }
}
