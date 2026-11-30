package net.minecraft.client.entity.particle;

import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

public class EntityPickupParticle extends Particle {
    private Entity entity;
    private Entity collector;
    private int age = 0;
    private int lifetime = 0;
    private float offsetY;

    public EntityPickupParticle(World world, Entity entity, Entity collector, float offsetY) {
        super(
                world,
                entity.x,
                entity.y,
                entity.z,
                entity.velocityX,
                entity.velocityY,
                entity.velocityZ);
        this.entity = entity;
        this.collector = collector;
        this.lifetime = 3;
        this.offsetY = offsetY;
    }

    @Override
    public void render(
            Tesselator tesselator,
            float tickDelta,
            float dx,
            float dy,
            float dz,
            float forwards,
            float sideways) {
        float var8 = (this.age + tickDelta) / this.lifetime;
        var8 *= var8;
        double var9 = this.entity.x;
        double var11 = this.entity.y;
        double var13 = this.entity.z;
        double var15 = this.collector.prevX + (this.collector.x - this.collector.prevX) * tickDelta;
        double var17 =
                this.collector.prevY
                        + (this.collector.y - this.collector.prevY) * tickDelta
                        + this.offsetY;
        double var19 = this.collector.prevZ + (this.collector.z - this.collector.prevZ) * tickDelta;
        double var21 = var9 + (var15 - var9) * var8;
        double var23 = var11 + (var17 - var11) * var8;
        double var25 = var13 + (var19 - var13) * var8;
        int var27 = MathHelper.floor(var21);
        int var28 = MathHelper.floor(var23 + this.eyeHeight / 2.0F);
        int var29 = MathHelper.floor(var25);
        float var30 = this.world.getBrightness(var27, var28, var29);
        var21 -= lerpCameraX;
        var23 -= lerpCameraY;
        var25 -= lerpCameraZ;
        GL11.glColor4f(var30, var30, var30, 1.0F);
        EntityRenderDispatcher.INSTANCE.render(
                this.entity,
                (float) var21,
                (float) var23,
                (float) var25,
                this.entity.yaw,
                tickDelta);
    }

    @Override
    public void tick() {
        this.age++;
        if (this.age == this.lifetime) {
            this.remove();
        }
    }

    @Override
    public int getAtlasType() {
        return 3;
    }
}
