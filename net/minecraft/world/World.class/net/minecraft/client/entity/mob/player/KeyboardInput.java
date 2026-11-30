package net.minecraft.client.entity.mob.player;

import net.minecraft.client.options.GameOptions;
import net.minecraft.entity.mob.player.PlayerEntity;

public class KeyboardInput extends Input {
    private boolean[] inputKeys = new boolean[10];
    private GameOptions options;

    public KeyboardInput(GameOptions options) {
        this.options = options;
    }

    @Override
    public void handleKeyEvent(int key, boolean state) {
        byte var3 = -1;
        if (key == this.options.forwardKey.keyCode) {
            var3 = 0;
        }

        if (key == this.options.backKey.keyCode) {
            var3 = 1;
        }

        if (key == this.options.leftKey.keyCode) {
            var3 = 2;
        }

        if (key == this.options.rightKey.keyCode) {
            var3 = 3;
        }

        if (key == this.options.jumpKey.keyCode) {
            var3 = 4;
        }

        if (key == this.options.sneakKey.keyCode) {
            var3 = 5;
        }

        if (var3 >= 0) {
            this.inputKeys[var3] = state;
        }
    }

    @Override
    public void releaseAllKeys() {
        for (int var1 = 0; var1 < 10; var1++) {
            this.inputKeys[var1] = false;
        }
    }

    @Override
    public void tick(PlayerEntity player) {
        this.movementSideways = 0.0F;
        this.movementForward = 0.0F;
        if (this.inputKeys[0]) {
            this.movementForward++;
        }

        if (this.inputKeys[1]) {
            this.movementForward--;
        }

        if (this.inputKeys[2]) {
            this.movementSideways++;
        }

        if (this.inputKeys[3]) {
            this.movementSideways--;
        }

        this.jumping = this.inputKeys[4];
        this.sneaking = this.inputKeys[5];
        if (this.sneaking) {
            this.movementSideways = (float) (this.movementSideways * 0.3);
            this.movementForward = (float) (this.movementForward * 0.3);
        }
    }
}
