package net.minecraft.client.entity.mob.player;

import net.minecraft.entity.mob.player.PlayerEntity;

public class Input {
    public float movementSideways = 0.0F;
    public float movementForward = 0.0F;
    public boolean wasJumping = false;
    public boolean jumping = false;
    public boolean sneaking = false;

    public void tick(PlayerEntity player) {}

    public void releaseAllKeys() {}

    public void handleKeyEvent(int key, boolean state) {}
}
