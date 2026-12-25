package net.grug.minecraft.stationapi;

import net.grug.minecraft.core.GrugEntityAccess;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.SheepEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.hit.HitResultType;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** This loader's player, entity and dropped item operations (#2439). */
public class StationApiEntityAccess implements GrugEntityAccess {
    /** The eye above the bottom of the box, which is the feet on a client and on a server. */
    private static final double EYE_HEIGHT = 1.62;

    private static final int TICKS_PER_SECOND = 20;

    private final StationApiAdapter adapter;

    StationApiEntityAccess(StationApiAdapter adapter) {
        this.adapter = adapter;
    }

    @Override
    public void damage(Object entity, double amount) {
        if (entity instanceof LivingEntity) {
            ((LivingEntity) entity).damage((Entity) null, (int) amount);
        }
    }

    @Override
    public double health(Object entity) {
        return entity instanceof LivingEntity ? Math.max(0, ((LivingEntity) entity).health) : 0;
    }

    @Override
    public void setOnFire(Object entity, int seconds) {
        Entity burning = (Entity) entity;
        burning.fireTicks = Math.max(burning.fireTicks, seconds * TICKS_PER_SECOND);
    }

    @Override
    public void setSheepColor(Object entity, int color) {
        if (entity instanceof SheepEntity) {
            ((SheepEntity) entity).setColor(color);
        }
    }

    @Override
    public Object entityStack(Object itemEntity) {
        return ((ItemEntity) itemEntity).stack;
    }

    @Override
    public void setEntityStack(Object itemEntity, Object stack) {
        ((ItemEntity) itemEntity).stack = ((ItemStack) stack).copy();
    }

    @Override
    public void discard(Object itemEntity) {
        ((ItemEntity) itemEntity).markDead();
    }

    @Override
    public void keepForever(Object itemEntity) {
        // The item despawns once its age reaches 6000, which an age this far below never does.
        ((ItemEntity) itemEntity).itemAge = Integer.MIN_VALUE;
    }

    @Override
    public String playerName(Object player) {
        return ((PlayerEntity) player).name;
    }

    @Override
    public boolean isSneaking(Object player) {
        return ((PlayerEntity) player).isSneaking();
    }

    @Override
    public void takeHeldItem(Object player) {
        PlayerEntity holder = (PlayerEntity) player;
        holder.inventory.removeStack(holder.inventory.selectedSlot, 1);
    }

    @Override
    public void closeScreen(Object player) {
        adapter.closeScreenOf(player);
    }

    @Override
    public RayHit rayTrace(Object playerObj, double reach) {
        PlayerEntity player = (PlayerEntity) playerObj;
        Vec3d look = player.getLookVector(1.0F);
        double eyeY = player.boundingBox.minY + EYE_HEIGHT;
        Vec3d eye = Vec3d.create(player.x, eyeY, player.z);
        Vec3d end =
                Vec3d.create(
                        player.x + look.x * reach,
                        eyeY + look.y * reach,
                        player.z + look.z * reach);
        // The block trace moves the vector it starts from, so it gets its own.
        HitResult block = player.world.raycast(Vec3d.create(player.x, eyeY, player.z), end);
        double nearest = block == null ? reach : eye.distanceTo(block.pos);
        Entity found = null;
        Vec3d foundAt = null;
        Box swept =
                player.boundingBox
                        .stretch(look.x * reach, look.y * reach, look.z * reach)
                        .expand(1, 1, 1);
        for (Object candidate : player.world.getEntities(player, swept)) {
            Entity entity = (Entity) candidate;
            if (!(entity instanceof LivingEntity) || !entity.isCollidable()) continue;
            double margin = entity.getTargetingMargin();
            HitResult hit = entity.boundingBox.expand(margin, margin, margin).raycast(eye, end);
            if (hit != null && eye.distanceTo(hit.pos) < nearest) {
                nearest = eye.distanceTo(hit.pos);
                found = entity;
                foundAt = hit.pos;
            }
        }
        if (found != null) return RayHit.entity(found, foundAt.x, foundAt.y, foundAt.z);
        return block == null || block.type != HitResultType.BLOCK
                ? null
                : RayHit.block(
                        block.blockX,
                        block.blockY,
                        block.blockZ,
                        block.side,
                        block.pos.x,
                        block.pos.y,
                        block.pos.z);
    }
}
