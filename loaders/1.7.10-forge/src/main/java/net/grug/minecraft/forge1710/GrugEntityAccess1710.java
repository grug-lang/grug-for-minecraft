package net.grug.minecraft.forge1710;

import net.grug.minecraft.core.GrugEntityAccess;
import net.grug.minecraft.forge1710.item.GrugItem1710;
import net.grug.minecraft.grug.GrugItemUse;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentText;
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

    @Override
    public boolean isOnFire(Object entity) {
        return ((Entity) entity).isBurning();
    }

    @Override
    public boolean sendMessage(Object player, String text) {
        ((EntityPlayer) player).addChatMessage(new ChatComponentText(text));
        return true;
    }

    @Override
    public Object findMob(Object level, double x, double y, double z, double radius) {
        AxisAlignedBB box =
                AxisAlignedBB.getBoundingBox(
                        x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        for (Object entity : ((World) level).getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            if (!(entity instanceof EntityPlayer)) return entity;
        }
        return null;
    }

    @Override
    public void attack(Object player, Object entity) {
        ((EntityPlayer) player).attackTargetEntityWithCurrentItem((Entity) entity);
    }

    @Override
    public int sheepColor(Object entity) {
        return entity instanceof EntitySheep ? ((EntitySheep) entity).getFleeceColor() : -1;
    }

    @Override
    public void mineBlock(Object playerObj, Object level, int x, int y, int z) {
        if (playerObj instanceof EntityPlayerMP) {
            ((EntityPlayerMP) playerObj).theItemInWorldManager.tryHarvestBlock(x, y, z);
            return;
        }
        // A joined client has no item-in-world manager for the server's copy of the world.
        EntityPlayer player = (EntityPlayer) playerObj;
        World world = (World) level;
        Block block = world.getBlock(x, y, z);
        if (block == Blocks.air) return;
        int metadata = world.getBlockMetadata(x, y, z);
        boolean harvests = player.canHarvestBlock(block);
        ItemStack held = player.getCurrentEquippedItem();
        world.setBlockToAir(x, y, z);
        if (held != null) {
            held.onBlockDestroyed(world, block, x, y, z, player);
            if (held.stackSize <= 0) player.destroyCurrentEquippedItem();
        }
        if (harvests) block.harvestBlock(world, player, x, y, z, metadata);
    }

    @Override
    public boolean useHeldItem(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        ItemStack held = player.inventory.getCurrentItem();
        return held != null
                && held.getItem() instanceof GrugItem1710
                && GrugItemUse.useInAir(
                        ((GrugItem1710) held.getItem()).itemFileId, player.worldObj, player, held);
    }
}
