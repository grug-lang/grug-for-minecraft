package net.minecraft.entity;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class PrimedTntEntity extends Entity {
    public int fuseTimer = 0;

    public PrimedTntEntity(World world) {
        super(world);
        this.blocksBuilding = true;
        this.setSize(0.98F, 0.98F);
        this.eyeHeight = this.height / 2.0F;
    }

    public PrimedTntEntity(World world, float x, float y, float z) {
        this(world);
        this.setPosition(x, y, z);
        float var5 = (float) (Math.random() * (float) Math.PI * 2.0);
        this.velocityX = -MathHelper.sin(var5 * (float) Math.PI / 180.0F) * 0.02F;
        this.velocityY = 0.2F;
        this.velocityZ = -MathHelper.cos(var5 * (float) Math.PI / 180.0F) * 0.02F;
        this.makesSteps = false;
        this.fuseTimer = 80;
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
        this.lastX = this.x;
        this.lastY = this.y;
        this.lastZ = this.z;
        this.velocityY -= 0.04F;
        this.move(this.velocityX, this.velocityY, this.velocityZ);
        this.velocityX *= 0.98F;
        this.velocityY *= 0.98F;
        this.velocityZ *= 0.98F;
        if (this.onGround) {
            this.velocityX *= 0.7F;
            this.velocityZ *= 0.7F;
            this.velocityY *= -0.5;
        }

        if (this.fuseTimer-- <= 0) {
            this.remove();
            this.explode();
        } else {
            this.world.addParticle("smoke", this.x, this.y + 0.5, this.z, 0.0, 0.0, 0.0);
        }
    }

    private void explode() {
        float var1 = 4.0F;
        this.world.explode(null, this.x, this.y, this.z, var1);
    }

    @Override
    protected void writeCustomNbt(NbtCompound nbt) {
        nbt.putByte("Fuse", (byte) this.fuseTimer);
    }

    @Override
    protected void readCustomNbt(NbtCompound nbt) {
        this.fuseTimer = nbt.getByte("Fuse");
    }

    @Override
    public float getShadowHeightOffset() {
        return 0.0F;
    }
}
