package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugEntityAccess;
import net.grug.minecraft.ornithe.item.GrugItem;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;

/** The player, entity and dropped item operations both Ornithe versions share (#2439). */
public abstract class OrnitheEntityAccess implements GrugEntityAccess {
    /** How far a mob's box is grown when a ray is tested against it. */
    private static final double PICK_MARGIN = 0.1;

    /** The eye above the bottom of the box, which is the feet on a client and on a server. */
    private static final double EYE_HEIGHT = 1.62;

    private static final int TICKS_PER_SECOND = 20;

    /** Whether a trace stopped at a block, which the two versions record differently. */
    protected abstract boolean isBlock(HitResult hit);

    /** The world the player is in, a field one version keeps to itself. */
    protected abstract World worldOf(PlayerEntity player);

    @Override
    public void damage(Object entity, double amount) {
        if (entity instanceof MobEntity) {
            ((MobEntity) entity).takeDamage(null, (int) amount);
        }
    }

    @Override
    public double health(Object entity) {
        return entity instanceof MobEntity ? Math.max(0, ((MobEntity) entity).health) : 0;
    }

    @Override
    public boolean isOnFire(Object entity) {
        return ((Entity) entity).onFireTimer > 0;
    }

    @Override
    public void setOnFire(Object entity, int seconds) {
        Entity burning = (Entity) entity;
        burning.onFireTimer = Math.max(burning.onFireTimer, seconds * TICKS_PER_SECOND);
    }

    /** Sheep have no colors before Beta 1.2, so only the version with them overrides this. */
    @Override
    public void setSheepColor(Object entity, int color) {}

    @Override
    public Object entityStack(Object itemEntity) {
        return ((ItemEntity) itemEntity).item;
    }

    @Override
    public void discard(Object itemEntity) {
        ((ItemEntity) itemEntity).remove();
    }

    @Override
    public void keepForever(Object itemEntity) {
        // The item despawns once its age reaches 6000, which an age this far below never does.
        ((ItemEntity) itemEntity).age = Integer.MIN_VALUE;
    }

    @Override
    public void setEntityStack(Object itemEntity, Object stack) {
        ((ItemEntity) itemEntity).item = copy((ItemStack) stack);
    }

    protected abstract ItemStack copy(ItemStack stack);

    @Override
    public String playerName(Object player) {
        return ((PlayerEntity) player).name;
    }

    @Override
    public boolean isSneaking(Object player) {
        return ((PlayerEntity) player).isSneaking();
    }

    @Override
    public boolean useHeldItem(Object player) {
        PlayerEntity holder = (PlayerEntity) player;
        ItemStack held = holder.inventory.getSelectedItem();
        return held != null
                && Item.BY_ID[held.id] instanceof GrugItem
                && ((GrugItem) Item.BY_ID[held.id]).useInAir(held, worldOf(holder), holder);
    }

    @Override
    public void takeHeldItem(Object player) {
        PlayerEntity holder = (PlayerEntity) player;
        // The array is written in place, because the a0.2.1 server's inventory has no removeItem.
        ItemStack[] items = holder.inventory.items;
        int slot = holder.inventory.selectedSlot;
        ItemStack held = items[slot];
        if (held != null && --held.size <= 0) {
            items[slot] = null;
        }
    }

    @Override
    public RayHit rayTrace(Object playerObj, double reach) {
        PlayerEntity player = (PlayerEntity) playerObj;
        World world = worldOf(player);
        Vec3d look = player.getLookVector(1.0F);
        double eyeY = player.shape.minY + EYE_HEIGHT;
        Vec3d eye = Vec3d.of(player.x, eyeY, player.z);
        Vec3d end =
                Vec3d.of(player.x, eyeY, player.z)
                        .add(look.x * reach, look.y * reach, look.z * reach);
        // The block trace moves the vector it starts from, so it gets its own.
        HitResult block = world.rayTrace(Vec3d.of(player.x, eyeY, player.z), end);
        double nearest = block == null ? reach : eye.distanceTo(block.facePos);
        Entity found = null;
        Vec3d foundAt = null;
        Box swept =
                player.shape
                        .expanded(look.x * reach, look.y * reach, look.z * reach)
                        .grown(1, 1, 1);
        for (Object candidate : world.getEntities(player, swept)) {
            Entity entity = (Entity) candidate;
            if (!(entity instanceof MobEntity) || !entity.hasCollision()) continue;
            HitResult hit =
                    entity.shape.grown(PICK_MARGIN, PICK_MARGIN, PICK_MARGIN).clip(eye, end);
            if (hit != null && eye.distanceTo(hit.facePos) < nearest) {
                nearest = eye.distanceTo(hit.facePos);
                found = entity;
                foundAt = hit.facePos;
            }
        }
        if (found != null) return RayHit.entity(found, foundAt.x, foundAt.y, foundAt.z);
        return block == null || !isBlock(block)
                ? null
                : RayHit.block(
                        block.x,
                        block.y,
                        block.z,
                        block.face,
                        block.facePos.x,
                        block.facePos.y,
                        block.facePos.z);
    }
}
