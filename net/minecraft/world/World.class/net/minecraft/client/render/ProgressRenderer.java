package net.minecraft.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.util.ProgressListener;

import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

public class ProgressRenderer implements ProgressListener {
    private String stage = "";
    private Minecraft minecraft;
    private String title = "";
    private long lastTime = System.currentTimeMillis();
    private boolean noAbort = false;

    public ProgressRenderer(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    public void progressStart(String title) {
        this.noAbort = false;
        this.start(title);
    }

    @Override
    public void progressStartNoAbort(String title) {
        this.noAbort = true;
        this.start(this.title);
    }

    public void start(String title) {
        if (!this.minecraft.running) {
            if (!this.noAbort) {
                throw new ProgressRenderError();
            }
        } else {
            this.title = title;
            Window var2 = new Window(this.minecraft.width, this.minecraft.height);
            int var3 = var2.getWidth();
            int var4 = var2.getHeight();
            GL11.glClear(256);
            GL11.glMatrixMode(5889);
            GL11.glLoadIdentity();
            GL11.glOrtho(0.0, var3, var4, 0.0, 100.0, 300.0);
            GL11.glMatrixMode(5888);
            GL11.glLoadIdentity();
            GL11.glTranslatef(0.0F, 0.0F, -200.0F);
        }
    }

    @Override
    public void progressStage(String stage) {
        if (!this.minecraft.running) {
            if (!this.noAbort) {
                throw new ProgressRenderError();
            }
        } else {
            this.lastTime = 0L;
            this.stage = stage;
            this.progressStagePercentage(-1);
            this.lastTime = 0L;
        }
    }

    @Override
    public void progressStagePercentage(int percentage) {
        if (!this.minecraft.running) {
            if (!this.noAbort) {
                throw new ProgressRenderError();
            }
        } else {
            long var2 = System.currentTimeMillis();
            if (var2 - this.lastTime >= 20L) {
                this.lastTime = var2;
                Window var4 = new Window(this.minecraft.width, this.minecraft.height);
                int var5 = var4.getWidth();
                int var6 = var4.getHeight();
                GL11.glClear(256);
                GL11.glMatrixMode(5889);
                GL11.glLoadIdentity();
                GL11.glOrtho(0.0, var5, var6, 0.0, 100.0, 300.0);
                GL11.glMatrixMode(5888);
                GL11.glLoadIdentity();
                GL11.glTranslatef(0.0F, 0.0F, -200.0F);
                GL11.glClear(16640);
                Tesselator var7 = Tesselator.INSTANCE;
                int var8 = this.minecraft.textureManager.load("/dirt.png");
                GL11.glBindTexture(3553, var8);
                float var9 = 32.0F;
                var7.begin();
                var7.color(4210752);
                var7.vertex(0.0, var6, 0.0, 0.0, var6 / var9);
                var7.vertex(var5, var6, 0.0, var5 / var9, var6 / var9);
                var7.vertex(var5, 0.0, 0.0, var5 / var9, 0.0);
                var7.vertex(0.0, 0.0, 0.0, 0.0, 0.0);
                var7.end();
                if (percentage >= 0) {
                    byte var10 = 100;
                    byte var11 = 2;
                    int var12 = var5 / 2 - var10 / 2;
                    int var13 = var6 / 2 + 16;
                    GL11.glDisable(3553);
                    var7.begin();
                    var7.color(8421504);
                    var7.vertex(var12, var13, 0.0);
                    var7.vertex(var12, var13 + var11, 0.0);
                    var7.vertex(var12 + var10, var13 + var11, 0.0);
                    var7.vertex(var12 + var10, var13, 0.0);
                    var7.color(8454016);
                    var7.vertex(var12, var13, 0.0);
                    var7.vertex(var12, var13 + var11, 0.0);
                    var7.vertex(var12 + percentage, var13 + var11, 0.0);
                    var7.vertex(var12 + percentage, var13, 0.0);
                    var7.end();
                    GL11.glEnable(3553);
                }

                this.minecraft.textRenderer.drawWithShadow(
                        this.title,
                        (var5 - this.minecraft.textRenderer.getWidth(this.title)) / 2,
                        var6 / 2 - 4 - 16,
                        16777215);
                this.minecraft.textRenderer.drawWithShadow(
                        this.stage,
                        (var5 - this.minecraft.textRenderer.getWidth(this.stage)) / 2,
                        var6 / 2 - 4 + 8,
                        16777215);
                Display.update();

                try {
                    Thread.yield();
                } catch (Exception var14) {
                }
            }
        }
    }
}
