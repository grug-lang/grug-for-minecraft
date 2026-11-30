package net.minecraft.entity;

import net.minecraft.block.Block;
import net.minecraft.block.Block$Sounds;
import net.minecraft.block.LiquidBlock;
import net.minecraft.block.material.Material;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtDouble;
import net.minecraft.nbt.NbtFloat;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;
import java.util.Random;

public abstract class Entity {
    private static int nextNetworkId = 0;
    public int networkId = nextNetworkId++;
    public double viewDistanceScaling = 1.0;
    public boolean blocksBuilding = false;
    public Entity rider;
    public Entity vehicle;
    protected World world;
    public double lastX;
    public double lastY;
    public double lastZ;
    public double x;
    public double y;
    public double z;
    public double velocityX;
    public double velocityY;
    public double velocityZ;
    public float yaw;
    public float pitch;
    public float lastYaw;
    public float lastPitch;
    public final Box shape = Box.of(0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    public boolean onGround = false;
    public boolean collidingHorizontally;
    public boolean collidingVertically;
    public boolean colliding = false;
    public boolean immovable = true;
    public boolean removed = false;
    public float eyeHeight = 0.0F;
    public float width = 0.6F;
    public float height = 1.8F;
    public float lastWalkDistance = 0.0F;
    public float walkDistance = 0.0F;
    protected boolean makesSteps = true;
    protected float fallDistance = 0.0F;
    private int blocksWalkedOn = 1;
    public double prevX;
    public double prevY;
    public double prevZ;
    public float eyeHeightSneakOffset = 0.0F;
    public float stepHeight = 0.0F;
    public boolean noClip = false;
    public float pushSpeedReduction = 0.0F;
    public boolean f_09841856 = false;
    protected Random random = new Random();
    public int ticks = 0;
    public int safeOnFireTime = 1;
    public int onFireTimer = 0;
    protected int breathCapacity = 300;
    protected boolean inWater = false;
    public int invulnerableTimer = 0;
    public int breath = 300;
    private boolean firstTick = true;
    public String skin;
    private double ridingEntityPitchDelta;
    private double ridingEntityYawDelta;
    public boolean inChunk = false;
    public int chunkX;
    public int chunkY;
    public int chunkZ;
    public int lastKnownX;
    public int lastKnownY;
    public int lastKnownZ;

    public Entity(World world) {
        this.world = world;
        this.setPosition(0.0, 0.0, 0.0);
    }

    @Override
    public boolean equals(Object object) {
        return object instanceof Entity ? ((Entity) object).networkId == this.networkId : false;
    }

    @Override
    public int hashCode() {
        return this.networkId;
    }

    protected void resetPos() {
        if (this.world != null) {
            while (this.y > 0.0) {
                this.setPosition(this.x, this.y, this.z);
                if (this.world.getCollisions(this, this.shape).size() == 0) {
                    break;
                }

                this.y++;
            }

            this.velocityX = this.velocityY = this.velocityZ = 0.0;
            this.pitch = 0.0F;
        }
    }

    public void remove() {
        this.removed = true;
    }

    protected void setSize(float width, float height) {
        this.width = width;
        this.height = height;
    }

    protected void setRotation(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public void setPosition(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        float var7 = this.width / 2.0F;
        float var8 = this.height;
        this.shape.set(
                x - var7,
                y - this.eyeHeight + this.eyeHeightSneakOffset,
                z - var7,
                x + var7,
                y - this.eyeHeight + this.eyeHeightSneakOffset + var8,
                z + var7);
    }

    public void updateLocalPlayerCamera(float yaw, float pitch) {
        float var3 = this.pitch;
        float var4 = this.yaw;
        this.yaw = (float) (this.yaw + yaw * 0.15);
        this.pitch = (float) (this.pitch - pitch * 0.15);
        if (this.pitch < -90.0F) {
            this.pitch = -90.0F;
        }

        if (this.pitch > 90.0F) {
            this.pitch = 90.0F;
        }

        this.lastPitch = this.lastPitch + (this.pitch - var3);
        this.lastYaw = this.lastYaw + (this.yaw - var4);
    }

    public void tick() {
        this.baseTick();
    }

    public void baseTick() {
        if (this.vehicle != null && this.vehicle.removed) {
            this.vehicle = null;
        }

        this.ticks++;
        this.lastWalkDistance = this.walkDistance;
        this.lastX = this.x;
        this.lastY = this.y;
        this.lastZ = this.z;
        this.lastPitch = this.pitch;
        this.lastYaw = this.yaw;
        if (this.checkWaterCollisions()) {
            if (!this.inWater && !this.firstTick) {
                float var1 =
                        MathHelper.sqrt(
                                        this.velocityX * this.velocityX * 0.2F
                                                + this.velocityY * this.velocityY
                                                + this.velocityZ * this.velocityZ * 0.2F)
                                * 0.2F;
                if (var1 > 1.0F) {
                    var1 = 1.0F;
                }

                this.world.playSound(
                        this,
                        "random.splash",
                        var1,
                        1.0F + (this.random.nextFloat() - this.random.nextFloat()) * 0.4F);
                float var2 = MathHelper.floor(this.shape.minY);

                for (int var3 = 0; var3 < 1.0F + this.width * 20.0F; var3++) {
                    float var4 = (this.random.nextFloat() * 2.0F - 1.0F) * this.width;
                    float var5 = (this.random.nextFloat() * 2.0F - 1.0F) * this.width;
                    this.world.addParticle(
                            "bubble",
                            this.x + var4,
                            var2 + 1.0F,
                            this.z + var5,
                            this.velocityX,
                            this.velocityY - this.random.nextFloat() * 0.2F,
                            this.velocityZ);
                }

                for (int var6 = 0; var6 < 1.0F + this.width * 20.0F; var6++) {
                    float var7 = (this.random.nextFloat() * 2.0F - 1.0F) * this.width;
                    float var8 = (this.random.nextFloat() * 2.0F - 1.0F) * this.width;
                    this.world.addParticle(
                            "splash",
                            this.x + var7,
                            var2 + 1.0F,
                            this.z + var8,
                            this.velocityX,
                            this.velocityY,
                            this.velocityZ);
                }
            }

            this.fallDistance = 0.0F;
            this.inWater = true;
            this.onFireTimer = 0;
        } else {
            this.inWater = false;
        }

        if (this.onFireTimer > 0) {
            if (this.onFireTimer % 20 == 0) {
                this.takeDamage(null, 1);
            }

            this.onFireTimer--;
        }

        if (this.isInLava()) {
            this.takeDamage(null, 10);
            this.onFireTimer = 600;
        }

        if (this.y < -64.0) {
            this.voidTick();
        }

        this.firstTick = false;
    }

    protected void voidTick() {
        this.remove();
    }

    public boolean canMove(double dx, double dy, double dz) {
        Box var7 = this.shape.moved(dx, dy, dz);
        List var8 = this.world.getCollisions(this, var7);
        return var8.size() > 0 ? false : !this.world.containsLiquid(var7);
    }

    public void move(double dx, double dy, double dz) {
        if (this.noClip) {
            this.shape.move(dx, dy, dz);
            this.x = (this.shape.minX + this.shape.maxX) / 2.0;
            this.y = this.shape.minY + this.eyeHeight - this.eyeHeightSneakOffset;
            this.z = (this.shape.minZ + this.shape.maxZ) / 2.0;
        } else {
            double var7 = this.x;
            double var9 = this.z;
            double var11 = dx;
            double var13 = dy;
            double var15 = dz;
            Box var17 = this.shape.copy();
            boolean var18 = this.onGround && this.isSneaking();
            if (var18) {
                double var19;
                for (var19 = 0.05;
                        dx != 0.0
                                && this.world
                                                .getCollisions(
                                                        this, this.shape.moved(dx, -1.0, 0.0))
                                                .size()
                                        == 0;
                        var11 = dx) {
                    if (dx < var19 && dx >= -var19) {
                        dx = 0.0;
                    } else if (dx > 0.0) {
                        dx -= var19;
                    } else {
                        dx += var19;
                    }
                }

                for (;
                        dz != 0.0
                                && this.world
                                                .getCollisions(
                                                        this, this.shape.moved(0.0, -1.0, dz))
                                                .size()
                                        == 0;
                        var15 = dz) {
                    if (dz < var19 && dz >= -var19) {
                        dz = 0.0;
                    } else if (dz > 0.0) {
                        dz -= var19;
                    } else {
                        dz += var19;
                    }
                }
            }

            List var35 = this.world.getCollisions(this, this.shape.expanded(dx, dy, dz));

            for (int var20 = 0; var20 < var35.size(); var20++) {
                dy = ((Box) var35.get(var20)).intersectY(this.shape, dy);
            }

            this.shape.move(0.0, dy, 0.0);
            if (!this.immovable && var13 != dy) {
                dz = 0.0;
                dy = 0.0;
                dx = 0.0;
            }

            boolean var37 = this.onGround || var13 != dy && var13 < 0.0;

            for (int var21 = 0; var21 < var35.size(); var21++) {
                dx = ((Box) var35.get(var21)).intersectX(this.shape, dx);
            }

            this.shape.move(dx, 0.0, 0.0);
            if (!this.immovable && var11 != dx) {
                dz = 0.0;
                dy = 0.0;
                dx = 0.0;
            }

            for (int var38 = 0; var38 < var35.size(); var38++) {
                dz = ((Box) var35.get(var38)).intersectZ(this.shape, dz);
            }

            this.shape.move(0.0, 0.0, dz);
            if (!this.immovable && var15 != dz) {
                dz = 0.0;
                dy = 0.0;
                dx = 0.0;
            }

            if (this.stepHeight > 0.0F
                    && var37
                    && this.eyeHeightSneakOffset < 0.05F
                    && (var11 != dx || var15 != dz)) {
                double var39 = dx;
                double var23 = dy;
                double var25 = dz;
                dx = var11;
                dy = this.stepHeight;
                dz = var15;
                Box var27 = this.shape.copy();
                this.shape.set(var17);
                var35 = this.world.getCollisions(this, this.shape.expanded(var11, dy, var15));

                for (int var28 = 0; var28 < var35.size(); var28++) {
                    dy = ((Box) var35.get(var28)).intersectY(this.shape, dy);
                }

                this.shape.move(0.0, dy, 0.0);
                if (!this.immovable && var13 != dy) {
                    dz = 0.0;
                    dy = 0.0;
                    dx = 0.0;
                }

                for (int var48 = 0; var48 < var35.size(); var48++) {
                    dx = ((Box) var35.get(var48)).intersectX(this.shape, dx);
                }

                this.shape.move(dx, 0.0, 0.0);
                if (!this.immovable && var11 != dx) {
                    dz = 0.0;
                    dy = 0.0;
                    dx = 0.0;
                }

                for (int var49 = 0; var49 < var35.size(); var49++) {
                    dz = ((Box) var35.get(var49)).intersectZ(this.shape, dz);
                }

                this.shape.move(0.0, 0.0, dz);
                if (!this.immovable && var15 != dz) {
                    dz = 0.0;
                    dy = 0.0;
                    dx = 0.0;
                }

                if (var39 * var39 + var25 * var25 >= dx * dx + dz * dz) {
                    dx = var39;
                    dy = var23;
                    dz = var25;
                    this.shape.set(var27);
                } else {
                    this.eyeHeightSneakOffset = (float) (this.eyeHeightSneakOffset + 0.5);
                }
            }

            this.x = (this.shape.minX + this.shape.maxX) / 2.0;
            this.y = this.shape.minY + this.eyeHeight - this.eyeHeightSneakOffset;
            this.z = (this.shape.minZ + this.shape.maxZ) / 2.0;
            this.collidingHorizontally = var11 != dx || var15 != dz;
            this.collidingVertically = var13 != dy;
            this.onGround = var13 != dy && var13 < 0.0;
            this.colliding = this.collidingHorizontally || this.collidingVertically;
            if (this.onGround) {
                if (this.fallDistance > 0.0F) {
                    this.takeFallDamage(this.fallDistance);
                    this.fallDistance = 0.0F;
                }
            } else if (dy < 0.0) {
                this.fallDistance = (float) (this.fallDistance - dy);
            }

            if (var11 != dx) {
                this.velocityX = 0.0;
            }

            if (var13 != dy) {
                this.velocityY = 0.0;
            }

            if (var15 != dz) {
                this.velocityZ = 0.0;
            }

            double var40 = this.x - var7;
            double var41 = this.z - var9;
            this.walkDistance =
                    (float)
                            (this.walkDistance
                                    + MathHelper.sqrt(var40 * var40 + var41 * var41) * 0.6);
            if (this.makesSteps && !var18) {
                int var42 = MathHelper.floor(this.x);
                int var26 = MathHelper.floor(this.y - 0.2F - this.eyeHeight);
                int var46 = MathHelper.floor(this.z);
                int var50 = this.world.getBlock(var42, var26, var46);
                if (this.walkDistance > this.blocksWalkedOn && var50 > 0) {
                    this.blocksWalkedOn++;
                    Block$Sounds var29 = Block.BY_ID[var50].sounds;
                    if (this.world.getBlock(var42, var26 + 1, var46) == Block.SNOW_LAYER.id) {
                        var29 = Block.SNOW_LAYER.sounds;
                        this.world.playSound(
                                this,
                                var29.getStepping(),
                                var29.getVolume() * 0.15F,
                                var29.getPitch());
                    } else if (!Block.BY_ID[var50].material.isLiquid()) {
                        this.world.playSound(
                                this,
                                var29.getStepping(),
                                var29.getVolume() * 0.15F,
                                var29.getPitch());
                    }

                    Block.BY_ID[var50].onSteppedOn(this.world, var42, var26, var46, this);
                }
            }

            int var43 = MathHelper.floor(this.shape.minX);
            int var45 = MathHelper.floor(this.shape.minY);
            int var47 = MathHelper.floor(this.shape.minZ);
            int var51 = MathHelper.floor(this.shape.maxX);
            int var53 = MathHelper.floor(this.shape.maxY);
            int var30 = MathHelper.floor(this.shape.maxZ);

            for (int var31 = var43; var31 <= var51; var31++) {
                for (int var32 = var45; var32 <= var53; var32++) {
                    for (int var33 = var47; var33 <= var30; var33++) {
                        int var34 = this.world.getBlock(var31, var32, var33);
                        if (var34 > 0) {
                            Block.BY_ID[var34].onEntityCollision(
                                    this.world, var31, var32, var33, this);
                        }
                    }
                }
            }

            this.eyeHeightSneakOffset *= 0.4F;
            boolean var44 = this.checkWaterCollisions();
            if (this.world.containsFireSource(this.shape)) {
                this.takeFireDamage(1);
                if (!var44) {
                    this.onFireTimer++;
                    if (this.onFireTimer == 0) {
                        this.onFireTimer = 300;
                    }
                }
            } else if (this.onFireTimer <= 0) {
                this.onFireTimer = -this.safeOnFireTime;
            }

            if (var44 && this.onFireTimer > 0) {
                this.world.playSound(
                        this,
                        "random.fizz",
                        0.7F,
                        1.6F + (this.random.nextFloat() - this.random.nextFloat()) * 0.4F);
                this.onFireTimer = -this.safeOnFireTime;
            }
        }
    }

    public boolean isSneaking() {
        return false;
    }

    public Box getCollisionShape() {
        return null;
    }

    protected void takeFireDamage(int amount) {
        this.takeDamage(null, amount);
    }

    protected void takeFallDamage(float distance) {}

    public boolean checkWaterCollisions() {
        return this.world.applyLiquidDrag(this.shape.grown(0.0, -0.4F, 0.0), Material.WATER, this);
    }

    public boolean isSubmergedIn(Material liquid) {
        double var2 = this.y + this.getEyeHeight();
        int var4 = MathHelper.floor(this.x);
        int var5 = MathHelper.floor((float) MathHelper.floor(var2));
        int var6 = MathHelper.floor(this.z);
        int var7 = this.world.getBlock(var4, var5, var6);
        if (var7 != 0 && Block.BY_ID[var7].material == liquid) {
            float var8 =
                    LiquidBlock.getHeightLoss(this.world.getBlockMetadata(var4, var5, var6))
                            - 0.11111111F;
            float var9 = var5 + 1 - var8;
            return var2 < var9;
        } else {
            return false;
        }
    }

    protected float getEyeHeight() {
        return 0.0F;
    }

    public boolean isInLava() {
        return this.world.containsMaterial(this.shape.grown(0.0, -0.4F, 0.0), Material.LAVA);
    }

    public void updateVelocity(float sideways, float forwards, float scale) {
        float var4 = MathHelper.sqrt(sideways * sideways + forwards * forwards);
        if (!(var4 < 0.01F)) {
            if (var4 < 1.0F) {
                var4 = 1.0F;
            }

            var4 = scale / var4;
            sideways *= var4;
            forwards *= var4;
            float var5 = MathHelper.sin(this.yaw * (float) Math.PI / 180.0F);
            float var6 = MathHelper.cos(this.yaw * (float) Math.PI / 180.0F);
            this.velocityX += sideways * var6 - forwards * var5;
            this.velocityZ += forwards * var6 + sideways * var5;
        }
    }

    public float getBrightness(float tickDelta) {
        int var2 = MathHelper.floor(this.x);
        double var3 = (this.shape.maxY - this.shape.minY) * 0.66;
        int var5 = MathHelper.floor(this.y - this.eyeHeight + var3);
        int var6 = MathHelper.floor(this.z);
        return this.world.getBrightness(var2, var5, var6);
    }

    public void setWorld(World world) {
        this.world = world;
    }

    public void updatePositionAndAngles(double x, double y, double z, float yaw, float pitch) {
        this.lastX = this.x = x;
        this.lastY = this.y = y;
        this.lastZ = this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.eyeHeightSneakOffset = 0.0F;
        double var9 = this.lastYaw - yaw;
        if (var9 < -180.0) {
            this.lastYaw += 360.0F;
        }

        if (var9 >= 180.0) {
            this.lastYaw -= 360.0F;
        }

        this.setPosition(this.x, this.y, this.z);
    }

    public void setPositionAndAngles(double x, double y, double z, float yaw, float pitch) {
        this.lastX = this.x = x;
        this.lastY = this.y = y + this.eyeHeight;
        this.lastZ = this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.setPosition(this.x, this.y, this.z);
    }

    public float distanceTo(Entity entity) {
        float var2 = (float) (this.x - entity.x);
        float var3 = (float) (this.y - entity.y);
        float var4 = (float) (this.z - entity.z);
        return MathHelper.sqrt(var2 * var2 + var3 * var3 + var4 * var4);
    }

    public double squaredDistanceTo(double x, double y, double z) {
        double var7 = this.x - x;
        double var9 = this.y - y;
        double var11 = this.z - z;
        return var7 * var7 + var9 * var9 + var11 * var11;
    }

    public double distanceTo(double x, double y, double z) {
        double var7 = this.x - x;
        double var9 = this.y - y;
        double var11 = this.z - z;
        return MathHelper.sqrt(var7 * var7 + var9 * var9 + var11 * var11);
    }

    public double squaredDistanceTo(Entity entity) {
        double var2 = this.x - entity.x;
        double var4 = this.y - entity.y;
        double var6 = this.z - entity.z;
        return var2 * var2 + var4 * var4 + var6 * var6;
    }

    public void onPlayerCollision(PlayerEntity player) {}

    public void push(Entity entity) {
        if (entity.rider != this && entity.vehicle != this) {
            double var2 = entity.x - this.x;
            double var4 = entity.z - this.z;
            double var6 = MathHelper.absMax(var2, var4);
            if (var6 >= 0.01F) {
                var6 = MathHelper.sqrt(var6);
                var2 /= var6;
                var4 /= var6;
                double var8 = 1.0 / var6;
                if (var8 > 1.0) {
                    var8 = 1.0;
                }

                var2 *= var8;
                var4 *= var8;
                var2 *= 0.05F;
                var4 *= 0.05F;
                var2 *= 1.0F - this.pushSpeedReduction;
                var4 *= 1.0F - this.pushSpeedReduction;
                this.addVelocity(-var2, 0.0, -var4);
                entity.addVelocity(var2, 0.0, var4);
            }
        }
    }

    public void addVelocity(double dx, double dy, double dz) {
        this.velocityX += dx;
        this.velocityY += dy;
        this.velocityZ += dz;
    }

    public boolean takeDamage(Entity source, int amount) {
        return false;
    }

    public boolean hasCollision() {
        return false;
    }

    public boolean isPushable() {
        return false;
    }

    public void takeKillScore(Entity victim, int score) {}

    public boolean shouldRender(Vec3d cameraPos) {
        double var2 = this.x - cameraPos.x;
        double var4 = this.y - cameraPos.y;
        double var6 = this.z - cameraPos.z;
        double var8 = var2 * var2 + var4 * var4 + var6 * var6;
        return this.shouldRender(var8);
    }

    public boolean shouldRender(double squaredDistanceToCamera) {
        double var3 = this.shape.getAverageSideLength();
        var3 *= 64.0 * this.viewDistanceScaling;
        return squaredDistanceToCamera < var3 * var3;
    }

    public String getTexture() {
        return null;
    }

    public boolean writeNbt(NbtCompound nbt) {
        String var2 = this.getTypeId();
        if (!this.removed && var2 != null) {
            nbt.putString("id", var2);
            this.writeNbtWithoutId(nbt);
            return true;
        } else {
            return false;
        }
    }

    public void writeNbtWithoutId(NbtCompound nbt) {
        nbt.put("Pos", this.toNbtList(this.x, this.y, this.z));
        nbt.put("Motion", this.toNbtList(this.velocityX, this.velocityY, this.velocityZ));
        nbt.put("Rotation", this.toNbtList(this.yaw, this.pitch));
        nbt.putFloat("FallDistance", this.fallDistance);
        nbt.putShort("Fire", (short) this.onFireTimer);
        nbt.putShort("Air", (short) this.breath);
        nbt.putBoolean("OnGround", this.onGround);
        this.writeCustomNbt(nbt);
    }

    public void readNbt(NbtCompound nbt) {
        NbtList var2 = nbt.getList("Pos");
        NbtList var3 = nbt.getList("Motion");
        NbtList var4 = nbt.getList("Rotation");
        this.setPosition(0.0, 0.0, 0.0);
        this.velocityX = ((NbtDouble) var3.get(0)).value;
        this.velocityY = ((NbtDouble) var3.get(1)).value;
        this.velocityZ = ((NbtDouble) var3.get(2)).value;
        this.lastX = this.prevX = this.x = ((NbtDouble) var2.get(0)).value;
        this.lastY = this.prevY = this.y = ((NbtDouble) var2.get(1)).value;
        this.lastZ = this.prevZ = this.z = ((NbtDouble) var2.get(2)).value;
        this.lastYaw = this.yaw = ((NbtFloat) var4.get(0)).value;
        this.lastPitch = this.pitch = ((NbtFloat) var4.get(1)).value;
        this.fallDistance = nbt.getFloat("FallDistance");
        this.onFireTimer = nbt.getShort("Fire");
        this.breath = nbt.getShort("Air");
        this.onGround = nbt.getBoolean("OnGround");
        this.setPosition(this.x, this.y, this.z);
        this.readCustomNbt(nbt);
    }

    protected final String getTypeId() {
        return Entities.getKey(this);
    }

    protected abstract void readCustomNbt(NbtCompound nbt);

    protected abstract void writeCustomNbt(NbtCompound nbt);

    protected NbtList toNbtList(double... values) {
        NbtList var2 = new NbtList();

        for (double var6 : values) {
            var2.addElement(new NbtDouble(var6));
        }

        return var2;
    }

    protected NbtList toNbtList(float... values) {
        NbtList var2 = new NbtList();

        for (float var6 : values) {
            var2.addElement(new NbtFloat(var6));
        }

        return var2;
    }

    public float getShadowHeightOffset() {
        return this.height / 2.0F;
    }

    public ItemEntity dropItem(int item, int amount) {
        return this.dropItem(item, amount, 0.0F);
    }

    public ItemEntity dropItem(int item, int amount, float offsetY) {
        ItemEntity var4 =
                new ItemEntity(
                        this.world, this.x, this.y + offsetY, this.z, new ItemStack(item, amount));
        var4.pickUpDelay = 10;
        this.world.addEntity(var4);
        return var4;
    }

    public boolean isAlive() {
        return !this.removed;
    }

    public boolean isInWall() {
        int var1 = MathHelper.floor(this.x);
        int var2 = MathHelper.floor(this.y + this.getEyeHeight());
        int var3 = MathHelper.floor(this.z);
        return this.world.isSolidBlock(var1, var2, var3);
    }

    public boolean interact(PlayerEntity player) {
        return false;
    }

    public Box getCollisionAgainstShape(Entity other) {
        return null;
    }

    public void rideTick() {
        if (this.vehicle.removed) {
            this.vehicle = null;
        } else {
            this.velocityX = 0.0;
            this.velocityY = 0.0;
            this.velocityZ = 0.0;
            this.tick();
            this.vehicle.updateRiderPositon();
            this.ridingEntityYawDelta =
                    this.ridingEntityYawDelta + (this.vehicle.yaw - this.vehicle.lastYaw);
            this.ridingEntityPitchDelta =
                    this.ridingEntityPitchDelta + (this.vehicle.pitch - this.vehicle.lastPitch);

            while (this.ridingEntityYawDelta >= 180.0) {
                this.ridingEntityYawDelta -= 360.0;
            }

            while (this.ridingEntityYawDelta < -180.0) {
                this.ridingEntityYawDelta += 360.0;
            }

            while (this.ridingEntityPitchDelta >= 180.0) {
                this.ridingEntityPitchDelta -= 360.0;
            }

            while (this.ridingEntityPitchDelta < -180.0) {
                this.ridingEntityPitchDelta += 360.0;
            }

            double var1 = this.ridingEntityYawDelta * 0.5;
            double var3 = this.ridingEntityPitchDelta * 0.5;
            float var5 = 10.0F;
            if (var1 > var5) {
                var1 = var5;
            }

            if (var1 < -var5) {
                var1 = -var5;
            }

            if (var3 > var5) {
                var3 = var5;
            }

            if (var3 < -var5) {
                var3 = -var5;
            }

            this.ridingEntityYawDelta -= var1;
            this.ridingEntityPitchDelta -= var3;
            this.yaw = (float) (this.yaw + var1);
            this.pitch = (float) (this.pitch + var3);
        }
    }

    protected void updateRiderPositon() {
        this.rider.setPosition(
                this.x, this.y + this.getMountHeight() + this.rider.getRideHeight(), this.z);
    }

    public double getRideHeight() {
        return this.eyeHeight;
    }

    public double getMountHeight() {
        return this.height * 0.75;
    }

    public void startRiding(Entity entity) {
        this.ridingEntityPitchDelta = 0.0;
        this.ridingEntityYawDelta = 0.0;
        if (this.vehicle == entity) {
            this.vehicle.rider = null;
            this.vehicle = null;
            this.setPositionAndAngles(
                    entity.x, entity.shape.minY + entity.height, entity.z, this.yaw, this.pitch);
        } else {
            if (this.vehicle != null) {
                this.vehicle.rider = null;
            }

            if (entity.rider != null) {
                entity.rider.vehicle = null;
            }

            this.vehicle = entity;
            entity.rider = this;
        }
    }

    public void lerpPositionAndAngles(
            double x, double y, double z, float yaw, float pitch, int steps) {
        this.setPosition(x, y, z);
        this.setRotation(yaw, pitch);
    }
}
