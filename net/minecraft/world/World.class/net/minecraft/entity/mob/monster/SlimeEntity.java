package net.minecraft.entity.mob.monster;

import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

public class SlimeEntity extends MobEntity implements Monster {
    public float stretch;
    public float lastStretch;
    private int jumpTimer = 0;
    public int size = 1;

    public SlimeEntity(World world) {
        super(world);
        this.texture = "/mob/slime.png";
        this.size = 1 << this.random.nextInt(3);
        this.eyeHeight = 0.0F;
        this.jumpTimer = this.random.nextInt(20) + 10;
        this.setSize(this.size);
    }

    public void setSize(int size) {
        this.size = size;
        this.setSize(0.6F * size, 0.6F * size);
        this.health = size * size;
        this.setPosition(this.x, this.y, this.z);
    }

    @Override
    public void writeCustomNbt(NbtCompound nbt) {
        super.writeCustomNbt(nbt);
        nbt.putInt("Size", this.size - 1);
    }

    @Override
    public void readCustomNbt(NbtCompound nbt) {
        super.readCustomNbt(nbt);
        this.size = nbt.getInt("Size") + 1;
    }

    @Override
    public void tick() {
        this.lastStretch = this.stretch;
        boolean var1 = this.onGround;
        super.tick();
        if (this.onGround && !var1) {
            for (int var2 = 0; var2 < this.size * 8; var2++) {
                float var3 = this.random.nextFloat() * (float) Math.PI * 2.0F;
                float var4 = this.random.nextFloat() * 0.5F + 0.5F;
                float var5 = MathHelper.sin(var3) * this.size * 0.5F * var4;
                float var6 = MathHelper.cos(var3) * this.size * 0.5F * var4;
                this.world.addParticle(
                        "slime", this.x + var5, this.shape.minY, this.z + var6, 0.0, 0.0, 0.0);
            }

            if (this.size > 2) {
                this.world.playSound(
                        this,
                        "mob.slime",
                        this.getSoundVolume(),
                        ((this.random.nextFloat() - this.random.nextFloat()) * 0.2F + 1.0F) / 0.8F);
            }

            this.stretch = -0.5F;
        }

        this.stretch *= 0.6F;
    }

    @Override
    protected void aiTick() {
        PlayerEntity var1 = this.world.getNearestPlayer(this, 16.0);
        if (var1 != null) {
            this.lookAt(var1, 10.0F);
        }

        if (this.onGround && this.jumpTimer-- <= 0) {
            this.jumpTimer = this.random.nextInt(20) + 10;
            if (var1 != null) {
                this.jumpTimer /= 3;
            }

            this.jumping = true;
            if (this.size > 1) {
                this.world.playSound(
                        this,
                        "mob.slime",
                        this.getSoundVolume(),
                        ((this.random.nextFloat() - this.random.nextFloat()) * 0.2F + 1.0F) * 0.8F);
            }

            this.stretch = 1.0F;
            this.sidewaysSpeed = 1.0F - this.random.nextFloat() * 2.0F;
            this.forwardSpeed = 1 * this.size;
        } else {
            this.jumping = false;
            if (this.onGround) {
                this.sidewaysSpeed = this.forwardSpeed = 0.0F;
            }
        }
    }

    @Override
    public void remove() {
        if (this.size > 1 && this.health == 0) {
            for (int var1 = 0; var1 < 4; var1++) {
                float var2 = (var1 % 2 - 0.5F) * this.size / 4.0F;
                float var3 = (var1 / 2 - 0.5F) * this.size / 4.0F;
                SlimeEntity var4 = new SlimeEntity(this.world);
                var4.setSize(this.size / 2);
                var4.setPositionAndAngles(
                        this.x + var2,
                        this.y + 0.5,
                        this.z + var3,
                        this.random.nextFloat() * 360.0F,
                        0.0F);
                this.world.addEntity(var4);
            }
        }

        super.remove();
    }

    @Override
    public void onPlayerCollision(PlayerEntity player) {
        if (this.size > 1
                && this.canSee(player)
                && this.distanceTo(player) < 0.6 * this.size
                && player.takeDamage(this, this.size)) {
            this.world.playSound(
                    this,
                    "mob.slimeattack",
                    1.0F,
                    (this.random.nextFloat() - this.random.nextFloat()) * 0.2F + 1.0F);
        }
    }

    @Override
    protected String getHurtSound() {
        return "mob.slime";
    }

    @Override
    protected String getDeathSound() {
        return "mob.slime";
    }

    @Override
    protected int getDropItem() {
        return this.size == 1 ? Item.SLIMEBALL.id : 0;
    }

    @Override
    public boolean canSpawn() {
        WorldChunk var1 = this.world.getChunk(MathHelper.floor(this.x), MathHelper.floor(this.y));
        return (this.size == 1 || this.world.difficulty > 0)
                && this.random.nextInt(10) == 0
                && var1.getRandomForSlime(987234911L).nextInt(10) == 0
                && this.y < 16.0;
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F;
    }
}
