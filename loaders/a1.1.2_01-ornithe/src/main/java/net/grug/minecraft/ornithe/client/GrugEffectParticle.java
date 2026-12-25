package net.grug.minecraft.ornithe.client;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.world.World;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;
import net.ornithemc.osl.resource.loader.api.resource.manager.ResourceManager;

import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import javax.imageio.ImageIO;

/** Level.add_glow_particle and Level.add_bolt (#2439), drawn at full brightness. */
@GrugGenerated("a CI client drops the effect, so no test reaches it")
public final class GrugEffectParticle extends Particle {
    private static final Map<String, Integer> TEXTURES = new HashMap<>();

    /** The texture of a glow, or null for a bolt. */
    private final String texture;

    private final float startSize;
    private final float endSize;
    private final double endX;
    private final double endY;
    private final double endZ;

    private GrugEffectParticle(
            World world,
            double x,
            double y,
            double z,
            String texture,
            float startSize,
            float endSize,
            double endX,
            double endY,
            double endZ,
            int rgb,
            int ticks) {
        super(world, x, y, z, 0, 0, 0);
        this.texture = texture;
        this.startSize = startSize;
        this.endSize = endSize;
        this.endX = endX;
        this.endY = endY;
        this.endZ = endZ;
        red = ((rgb >> 16) & 0xFF) / 255.0F;
        green = ((rgb >> 8) & 0xFF) / 255.0F;
        blue = (rgb & 0xFF) / 255.0F;
        lifetime = ticks;
        velocityX = 0;
        velocityY = 0;
        velocityZ = 0;
    }

    public static void glow(
            World world,
            String texture,
            double[] at,
            double[] velocity,
            int rgb,
            float size,
            float endSize,
            int ticks) {
        GrugEffectParticle particle =
                new GrugEffectParticle(
                        world, at[0], at[1], at[2], texture, size, endSize, 0, 0, 0, rgb, ticks);
        particle.velocityX = velocity[0];
        particle.velocityY = velocity[1];
        particle.velocityZ = velocity[2];
        MinecraftInstance.get().particleManager.add(particle);
    }

    public static void bolt(World world, double[] from, double[] to, int rgb) {
        MinecraftInstance.get()
                .particleManager
                .add(
                        new GrugEffectParticle(
                                world, from[0], from[1], from[2], null, 0, 0, to[0], to[1], to[2],
                                rgb, 6));
    }

    @Override
    public void tick() {
        lastX = x;
        lastY = y;
        lastZ = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        x += velocityX;
        y += velocityY;
        z += velocityZ;
    }

    /** The particle manager is mid-batch on its own atlas, so this draws a batch of its own. */
    @Override
    public void render(
            Tesselator tesselator,
            float tickDelta,
            float rotX,
            float rotXZ,
            float rotZ,
            float rotYZ,
            float rotXY) {
        tesselator.end();
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        if (texture == null) {
            drawBolt();
        } else {
            drawGlow(tesselator, tickDelta, rotX, rotXZ, rotZ, rotYZ, rotXY);
        }
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        MinecraftInstance.get()
                .textureManager
                .bind(MinecraftInstance.get().textureManager.load("/particles.png"));
        tesselator.begin();
    }

    private void drawGlow(
            Tesselator tesselator,
            float tickDelta,
            float rotX,
            float rotXZ,
            float rotZ,
            float rotYZ,
            float rotXY) {
        Integer id = TEXTURES.computeIfAbsent(texture, GrugEffectParticle::load);
        if (id < 0) return;
        MinecraftInstance.get().textureManager.bind(id);
        float done = Math.min(1.0F, (age + tickDelta) / lifetime);
        float half = (startSize + (endSize - startSize) * done) / 2.0F;
        double cx = lastX + (x - lastX) * tickDelta - lerpCameraX;
        double cy = lastY + (y - lastY) * tickDelta - lerpCameraY;
        double cz = lastZ + (z - lastZ) * tickDelta - lerpCameraZ;
        tesselator.begin();
        tesselator.color(red, green, blue, 1.0F - done);
        tesselator.vertex(
                cx - (rotX + rotYZ) * half, cy - rotXZ * half, cz - (rotZ + rotXY) * half, 0, 1);
        tesselator.vertex(
                cx - (rotX - rotYZ) * half, cy + rotXZ * half, cz - (rotZ - rotXY) * half, 0, 0);
        tesselator.vertex(
                cx + (rotX + rotYZ) * half, cy + rotXZ * half, cz + (rotZ + rotXY) * half, 1, 0);
        tesselator.vertex(
                cx + (rotX - rotYZ) * half, cy - rotXZ * half, cz + (rotZ - rotXY) * half, 1, 1);
        tesselator.end();
    }

    /** A jagged line that takes a new shape half way; equal ends make short rays around them. */
    private void drawBolt() {
        Random shape = new Random(System.identityHashCode(this) + (age * 2L >= lifetime ? 1 : 0));
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glLineWidth(2.0F);
        GL11.glColor4f(red, green, blue, 1.0F);
        boolean spark = x == endX && y == endY && z == endZ;
        for (int ray = 0; ray < (spark ? 5 : 1); ray++) {
            double tx = spark ? x + shape.nextDouble() - 0.5 : endX;
            double ty = spark ? y + shape.nextDouble() - 0.5 : endY;
            double tz = spark ? z + shape.nextDouble() - 0.5 : endZ;
            GL11.glBegin(GL11.GL_LINE_STRIP);
            for (int i = 0; i <= 6; i++) {
                double at = i / 6.0;
                double jag = i == 0 || i == 6 ? 0 : 0.2;
                GL11.glVertex3d(
                        x + (tx - x) * at + (shape.nextDouble() - 0.5) * jag - lerpCameraX,
                        y + (ty - y) * at + (shape.nextDouble() - 0.5) * jag - lerpCameraY,
                        z + (tz - z) * at + (shape.nextDouble() - 0.5) * jag - lerpCameraZ);
            }
            GL11.glEnd();
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }

    private static int load(String path) {
        int assets = path.indexOf("/assets/");
        String resource = assets < 0 ? path : path.substring(assets + 1);
        try (InputStream in = ResourceManager.client().getResource(resource)) {
            return MinecraftInstance.get().textureManager.load(ImageIO.read(in));
        } catch (IOException e) {
            return -1;
        }
    }
}
