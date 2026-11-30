package net.minecraft.isom;

import net.minecraft.world.World;

import java.awt.Canvas;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferStrategy;
import java.io.File;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

public class IsomPreviewCanvas extends Canvas
        implements KeyListener, MouseListener, MouseMotionListener, Runnable {
    private int frames = 0;
    private int scale = 2;
    private boolean renderDebugInfo = true;
    private World world;
    private File workingDir;
    private boolean running = true;
    private List chunksToRender = Collections.synchronizedList(new LinkedList());
    private IsomRenderChunk[][] chunks = new IsomRenderChunk[64][64];
    private int offsetX;
    private int offsetZ;
    private int mouseX;
    private int mouseY;

    public File getWorkingDirectory() {
        if (this.workingDir == null) {
            this.workingDir = this.getWorkingDirectory("minecraft");
        }

        return this.workingDir;
    }

    // $VF: Unable to simplify switch on enum
    // Please report this to the Vineflower issue tracker, at
    // https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have
    // the rights to distribute it!)
    public File getWorkingDirectory(String name) {
        String var2 = System.getProperty("user.home", ".");
        File var3;
        switch (getOs()) {
            case LINUX:
            case SOLARIS:
                var3 = new File(var2, '.' + name + '/');
                break;
            case WINDOWS:
                String var4 = System.getenv("APPDATA");
                if (var4 != null) {
                    var3 = new File(var4, "." + name + '/');
                } else {
                    var3 = new File(var2, '.' + name + '/');
                }
                break;
            case MACOS:
                var3 = new File(var2, "Library/Application Support/" + name);
                break;
            default:
                var3 = new File(var2, name + '/');
        }

        if (!var3.exists() && !var3.mkdirs()) {
            throw new RuntimeException("The working directory could not be created: " + var3);
        } else {
            return var3;
        }
    }

    private static IsomPreviewCanvas$OS getOs() {
        String var0 = System.getProperty("os.name").toLowerCase();
        if (var0.contains("win")) {
            return IsomPreviewCanvas$OS.WINDOWS;
        } else if (var0.contains("mac")) {
            return IsomPreviewCanvas$OS.MACOS;
        } else if (var0.contains("solaris")) {
            return IsomPreviewCanvas$OS.SOLARIS;
        } else if (var0.contains("sunos")) {
            return IsomPreviewCanvas$OS.SOLARIS;
        } else if (var0.contains("linux")) {
            return IsomPreviewCanvas$OS.LINUX;
        } else {
            return var0.contains("unix")
                    ? IsomPreviewCanvas$OS.LINUX
                    : IsomPreviewCanvas$OS.UNKNOWN;
        }
    }

    public IsomPreviewCanvas() {
        this.workingDir = this.getWorkingDirectory();

        for (int var1 = 0; var1 < 64; var1++) {
            for (int var2 = 0; var2 < 64; var2++) {
                this.chunks[var1][var2] = new IsomRenderChunk(null, var1, var2);
            }
        }

        this.addMouseListener(this);
        this.addMouseMotionListener(this);
        this.addKeyListener(this);
        this.setFocusable(true);
        this.requestFocus();
        this.setBackground(Color.red);
    }

    public void openWorld(String saveName) {
        this.offsetX = this.offsetZ = 0;
        this.world =
                new IsomPreviewCanvas$37986924(this, new File(this.workingDir, "saves"), saveName);
        this.world.ambientDarkness = 0;
        synchronized (this.chunksToRender) {
            this.chunksToRender.clear();

            for (int var3 = 0; var3 < 64; var3++) {
                for (int var4 = 0; var4 < 64; var4++) {
                    this.chunks[var3][var4].init(this.world, var3, var4);
                }
            }
        }
    }

    private void setAmbientDarkness(int ambientDarkness) {
        synchronized (this.chunksToRender) {
            this.world.ambientDarkness = ambientDarkness;
            this.chunksToRender.clear();

            for (int var3 = 0; var3 < 64; var3++) {
                for (int var4 = 0; var4 < 64; var4++) {
                    this.chunks[var3][var4].init(this.world, var3, var4);
                }
            }
        }
    }

    public void start() {
        new IsomPreviewCanvas$35616119(this).start();

        for (int var1 = 0; var1 < 8; var1++) {
            new Thread(this).start();
        }
    }

    public void stop() {
        this.running = false;
    }

    private IsomRenderChunk getChunk(int x, int y) {
        int var3 = x & 63;
        int var4 = y & 63;
        IsomRenderChunk var5 = this.chunks[var3][var4];
        if (var5.chunkX == x && var5.chunkZ == y) {
            return var5;
        } else {
            synchronized (this.chunksToRender) {
                this.chunksToRender.remove(var5);
            }

            var5.init(x, y);
            return var5;
        }
    }

    @Override
    public void run() {
        IsomChunkRenderer var1 = new IsomChunkRenderer();

        while (this.running) {
            IsomRenderChunk var2 = null;
            synchronized (this.chunksToRender) {
                if (this.chunksToRender.size() > 0) {
                    var2 = (IsomRenderChunk) this.chunksToRender.remove(0);
                }
            }

            if (var2 != null) {
                if (this.frames - var2.lastVisible < 2) {
                    var1.render(var2);
                    this.repaint();
                } else {
                    var2.toBeRendered = false;
                }
            }

            try {
                Thread.sleep(2L);
            } catch (InterruptedException var5) {
                var5.printStackTrace();
            }
        }
    }

    @Override
    public void update(Graphics graphics) {}

    @Override
    public void paint(Graphics graphics) {}

    public void render() {
        BufferStrategy var1 = this.getBufferStrategy();
        if (var1 == null) {
            this.createBufferStrategy(2);
        } else {
            this.render((Graphics2D) var1.getDrawGraphics());
            var1.show();
        }
    }

    public void render(Graphics2D graphics) {
        this.frames++;
        AffineTransform var2 = graphics.getTransform();
        graphics.setClip(0, 0, this.getWidth(), this.getHeight());
        graphics.setRenderingHint(
                RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        graphics.translate(this.getWidth() / 2, this.getHeight() / 2);
        graphics.scale(this.scale, this.scale);
        graphics.translate(this.offsetX, this.offsetZ);
        if (this.world != null) {
            graphics.translate(
                    -(this.world.spawnPointX + this.world.spawnPointZ),
                    -(-this.world.spawnPointX + this.world.spawnPointZ) + 64);
        }

        Rectangle var3 = graphics.getClipBounds();
        graphics.setColor(new Color(-15724512));
        graphics.fillRect(var3.x, var3.y, var3.width, var3.height);
        byte var4 = 16;
        byte var5 = 3;
        int var6 = var3.x / var4 / 2 - 2 - var5;
        int var7 = (var3.x + var3.width) / var4 / 2 + 1 + var5;
        int var8 = var3.y / var4 - 1 - var5 * 2;
        int var9 = (var3.y + var3.height + 16 + 128) / var4 + 1 + var5 * 2;

        for (int var10 = var8; var10 <= var9; var10++) {
            for (int var11 = var6; var11 <= var7; var11++) {
                int var12 = var11 - (var10 >> 1);
                int var13 = var11 + (var10 + 1 >> 1);
                IsomRenderChunk var14 = this.getChunk(var12, var13);
                var14.lastVisible = this.frames;
                if (!var14.rendered) {
                    if (!var14.toBeRendered) {
                        var14.toBeRendered = true;
                        this.chunksToRender.add(var14);
                    }
                } else {
                    var14.toBeRendered = false;
                    if (!var14.empty) {
                        int var15 = var11 * var4 * 2 + (var10 & 1) * var4;
                        int var16 = var10 * var4 - 128 - 16;
                        graphics.drawImage(var14.image, var15, var16, null);
                    }
                }
            }
        }

        if (this.renderDebugInfo) {
            graphics.setTransform(var2);
            int var17 = this.getHeight() - 32 - 4;
            graphics.setColor(new Color(Integer.MIN_VALUE, true));
            graphics.fillRect(4, this.getHeight() - 32 - 4, this.getWidth() - 8, 32);
            graphics.setColor(Color.WHITE);
            String var18 =
                    "F1 - F5: load levels   |   0-9: Set time of day   |   Space: return to spawn  "
                            + " |   Double click: zoom   |   Escape: hide this text";
            graphics.drawString(
                    var18,
                    this.getWidth() / 2 - graphics.getFontMetrics().stringWidth(var18) / 2,
                    var17 + 20);
        }

        graphics.dispose();
    }

    @Override
    public void mouseDragged(MouseEvent mouseEvent) {
        int var2 = mouseEvent.getX() / this.scale;
        int var3 = mouseEvent.getY() / this.scale;
        this.offsetX = this.offsetX + (var2 - this.mouseX);
        this.offsetZ = this.offsetZ + (var3 - this.mouseY);
        this.mouseX = var2;
        this.mouseY = var3;
        this.repaint();
    }

    @Override
    public void mouseMoved(MouseEvent mouseEvent) {}

    @Override
    public void mouseClicked(MouseEvent mouseEvent) {
        if (mouseEvent.getClickCount() == 2) {
            this.scale = 3 - this.scale;
            this.repaint();
        }
    }

    @Override
    public void mouseEntered(MouseEvent mouseEvent) {}

    @Override
    public void mouseExited(MouseEvent mouseEvent) {}

    @Override
    public void mousePressed(MouseEvent mouseEvent) {
        int var2 = mouseEvent.getX() / this.scale;
        int var3 = mouseEvent.getY() / this.scale;
        this.mouseX = var2;
        this.mouseY = var3;
    }

    @Override
    public void mouseReleased(MouseEvent mouseEvent) {}

    @Override
    public void keyPressed(KeyEvent keyEvent) {
        if (keyEvent.getKeyCode() == 48) {
            this.setAmbientDarkness(11);
        }

        if (keyEvent.getKeyCode() == 49) {
            this.setAmbientDarkness(10);
        }

        if (keyEvent.getKeyCode() == 50) {
            this.setAmbientDarkness(9);
        }

        if (keyEvent.getKeyCode() == 51) {
            this.setAmbientDarkness(7);
        }

        if (keyEvent.getKeyCode() == 52) {
            this.setAmbientDarkness(6);
        }

        if (keyEvent.getKeyCode() == 53) {
            this.setAmbientDarkness(5);
        }

        if (keyEvent.getKeyCode() == 54) {
            this.setAmbientDarkness(3);
        }

        if (keyEvent.getKeyCode() == 55) {
            this.setAmbientDarkness(2);
        }

        if (keyEvent.getKeyCode() == 56) {
            this.setAmbientDarkness(1);
        }

        if (keyEvent.getKeyCode() == 57) {
            this.setAmbientDarkness(0);
        }

        if (keyEvent.getKeyCode() == 112) {
            this.openWorld("World1");
        }

        if (keyEvent.getKeyCode() == 113) {
            this.openWorld("World2");
        }

        if (keyEvent.getKeyCode() == 114) {
            this.openWorld("World3");
        }

        if (keyEvent.getKeyCode() == 115) {
            this.openWorld("World4");
        }

        if (keyEvent.getKeyCode() == 116) {
            this.openWorld("World5");
        }

        if (keyEvent.getKeyCode() == 32) {
            this.offsetX = this.offsetZ = 0;
        }

        if (keyEvent.getKeyCode() == 27) {
            this.renderDebugInfo = !this.renderDebugInfo;
        }

        this.repaint();
    }

    @Override
    public void keyReleased(KeyEvent keyEvent) {}

    @Override
    public void keyTyped(KeyEvent keyEvent) {}
}
