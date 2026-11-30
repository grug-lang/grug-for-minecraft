package net.minecraft.client.render.block.entity;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

public class BlockEntityRenderDispatcher {
    private Map renderers = new HashMap();
    public static BlockEntityRenderDispatcher INSTANCE = new BlockEntityRenderDispatcher();
    private TextRenderer textRenderer;
    public static double offsetX;
    public static double offsetY;
    public static double offsetZ;
    public TextureManager textureManager;
    public World world;
    public PlayerEntity camera;
    public float cameraYaw;
    public float cameraPitch;
    public double cameraX;
    public double cameraY;
    public double cameraZ;

    private BlockEntityRenderDispatcher() {
        this.renderers.put(SignBlockEntity.class, new SignRenderer());
        this.renderers.put(MobSpawnerBlockEntity.class, new MobSpawnerRenderer());

        for (BlockEntityRenderer var2 : this.renderers.values()) {
            var2.init(this);
        }
    }

    public BlockEntityRenderer getRenderer(Class type) {
        BlockEntityRenderer var2 = (BlockEntityRenderer) this.renderers.get(type);
        if (var2 == null && type != BlockEntity.class) {
            var2 = this.getRenderer(type.getSuperclass());
            this.renderers.put(type, var2);
        }

        return var2;
    }

    public boolean hasRenderer(BlockEntity blockEntity) {
        return this.getRenderer(blockEntity) != null;
    }

    public BlockEntityRenderer getRenderer(BlockEntity blockEntity) {
        return this.getRenderer(blockEntity.getClass());
    }

    public void prepare(
            World world,
            TextureManager textureManager,
            TextRenderer textRenderer,
            PlayerEntity camera,
            float tickDelta) {
        this.world = world;
        this.textureManager = textureManager;
        this.camera = camera;
        this.textRenderer = textRenderer;
        this.cameraYaw = camera.lastYaw + (camera.yaw - camera.lastYaw) * tickDelta;
        this.cameraPitch = camera.lastPitch + (camera.pitch - camera.lastPitch) * tickDelta;
        this.cameraX = camera.prevX + (camera.x - camera.prevX) * tickDelta;
        this.cameraY = camera.prevY + (camera.y - camera.prevY) * tickDelta;
        this.cameraZ = camera.prevZ + (camera.z - camera.prevZ) * tickDelta;
    }

    public void render(BlockEntity blockEntity, float tickDelta) {
        if (blockEntity.squaredDistanceTo(this.cameraX, this.cameraY, this.cameraZ) < 4096.0) {
            float var3 = this.world.getBrightness(blockEntity.x, blockEntity.y, blockEntity.z);
            GL11.glColor3f(var3, var3, var3);
            this.render(
                    blockEntity,
                    blockEntity.x - offsetX,
                    blockEntity.y - offsetY,
                    blockEntity.z - offsetZ,
                    tickDelta);
        }
    }

    public void render(BlockEntity blockEntity, double dx, double dy, double dz, float tickDelta) {
        BlockEntityRenderer var9 = this.getRenderer(blockEntity);
        if (var9 != null) {
            var9.render(blockEntity, dx, dy, dz, tickDelta);
        }
    }

    public TextRenderer getTextRenderer() {
        return this.textRenderer;
    }
}
