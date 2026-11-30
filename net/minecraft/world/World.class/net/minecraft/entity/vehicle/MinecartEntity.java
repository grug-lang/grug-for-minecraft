package net.minecraft.entity.vehicle;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

public class MinecartEntity extends Entity implements Inventory {
    private ItemStack[] inventory = new ItemStack[36];
    public int damage = 0;
    public int damagedTimer = 0;
    public int damagedSwingDir = 1;
    private boolean flipped = false;
    public int type;
    public int fuel;
    public double pushX;
    public double pushZ;
    private static final int[][][] ADJACENT_RAIL_POSITIONS_BY_SHAPE =
            new int[][][] {
                {{0, 0, -1}, {0, 0, 1}},
                {{-1, 0, 0}, {1, 0, 0}},
                {{-1, -1, 0}, {1, 0, 0}},
                {{-1, 0, 0}, {1, -1, 0}},
                {{0, 0, -1}, {0, -1, 1}},
                {{0, -1, -1}, {0, 0, 1}},
                {{0, 0, 1}, {1, 0, 0}},
                {{0, 0, 1}, {-1, 0, 0}},
                {{0, 0, -1}, {-1, 0, 0}},
                {{0, 0, -1}, {1, 0, 0}}
            };
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private double lerpYaw;
    private double lerpPitch;

    public MinecartEntity(World world) {
        super(world);
        this.blocksBuilding = true;
        this.setSize(0.98F, 0.7F);
        this.eyeHeight = this.height / 2.0F;
        this.makesSteps = false;
    }

    @Override
    public Box getCollisionAgainstShape(Entity other) {
        return other.shape;
    }

    @Override
    public Box getCollisionShape() {
        return this.shape;
    }

    @Override
    public boolean isPushable() {
        return true;
    }

    public MinecartEntity(World world, double x, double y, double z, int type) {
        this(world);
        this.setPosition(x, y + this.eyeHeight, z);
        this.velocityX = 0.0;
        this.velocityY = 0.0;
        this.velocityZ = 0.0;
        this.lastX = x;
        this.lastY = y;
        this.lastZ = z;
        this.type = type;
    }

    @Override
    public double getMountHeight() {
        return this.height * 0.0 - 0.3F;
    }

    @Override
    public boolean takeDamage(Entity source, int amount) {
        this.damagedSwingDir = -this.damagedSwingDir;
        this.damagedTimer = 10;
        this.damage += amount * 10;
        if (this.damage > 40) {
            this.dropItem(Item.MINECART.id, 1, 0.0F);
            if (this.type == 1) {
                this.dropItem(Block.CHEST.id, 1, 0.0F);
            } else if (this.type == 2) {
                this.dropItem(Block.FURNACE.id, 1, 0.0F);
            }

            this.remove();
        }

        return true;
    }

    @Override
    public boolean hasCollision() {
        return !this.removed;
    }

    @Override
    public void remove() {
        for (int var1 = 0; var1 < this.getSize(); var1++) {
            ItemStack var2 = this.getItem(var1);
            if (var2 != null) {
                float var3 = this.random.nextFloat() * 0.8F + 0.1F;
                float var4 = this.random.nextFloat() * 0.8F + 0.1F;
                float var5 = this.random.nextFloat() * 0.8F + 0.1F;

                while (var2.size > 0) {
                    int var6 = this.random.nextInt(21) + 10;
                    if (var6 > var2.size) {
                        var6 = var2.size;
                    }

                    var2.size -= var6;
                    ItemEntity var7 =
                            new ItemEntity(
                                    this.world,
                                    this.x + var3,
                                    this.y + var4,
                                    this.z + var5,
                                    new ItemStack(var2.id, var6, var2.metadata));
                    float var8 = 0.05F;
                    var7.velocityX = (float) this.random.nextGaussian() * var8;
                    var7.velocityY = (float) this.random.nextGaussian() * var8 + 0.2F;
                    var7.velocityZ = (float) this.random.nextGaussian() * var8;
                    this.world.addEntity(var7);
                }
            }
        }

        super.remove();
    }

    @Override
    public void tick() {
        if (this.world.isMultiplayer) {
            if (this.lerpSteps > 0) {
                double var41 = this.x + (this.lerpX - this.x) / this.lerpSteps;
                double var42 = this.y + (this.lerpY - this.y) / this.lerpSteps;
                double var5 = this.z + (this.lerpZ - this.z) / this.lerpSteps;
                double var43 = this.lerpYaw - this.yaw;

                while (var43 < -180.0) {
                    var43 += 360.0;
                }

                while (var43 >= 180.0) {
                    var43 -= 360.0;
                }

                this.yaw = (float) (this.yaw + var43 / this.lerpSteps);
                this.pitch = (float) (this.pitch + (this.lerpPitch - this.pitch) / this.lerpSteps);
                this.lerpSteps--;
                this.setPosition(var41, var42, var5);
                this.setRotation(this.yaw, this.pitch);
            } else {
                this.setPosition(this.x, this.y, this.z);
                this.setRotation(this.yaw, this.pitch);
            }
        } else {
            if (this.damagedTimer > 0) {
                this.damagedTimer--;
            }

            if (this.damage > 0) {
                this.damage--;
            }

            this.lastX = this.x;
            this.lastY = this.y;
            this.lastZ = this.z;
            this.velocityY -= 0.04F;
            int var1 = MathHelper.floor(this.x);
            int var2 = MathHelper.floor(this.y);
            int var3 = MathHelper.floor(this.z);
            if (this.world.getBlock(var1, var2 - 1, var3) == Block.RAIL.id) {
                var2--;
            }

            double var4 = 0.4;
            boolean var6 = false;
            double var7 = 0.0078125;
            if (this.world.getBlock(var1, var2, var3) == Block.RAIL.id) {
                Vec3d var9 = this.snapPositionToRail(this.x, this.y, this.z);
                int var10 = this.world.getBlockMetadata(var1, var2, var3);
                this.y = var2;
                if (var10 >= 2 && var10 <= 5) {
                    this.y = var2 + 1;
                }

                if (var10 == 2) {
                    this.velocityX -= var7;
                }

                if (var10 == 3) {
                    this.velocityX += var7;
                }

                if (var10 == 4) {
                    this.velocityZ += var7;
                }

                if (var10 == 5) {
                    this.velocityZ -= var7;
                }

                int[][] var11 = ADJACENT_RAIL_POSITIONS_BY_SHAPE[var10];
                double var12 = var11[1][0] - var11[0][0];
                double var14 = var11[1][2] - var11[0][2];
                double var16 = Math.sqrt(var12 * var12 + var14 * var14);
                double var18 = this.velocityX * var12 + this.velocityZ * var14;
                if (var18 < 0.0) {
                    var12 = -var12;
                    var14 = -var14;
                }

                double var20 =
                        Math.sqrt(
                                this.velocityX * this.velocityX + this.velocityZ * this.velocityZ);
                this.velocityX = var20 * var12 / var16;
                this.velocityZ = var20 * var14 / var16;
                double var22 = 0.0;
                double var24 = var1 + 0.5 + var11[0][0] * 0.5;
                double var26 = var3 + 0.5 + var11[0][2] * 0.5;
                double var28 = var1 + 0.5 + var11[1][0] * 0.5;
                double var30 = var3 + 0.5 + var11[1][2] * 0.5;
                var12 = var28 - var24;
                var14 = var30 - var26;
                if (var12 == 0.0) {
                    this.x = var1 + 0.5;
                    var22 = this.z - var3;
                } else if (var14 == 0.0) {
                    this.z = var3 + 0.5;
                    var22 = this.x - var1;
                } else {
                    double var32 = this.x - var24;
                    double var34 = this.z - var26;
                    double var36 = (var32 * var12 + var34 * var14) * 2.0;
                    var22 = var36;
                }

                this.x = var24 + var12 * var22;
                this.z = var26 + var14 * var22;
                this.setPosition(this.x, this.y + this.eyeHeight, this.z);
                double var52 = this.velocityX;
                double var53 = this.velocityZ;
                if (this.rider != null) {
                    var52 *= 0.75;
                    var53 *= 0.75;
                }

                if (var52 < -var4) {
                    var52 = -var4;
                }

                if (var52 > var4) {
                    var52 = var4;
                }

                if (var53 < -var4) {
                    var53 = -var4;
                }

                if (var53 > var4) {
                    var53 = var4;
                }

                this.move(var52, 0.0, var53);
                if (var11[0][1] != 0
                        && MathHelper.floor(this.x) - var1 == var11[0][0]
                        && MathHelper.floor(this.z) - var3 == var11[0][2]) {
                    this.setPosition(this.x, this.y + var11[0][1], this.z);
                } else if (var11[1][1] != 0
                        && MathHelper.floor(this.x) - var1 == var11[1][0]
                        && MathHelper.floor(this.z) - var3 == var11[1][2]) {
                    this.setPosition(this.x, this.y + var11[1][1], this.z);
                }

                if (this.rider != null) {
                    this.velocityX *= 0.997F;
                    this.velocityY *= 0.0;
                    this.velocityZ *= 0.997F;
                } else {
                    if (this.type == 2) {
                        double var54 =
                                MathHelper.sqrt(this.pushX * this.pushX + this.pushZ * this.pushZ);
                        if (var54 > 0.01) {
                            var6 = true;
                            this.pushX /= var54;
                            this.pushZ /= var54;
                            double var38 = 0.04;
                            this.velocityX *= 0.8F;
                            this.velocityY *= 0.0;
                            this.velocityZ *= 0.8F;
                            this.velocityX = this.velocityX + this.pushX * var38;
                            this.velocityZ = this.velocityZ + this.pushZ * var38;
                        } else {
                            this.velocityX *= 0.9F;
                            this.velocityY *= 0.0;
                            this.velocityZ *= 0.9F;
                        }
                    }

                    this.velocityX *= 0.96F;
                    this.velocityY *= 0.0;
                    this.velocityZ *= 0.96F;
                }

                Vec3d var55 = this.snapPositionToRail(this.x, this.y, this.z);
                if (var55 != null && var9 != null) {
                    double var37 = (var9.y - var55.y) * 0.05;
                    var20 =
                            Math.sqrt(
                                    this.velocityX * this.velocityX
                                            + this.velocityZ * this.velocityZ);
                    if (var20 > 0.0) {
                        this.velocityX = this.velocityX / var20 * (var20 + var37);
                        this.velocityZ = this.velocityZ / var20 * (var20 + var37);
                    }

                    this.setPosition(this.x, var55.y, this.z);
                }

                int var56 = MathHelper.floor(this.x);
                int var57 = MathHelper.floor(this.z);
                if (var56 != var1 || var57 != var3) {
                    var20 =
                            Math.sqrt(
                                    this.velocityX * this.velocityX
                                            + this.velocityZ * this.velocityZ);
                    this.velocityX = var20 * (var56 - var1);
                    this.velocityZ = var20 * (var57 - var3);
                }

                if (this.type == 2) {
                    double var39 =
                            MathHelper.sqrt(this.pushX * this.pushX + this.pushZ * this.pushZ);
                    if (var39 > 0.01
                            && this.velocityX * this.velocityX + this.velocityZ * this.velocityZ
                                    > 0.001) {
                        this.pushX /= var39;
                        this.pushZ /= var39;
                        if (this.pushX * this.velocityX + this.pushZ * this.velocityZ < 0.0) {
                            this.pushX = 0.0;
                            this.pushZ = 0.0;
                        } else {
                            this.pushX = this.velocityX;
                            this.pushZ = this.velocityZ;
                        }
                    }
                }
            } else {
                if (this.velocityX < -var4) {
                    this.velocityX = -var4;
                }

                if (this.velocityX > var4) {
                    this.velocityX = var4;
                }

                if (this.velocityZ < -var4) {
                    this.velocityZ = -var4;
                }

                if (this.velocityZ > var4) {
                    this.velocityZ = var4;
                }

                if (this.onGround) {
                    this.velocityX *= 0.5;
                    this.velocityY *= 0.5;
                    this.velocityZ *= 0.5;
                }

                this.move(this.velocityX, this.velocityY, this.velocityZ);
                if (!this.onGround) {
                    this.velocityX *= 0.95F;
                    this.velocityY *= 0.95F;
                    this.velocityZ *= 0.95F;
                }
            }

            this.pitch = 0.0F;
            double var44 = this.lastX - this.x;
            double var45 = this.lastZ - this.z;
            if (var44 * var44 + var45 * var45 > 0.001) {
                this.yaw = (float) (Math.atan2(var45, var44) * 180.0 / Math.PI);
                if (this.flipped) {
                    this.yaw += 180.0F;
                }
            }

            double var13 = this.yaw - this.lastYaw;

            while (var13 >= 180.0) {
                var13 -= 360.0;
            }

            while (var13 < -180.0) {
                var13 += 360.0;
            }

            if (var13 < -170.0 || var13 >= 170.0) {
                this.yaw += 180.0F;
                this.flipped = !this.flipped;
            }

            this.setRotation(this.yaw, this.pitch);
            List var15 = this.world.getEntities(this, this.shape.grown(0.2F, 0.0, 0.2F));
            if (var15 != null && var15.size() > 0) {
                for (int var48 = 0; var48 < var15.size(); var48++) {
                    Entity var17 = (Entity) var15.get(var48);
                    if (var17 != this.rider
                            && var17.isPushable()
                            && var17 instanceof MinecartEntity) {
                        var17.push(this);
                    }
                }
            }

            if (this.rider != null && this.rider.removed) {
                this.rider = null;
            }

            if (var6 && this.random.nextInt(4) == 0) {
                this.fuel--;
                if (this.fuel < 0) {
                    this.pushX = this.pushZ = 0.0;
                }

                this.world.addParticle("largesmoke", this.x, this.y + 0.8, this.z, 0.0, 0.0, 0.0);
            }
        }
    }

    public Vec3d snapPositionToRailWithOffset(double x, double y, double z, double offset) {
        int var9 = MathHelper.floor(x);
        int var10 = MathHelper.floor(y);
        int var11 = MathHelper.floor(z);
        if (this.world.getBlock(var9, var10 - 1, var11) == Block.RAIL.id) {
            var10--;
        }

        if (this.world.getBlock(var9, var10, var11) == Block.RAIL.id) {
            int var12 = this.world.getBlockMetadata(var9, var10, var11);
            y = var10;
            if (var12 >= 2 && var12 <= 5) {
                y = var10 + 1;
            }

            int[][] var13 = ADJACENT_RAIL_POSITIONS_BY_SHAPE[var12];
            double var14 = var13[1][0] - var13[0][0];
            double var16 = var13[1][2] - var13[0][2];
            double var18 = Math.sqrt(var14 * var14 + var16 * var16);
            var14 /= var18;
            var16 /= var18;
            x += var14 * offset;
            z += var16 * offset;
            if (var13[0][1] != 0
                    && MathHelper.floor(x) - var9 == var13[0][0]
                    && MathHelper.floor(z) - var11 == var13[0][2]) {
                y += var13[0][1];
            } else if (var13[1][1] != 0
                    && MathHelper.floor(x) - var9 == var13[1][0]
                    && MathHelper.floor(z) - var11 == var13[1][2]) {
                y += var13[1][1];
            }

            return this.snapPositionToRail(x, y, z);
        } else {
            return null;
        }
    }

    public Vec3d snapPositionToRail(double x, double y, double z) {
        int var7 = MathHelper.floor(x);
        int var8 = MathHelper.floor(y);
        int var9 = MathHelper.floor(z);
        if (this.world.getBlock(var7, var8 - 1, var9) == Block.RAIL.id) {
            var8--;
        }

        if (this.world.getBlock(var7, var8, var9) == Block.RAIL.id) {
            int var10 = this.world.getBlockMetadata(var7, var8, var9);
            y = var8;
            if (var10 >= 2 && var10 <= 5) {
                y = var8 + 1;
            }

            int[][] var11 = ADJACENT_RAIL_POSITIONS_BY_SHAPE[var10];
            double var12 = 0.0;
            double var14 = var7 + 0.5 + var11[0][0] * 0.5;
            double var16 = var8 + 0.5 + var11[0][1] * 0.5;
            double var18 = var9 + 0.5 + var11[0][2] * 0.5;
            double var20 = var7 + 0.5 + var11[1][0] * 0.5;
            double var22 = var8 + 0.5 + var11[1][1] * 0.5;
            double var24 = var9 + 0.5 + var11[1][2] * 0.5;
            double var26 = var20 - var14;
            double var28 = (var22 - var16) * 2.0;
            double var30 = var24 - var18;
            if (var26 == 0.0) {
                x = var7 + 0.5;
                var12 = z - var9;
            } else if (var30 == 0.0) {
                z = var9 + 0.5;
                var12 = x - var7;
            } else {
                double var32 = x - var14;
                double var34 = z - var18;
                double var36 = (var32 * var26 + var34 * var30) * 2.0;
                var12 = var36;
            }

            x = var14 + var26 * var12;
            y = var16 + var28 * var12;
            z = var18 + var30 * var12;
            if (var28 < 0.0) {
                y++;
            }

            if (var28 > 0.0) {
                y += 0.5;
            }

            return Vec3d.fromPool(x, y, z);
        } else {
            return null;
        }
    }

    @Override
    protected void writeCustomNbt(NbtCompound nbt) {
        nbt.putInt("Type", this.type);
        if (this.type == 2) {
            nbt.putDouble("PushX", this.pushX);
            nbt.putDouble("PushZ", this.pushZ);
            nbt.putShort("Fuel", (short) this.fuel);
        } else if (this.type == 1) {
            NbtList var2 = new NbtList();

            for (int var3 = 0; var3 < this.inventory.length; var3++) {
                if (this.inventory[var3] != null) {
                    NbtCompound var4 = new NbtCompound();
                    var4.putByte("Slot", (byte) var3);
                    this.inventory[var3].writeNbt(var4);
                    var2.addElement(var4);
                }
            }

            nbt.put("Items", var2);
        }
    }

    @Override
    protected void readCustomNbt(NbtCompound nbt) {
        this.type = nbt.getInt("Type");
        if (this.type == 2) {
            this.pushX = nbt.getDouble("PushX");
            this.pushZ = nbt.getDouble("PushZ");
            this.fuel = nbt.getShort("Fuel");
        } else if (this.type == 1) {
            NbtList var2 = nbt.getList("Items");
            this.inventory = new ItemStack[this.getSize()];

            for (int var3 = 0; var3 < var2.size(); var3++) {
                NbtCompound var4 = (NbtCompound) var2.get(var3);
                int var5 = var4.getByte("Slot") & 255;
                if (var5 >= 0 && var5 < this.inventory.length) {
                    this.inventory[var5] = new ItemStack(var4);
                }
            }
        }
    }

    @Override
    public float getShadowHeightOffset() {
        return 0.0F;
    }

    @Override
    public void push(Entity entity) {
        if (entity != this.rider) {
            if (entity instanceof MobEntity
                    && !(entity instanceof PlayerEntity)
                    && this.type == 0
                    && this.velocityX * this.velocityX + this.velocityZ * this.velocityZ > 0.01
                    && this.rider == null
                    && entity.vehicle == null) {
                entity.startRiding(this);
            }

            double var2 = entity.x - this.x;
            double var4 = entity.z - this.z;
            double var6 = var2 * var2 + var4 * var4;
            if (var6 >= 1.0E-4F) {
                var6 = MathHelper.sqrt(var6);
                var2 /= var6;
                var4 /= var6;
                double var8 = 1.0 / var6;
                if (var8 > 1.0) {
                    var8 = 1.0;
                }

                var2 *= var8;
                var4 *= var8;
                var2 *= 0.1F;
                var4 *= 0.1F;
                var2 *= 1.0F - this.pushSpeedReduction;
                var4 *= 1.0F - this.pushSpeedReduction;
                var2 *= 0.5;
                var4 *= 0.5;
                if (entity instanceof MinecartEntity) {
                    double var10 = entity.velocityX + this.velocityX;
                    double var12 = entity.velocityZ + this.velocityZ;
                    if (((MinecartEntity) entity).type == 2 && this.type != 2) {
                        this.velocityX *= 0.2F;
                        this.velocityZ *= 0.2F;
                        this.addVelocity(entity.velocityX - var2, 0.0, entity.velocityZ - var4);
                        entity.velocityX *= 0.7F;
                        entity.velocityZ *= 0.7F;
                    } else if (((MinecartEntity) entity).type != 2 && this.type == 2) {
                        entity.velocityX *= 0.2F;
                        entity.velocityZ *= 0.2F;
                        entity.addVelocity(this.velocityX + var2, 0.0, this.velocityZ + var4);
                        this.velocityX *= 0.7F;
                        this.velocityZ *= 0.7F;
                    } else {
                        var10 /= 2.0;
                        var12 /= 2.0;
                        this.velocityX *= 0.2F;
                        this.velocityZ *= 0.2F;
                        this.addVelocity(var10 - var2, 0.0, var12 - var4);
                        entity.velocityX *= 0.2F;
                        entity.velocityZ *= 0.2F;
                        entity.addVelocity(var10 + var2, 0.0, var12 + var4);
                    }
                } else {
                    this.addVelocity(-var2, 0.0, -var4);
                    entity.addVelocity(var2 / 4.0, 0.0, var4 / 4.0);
                }
            }
        }
    }

    @Override
    public int getSize() {
        return 27;
    }

    @Override
    public ItemStack getItem(int slot) {
        return this.inventory[slot];
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (this.inventory[slot] != null) {
            if (this.inventory[slot].size <= amount) {
                ItemStack var4 = this.inventory[slot];
                this.inventory[slot] = null;
                return var4;
            } else {
                ItemStack var3 = this.inventory[slot].split(amount);
                if (this.inventory[slot].size == 0) {
                    this.inventory[slot] = null;
                }

                return var3;
            }
        } else {
            return null;
        }
    }

    @Override
    public void setItem(int slot, ItemStack item) {
        this.inventory[slot] = item;
        if (item != null && item.size > this.getMaxStackSize()) {
            item.size = this.getMaxStackSize();
        }
    }

    @Override
    public String getInventoryName() {
        return "Minecart";
    }

    @Override
    public int getMaxStackSize() {
        return 64;
    }

    @Override
    public void markDirty() {}

    @Override
    public boolean interact(PlayerEntity player) {
        if (this.type == 0) {
            player.startRiding(this);
        } else if (this.type == 1) {
            player.openChestMenu(this);
        } else if (this.type == 2) {
            ItemStack var2 = player.inventory.getSelectedItem();
            if (var2 != null && var2.id == Item.COAL.id) {
                if (--var2.size == 0) {
                    player.inventory.setItem(player.inventory.selectedSlot, null);
                }

                this.fuel += 1200;
            }

            this.pushX = this.x - player.x;
            this.pushZ = this.z - player.z;
        }

        return true;
    }

    @Override
    public void lerpPositionAndAngles(
            double x, double y, double z, float yaw, float pitch, int steps) {
        this.lerpX = x;
        this.lerpY = y;
        this.lerpZ = z;
        this.lerpYaw = yaw;
        this.lerpPitch = pitch;
        this.lerpSteps = steps;
    }
}
