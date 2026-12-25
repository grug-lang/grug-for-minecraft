package net.grug.minecraft.ornithe;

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
}
