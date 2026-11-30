package net.minecraft.entity;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class FallingBlockEntity extends Entity {
    public int block;
    public int fallingTicks = 0;

    public FallingBlockEntity(World world) {
        super(world);
    }

    public FallingBlockEntity(World world, float x, float y, float z, int block) {
        super(world);
        this.block = block;
        this.blocksBuilding = true;
        this.setSize(0.98F, 0.98F);
        this.eyeHeight = this.height / 2.0F;
        this.setPosition(x, y, z);
        this.velocityX = 0.0;
        this.velocityY = 0.0;
        this.velocityZ = 0.0;
        this.makesSteps = false;
        this.lastX = x;
        this.lastY = y;
        this.lastZ = z;
    }

    @Override
    public boolean hasCollision() {
        return !this.removed;
    }

    @Override
    public void tick() {
        if (this.block == 0) {
            this.remove();
        } else {
            this.lastX = this.x;
            this.lastY = this.y;
            this.lastZ = this.z;
            this.fallingTicks++;
            this.velocityY -= 0.04F;
            this.move(this.velocityX, this.velocityY, this.velocityZ);
            this.velocityX *= 0.98F;
            this.velocityY *= 0.98F;
            this.velocityZ *= 0.98F;
            int var1 = MathHelper.floor(this.x);
            int var2 = MathHelper.floor(this.y);
            int var3 = MathHelper.floor(this.z);
            if (this.world.getBlock(var1, var2, var3) == this.block) {
                this.world.setBlock(var1, var2, var3, 0);
            }

            if (this.onGround) {
                this.velocityX *= 0.7F;
                this.velocityZ *= 0.7F;
                this.velocityY *= -0.5;
                this.remove();
                if (!this.world.canPlace(this.block, var1, var2, var3, true)
                        || !this.world.setBlock(var1, var2, var3, this.block)) {
                    this.dropItem(this.block, 1);
                }
            } else if (this.fallingTicks > 100) {
                this.dropItem(this.block, 1);
                this.remove();
            }
        }
    }

    @Override
    protected void writeCustomNbt(NbtCompound nbt) {
        nbt.putByte("Tile", (byte) this.block);
    }

    @Override
    protected void readCustomNbt(NbtCompound nbt) {
        this.block = nbt.getByte("Tile") & 255;
    }

    @Override
    public float getShadowHeightOffset() {
        return 0.0F;
    }

    public World getWorld() {
        return this.world;
    }
}
