package net.grug.minecraft.forge125;

import net.grug.minecraft.core.GrugEntityAccess;
import net.minecraft.src.AxisAlignedBB;
import net.minecraft.src.DamageSource;
import net.minecraft.src.Entity;
import net.minecraft.src.EntityItem;
import net.minecraft.src.EntityLiving;
import net.minecraft.src.EntityPlayer;
import net.minecraft.src.EntityPlayerSP;
import net.minecraft.src.EntitySheep;
import net.minecraft.src.EnumMovingObjectType;
import net.minecraft.src.ItemStack;
import net.minecraft.src.MovingObjectPosition;
import net.minecraft.src.Vec3D;
import net.minecraft.src.World;

/** 1.2.5's player, entity and dropped item operations (#2439). */
public class Grug125EntityAccess implements GrugEntityAccess {
    @Override
    public void damage(Object entity, double amount) {
        if (entity instanceof EntityLiving) {
            ((EntityLiving) entity).attackEntityFrom(DamageSource.magic, (int) amount);
        }
    }

    @Override
    public double health(Object entity) {
        return entity instanceof EntityLiving
                ? Math.max(0, ((EntityLiving) entity).getHealth())
                : 0;
    }

    @Override
    public void setOnFire(Object entity, int seconds) {
        ((Entity) entity).setFire(seconds);
    }

    @Override
    public void setSheepColor(Object entity, int color) {
        if (entity instanceof EntitySheep) {
            ((EntitySheep) entity).setFleeceColor(color);
        }
    }

    @Override
    public Object entityStack(Object itemEntity) {
        return ((EntityItem) itemEntity).item;
    }

    @Override
    public void setEntityStack(Object itemEntity, Object stack) {
        ((EntityItem) itemEntity).item = ((ItemStack) stack).copy();
    }

    @Override
    public void discard(Object itemEntity) {
        ((EntityItem) itemEntity).setDead();
    }

    @Override
    public void keepForever(Object itemEntity) {
        // The item despawns once its age reaches 6000, which an age this far below never does.
        ((EntityItem) itemEntity).age = Integer.MIN_VALUE;
    }

    @Override
    public String playerName(Object player) {
        return ((EntityPlayer) player).username;
    }

    @Override
    public boolean isSneaking(Object player) {
        return ((EntityPlayer) player).isSneaking();
    }

    @Override
    public void takeHeldItem(Object player) {
        EntityPlayer entityPlayer = (EntityPlayer) player;
        entityPlayer.inventory.decrStackSize(entityPlayer.inventory.currentItem, 1);
    }

    /** A client's close. The dedicated server overrides this for its own player class. */
    @Override
    public void closeScreen(Object player) {
        if (player instanceof EntityPlayerSP) {
            ((EntityPlayerSP) player).closeScreen();
        }
    }

    @Override
    public RayHit rayTrace(Object playerObj, double reach) {
        EntityPlayer player = (EntityPlayer) playerObj;
        World world = player.worldObj;
        Vec3D look = player.getLookVec();
        // The bottom of the box is the feet on a client and on a server, where posY is not.
        double eyeY = player.boundingBox.minY + 1.62;
        Vec3D eye = Vec3D.createVector(player.posX, eyeY, player.posZ);
        Vec3D end = eye.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
        // The block trace moves the vector it starts from, so it gets its own.
        MovingObjectPosition block =
                world.rayTraceBlocks(
                        Vec3D.createVector(player.posX, player.posY, player.posZ), end);
        double nearest = block == null ? reach : eye.distanceTo(block.hitVec);
        Entity found = null;
        Vec3D foundAt = null;
        AxisAlignedBB swept =
                player.boundingBox
                        .addCoord(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach)
                        .expand(1, 1, 1);
        for (Object candidate : world.getEntitiesWithinAABBExcludingEntity(player, swept)) {
            Entity entity = (Entity) candidate;
            if (!(entity instanceof EntityLiving) || !entity.canBeCollidedWith()) continue;
            double border = entity.getCollisionBorderSize();
            MovingObjectPosition hit =
                    entity.boundingBox.expand(border, border, border).calculateIntercept(eye, end);
            if (hit != null && eye.distanceTo(hit.hitVec) < nearest) {
                nearest = eye.distanceTo(hit.hitVec);
                found = entity;
                foundAt = hit.hitVec;
            }
        }
        if (found != null)
            return RayHit.entity(found, foundAt.xCoord, foundAt.yCoord, foundAt.zCoord);
        return block == null || block.typeOfHit != EnumMovingObjectType.TILE
                ? null
                : RayHit.block(
                        block.blockX,
                        block.blockY,
                        block.blockZ,
                        block.sideHit,
                        block.hitVec.xCoord,
                        block.hitVec.yCoord,
                        block.hitVec.zCoord);
    }
}
