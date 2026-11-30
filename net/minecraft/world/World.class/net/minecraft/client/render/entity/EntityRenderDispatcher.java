package net.minecraft.client.render.entity;

import net.minecraft.client.options.GameOptions;
import net.minecraft.client.render.ItemInHandRenderer;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.model.entity.ChickenModel;
import net.minecraft.client.render.model.entity.CowModel;
import net.minecraft.client.render.model.entity.HumanoidModel;
import net.minecraft.client.render.model.entity.PigModel;
import net.minecraft.client.render.model.entity.SheepFurModel;
import net.minecraft.client.render.model.entity.SheepModel;
import net.minecraft.client.render.model.entity.SkeletonModel;
import net.minecraft.client.render.model.entity.SlimeModel;
import net.minecraft.client.render.model.entity.ZombieModel;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.PrimedTntEntity;
import net.minecraft.entity.decoration.PaintingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.animal.ChickenEntity;
import net.minecraft.entity.mob.animal.CowEntity;
import net.minecraft.entity.mob.animal.PigEntity;
import net.minecraft.entity.mob.animal.SheepEntity;
import net.minecraft.entity.mob.monster.CreeperEntity;
import net.minecraft.entity.mob.monster.GiantEntity;
import net.minecraft.entity.mob.monster.SkeletonEntity;
import net.minecraft.entity.mob.monster.SlimeEntity;
import net.minecraft.entity.mob.monster.SpiderEntity;
import net.minecraft.entity.mob.monster.ZombieEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

public class EntityRenderDispatcher {
    private Map renderers = new HashMap();
    public static EntityRenderDispatcher INSTANCE = new EntityRenderDispatcher();
    private TextRenderer textRenderer;
    public static double offsetX;
    public static double offsetY;
    public static double offsetZ;
    public TextureManager textureManager;
    public ItemInHandRenderer itemInHandRenderer;
    public World world;
    public PlayerEntity camera;
    public float cameraYaw;
    public float cameraPitch;
    public GameOptions options;
    public double cameraX;
    public double cameraY;
    public double cameraZ;

    private EntityRenderDispatcher() {
        this.renderers.put(SpiderEntity.class, new SpiderRenderer());
        this.renderers.put(
                PigEntity.class, new PigRenderer(new PigModel(), new PigModel(0.5F), 0.7F));
        this.renderers.put(
                SheepEntity.class, new SheepRenderer(new SheepModel(), new SheepFurModel(), 0.7F));
        this.renderers.put(CowEntity.class, new CowRenderer(new CowModel(), 0.7F));
        this.renderers.put(ChickenEntity.class, new ChickenRenderer(new ChickenModel(), 0.3F));
        this.renderers.put(CreeperEntity.class, new CreeperRenderer());
        this.renderers.put(SkeletonEntity.class, new MobRenderer(new SkeletonModel(), 0.5F));
        this.renderers.put(ZombieEntity.class, new MobRenderer(new ZombieModel(), 0.5F));
        this.renderers.put(
                SlimeEntity.class, new SlimeRenderer(new SlimeModel(16), new SlimeModel(0), 0.25F));
        this.renderers.put(PlayerEntity.class, new PlayerRenderer());
        this.renderers.put(GiantEntity.class, new GiantRenderer(new ZombieModel(), 0.5F, 6.0F));
        this.renderers.put(MobEntity.class, new MobRenderer(new HumanoidModel(), 0.5F));
        this.renderers.put(Entity.class, new DefaultRenderer());
        this.renderers.put(PaintingEntity.class, new PaintingRenderer());
        this.renderers.put(ArrowEntity.class, new ArrowRenderer());
        this.renderers.put(SnowballEntity.class, new SnowballRenderer());
        this.renderers.put(ItemEntity.class, new ItemRenderer());
        this.renderers.put(PrimedTntEntity.class, new PrimedTntRenderer());
        this.renderers.put(FallingBlockEntity.class, new FallingBlockRenderer());
        this.renderers.put(MinecartEntity.class, new MinecartRenderer());
        this.renderers.put(BoatEntity.class, new BoatRenderer());

        for (EntityRenderer var2 : this.renderers.values()) {
            var2.init(this);
        }
    }

    public EntityRenderer getRenderer(Class type) {
        EntityRenderer var2 = (EntityRenderer) this.renderers.get(type);
        if (var2 == null && type != Entity.class) {
            var2 = this.getRenderer(type.getSuperclass());
            this.renderers.put(type, var2);
        }

        return var2;
    }

    public EntityRenderer getRenderer(Entity entity) {
        return this.getRenderer(entity.getClass());
    }

    public void prepare(
            World world,
            TextureManager textureManager,
            TextRenderer textRenderer,
            PlayerEntity camera,
            GameOptions options,
            float tickDelta) {
        this.world = world;
        this.textureManager = textureManager;
        this.options = options;
        this.camera = camera;
        this.textRenderer = textRenderer;
        this.cameraYaw = camera.lastYaw + (camera.yaw - camera.lastYaw) * tickDelta;
        this.cameraPitch = camera.lastPitch + (camera.pitch - camera.lastPitch) * tickDelta;
        this.cameraX = camera.prevX + (camera.x - camera.prevX) * tickDelta;
        this.cameraY = camera.prevY + (camera.y - camera.prevY) * tickDelta;
        this.cameraZ = camera.prevZ + (camera.z - camera.prevZ) * tickDelta;
    }

    public void render(Entity entity, float tickDelta) {
        double var3 = entity.prevX + (entity.x - entity.prevX) * tickDelta;
        double var5 = entity.prevY + (entity.y - entity.prevY) * tickDelta;
        double var7 = entity.prevZ + (entity.z - entity.prevZ) * tickDelta;
        float var9 = entity.lastYaw + (entity.yaw - entity.lastYaw) * tickDelta;
        float var10 = entity.getBrightness(tickDelta);
        GL11.glColor3f(var10, var10, var10);
        this.render(entity, var3 - offsetX, var5 - offsetY, var7 - offsetZ, var9, tickDelta);
    }

    public void render(Entity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        EntityRenderer var10 = this.getRenderer(entity);
        if (var10 != null) {
            var10.render(entity, dx, dy, dz, yaw, tickDelta);
            var10.postRender(entity, dx, dy, dz, yaw, tickDelta);
        }
    }

    public void setWorld(World world) {
        this.world = world;
    }

    public double squaredDistanceToCamera(double x, double y, double z) {
        double var7 = x - this.cameraX;
        double var9 = y - this.cameraY;
        double var11 = z - this.cameraZ;
        return var7 * var7 + var9 * var9 + var11 * var11;
    }

    public TextRenderer getTextRenderer() {
        return this.textRenderer;
    }
}
