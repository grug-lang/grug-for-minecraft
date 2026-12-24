package net.grug.minecraft.ornithe;

import net.minecraft.entity.mob.animal.SheepEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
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
        return player.world;
    }

    @Override
    protected boolean isBlock(HitResult hit) {
        return hit.type == HitResult.Type.BLOCK;
    }

    @Override
    protected ItemStack copy(ItemStack stack) {
        return (ItemStack) ((OrnitheStacks) adapter.stacks()).copyOf(stack);
    }

    @Override
    public void setSheepColor(Object entity, int color) {
        if (entity instanceof SheepEntity) {
            ((SheepEntity) entity).setColor(color);
        }
    }

    /** A client's close. The dedicated server overrides this for its own player class. */
    @Override
    public void closeScreen(Object player) {
        adapter.closeScreenOf(player);
    }
}
