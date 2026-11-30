package net.minecraft.entity.mob;

import net.minecraft.block.Block;
import net.minecraft.block.Block$Sounds;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;

import java.util.List;

public class MobEntity extends Entity {
    public int invulnerableTicks = 20;
    public float f_26584770;
    public float f_26890866;
    public float f_75186175;
    public float bodyYaw = 0.0F;
    public float lastBodyYaw = 0.0F;
    protected float lastWalkProgress;
    protected float walkProgress;
    protected float totalWalkDistance;
    protected float lastTotalWalkDistance;
    protected boolean f_15736313 = true;
    protected String texture = "/char.png";
    protected boolean f_92491955 = true;
    protected float rotationOffset = 0.0F;
    protected String modelName = null;
    protected float f_94758649 = 1.0F;
    protected int score = 0;
    protected float lastDamageTaken = 0.0F;
    public boolean interpolateOnly = false;
    public float lastAttackAnimationProgress;
    public float attackAnimationProgress;
    public int health;
    public int prevHealth;
    private int ambientSoundTimer;
    public int damagedTimer;
    public int damagedTime;
    public float damagedSwingDir = 0.0F;
    public int deathTicks = 0;
    public int attackTimer = 0;
    public float lastTilt;
    public float tilt;
    protected boolean dead = false;
    public int f_08869654 = -1;
    public float f_92185951 = (float) (Math.random() * 0.9F + 0.1F);
    public float lastWalkAnimationSpeed;
    public float walkAnimationSpeed;
    public float walkAnimationProgress;
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private double lerpYaw;
    private double lerpPitch;
    float f_40453667 = 0.0F;
    protected int farFromPlayerTicks = 0;
    protected float sidewaysSpeed;
    protected float forwardSpeed;
    protected float rotationSpeed;
    protected boolean jumping = false;
    protected float defaultPitch = 0.0F;
    protected float walkSpeed = 0.7F;
    private Entity lookTarget;
    private int lookTimer = 0;

    public MobEntity(World world) {
        super(world);
        this.health = 10;
        this.blocksBuilding = true;
        this.f_75186175 = (float) (Math.random() + 1.0) * 0.01F;
        this.setPosition(this.x, this.y, this.z);
        this.f_26584770 = (float) Math.random() * 12398.0F;
        this.yaw = (float) (Math.random() * (float) Math.PI * 2.0);
        this.f_26890866 = 1.0F;
        this.stepHeight = 0.5F;
    }

    protected boolean canSee(Entity entity) {
        return this.world.rayTrace(
                        Vec3d.fromPool(this.x, this.y + this.getEyeHeight(), this.z),
                        Vec3d.fromPool(entity.x, entity.y + entity.getEyeHeight(), entity.z))
                == null;
    }

    @Override
    public String getTexture() {
        return this.texture;
    }

    @Override
    public boolean hasCollision() {
        return !this.removed;
    }

    @Override
    public boolean isPushable() {
        return !this.removed;
    }

    @Override
    protected float getEyeHeight() {
        return this.height * 0.85F;
    }

    public int getAmbientSoundInterval() {
        return 80;
    }

    @Override
    public void baseTick() {
        this.lastAttackAnimationProgress = this.attackAnimationProgress;
        super.baseTick();
        if (this.random.nextInt(1000) < this.ambientSoundTimer++) {
            this.ambientSoundTimer = -this.getAmbientSoundInterval();
            String var1 = this.getAmbientSound();
            if (var1 != null) {
                this.world.playSound(
                        this,
                        var1,
                        this.getSoundVolume(),
                        (this.random.nextFloat() - this.random.nextFloat()) * 0.2F + 1.0F);
            }
        }

        if (this.isAlive() && this.isInWall()) {
            this.takeDamage(null, 1);
        }

        if (this.isAlive() && this.isSubmergedIn(Material.WATER)) {
            this.breath--;
            if (this.breath == -20) {
                this.breath = 0;

                for (int var8 = 0; var8 < 8; var8++) {
                    float var2 = this.random.nextFloat() - this.random.nextFloat();
                    float var3 = this.random.nextFloat() - this.random.nextFloat();
                    float var4 = this.random.nextFloat() - this.random.nextFloat();
                    this.world.addParticle(
                            "bubble",
                            this.x + var2,
                            this.y + var3,
                            this.z + var4,
                            this.velocityX,
                            this.velocityY,
                            this.velocityZ);
                }

                this.takeDamage(null, 2);
            }

            this.onFireTimer = 0;
        } else {
            this.breath = this.breathCapacity;
        }

        this.lastTilt = this.tilt;
        if (this.attackTimer > 0) {
            this.attackTimer--;
        }

        if (this.damagedTimer > 0) {
            this.damagedTimer--;
        }

        if (this.invulnerableTimer > 0) {
            this.invulnerableTimer--;
        }

        if (this.health <= 0) {
            this.deathTicks++;
            if (this.deathTicks > 20) {
                this.beforeRemove();
                this.remove();

                for (int var9 = 0; var9 < 20; var9++) {
                    double var10 = this.random.nextGaussian() * 0.02;
                    double var11 = this.random.nextGaussian() * 0.02;
                    double var6 = this.random.nextGaussian() * 0.02;
                    this.world.addParticle(
                            "explode",
                            this.x + this.random.nextFloat() * this.width * 2.0F - this.width,
                            this.y + this.random.nextFloat() * this.height,
                            this.z + this.random.nextFloat() * this.width * 2.0F - this.width,
                            var10,
                            var11,
                            var6);
                }
            }
        }

        this.lastTotalWalkDistance = this.totalWalkDistance;
        this.lastBodyYaw = this.bodyYaw;
        this.lastYaw = this.yaw;
        this.lastPitch = this.pitch;
    }

    public void animateSpawn() {
        for (int var1 = 0; var1 < 20; var1++) {
            double var2 = this.random.nextGaussian() * 0.02;
            double var4 = this.random.nextGaussian() * 0.02;
            double var6 = this.random.nextGaussian() * 0.02;
            double var8 = 10.0;
            this.world.addParticle(
                    "explode",
                    this.x + this.random.nextFloat() * this.width * 2.0F - this.width - var2 * var8,
                    this.y + this.random.nextFloat() * this.height - var4 * var8,
                    this.z + this.random.nextFloat() * this.width * 2.0F - this.width - var6 * var8,
                    var2,
                    var4,
                    var6);
        }
    }

    @Override
    public void rideTick() {
        super.rideTick();
        this.lastWalkProgress = this.walkProgress;
        this.walkProgress = 0.0F;
    }

    @Override
    public void lerpPositionAndAngles(
            double x, double y, double z, float yaw, float pitch, int steps) {
        this.eyeHeight = 0.0F;
        this.lerpX = x;
        this.lerpY = y;
        this.lerpZ = z;
        this.lerpYaw = yaw;
        this.lerpPitch = pitch;
        this.lerpSteps = steps;
    }

    @Override
    public void tick() {
        super.tick();
        this.mobTick();
        double var1 = this.x - this.lastX;
        double var3 = this.z - this.lastZ;
        float var5 = MathHelper.sqrt(var1 * var1 + var3 * var3);
        float var6 = this.bodyYaw;
        float var7 = 0.0F;
        this.lastWalkProgress = this.walkProgress;
        float var8 = 0.0F;
        if (!(var5 <= 0.05F)) {
            var8 = 1.0F;
            var7 = var5 * 3.0F;
            var6 = (float) Math.atan2(var3, var1) * 180.0F / (float) Math.PI - 90.0F;
        }

        if (this.attackAnimationProgress > 0.0F) {
            var6 = this.yaw;
        }

        if (!this.onGround) {
            var8 = 0.0F;
        }

        this.walkProgress = this.walkProgress + (var8 - this.walkProgress) * 0.3F;
        float var9 = var6 - this.bodyYaw;

        while (var9 < -180.0F) {
            var9 += 360.0F;
        }

        while (var9 >= 180.0F) {
            var9 -= 360.0F;
        }

        this.bodyYaw += var9 * 0.3F;
        float var10 = this.yaw - this.bodyYaw;

        while (var10 < -180.0F) {
            var10 += 360.0F;
        }

        while (var10 >= 180.0F) {
            var10 -= 360.0F;
        }

        boolean var11 = var10 < -90.0F || var10 >= 90.0F;
        if (var10 < -75.0F) {
            var10 = -75.0F;
        }

        if (var10 >= 75.0F) {
            var10 = 75.0F;
        }

        this.bodyYaw = this.yaw - var10;
        if (var10 * var10 > 2500.0F) {
            this.bodyYaw += var10 * 0.2F;
        }

        if (var11) {
            var7 *= -1.0F;
        }

        while (this.yaw - this.lastYaw < -180.0F) {
            this.lastYaw -= 360.0F;
        }

        while (this.yaw - this.lastYaw >= 180.0F) {
            this.lastYaw += 360.0F;
        }

        while (this.bodyYaw - this.lastBodyYaw < -180.0F) {
            this.lastBodyYaw -= 360.0F;
        }

        while (this.bodyYaw - this.lastBodyYaw >= 180.0F) {
            this.lastBodyYaw += 360.0F;
        }

        while (this.pitch - this.lastPitch < -180.0F) {
            this.lastPitch -= 360.0F;
        }

        while (this.pitch - this.lastPitch >= 180.0F) {
            this.lastPitch += 360.0F;
        }

        this.totalWalkDistance += var7;
    }

    @Override
    protected void setSize(float width, float height) {
        super.setSize(width, height);
    }

    public void heal(int amount) {
        if (this.health > 0) {
            this.health += amount;
            if (this.health > 20) {
                this.health = 20;
            }

            this.invulnerableTimer = this.invulnerableTicks / 2;
        }
    }

    @Override
    public boolean takeDamage(Entity source, int amount) {
        if (this.world.isMultiplayer) {
            amount = 0;
        }

        this.farFromPlayerTicks = 0;
        if (this.health <= 0) {
            return false;
        } else {
            this.walkAnimationSpeed = 1.5F;
            if (this.invulnerableTimer > this.invulnerableTicks / 2.0F) {
                if (this.prevHealth - amount >= this.health) {
                    return false;
                }

                this.health = this.prevHealth - amount;
            } else {
                this.prevHealth = this.health;
                this.invulnerableTimer = this.invulnerableTicks;
                this.health -= amount;
                this.damagedTimer = this.damagedTime = 10;
            }

            this.damagedSwingDir = 0.0F;
            if (source != null) {
                double var3 = source.x - this.x;

                double var5;
                for (var5 = source.z - this.z;
                        var3 * var3 + var5 * var5 < 1.0E-4;
                        var5 = (Math.random() - Math.random()) * 0.01) {
                    var3 = (Math.random() - Math.random()) * 0.01;
                }

                this.damagedSwingDir =
                        (float) (Math.atan2(var5, var3) * 180.0 / (float) Math.PI) - this.yaw;
                this.applyKnockback(source, amount, var3, var5);
            } else {
                this.damagedSwingDir = (int) (Math.random() * 2.0) * 180;
            }

            if (this.health <= 0) {
                this.world.playSound(
                        this,
                        this.getDeathSound(),
                        this.getSoundVolume(),
                        (this.random.nextFloat() - this.random.nextFloat()) * 0.2F + 1.0F);
                this.die(source);
            } else {
                this.world.playSound(
                        this,
                        this.getHurtSound(),
                        this.getSoundVolume(),
                        (this.random.nextFloat() - this.random.nextFloat()) * 0.2F + 1.0F);
            }

            return true;
        }
    }

    protected float getSoundVolume() {
        return 1.0F;
    }

    protected String getAmbientSound() {
        return null;
    }

    protected String getHurtSound() {
        return "random.hurt";
    }

    protected String getDeathSound() {
        return "random.hurt";
    }

    public void applyKnockback(Entity attacker, int amount, double dx, double dz) {
        float var7 = MathHelper.sqrt(dx * dx + dz * dz);
        float var8 = 0.4F;
        this.velocityX /= 2.0;
        this.velocityY /= 2.0;
        this.velocityZ /= 2.0;
        this.velocityX -= dx / var7 * var8;
        this.velocityY += 0.4F;
        this.velocityZ -= dz / var7 * var8;
        if (this.velocityY > 0.4F) {
            this.velocityY = 0.4F;
        }
    }

    public void die(Entity killer) {
        if (this.score > 0 && killer != null) {
            killer.takeKillScore(this, this.score);
        }

        this.dead = true;
        int var2 = this.getDropItem();
        if (var2 > 0) {
            int var3 = this.random.nextInt(3);

            for (int var4 = 0; var4 < var3; var4++) {
                this.dropItem(var2, 1);
            }
        }
    }

    protected int getDropItem() {
        return 0;
    }

    @Override
    protected void takeFallDamage(float distance) {
        int var2 = (int) Math.ceil(distance - 3.0F);
        if (var2 > 0) {
            this.takeDamage(null, var2);
            int var3 =
                    this.world.getBlock(
                            MathHelper.floor(this.x),
                            MathHelper.floor(this.y - 0.2F - this.eyeHeight),
                            MathHelper.floor(this.z));
            if (var3 > 0) {
                Block$Sounds var4 = Block.BY_ID[var3].sounds;
                this.world.playSound(
                        this, var4.getStepping(), var4.getVolume() * 0.5F, var4.getPitch() * 0.75F);
            }
        }
    }

    public void moveRelative(float sideways, float forwards) {
        if (this.checkWaterCollisions()) {
            double var3 = this.y;
            this.updateVelocity(sideways, forwards, 0.02F);
            this.move(this.velocityX, this.velocityY, this.velocityZ);
            this.velocityX *= 0.8F;
            this.velocityY *= 0.8F;
            this.velocityZ *= 0.8F;
            this.velocityY -= 0.02;
            if (this.collidingHorizontally
                    && this.canMove(
                            this.velocityX,
                            this.velocityY + 0.6F - this.y + var3,
                            this.velocityZ)) {
                this.velocityY = 0.3F;
            }
        } else if (this.isInLava()) {
            double var8 = this.y;
            this.updateVelocity(sideways, forwards, 0.02F);
            this.move(this.velocityX, this.velocityY, this.velocityZ);
            this.velocityX *= 0.5;
            this.velocityY *= 0.5;
            this.velocityZ *= 0.5;
            this.velocityY -= 0.02;
            if (this.collidingHorizontally
                    && this.canMove(
                            this.velocityX,
                            this.velocityY + 0.6F - this.y + var8,
                            this.velocityZ)) {
                this.velocityY = 0.3F;
            }
        } else {
            float var9 = 0.91F;
            if (this.onGround) {
                var9 = 0.54600006F;
                int var4 =
                        this.world.getBlock(
                                MathHelper.floor(this.x),
                                MathHelper.floor(this.shape.minY) - 1,
                                MathHelper.floor(this.z));
                if (var4 > 0) {
                    var9 = Block.BY_ID[var4].slipperiness * 0.91F;
                }
            }

            float var12 = 0.16277136F / (var9 * var9 * var9);
            this.updateVelocity(sideways, forwards, this.onGround ? 0.1F * var12 : 0.02F);
            var9 = 0.91F;
            if (this.onGround) {
                var9 = 0.54600006F;
                int var5 =
                        this.world.getBlock(
                                MathHelper.floor(this.x),
                                MathHelper.floor(this.shape.minY) - 1,
                                MathHelper.floor(this.z));
                if (var5 > 0) {
                    var9 = Block.BY_ID[var5].slipperiness * 0.91F;
                }
            }

            if (this.isClimbing()) {
                this.fallDistance = 0.0F;
                if (this.velocityY < -0.15) {
                    this.velocityY = -0.15;
                }
            }

            this.move(this.velocityX, this.velocityY, this.velocityZ);
            if (this.collidingHorizontally && this.isClimbing()) {
                this.velocityY = 0.2;
            }

            this.velocityY -= 0.08;
            this.velocityY *= 0.98F;
            this.velocityX *= var9;
            this.velocityZ *= var9;
        }

        this.lastWalkAnimationSpeed = this.walkAnimationSpeed;
        double var11 = this.x - this.lastX;
        double var13 = this.z - this.lastZ;
        float var7 = MathHelper.sqrt(var11 * var11 + var13 * var13) * 4.0F;
        if (var7 > 1.0F) {
            var7 = 1.0F;
        }

        this.walkAnimationSpeed = this.walkAnimationSpeed + (var7 - this.walkAnimationSpeed) * 0.4F;
        this.walkAnimationProgress = this.walkAnimationProgress + this.walkAnimationSpeed;
    }

    public boolean isClimbing() {
        int var1 = MathHelper.floor(this.x);
        int var2 = MathHelper.floor(this.shape.minY);
        int var3 = MathHelper.floor(this.z);
        return this.world.getBlock(var1, var2, var3) == Block.LADDER.id
                || this.world.getBlock(var1, var2 + 1, var3) == Block.LADDER.id;
    }

    @Override
    public void writeCustomNbt(NbtCompound nbt) {
        nbt.putShort("Health", (short) this.health);
        nbt.putShort("HurtTime", (short) this.damagedTimer);
        nbt.putShort("DeathTime", (short) this.deathTicks);
        nbt.putShort("AttackTime", (short) this.attackTimer);
    }

    @Override
    public void readCustomNbt(NbtCompound nbt) {
        this.health = nbt.getShort("Health");
        if (!nbt.contains("Health")) {
            this.health = 10;
        }

        this.damagedTimer = nbt.getShort("HurtTime");
        this.deathTicks = nbt.getShort("DeathTime");
        this.attackTimer = nbt.getShort("AttackTime");
    }

    @Override
    public boolean isAlive() {
        return !this.removed && this.health > 0;
    }

    public void mobTick() {
        if (this.lerpSteps > 0) {
            double var1 = this.x + (this.lerpX - this.x) / this.lerpSteps;
            double var3 = this.y + (this.lerpY - this.y) / this.lerpSteps;
            double var5 = this.z + (this.lerpZ - this.z) / this.lerpSteps;
            double var7 = this.lerpYaw - this.yaw;

            while (var7 < -180.0) {
                var7 += 360.0;
            }

            while (var7 >= 180.0) {
                var7 -= 360.0;
            }

            this.yaw = (float) (this.yaw + var7 / this.lerpSteps);
            this.pitch = (float) (this.pitch + (this.lerpPitch - this.pitch) / this.lerpSteps);
            this.lerpSteps--;
            this.setPosition(var1, var3, var5);
            this.setRotation(this.yaw, this.pitch);
        }

        if (this.health <= 0) {
            this.jumping = false;
            this.sidewaysSpeed = 0.0F;
            this.forwardSpeed = 0.0F;
            this.rotationSpeed = 0.0F;
        } else if (!this.interpolateOnly) {
            this.aiTick();
        }

        boolean var9 = this.checkWaterCollisions();
        boolean var2 = this.isInLava();
        if (this.jumping) {
            if (var9) {
                this.velocityY += 0.04F;
            } else if (var2) {
                this.velocityY += 0.04F;
            } else if (this.onGround) {
                this.jump();
            }
        }

        this.sidewaysSpeed *= 0.98F;
        this.forwardSpeed *= 0.98F;
        this.rotationSpeed *= 0.9F;
        this.moveRelative(this.sidewaysSpeed, this.forwardSpeed);
        List var10 = this.world.getEntities(this, this.shape.grown(0.2F, 0.0, 0.2F));
        if (var10 != null && var10.size() > 0) {
            for (int var4 = 0; var4 < var10.size(); var4++) {
                Entity var11 = (Entity) var10.get(var4);
                if (var11.isPushable()) {
                    var11.push(this);
                }
            }
        }
    }

    protected void jump() {
        this.velocityY = 0.42F;
    }

    protected void aiTick() {
        this.farFromPlayerTicks++;
        PlayerEntity var1 = this.world.getNearestPlayer(this, -1.0);
        if (var1 != null) {
            double var2 = var1.x - this.x;
            double var4 = var1.y - this.y;
            double var6 = var1.z - this.z;
            double var8 = var2 * var2 + var4 * var4 + var6 * var6;
            if (var8 > 16384.0) {
                this.remove();
            }

            if (this.farFromPlayerTicks > 600 && this.random.nextInt(800) == 0) {
                if (var8 < 1024.0) {
                    this.farFromPlayerTicks = 0;
                } else {
                    this.remove();
                }
            }
        }

        this.sidewaysSpeed = 0.0F;
        this.forwardSpeed = 0.0F;
        float var11 = 8.0F;
        if (this.random.nextFloat() < 0.02F) {
            var1 = this.world.getNearestPlayer(this, var11);
            if (var1 != null) {
                this.lookTarget = var1;
                this.lookTimer = 10 + this.random.nextInt(20);
            } else {
                this.rotationSpeed = (this.random.nextFloat() - 0.5F) * 20.0F;
            }
        }

        if (this.lookTarget != null) {
            this.lookAt(this.lookTarget, 10.0F);
            if (this.lookTimer-- <= 0
                    || this.lookTarget.removed
                    || this.lookTarget.squaredDistanceTo(this) > var11 * var11) {
                this.lookTarget = null;
            }
        } else {
            if (this.random.nextFloat() < 0.05F) {
                this.rotationSpeed = (this.random.nextFloat() - 0.5F) * 20.0F;
            }

            this.yaw = this.yaw + this.rotationSpeed;
            this.pitch = this.defaultPitch;
        }

        boolean var3 = this.checkWaterCollisions();
        boolean var12 = this.isInLava();
        if (var3 || var12) {
            this.jumping = this.random.nextFloat() < 0.8F;
        }
    }

    public void lookAt(Entity target, float maxRotationChange) {
        double var3 = target.x - this.x;
        double var7 = target.z - this.z;
        double var5;
        if (target instanceof MobEntity) {
            MobEntity var9 = (MobEntity) target;
            var5 = var9.y + var9.getEyeHeight() - (this.y + this.getEyeHeight());
        } else {
            var5 = (target.shape.minY + target.shape.maxY) / 2.0 - (this.y + this.getEyeHeight());
        }

        double var13 = MathHelper.sqrt(var3 * var3 + var7 * var7);
        float var11 = (float) (Math.atan2(var7, var3) * 180.0 / (float) Math.PI) - 90.0F;
        float var12 = (float) (Math.atan2(var5, var13) * 180.0 / (float) Math.PI);
        this.pitch = this.lerpRotation(this.pitch, var12, maxRotationChange);
        this.yaw = this.lerpRotation(this.yaw, var11, maxRotationChange);
    }

    private float lerpRotation(float from, float to, float maxChange) {
        float var4 = to - from;

        while (var4 < -180.0F) {
            var4 += 360.0F;
        }

        while (var4 >= 180.0F) {
            var4 -= 360.0F;
        }

        if (var4 > maxChange) {
            var4 = maxChange;
        }

        if (var4 < -maxChange) {
            var4 = -maxChange;
        }

        return from + var4;
    }

    public void beforeRemove() {}

    public boolean canSpawn() {
        return this.world.isUnobstructed(this.shape)
                && this.world.getCollisions(this, this.shape).size() == 0
                && !this.world.containsLiquid(this.shape);
    }

    @Override
    protected void voidTick() {
        this.takeDamage(null, 4);
    }

    public float getAttackAnimationProgress(float tickDelta) {
        float var2 = this.attackAnimationProgress - this.lastAttackAnimationProgress;
        if (var2 < 0.0F) {
            var2++;
        }

        return this.lastAttackAnimationProgress + var2 * tickDelta;
    }

    public Vec3d getPosition(float tickDelta) {
        if (tickDelta == 1.0F) {
            return Vec3d.fromPool(this.x, this.y, this.z);
        } else {
            double var2 = this.lastX + (this.x - this.lastX) * tickDelta;
            double var4 = this.lastY + (this.y - this.lastY) * tickDelta;
            double var6 = this.lastZ + (this.z - this.lastZ) * tickDelta;
            return Vec3d.fromPool(var2, var4, var6);
        }
    }

    public Vec3d getLookVector(float tickDelta) {
        if (tickDelta == 1.0F) {
            float var8 = MathHelper.cos(-this.yaw * (float) (Math.PI / 180.0) - (float) Math.PI);
            float var9 = MathHelper.sin(-this.yaw * (float) (Math.PI / 180.0) - (float) Math.PI);
            float var10 = -MathHelper.cos(-this.pitch * (float) (Math.PI / 180.0));
            float var11 = MathHelper.sin(-this.pitch * (float) (Math.PI / 180.0));
            return Vec3d.fromPool(var9 * var10, var11, var8 * var10);
        } else {
            float var2 = this.lastPitch + (this.pitch - this.lastPitch) * tickDelta;
            float var3 = this.lastYaw + (this.yaw - this.lastYaw) * tickDelta;
            float var4 = MathHelper.cos(-var3 * (float) (Math.PI / 180.0) - (float) Math.PI);
            float var5 = MathHelper.sin(-var3 * (float) (Math.PI / 180.0) - (float) Math.PI);
            float var6 = -MathHelper.cos(-var2 * (float) (Math.PI / 180.0));
            float var7 = MathHelper.sin(-var2 * (float) (Math.PI / 180.0));
            return Vec3d.fromPool(var5 * var6, var7, var4 * var6);
        }
    }

    public HitResult rayTrace(double distance, float tickDelta) {
        Vec3d var4 = this.getPosition(tickDelta);
        Vec3d var5 = this.getLookVector(tickDelta);
        Vec3d var6 = var4.add(var5.x * distance, var5.y * distance, var5.z * distance);
        return this.world.rayTrace(var4, var6);
    }
}
