package net.minecraft.entity.mob;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class PathFinderMobEntity extends MobEntity {
    private Path path;
    protected Entity walkTarget;
    protected boolean stoppedMoving = false;

    public PathFinderMobEntity(World world) {
        super(world);
    }

    @Override
    protected void aiTick() {
        this.stoppedMoving = false;
        float var1 = 16.0F;
        if (this.walkTarget == null) {
            this.walkTarget = this.findTarget();
            if (this.walkTarget != null) {
                this.path = this.world.findPath(this, this.walkTarget, var1);
            }
        } else if (!this.walkTarget.isAlive()) {
            this.walkTarget = null;
        } else {
            float var2 = this.walkTarget.distanceTo(this);
            if (this.canSee(this.walkTarget)) {
                this.targetInSight(this.walkTarget, var2);
            }
        }

        if (this.stoppedMoving
                || this.walkTarget == null
                || this.path != null && this.random.nextInt(20) != 0) {
            if (this.path == null && this.random.nextInt(80) == 0 || this.random.nextInt(80) == 0) {
                boolean var21 = false;
                int var3 = -1;
                int var4 = -1;
                int var5 = -1;
                float var6 = -99999.0F;

                for (int var7 = 0; var7 < 10; var7++) {
                    int var8 = MathHelper.floor(this.x + this.random.nextInt(13) - 6.0);
                    int var9 = MathHelper.floor(this.y + this.random.nextInt(7) - 3.0);
                    int var10 = MathHelper.floor(this.z + this.random.nextInt(13) - 6.0);
                    float var11 = this.getPathfindingFavor(var8, var9, var10);
                    if (var11 > var6) {
                        var6 = var11;
                        var3 = var8;
                        var4 = var9;
                        var5 = var10;
                        var21 = true;
                    }
                }

                if (var21) {
                    this.path = this.world.findPath(this, var3, var4, var5, 10.0F);
                }
            }
        } else {
            this.path = this.world.findPath(this, this.walkTarget, var1);
        }

        int var22 = MathHelper.floor(this.shape.minY);
        boolean var23 = this.checkWaterCollisions();
        boolean var24 = this.isInLava();
        this.pitch = 0.0F;
        if (this.path != null && this.random.nextInt(100) != 0) {
            Vec3d var25 = this.path.getPos(this);
            double var26 = this.width * 2.0F;

            while (var25 != null
                    && var25.squaredDistanceTo(this.x, var25.y, this.z) < var26 * var26) {
                this.path.advance();
                if (this.path.isDone()) {
                    var25 = null;
                    this.path = null;
                } else {
                    var25 = this.path.getPos(this);
                }
            }

            this.jumping = false;
            if (var25 != null) {
                double var27 = var25.x - this.x;
                double var28 = var25.z - this.z;
                double var12 = var25.y - var22;
                float var14 = (float) (Math.atan2(var28, var27) * 180.0 / (float) Math.PI) - 90.0F;
                float var15 = var14 - this.yaw;
                this.forwardSpeed = this.walkSpeed;

                while (var15 < -180.0F) {
                    var15 += 360.0F;
                }

                while (var15 >= 180.0F) {
                    var15 -= 360.0F;
                }

                if (var15 > 30.0F) {
                    var15 = 30.0F;
                }

                if (var15 < -30.0F) {
                    var15 = -30.0F;
                }

                this.yaw += var15;
                if (this.stoppedMoving && this.walkTarget != null) {
                    double var16 = this.walkTarget.x - this.x;
                    double var18 = this.walkTarget.z - this.z;
                    float var20 = this.yaw;
                    this.yaw = (float) (Math.atan2(var18, var16) * 180.0 / (float) Math.PI) - 90.0F;
                    var15 = (var20 - this.yaw + 90.0F) * (float) Math.PI / 180.0F;
                    this.sidewaysSpeed = -MathHelper.sin(var15) * this.forwardSpeed * 1.0F;
                    this.forwardSpeed = MathHelper.cos(var15) * this.forwardSpeed * 1.0F;
                }

                if (var12 > 0.0) {
                    this.jumping = true;
                }
            }

            if (this.walkTarget != null) {
                this.lookAt(this.walkTarget, 30.0F);
            }

            if (this.collidingHorizontally) {
                this.jumping = true;
            }

            if (this.random.nextFloat() < 0.8F && (var23 || var24)) {
                this.jumping = true;
            }
        } else {
            super.aiTick();
            this.path = null;
        }
    }

    protected void targetInSight(Entity target, float distance) {}

    protected float getPathfindingFavor(int x, int y, int z) {
        return 0.0F;
    }

    protected Entity findTarget() {
        return null;
    }

    @Override
    public boolean canSpawn() {
        int var1 = MathHelper.floor(this.x);
        int var2 = MathHelper.floor(this.shape.minY);
        int var3 = MathHelper.floor(this.z);
        return super.canSpawn() && this.getPathfindingFavor(var1, var2, var3) >= 0.0F;
    }
}
