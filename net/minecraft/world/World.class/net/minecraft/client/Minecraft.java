package net.minecraft.client;

import net.minecraft.block.Block;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.entity.mob.player.KeyboardInput;
import net.minecraft.client.gui.GameGui;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.ConnectScreen;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.FatalErrorScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.WorldSaveConflictScreen;
import net.minecraft.client.gui.screen.inventory.menu.SurvivalInventoryScreen;
import net.minecraft.client.options.GameOptions;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.ItemInHandRenderer;
import net.minecraft.client.render.OpenGlCapabilities;
import net.minecraft.client.render.ProgressRenderError;
import net.minecraft.client.render.ProgressRenderer;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.model.entity.HumanoidModel;
import net.minecraft.client.render.platform.MemoryTracker;
import net.minecraft.client.render.texture.CompassSprite;
import net.minecraft.client.render.texture.FireSprite;
import net.minecraft.client.render.texture.LavaSideSprite;
import net.minecraft.client.render.texture.LavaSprite;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.texture.WaterSideSprite;
import net.minecraft.client.render.texture.WaterSprite;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.client.render.world.RenderChunk;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.client.resource.ResourceDownloader;
import net.minecraft.client.sound.SoundEngine;
import net.minecraft.item.ItemStack;
import net.minecraft.util.crash.CrashReport;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;
import net.minecraft.world.storage.exception.SessionLockException;

import org.lwjgl.LWJGLException;
import org.lwjgl.input.Controllers;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.GLU;

import java.awt.BorderLayout;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Graphics;
import java.io.File;

public abstract class Minecraft implements Runnable {
    public ClientPlayerInteractionManager interactionManager;
    private boolean fullscreen = false;
    public int width;
    public int height;
    private OpenGlCapabilities openGlCapabilities;
    private TickTimer timer = new TickTimer(20.0F);
    public World world;
    public WorldRenderer worldRenderer;
    public ClientPlayerEntity player;
    public ParticleManager particleManager;
    public Session session = null;
    public String hostAddress;
    public Canvas canvas;
    public boolean appletMode = true;
    public volatile boolean paused = false;
    public TextureManager textureManager;
    public TextRenderer textRenderer;
    public Screen screen = null;
    public ProgressRenderer progressRenderer = new ProgressRenderer(this);
    public GameRenderer gameRenderer = new GameRenderer(this);
    private ResourceDownloader resourceDownloader;
    private int ticks = 0;
    private int attackCooldown = 0;
    private int initWidth;
    private int initHeight;
    public String loadmapUser = null;
    public int loadmapId = 0;
    public GameGui gui;
    public boolean skipGameRender = false;
    public HumanoidModel humanoidModel = new HumanoidModel(0.0F);
    public HitResult crosshairTarget = null;
    public GameOptions options;
    protected MinecraftApplet applet;
    public SoundEngine soundEngine = new SoundEngine();
    public Mouse mouse;
    public File gameDir;
    public static long[] frameTimes = new long[512];
    public static int frameTimeIndex = 0;
    private String startupServerAddress;
    private int startupServerPort;
    private WaterSprite waterSprite = new WaterSprite();
    private LavaSprite lavaSprite = new LavaSprite();
    private static File workingDirectory = null;
    public volatile boolean running = true;
    public String fpsDebugInfo = "";
    long timeAfterLastTick = -1L;
    public boolean focused = false;
    private int lastClickTicks = 0;
    public boolean raining = false;
    long lastTickTime = System.currentTimeMillis();
    private int joinPlayerCounter = 0;

    public Minecraft(
            Component component,
            Canvas canvas,
            MinecraftApplet applet,
            int width,
            int height,
            boolean fullscreen) {
        this.initWidth = width;
        this.initHeight = height;
        this.fullscreen = fullscreen;
        this.applet = applet;
        new Minecraft$32171470(this, "Timer hack thread");
        this.canvas = canvas;
        this.width = width;
        this.height = height;
        this.fullscreen = fullscreen;
    }

    public abstract void handleCrash(CrashReport report);

    public void setStartupServer(String address, int port) {
        this.startupServerAddress = address;
        this.startupServerPort = port;
    }

    public void init() {
        if (this.canvas != null) {
            Graphics var1 = this.canvas.getGraphics();
            if (var1 != null) {
                var1.setColor(Color.BLACK);
                var1.fillRect(0, 0, this.width, this.height);
                var1.dispose();
            }

            Display.setParent(this.canvas);
        } else if (this.fullscreen) {
            Display.setFullscreen(true);
            this.width = Display.getDisplayMode().getWidth();
            this.height = Display.getDisplayMode().getHeight();
            if (this.width <= 0) {
                this.width = 1;
            }

            if (this.height <= 0) {
                this.height = 1;
            }
        } else {
            Display.setDisplayMode(new DisplayMode(this.width, this.height));
        }

        Display.setTitle("Minecraft Minecraft Alpha v1.1.2_01");

        try {
            Display.create();
        } catch (LWJGLException var6) {
            var6.printStackTrace();

            try {
                Thread.sleep(1000L);
            } catch (InterruptedException var5) {
            }

            Display.create();
        }

        EntityRenderDispatcher.INSTANCE.itemInHandRenderer = new ItemInHandRenderer(this);
        this.gameDir = getWorkingDirectory();
        this.options = new GameOptions(this, this.gameDir);
        this.textureManager = new TextureManager(this.options);
        this.textRenderer = new TextRenderer(this.options, "/default.png", this.textureManager);
        this.renderLoadingScreen();
        Keyboard.create();
        org.lwjgl.input.Mouse.create();
        this.mouse = new Mouse(this.canvas);

        try {
            Controllers.create();
        } catch (Exception var4) {
            var4.printStackTrace();
        }

        this.logGlError("Pre startup");
        GL11.glEnable(3553);
        GL11.glShadeModel(7425);
        GL11.glClearDepth(1.0);
        GL11.glEnable(2929);
        GL11.glDepthFunc(515);
        GL11.glEnable(3008);
        GL11.glAlphaFunc(516, 0.1F);
        GL11.glCullFace(1029);
        GL11.glMatrixMode(5889);
        GL11.glLoadIdentity();
        GL11.glMatrixMode(5888);
        this.logGlError("Startup");
        this.openGlCapabilities = new OpenGlCapabilities();
        this.soundEngine.load(this.options);
        this.textureManager.addDynamicTexture(this.lavaSprite);
        this.textureManager.addDynamicTexture(this.waterSprite);
        this.textureManager.addDynamicTexture(new CompassSprite(this));
        this.textureManager.addDynamicTexture(new WaterSideSprite());
        this.textureManager.addDynamicTexture(new LavaSideSprite());
        this.textureManager.addDynamicTexture(new FireSprite(0));
        this.textureManager.addDynamicTexture(new FireSprite(1));
        this.worldRenderer = new WorldRenderer(this, this.textureManager);
        GL11.glViewport(0, 0, this.width, this.height);
        this.particleManager = new ParticleManager(this.world, this.textureManager);

        try {
            this.resourceDownloader = new ResourceDownloader(this.gameDir, this);
            this.resourceDownloader.start();
        } catch (Exception var3) {
        }

        this.logGlError("Post startup");
        this.gui = new GameGui(this);
        if (this.startupServerAddress != null) {
            this.openScreen(
                    new ConnectScreen(this, this.startupServerAddress, this.startupServerPort));
        } else {
            this.openScreen(new TitleScreen());
        }
    }

    private void renderLoadingScreen() {
        Window var1 = new Window(this.width, this.height);
        int var2 = var1.getWidth();
        int var3 = var1.getHeight();
        GL11.glClear(16640);
        GL11.glMatrixMode(5889);
        GL11.glLoadIdentity();
        GL11.glOrtho(0.0, var2, var3, 0.0, 1000.0, 3000.0);
        GL11.glMatrixMode(5888);
        GL11.glLoadIdentity();
        GL11.glTranslatef(0.0F, 0.0F, -2000.0F);
        GL11.glViewport(0, 0, this.width, this.height);
        GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        Tesselator var4 = Tesselator.INSTANCE;
        GL11.glDisable(2896);
        GL11.glEnable(3553);
        GL11.glDisable(2912);
        GL11.glBindTexture(3553, this.textureManager.load("/title/mojang.png"));
        var4.begin();
        var4.color(16777215);
        var4.vertex(0.0, this.height, 0.0, 0.0, 0.0);
        var4.vertex(this.width, this.height, 0.0, 0.0, 0.0);
        var4.vertex(this.width, 0.0, 0.0, 0.0, 0.0);
        var4.vertex(0.0, 0.0, 0.0, 0.0, 0.0);
        var4.end();
        short var5 = 256;
        short var6 = 256;
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        var4.color(16777215);
        this.draw((this.width / 2 - var5) / 2, (this.height / 2 - var6) / 2, 0, 0, var5, var6);
        GL11.glDisable(2896);
        GL11.glDisable(2912);
        GL11.glEnable(3008);
        GL11.glAlphaFunc(516, 0.1F);
        Display.swapBuffers();
    }

    public void draw(int x, int y, int u, int v, int width, int height) {
        float var7 = 0.00390625F;
        float var8 = 0.00390625F;
        Tesselator var9 = Tesselator.INSTANCE;
        var9.begin();
        var9.vertex(x + 0, y + height, 0.0, (u + 0) * var7, (v + height) * var8);
        var9.vertex(x + width, y + height, 0.0, (u + width) * var7, (v + height) * var8);
        var9.vertex(x + width, y + 0, 0.0, (u + width) * var7, (v + 0) * var8);
        var9.vertex(x + 0, y + 0, 0.0, (u + 0) * var7, (v + 0) * var8);
        var9.end();
    }

    public static File getWorkingDirectory() {
        if (workingDirectory == null) {
            workingDirectory = getWorkingDirectory("minecraft");
        }

        return workingDirectory;
    }

    public static File getWorkingDirectory(String name) {
        String var1 = System.getProperty("user.home", ".");
        File var2;
        switch (getOs()) {
            case LINUX:
            case SOLARIS:
                var2 = new File(var1, '.' + name + '/');
                break;
            case WINDOWS:
                String var3 = System.getenv("APPDATA");
                if (var3 != null) {
                    var2 = new File(var3, "." + name + '/');
                } else {
                    var2 = new File(var1, '.' + name + '/');
                }
                break;
            case MACOS:
                var2 = new File(var1, "Library/Application Support/" + name);
                break;
            default:
                var2 = new File(var1, name + '/');
        }

        if (!var2.exists() && !var2.mkdirs()) {
            throw new RuntimeException("The working directory could not be created: " + var2);
        } else {
            return var2;
        }
    }

    private static Minecraft$OS getOs() {
        String var0 = System.getProperty("os.name").toLowerCase();
        if (var0.contains("win")) {
            return Minecraft$OS.WINDOWS;
        } else if (var0.contains("mac")) {
            return Minecraft$OS.MACOS;
        } else if (var0.contains("solaris")) {
            return Minecraft$OS.SOLARIS;
        } else if (var0.contains("sunos")) {
            return Minecraft$OS.SOLARIS;
        } else if (var0.contains("linux")) {
            return Minecraft$OS.LINUX;
        } else {
            return var0.contains("unix") ? Minecraft$OS.LINUX : Minecraft$OS.UNKNOWN;
        }
    }

    public void openScreen(Screen screen) {
        if (!(this.screen instanceof FatalErrorScreen)) {
            if (this.screen != null) {
                this.screen.removed();
            }

            if (screen == null && this.world == null) {
                screen = new TitleScreen();
            } else if (screen == null && this.player.health <= 0) {
                screen = new DeathScreen();
            }

            this.screen = screen;
            if (screen != null) {
                this.unlockMouse();
                Window var2 = new Window(this.width, this.height);
                int var3 = var2.getWidth();
                int var4 = var2.getHeight();
                screen.init(this, var3, var4);
                this.skipGameRender = false;
            } else {
                this.lockMouse();
            }
        }
    }

    private void logGlError(String message) {
        int var2 = GL11.glGetError();
        if (var2 != 0) {
            String var3 = GLU.gluErrorString(var2);
            System.out.println("########## GL ERROR ##########");
            System.out.println("@ " + message);
            System.out.println(var2 + ": " + var3);
            System.exit(0);
        }
    }

    public void shutdown() {
        if (this.applet != null) {
            this.applet.clearMemory();
        }

        try {
            if (this.resourceDownloader != null) {
                this.resourceDownloader.shutdown();
            }
        } catch (Exception var8) {
        }

        try {
            System.out.println("Stopping!");
            this.setWorld(null);

            try {
                MemoryTracker.releaseLists();
            } catch (Exception var6) {
            }

            this.soundEngine.close();
            org.lwjgl.input.Mouse.destroy();
            Keyboard.destroy();
        } finally {
            Display.destroy();
        }

        System.gc();
    }

    @Override
    public void run() {
        this.running = true;

        try {
            this.init();
        } catch (Exception var13) {
            var13.printStackTrace();
            this.handleCrash(new CrashReport("Failed to start game", var13));
            return;
        }

        try {
            try {
                long var1 = System.currentTimeMillis();
                int var3 = 0;

                while (this.running && (this.applet == null || this.applet.isActive())) {
                    Box.resetPool();
                    Vec3d.resetPool();
                    if (this.canvas == null && Display.isCloseRequested()) {
                        this.stop();
                    }

                    if (this.paused && this.world != null) {
                        float var4 = this.timer.partialTick;
                        this.timer.advance();
                        this.timer.partialTick = var4;
                    } else {
                        this.timer.advance();
                    }

                    for (int var17 = 0; var17 < this.timer.ticksThisFrame; var17++) {
                        this.ticks++;

                        try {
                            this.tick();
                        } catch (SessionLockException var12) {
                            this.world = null;
                            this.setWorld(null);
                            this.openScreen(new WorldSaveConflictScreen());
                        }
                    }

                    this.logGlError("Pre render");
                    this.soundEngine.update(this.player, this.timer.partialTick);
                    GL11.glEnable(3553);
                    if (this.world != null) {
                        while (this.world.doLightUpdates()) {}
                    }

                    if (!this.skipGameRender) {
                        if (this.interactionManager != null) {
                            this.interactionManager.render(this.timer.partialTick);
                        }

                        this.gameRenderer.render(this.timer.partialTick);
                    }

                    if (!Display.isActive()) {
                        if (this.fullscreen) {
                            this.toggleFullscreen();
                        }

                        Thread.sleep(10L);
                    }

                    if (Keyboard.isKeyDown(64)) {
                        this.renderProfilerChart();
                    } else {
                        this.timeAfterLastTick = System.nanoTime();
                    }

                    Thread.yield();
                    Display.update();
                    if (this.canvas != null
                            && !this.fullscreen
                            && (this.canvas.getWidth() != this.width
                                    || this.canvas.getHeight() != this.height)) {
                        this.width = this.canvas.getWidth();
                        this.height = this.canvas.getHeight();
                        if (this.width <= 0) {
                            this.width = 1;
                        }

                        if (this.height <= 0) {
                            this.height = 1;
                        }

                        this.resize(this.width, this.height);
                    }

                    if (this.options.fpsLimit) {
                        Thread.sleep(5L);
                    }

                    this.logGlError("Post render");
                    var3++;

                    for (this.paused =
                                    !this.isMultiplayer()
                                            && this.screen != null
                                            && this.screen.isPauseScreen();
                            System.currentTimeMillis() >= var1 + 1000L;
                            var3 = 0) {
                        this.fpsDebugInfo =
                                var3 + " fps, " + RenderChunk.updateCounter + " chunk updates";
                        RenderChunk.updateCounter = 0;
                        var1 += 1000L;
                    }
                }
            } catch (ProgressRenderError var14) {
            } catch (Throwable var15) {
                this.world = null;
                var15.printStackTrace();
                this.handleCrash(new CrashReport("Unexpected error", var15));
            }
        } finally {
            ;
        }
    }

    private void renderProfilerChart() {
        if (this.timeAfterLastTick == -1L) {
            this.timeAfterLastTick = System.nanoTime();
        }

        long var1 = System.nanoTime();
        frameTimes[frameTimeIndex++ & frameTimes.length - 1] = var1 - this.timeAfterLastTick;
        this.timeAfterLastTick = var1;
        GL11.glClear(256);
        GL11.glMatrixMode(5889);
        GL11.glLoadIdentity();
        GL11.glOrtho(0.0, this.width, this.height, 0.0, 1000.0, 3000.0);
        GL11.glMatrixMode(5888);
        GL11.glLoadIdentity();
        GL11.glTranslatef(0.0F, 0.0F, -2000.0F);
        GL11.glLineWidth(1.0F);
        GL11.glDisable(3553);
        Tesselator var3 = Tesselator.INSTANCE;
        var3.begin(7);
        var3.color(538968064);
        var3.vertex(0.0, this.height - 100, 0.0);
        var3.vertex(0.0, this.height, 0.0);
        var3.vertex(frameTimes.length, this.height, 0.0);
        var3.vertex(frameTimes.length, this.height - 100, 0.0);
        var3.end();
        long var4 = 0L;

        for (int var6 = 0; var6 < frameTimes.length; var6++) {
            var4 += frameTimes[var6];
        }

        int var13 = (int) (var4 / 200000L / frameTimes.length);
        var3.begin(7);
        var3.color(541065216);
        var3.vertex(0.0, this.height - var13, 0.0);
        var3.vertex(0.0, this.height, 0.0);
        var3.vertex(frameTimes.length, this.height, 0.0);
        var3.vertex(frameTimes.length, this.height - var13, 0.0);
        var3.end();
        var3.begin(1);

        for (int var7 = 0; var7 < frameTimes.length; var7++) {
            int var8 = (var7 - frameTimeIndex & frameTimes.length - 1) * 255 / frameTimes.length;
            int var9 = var8 * var8 / 255;
            var9 = var9 * var9 / 255;
            int var10 = var9 * var9 / 255;
            var10 = var10 * var10 / 255;
            var3.color(-16777216 + var10 + var9 * 256 + var8 * 65536);
            long var11 = frameTimes[var7] / 200000L;
            var3.vertex(var7 + 0.5F, (float) (this.height - var11) + 0.5F, 0.0);
            var3.vertex(var7 + 0.5F, this.height + 0.5F, 0.0);
        }

        var3.end();
        GL11.glEnable(3553);
    }

    public void stop() {
        this.running = false;
    }

    public void lockMouse() {
        if (Display.isActive()) {
            if (!this.focused) {
                this.focused = true;
                this.mouse.lock();
                this.openScreen(null);
                this.lastClickTicks = this.ticks + 10000;
            }
        }
    }

    public void unlockMouse() {
        if (this.focused) {
            if (this.player != null) {
                this.player.releaseAllKeys();
            }

            this.focused = false;
            this.mouse.unlock();
        }
    }

    public void pauseGame() {
        if (this.screen == null) {
            this.openScreen(new GameMenuScreen());
        }
    }

    private void handleMouseDown(int button, boolean holdingAttack) {
        if (!this.interactionManager.creative) {
            if (button != 0 || this.attackCooldown <= 0) {
                if (holdingAttack
                        && this.crosshairTarget != null
                        && this.crosshairTarget.type == 0
                        && button == 0) {
                    int var3 = this.crosshairTarget.x;
                    int var4 = this.crosshairTarget.y;
                    int var5 = this.crosshairTarget.z;
                    this.interactionManager.tickBlockMining(
                            var3, var4, var5, this.crosshairTarget.face);
                    this.particleManager.handleBlockMining(
                            var3, var4, var5, this.crosshairTarget.face);
                } else {
                    this.interactionManager.stopMiningBlock();
                }
            }
        }
    }

    private void handleMouseClick(int button) {
        if (button != 0 || this.attackCooldown <= 0) {
            if (button == 0) {
                this.player.swingArm();
            }

            if (this.crosshairTarget == null) {
                if (button == 0
                        && !(this.interactionManager instanceof CreativeInteractionManager)) {
                    this.attackCooldown = 10;
                }
            } else if (this.crosshairTarget.type == 1) {
                if (button == 0) {
                    this.player.attack(this.crosshairTarget.entity);
                }

                if (button == 1) {
                    this.player.interact(this.crosshairTarget.entity);
                }
            } else if (this.crosshairTarget.type == 0) {
                int var2 = this.crosshairTarget.x;
                int var3 = this.crosshairTarget.y;
                int var4 = this.crosshairTarget.z;
                int var5 = this.crosshairTarget.face;
                Block var6 = Block.BY_ID[this.world.getBlock(var2, var3, var4)];
                if (button == 0) {
                    this.world.extinguishFire(var2, var3, var4, this.crosshairTarget.face);
                    if (var6 != Block.BEDROCK || this.player.userType >= 100) {
                        this.interactionManager.startMiningBlock(
                                var2, var3, var4, this.crosshairTarget.face);
                    }
                } else {
                    ItemStack var7 = this.player.inventory.getSelectedItem();
                    int var8 = var7 != null ? var7.size : 0;
                    if (this.interactionManager.useBlock(
                            this.player, this.world, var7, var2, var3, var4, var5)) {
                        this.player.swingArm();
                    }

                    if (var7 == null) {
                        return;
                    }

                    if (var7.size == 0) {
                        this.player.inventory.items[this.player.inventory.selectedSlot] = null;
                    } else if (var7.size != var8) {
                        this.gameRenderer.itemInHandRenderer.onBlockUsed();
                    }
                }
            }

            if (button == 1) {
                ItemStack var9 = this.player.inventory.getSelectedItem();
                if (var9 != null) {
                    int var10 = var9.size;
                    ItemStack var11 = var9.startUsing(this.world, this.player);
                    if (var11 != var9 || var11 != null && var11.size != var10) {
                        this.player.inventory.items[this.player.inventory.selectedSlot] = var11;
                        this.gameRenderer.itemInHandRenderer.onItemUsed();
                        if (var11.size == 0) {
                            this.player.inventory.items[this.player.inventory.selectedSlot] = null;
                        }
                    }
                }
            }
        }
    }

    public void toggleFullscreen() {
        try {
            this.fullscreen = !this.fullscreen;
            System.out.println("Toggle fullscreen!");
            if (this.fullscreen) {
                Display.setDisplayMode(Display.getDesktopDisplayMode());
                this.width = Display.getDisplayMode().getWidth();
                this.height = Display.getDisplayMode().getHeight();
                if (this.width <= 0) {
                    this.width = 1;
                }

                if (this.height <= 0) {
                    this.height = 1;
                }
            } else {
                if (this.canvas != null) {
                    this.width = this.canvas.getWidth();
                    this.height = this.canvas.getHeight();
                } else {
                    this.width = this.initWidth;
                    this.height = this.initHeight;
                }

                if (this.width <= 0) {
                    this.width = 1;
                }

                if (this.height <= 0) {
                    this.height = 1;
                }

                Display.setDisplayMode(new DisplayMode(this.initWidth, this.initHeight));
            }

            this.unlockMouse();
            Display.setFullscreen(this.fullscreen);
            Display.update();
            Thread.sleep(1000L);
            if (this.fullscreen) {
                this.lockMouse();
            }

            if (this.screen != null) {
                this.unlockMouse();
                this.resize(this.width, this.height);
            }

            System.out.println("Size: " + this.width + ", " + this.height);
        } catch (Exception var2) {
            var2.printStackTrace();
        }
    }

    private void resize(int width, int height) {
        if (width <= 0) {
            width = 1;
        }

        if (height <= 0) {
            height = 1;
        }

        this.width = width;
        this.height = height;
        if (this.screen != null) {
            Window var3 = new Window(width, height);
            int var4 = var3.getWidth();
            int var5 = var3.getHeight();
            this.screen.init(this, var4, var5);
        }
    }

    private void handlePickBlock() {
        if (this.crosshairTarget != null) {
            int var1 =
                    this.world.getBlock(
                            this.crosshairTarget.x, this.crosshairTarget.y, this.crosshairTarget.z);
            if (var1 == Block.GRASS.id) {
                var1 = Block.DIRT.id;
            }

            if (var1 == Block.DOUBLE_STONE_SLAB.id) {
                var1 = Block.STONE_SLAB.id;
            }

            if (var1 == Block.BEDROCK.id) {
                var1 = Block.STONE.id;
            }

            this.player.inventory.selectSlot(
                    var1, this.interactionManager instanceof CreativeInteractionManager);
        }
    }

    public void tick() {
        this.gui.tick();
        this.gameRenderer.pick(1.0F);
        if (this.player != null) {
            this.player.beforeTick();
        }

        if (!this.paused && this.world != null) {
            this.interactionManager.tick();
        }

        GL11.glBindTexture(3553, this.textureManager.load("/terrain.png"));
        if (!this.paused) {
            this.textureManager.tick();
        }

        if (this.screen == null && this.player != null && this.player.health <= 0) {
            this.openScreen(null);
        }

        if (this.screen != null) {
            this.lastClickTicks = this.ticks + 10000;
        }

        if (this.screen != null) {
            this.screen.handleInputs();
            if (this.screen != null) {
                this.screen.tick();
            }
        }

        if (this.screen == null || this.screen.passEvents) {
            while (org.lwjgl.input.Mouse.next()) {
                long var1 = System.currentTimeMillis() - this.lastTickTime;
                if (var1 <= 200L) {
                    int var3 = org.lwjgl.input.Mouse.getEventDWheel();
                    if (var3 != 0) {
                        this.player.inventory.scrollInHotbar(var3);
                    }

                    if (this.screen == null) {
                        if (!this.focused && org.lwjgl.input.Mouse.getEventButtonState()) {
                            this.lockMouse();
                        } else {
                            if (org.lwjgl.input.Mouse.getEventButton() == 0
                                    && org.lwjgl.input.Mouse.getEventButtonState()) {
                                this.handleMouseClick(0);
                                this.lastClickTicks = this.ticks;
                            }

                            if (org.lwjgl.input.Mouse.getEventButton() == 1
                                    && org.lwjgl.input.Mouse.getEventButtonState()) {
                                this.handleMouseClick(1);
                                this.lastClickTicks = this.ticks;
                            }

                            if (org.lwjgl.input.Mouse.getEventButton() == 2
                                    && org.lwjgl.input.Mouse.getEventButtonState()) {
                                this.handlePickBlock();
                            }
                        }
                    } else if (this.screen != null) {
                        this.screen.handleMouse();
                    }
                }
            }

            if (this.attackCooldown > 0) {
                this.attackCooldown--;
            }

            while (Keyboard.next()) {
                this.player.handleKeyEvent(Keyboard.getEventKey(), Keyboard.getEventKeyState());
                if (Keyboard.getEventKeyState()) {
                    if (Keyboard.getEventKey() == 87) {
                        this.toggleFullscreen();
                    } else {
                        if (this.screen != null) {
                            this.screen.handleKeyboard();
                        } else {
                            if (Keyboard.getEventKey() == 1) {
                                this.pauseGame();
                            }

                            if (Keyboard.getEventKey() == 31 && Keyboard.isKeyDown(61)) {
                                this.forceReload();
                            }

                            if (Keyboard.getEventKey() == 63) {
                                this.options.perspective = !this.options.perspective;
                            }

                            if (Keyboard.getEventKey() == this.options.inventoryKey.keyCode) {
                                this.openScreen(
                                        new SurvivalInventoryScreen(
                                                this.player.inventory,
                                                this.player.inventory.crafting));
                            }

                            if (Keyboard.getEventKey() == this.options.dropKey.keyCode) {
                                this.player.dropItem(
                                        this.player.inventory.removeItem(
                                                this.player.inventory.selectedSlot, 1),
                                        false);
                            }

                            if (this.isMultiplayer()
                                    && Keyboard.getEventKey() == this.options.chatKey.keyCode) {
                                this.openScreen(new ChatScreen());
                            }
                        }

                        for (int var4 = 0; var4 < 9; var4++) {
                            if (Keyboard.getEventKey() == 2 + var4) {
                                this.player.inventory.selectedSlot = var4;
                            }
                        }

                        if (Keyboard.getEventKey() == this.options.fogKey.keyCode) {
                            this.options.set(
                                    4, !Keyboard.isKeyDown(42) && !Keyboard.isKeyDown(54) ? 1 : -1);
                        }
                    }
                }
            }

            if (this.screen == null) {
                if (org.lwjgl.input.Mouse.isButtonDown(0)
                        && this.ticks - this.lastClickTicks >= this.timer.tps / 4.0F
                        && this.focused) {
                    this.handleMouseClick(0);
                    this.lastClickTicks = this.ticks;
                }

                if (org.lwjgl.input.Mouse.isButtonDown(1)
                        && this.ticks - this.lastClickTicks >= this.timer.tps / 4.0F
                        && this.focused) {
                    this.handleMouseClick(1);
                    this.lastClickTicks = this.ticks;
                }
            }

            this.handleMouseDown(
                    0,
                    this.screen == null && org.lwjgl.input.Mouse.isButtonDown(0) && this.focused);
        }

        if (this.world != null) {
            if (this.player != null) {
                this.joinPlayerCounter++;
                if (this.joinPlayerCounter == 30) {
                    this.joinPlayerCounter = 0;
                    this.world.addEntityAlways(this.player);
                }
            }

            this.world.difficulty = this.options.difficulty;
            if (!this.paused) {
                this.gameRenderer.tick();
            }

            if (!this.paused) {
                this.worldRenderer.tick();
            }

            if (!this.paused) {
                this.world.tickEntities();
            }

            if (!this.paused || this.isMultiplayer()) {
                this.world.tick();
            }

            if (!this.paused && this.world != null) {
                this.world.doRandomDisplayTicks(
                        MathHelper.floor(this.player.x),
                        MathHelper.floor(this.player.y),
                        MathHelper.floor(this.player.z));
            }

            if (!this.paused) {
                this.particleManager.tick();
            }
        }

        this.lastTickTime = System.currentTimeMillis();
    }

    private void forceReload() {
        System.out.println("FORCING RELOAD!");
        this.soundEngine = new SoundEngine();
        this.soundEngine.load(this.options);
        this.resourceDownloader.forceReload();
    }

    public boolean isMultiplayer() {
        return this.world != null && this.world.isMultiplayer;
    }

    public void startGame(String saveName) {
        this.setWorld(null);
        System.gc();
        World var2 = new World(new File(getWorkingDirectory(), "saves"), saveName);
        if (var2.isNew) {
            this.setWorld(var2, "Generating level");
        } else {
            this.setWorld(var2, "Loading level");
        }
    }

    public void setWorld(World world) {
        this.setWorld(world, "");
    }

    public void setWorld(World world, String message) {
        this.soundEngine.playRecord(null, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        if (this.world != null) {
            this.world.forceSave(this.progressRenderer);
        }

        this.world = world;
        if (world != null) {
            this.interactionManager.initWorld(world);
            world.textRenderer = this.textRenderer;
            if (!this.isMultiplayer()) {
                this.player =
                        (ClientPlayerEntity) world.getEntityOfSubtype(ClientPlayerEntity.class);
            } else if (this.player != null) {
                this.player.resetPos();
                if (world != null) {
                    world.addEntity(this.player);
                }
            }

            if (!world.isMultiplayer) {
                this.prepareWorld(message);
            }

            if (this.player == null) {
                this.player = (ClientPlayerEntity) this.interactionManager.createPlayer(world);
                this.player.resetPos();
                this.interactionManager.initPlayer(this.player);
            }

            this.player.input = new KeyboardInput(this.options);
            if (this.worldRenderer != null) {
                this.worldRenderer.setWorld(world);
            }

            if (this.particleManager != null) {
                this.particleManager.setWorld(world);
            }

            this.interactionManager.adjustPlayer(this.player);
            world.loadPlayer(this.player);
            if (world.isNew) {
                world.forceSave(this.progressRenderer);
            }
        } else {
            this.player = null;
        }

        System.gc();
        this.lastTickTime = 0L;
    }

    private void prepareWorld(String saveName) {
        this.progressRenderer.progressStart(saveName);
        this.progressRenderer.progressStage("Building terrain");
        short var2 = 128;
        int var3 = 0;
        int var4 = var2 * 2 / 16 + 1;
        var4 *= var4;

        for (int var5 = -var2; var5 <= var2; var5 += 16) {
            int var6 = this.world.spawnPointX;
            int var7 = this.world.spawnPointZ;
            if (this.player != null) {
                var6 = (int) this.player.x;
                var7 = (int) this.player.z;
            }

            for (int var8 = -var2; var8 <= var2; var8 += 16) {
                this.progressRenderer.progressStagePercentage(var3++ * 100 / var4);
                this.world.getBlock(var6 + var5, 64, var7 + var8);

                while (this.world.doLightUpdates()) {}
            }
        }

        this.progressRenderer.progressStage("Simulating world for a bit");
        short var10 = 2000;
        this.world.prepare();
    }

    public void loadResource(String path, File file) {
        int var3 = path.indexOf("/");
        String var4 = path.substring(0, var3);
        path = path.substring(var3 + 1);
        if (var4.equalsIgnoreCase("sound")) {
            this.soundEngine.loadSound(path, file);
        } else if (var4.equalsIgnoreCase("newsound")) {
            this.soundEngine.loadSound(path, file);
        } else if (var4.equalsIgnoreCase("streaming")) {
            this.soundEngine.loadRecord(path, file);
        } else if (var4.equalsIgnoreCase("music")) {
            this.soundEngine.loadMusic(path, file);
        } else if (var4.equalsIgnoreCase("newmusic")) {
            this.soundEngine.loadMusic(path, file);
        }
    }

    public OpenGlCapabilities getOpenGlCapabilities() {
        return this.openGlCapabilities;
    }

    public String getRenderChunkDebugInfo() {
        return this.worldRenderer.getChunkDebugInfo();
    }

    public String getRenderEntityDebugInfo() {
        return this.worldRenderer.getEntityDebugInfo();
    }

    public String getWorldDebugInfo() {
        return "P: " + this.particleManager.getDebugInfo() + ". T: " + this.world.getDebugInfo();
    }

    public void respawnPlayer() {
        this.world.resetSpawnPoint();
        if (this.player != null) {
            this.world.removeEntity(this.player);
        }

        this.player = (ClientPlayerEntity) this.interactionManager.createPlayer(this.world);
        this.player.resetPos();
        this.interactionManager.initPlayer(this.player);
        this.world.loadPlayer(this.player);
        this.player.input = new KeyboardInput(this.options);
        this.interactionManager.adjustPlayer(this.player);
        this.prepareWorld("Respawning");
    }

    public static void start(String username, String sessionId) {
        startAndConnect(username, sessionId, null);
    }

    public static void startAndConnect(String username, String sessionId, String server) {
        boolean var3 = false;
        Frame var5 = new Frame("Minecraft");
        Canvas var6 = new Canvas();
        var5.setLayout(new BorderLayout());
        var5.add(var6, "Center");
        var6.setPreferredSize(new Dimension(854, 480));
        var5.pack();
        var5.setLocationRelativeTo(null);
        Minecraft$40594244 var7 = new Minecraft$40594244(var5, var6, null, 854, 480, var3, var5);
        Thread var8 = new Thread(var7, "Minecraft main thread");
        var8.setPriority(10);
        var7.appletMode = false;
        var7.hostAddress = "www.minecraft.net";
        if (username != null && sessionId != null) {
            var7.session = new Session(username, sessionId);
        } else {
            var7.session = new Session("Player" + System.currentTimeMillis() % 1000L, "");
        }

        if (server != null) {
            String[] var9 = server.split(":");
            var7.setStartupServer(var9[0], Integer.parseInt(var9[1]));
        }

        var5.setVisible(true);
        var5.addWindowListener(new Minecraft$35989700(var7, var8));
        var8.start();
    }

    public static void main(String[] args) {
        String var1 = "Player" + System.currentTimeMillis() % 1000L;
        if (args.length > 0) {
            var1 = args[0];
        }

        String var2 = "-";
        if (args.length > 1) {
            var2 = args[1];
        }

        start(var1, var2);
    }
}
