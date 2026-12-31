package net.grug.minecraft.forge1710.client;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import java.util.Random;

/** Level.add_glow_particle and Level.add_bolt (#2439), drawn at full brightness. */
@GrugGenerated("a CI client drops the effect, so no test reaches it")
public final class GrugEffectParticle1710 extends EntityFX {
    /** The texture of a glow, or null for a bolt. */
    private final ResourceLocation texture;

    private final float startSize;
    private final float endSize;
    private final double endX;
    private final double endY;
    private final double endZ;

    private GrugEffectParticle1710(
            World world,
            double[] at,
            ResourceLocation texture,
            float startSize,
            float endSize,
            double[] end,
            int rgb,
            int ticks) {
        super(world, at[0], at[1], at[2], 0, 0, 0);
        this.texture = texture;
        this.startSize = startSize;
        this.endSize = endSize;
        this.endX = end[0];
        this.endY = end[1];
        this.endZ = end[2];
        particleRed = ((rgb >> 16) & 0xFF) / 255.0F;
        particleGreen = ((rgb >> 8) & 0xFF) / 255.0F;
        particleBlue = (rgb & 0xFF) / 255.0F;
        particleMaxAge = ticks;
        motionX = 0;
        motionY = 0;
        motionZ = 0;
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
        GrugEffectParticle1710 particle =
                new GrugEffectParticle1710(
                        world, at, resource(texture), size, endSize, new double[3], rgb, ticks);
        particle.motionX = velocity[0];
        particle.motionY = velocity[1];
        particle.motionZ = velocity[2];
        Minecraft.getMinecraft().effectRenderer.addEffect(particle);
    }

    public static void bolt(World world, double[] from, double[] to, int rgb) {
        Minecraft.getMinecraft()
                .effectRenderer
                .addEffect(new GrugEffectParticle1710(world, from, null, 0, 0, to, rgb, 6));
    }

    /** The resource a mod's "assets/&lt;domain&gt;/&lt;path&gt;" texture names. */
    private static ResourceLocation resource(String path) {
        String rest = path.substring(path.indexOf("assets/") + "assets/".length());
        int slash = rest.indexOf('/');
        return new ResourceLocation(rest.substring(0, slash), rest.substring(slash + 1));
    }

    @Override
    public void onUpdate() {
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        if (particleAge++ >= particleMaxAge) {
            setDead();
            return;
        }
        posX += motionX;
        posY += motionY;
        posZ += motionZ;
    }

    /** The layer that leaves the tessellator and the texture to the particle. */
    @Override
    public int getFXLayer() {
        return 3;
    }

    @Override
    public void renderParticle(
            Tessellator tessellator,
            float partial,
            float rotX,
            float rotXZ,
            float rotZ,
            float rotYZ,
            float rotXY) {
        EntityLivingBase view = Minecraft.getMinecraft().renderViewEntity;
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partial;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partial;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partial;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        if (texture == null) {
            drawBolt(camX, camY, camZ);
        } else {
            Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
            float done = Math.min(1.0F, (particleAge + partial) / particleMaxAge);
            float half = (startSize + (endSize - startSize) * done) / 2.0F;
            double cx = prevPosX + (posX - prevPosX) * partial - camX;
            double cy = prevPosY + (posY - prevPosY) * partial - camY;
            double cz = prevPosZ + (posZ - prevPosZ) * partial - camZ;
            tessellator.startDrawingQuads();
            tessellator.setColorRGBA_F(particleRed, particleGreen, particleBlue, 1.0F - done);
            tessellator.addVertexWithUV(
                    cx - (rotX + rotYZ) * half,
                    cy - rotXZ * half,
                    cz - (rotZ + rotXY) * half,
                    0,
                    1);
            tessellator.addVertexWithUV(
                    cx - (rotX - rotYZ) * half,
                    cy + rotXZ * half,
                    cz - (rotZ - rotXY) * half,
                    0,
                    0);
            tessellator.addVertexWithUV(
                    cx + (rotX + rotYZ) * half,
                    cy + rotXZ * half,
                    cz + (rotZ + rotXY) * half,
                    1,
                    0);
            tessellator.addVertexWithUV(
                    cx + (rotX - rotYZ) * half,
                    cy - rotXZ * half,
                    cz + (rotZ - rotXY) * half,
                    1,
                    1);
            tessellator.draw();
        }
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDisable(GL11.GL_BLEND);
    }

    /** A jagged line that takes a new shape half way; equal ends make short rays around them. */
    private void drawBolt(double camX, double camY, double camZ) {
        Random shape =
                new Random(
                        System.identityHashCode(this)
                                + (particleAge * 2L >= particleMaxAge ? 1 : 0));
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glLineWidth(2.0F);
        GL11.glColor4f(particleRed, particleGreen, particleBlue, 1.0F);
        boolean spark = posX == endX && posY == endY && posZ == endZ;
        for (int ray = 0; ray < (spark ? 5 : 1); ray++) {
            double tx = spark ? posX + shape.nextDouble() - 0.5 : endX;
            double ty = spark ? posY + shape.nextDouble() - 0.5 : endY;
            double tz = spark ? posZ + shape.nextDouble() - 0.5 : endZ;
            GL11.glBegin(GL11.GL_LINE_STRIP);
            for (int i = 0; i <= 6; i++) {
                double at = i / 6.0;
                double jag = i == 0 || i == 6 ? 0 : 0.2;
                GL11.glVertex3d(
                        posX + (tx - posX) * at + (shape.nextDouble() - 0.5) * jag - camX,
                        posY + (ty - posY) * at + (shape.nextDouble() - 0.5) * jag - camY,
                        posZ + (tz - posZ) * at + (shape.nextDouble() - 0.5) * jag - camZ);
            }
            GL11.glEnd();
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }
}
