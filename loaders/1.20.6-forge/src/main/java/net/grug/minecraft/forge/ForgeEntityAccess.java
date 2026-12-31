package net.grug.minecraft.forge;

import net.grug.minecraft.core.GrugEntityAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 1.20.6's player, entity and dropped item operations (#2439). */
public class ForgeEntityAccess implements GrugEntityAccess {
    private final ForgeAdapter adapter;

    ForgeEntityAccess(ForgeAdapter adapter) {
        this.adapter = adapter;
    }

    @Override
    public void damage(Object entity, double amount) {
        if (entity instanceof LivingEntity living) {
            living.hurt(living.damageSources().magic(), (float) amount);
        }
    }

    @Override
    public double health(Object entity) {
        return entity instanceof LivingEntity living ? living.getHealth() : 0;
    }

    @Override
    public void setOnFire(Object entity, int seconds) {
        ((Entity) entity).igniteForSeconds(seconds);
    }

    @Override
    public void setSheepColor(Object entity, int color) {
        if (entity instanceof Sheep sheep) {
            sheep.setColor(DyeColor.byId(color));
        }
    }

    @Override
    public Object entityStack(Object itemEntity) {
        return ((ItemEntity) itemEntity).getItem();
    }

    @Override
    public void setEntityStack(Object itemEntity, Object stack) {
        ((ItemEntity) itemEntity).setItem(((ItemStack) stack).copy());
    }

    @Override
    public void discard(Object itemEntity) {
        ((ItemEntity) itemEntity).discard();
    }

    @Override
    public void keepForever(Object itemEntity) {
        ((ItemEntity) itemEntity).setUnlimitedLifetime();
    }

    @Override
    public String playerName(Object player) {
        return ((Player) player).getGameProfile().getName();
    }

    @Override
    public boolean isSneaking(Object player) {
        return ((Player) player).isShiftKeyDown();
    }

    @Override
    public void takeHeldItem(Object player) {
        ((Player) player).getMainHandItem().shrink(1);
    }

    @Override
    public void closeScreen(Object player) {
        adapter.closeScreenOf(player);
    }

    @Override
    public RayHit rayTrace(Object playerObj, double reach) {
        Player player = (Player) playerObj;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F).scale(reach);
        HitResult block = player.pick(reach, 1.0F, false);
        double nearest =
                block.getType() == HitResult.Type.MISS
                        ? reach * reach
                        : block.getLocation().distanceToSqr(eye);
        AABB swept = player.getBoundingBox().expandTowards(look).inflate(1.0);
        EntityHitResult entity =
                ProjectileUtil.getEntityHitResult(
                        player,
                        eye,
                        eye.add(look),
                        swept,
                        candidate -> candidate instanceof LivingEntity && candidate.isPickable(),
                        nearest);
        if (entity != null) {
            Vec3 at = entity.getLocation();
            return RayHit.entity(entity.getEntity(), at.x, at.y, at.z);
        }
        if (block.getType() != HitResult.Type.BLOCK) return null;
        BlockHitResult hit = (BlockHitResult) block;
        BlockPos pos = hit.getBlockPos();
        return RayHit.block(
                pos.getX(),
                pos.getY(),
                pos.getZ(),
                hit.getDirection().get3DDataValue(),
                hit.getLocation().x,
                hit.getLocation().y,
                hit.getLocation().z);
    }
}
