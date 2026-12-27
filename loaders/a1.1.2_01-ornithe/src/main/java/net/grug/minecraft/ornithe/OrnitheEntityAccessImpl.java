package net.grug.minecraft.ornithe;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.grug.minecraft.ornithe.item.GrugDeclaredItem;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.animal.SheepEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;

/** This version's player, entity and dropped item operations (#2439). */
public class OrnitheEntityAccessImpl extends OrnitheEntityAccess {
    private final OrnitheAdapter adapter;

    public OrnitheEntityAccessImpl(OrnitheAdapter adapter) {
        this.adapter = adapter;
    }

    @Override
    protected World worldOf(PlayerEntity player) {
        return (World) adapter.getLevel();
    }

    @Override
    protected boolean isBlock(HitResult hit) {
        return hit.type == 0;
    }

    @Override
    protected ItemStack copy(ItemStack stack) {
        return (ItemStack) ((OrnitheStacks) adapter.stacks()).copyOf(stack);
    }

    @Override
    public boolean sendMessage(Object player, String text) {
        adapter.sendChatTo((PlayerEntity) player, text);
        return true;
    }

    @Override
    public void closeScreen(Object player) {
        adapter.closeScreenOf(player);
    }

    @Override
    public Object findMob(Object level, double x, double y, double z, double radius) {
        Box box =
                Box.fromPool(
                        x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        for (Object entity : ((World) level).getEntities(null, box)) {
            if (entity instanceof MobEntity && !(entity instanceof PlayerEntity)) return entity;
        }
        return null;
    }

    @Override
    public void attack(Object player, Object entity) {
        PlayerEntity attacker = (PlayerEntity) player;
        Entity target = (Entity) entity;
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER) {
            attackOnServer(attacker, target);
            return;
        }
        // ClientPlayerEntity.attack's steps.
        int damage = attacker.inventory.getAttackDamage(target);
        if (damage <= 0) return;
        target.takeDamage(attacker, damage);
        ItemStack held = attacker.inventory.getSelectedItem();
        if (held == null || !(target instanceof MobEntity)) return;
        held.attack((MobEntity) target);
        if (held.size <= 0) {
            attacker.inventory.setItem(attacker.inventory.selectedSlot, null);
        }
    }

    /**
     * The same on a dedicated server, whose game has no attack damage or weapon wear of its own: a
     * grug item deals its declared damage and runs {@code hit_entity}, and anything else deals 1.
     */
    private void attackOnServer(PlayerEntity attacker, Entity target) {
        ItemStack held = attacker.inventory.getSelectedItem();
        GrugDeclaredItem item =
                held != null && Item.BY_ID[held.id] instanceof GrugDeclaredItem
                        ? (GrugDeclaredItem) Item.BY_ID[held.id]
                        : null;
        target.takeDamage(attacker, item == null ? 1 : item.declaredAttackDamage());
        if (item != null && target instanceof MobEntity) {
            item.hit(held, (MobEntity) target, attacker);
        }
    }

    @Override
    public int sheepColor(Object entity) {
        // Alpha has no dye, so every fleece is white.
        return entity instanceof SheepEntity ? 0 : -1;
    }

    @Override
    public void mineBlock(Object playerObj, Object level, int x, int y, int z) {
        PlayerEntity player = (PlayerEntity) playerObj;
        World world = (World) level;
        int id = world.getBlock(x, y, z) & 0xFF;
        Block block = Block.BY_ID[id];
        if (block == null) return;
        int metadata = world.getBlockMetadata(x, y, z);
        world.setBlock(x, y, z, 0);
        boolean harvests = player.canMineBlock(block);
        ItemStack held = player.inventory.getSelectedItem();
        if (held != null) {
            held.mineBlock(id, x, y, z);
            if (held.size <= 0) player.inventory.setItem(player.inventory.selectedSlot, null);
        }
        if (!harvests) return;
        // The a0.2.1 server has no afterMinedByPlayer, only the drop it makes.
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER) {
            block.dropItems(world, x, y, z, metadata);
        } else {
            block.afterMinedByPlayer(world, x, y, z, metadata);
        }
    }
}
