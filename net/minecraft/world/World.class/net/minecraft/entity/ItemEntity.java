package net.minecraft.entity;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

public class ItemEntity extends Entity {
    public ItemStack item;
    private int renderTicks;
    public int age = 0;
    public int pickUpDelay;
    private int health = 5;
    public float bobOffset = (float) (Math.random() * Math.PI * 2.0);

    public ItemEntity(World world, double x, double y, double z, ItemStack item) {
        super(world);
        this.setSize(0.25F, 0.25F);
        this.eyeHeight = this.height / 2.0F;
        this.setPosition(x, y, z);
        this.item = item;
        this.yaw = (float) (Math.random() * 360.0);
        this.velocityX = (float) (Math.random() * 0.2F - 0.1F);
        this.velocityY = 0.2F;
        this.velocityZ = (float) (Math.random() * 0.2F - 0.1F);
        this.makesSteps = false;
    }

    public ItemEntity(World world) {
        super(world);
        this.setSize(0.25F, 0.25F);
        this.eyeHeight = this.height / 2.0F;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.pickUpDelay > 0) {
            this.pickUpDelay--;
        }

        this.lastX = this.x;
        this.lastY = this.y;
        this.lastZ = this.z;
        this.velocityY -= 0.04F;
        if (this.world.getMaterial(
                        MathHelper.floor(this.x),
                        MathHelper.floor(this.y),
                        MathHelper.floor(this.z))
                == Material.LAVA) {
            this.velocityY = 0.2F;
            this.velocityX = (this.random.nextFloat() - this.random.nextFloat()) * 0.2F;
            this.velocityZ = (this.random.nextFloat() - this.random.nextFloat()) * 0.2F;
            this.world.playSound(this, "random.fizz", 0.4F, 2.0F + this.random.nextFloat() * 0.4F);
        }

        this.checkBlockCollisions(this.x, this.y, this.z);
        this.checkWaterCollisions();
        this.move(this.velocityX, this.velocityY, this.velocityZ);
        float var1 = 0.98F;
        if (this.onGround) {
            var1 = 0.58800006F;
            int var2 =
                    this.world.getBlock(
                            MathHelper.floor(this.x),
                            MathHelper.floor(this.shape.minY) - 1,
                            MathHelper.floor(this.z));
            if (var2 > 0) {
                var1 = Block.BY_ID[var2].slipperiness * 0.98F;
            }
        }

        this.velocityX *= var1;
        this.velocityY *= 0.98F;
        this.velocityZ *= var1;
        if (this.onGround) {
            this.velocityY *= -0.5;
        }

        this.renderTicks++;
        this.age++;
        if (this.age >= 6000) {
            this.remove();
        }
    }

    @Override
    public boolean checkWaterCollisions() {
        return this.world.applyLiquidDrag(this.shape, Material.WATER, this);
    }

    private boolean checkBlockCollisions(double x, double y, double z) {
        int var7 = MathHelper.floor(x);
        int var8 = MathHelper.floor(y);
        int var9 = MathHelper.floor(z);
        double var10 = x - var7;
        double var12 = y - var8;
        double var14 = z - var9;
        if (Block.IS_SOLID[this.world.getBlock(var7, var8, var9)]) {
            boolean var16 = !Block.IS_SOLID[this.world.getBlock(var7 - 1, var8, var9)];
            boolean var17 = !Block.IS_SOLID[this.world.getBlock(var7 + 1, var8, var9)];
            boolean var18 = !Block.IS_SOLID[this.world.getBlock(var7, var8 - 1, var9)];
            boolean var19 = !Block.IS_SOLID[this.world.getBlock(var7, var8 + 1, var9)];
            boolean var20 = !Block.IS_SOLID[this.world.getBlock(var7, var8, var9 - 1)];
            boolean var21 = !Block.IS_SOLID[this.world.getBlock(var7, var8, var9 + 1)];
            byte var22 = -1;
            double var23 = 9999.0;
            if (var16 && var10 < var23) {
                var23 = var10;
                var22 = 0;
            }

            if (var17 && 1.0 - var10 < var23) {
                var23 = 1.0 - var10;
                var22 = 1;
            }

            if (var18 && var12 < var23) {
                var23 = var12;
                var22 = 2;
            }

            if (var19 && 1.0 - var12 < var23) {
                var23 = 1.0 - var12;
                var22 = 3;
            }

            if (var20 && var14 < var23) {
                var23 = var14;
                var22 = 4;
            }

            if (var21 && 1.0 - var14 < var23) {
                var23 = 1.0 - var14;
                var22 = 5;
            }

            float var25 = this.random.nextFloat() * 0.2F + 0.1F;
            if (var22 == 0) {
                this.velocityX = -var25;
            }

            if (var22 == 1) {
                this.velocityX = var25;
            }

            if (var22 == 2) {
                this.velocityY = -var25;
            }

            if (var22 == 3) {
                this.velocityY = var25;
            }

            if (var22 == 4) {
                this.velocityZ = -var25;
            }

            if (var22 == 5) {
                this.velocityZ = var25;
            }
        }

        return false;
    }

    @Override
    protected void takeFireDamage(int amount) {
        this.takeDamage(null, amount);
    }

    @Override
    public boolean takeDamage(Entity source, int amount) {
        this.health -= amount;
        if (this.health <= 0) {
            this.remove();
        }

        return false;
    }

    @Override
    public void writeCustomNbt(NbtCompound nbt) {
        nbt.putShort("Health", (byte) this.health);
        nbt.putShort("Age", (short) this.age);
        nbt.putCompound("Item", this.item.writeNbt(new NbtCompound()));
    }

    @Override
    public void readCustomNbt(NbtCompound nbt) {
        this.health = nbt.getShort("Health") & 255;
        this.age = nbt.getShort("Age");
        NbtCompound var2 = nbt.getCompound("Item");
        this.item = new ItemStack(var2);
    }

    @Override
    public void onPlayerCollision(PlayerEntity player) {
        if (!this.world.isMultiplayer) {
            int var2 = this.item.size;
            if (this.pickUpDelay == 0 && player.inventory.addItem(this.item)) {
                this.world.playSound(
                        this,
                        "random.pop",
                        0.2F,
                        ((this.random.nextFloat() - this.random.nextFloat()) * 0.7F + 1.0F) * 2.0F);
                player.pickUp(this, var2);
                this.remove();
            }
        }
    }
}
