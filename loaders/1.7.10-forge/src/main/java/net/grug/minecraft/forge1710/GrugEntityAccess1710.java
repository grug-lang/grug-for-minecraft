package net.grug.minecraft.forge1710;

import net.grug.minecraft.core.GrugEntityAccess;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** 1.7.10's player, entity and dropped item operations (#2439). */
final class GrugEntityAccess1710 implements GrugEntityAccess {
    @Override
    public void damage(Object entity, double amount) {
        if (entity instanceof EntityLivingBase) {
            ((EntityLivingBase) entity).attackEntityFrom(DamageSource.magic, (float) amount);
        }
    }

    @Override
    public double health(Object entity) {
        return entity instanceof EntityLivingBase
                ? Math.max(0, ((EntityLivingBase) entity).getHealth())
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
        return ((EntityItem) itemEntity).getEntityItem();
    }

    @Override
    public void setEntityStack(Object itemEntity, Object stack) {
        ((EntityItem) itemEntity).setEntityItemStack(((ItemStack) stack).copy());
    }

    @Override
    public void discard(Object itemEntity) {
        ((EntityItem) itemEntity).setDead();
    }

    @Override
    public void keepForever(Object itemEntity) {
        // The despawn check is age >= lifespan, which an age this far below never reaches.
        ((EntityItem) itemEntity).age = Integer.MIN_VALUE;
    }

    @Override
    public String playerName(Object player) {
        return ((EntityPlayer) player).getCommandSenderName();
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

    @Override
    public void closeScreen(Object player) {
        if (player instanceof EntityPlayerMP) {
            ((EntityPlayerMP) player).closeScreen();
        }
    }

    @Override
    public RayHit rayTrace(Object playerObj, double reach) {
        EntityPlayer player = (EntityPlayer) playerObj;
        World world = player.worldObj;
        // The bottom of the box is the feet on a client and on a server, where posY is not.
        double eyeY = player.boundingBox.minY + 1.62;
        Vec3 look = player.getLookVec();
        Vec3 eye = Vec3.createVectorHelper(player.posX, eyeY, player.posZ);
        Vec3 end = eye.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
        // The block trace moves the vector it starts from, so it gets its own.
        MovingObjectPosition block =
                world.rayTraceBlocks(Vec3.createVectorHelper(player.posX, eyeY, player.posZ), end);
        double nearest = block == null ? reach : eye.distanceTo(block.hitVec);
        Entity found = null;
        Vec3 foundAt = null;
        for (Object candidate :
                world.getEntitiesWithinAABBExcludingEntity(
                        player,
                        player.boundingBox
                                .addCoord(
                                        look.xCoord * reach,
                                        look.yCoord * reach,
                                        look.zCoord * reach)
                                .expand(1, 1, 1))) {
            Entity entity = (Entity) candidate;
            if (!(entity instanceof EntityLivingBase) || !entity.canBeCollidedWith()) continue;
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
        return block == null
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
