package net.minecraft.client.gui.screen;

import net.minecraft.block.Block;
import net.minecraft.client.gui.screen.options.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.util.math.MathHelper;

import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.GLU;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Random;

public class TitleScreen extends Screen {
    private static final Random RANDOM = new Random();
    String[] logo =
            new String[] {
                " *   * * *   * *** *** *** *** *** ***",
                " ** ** * **  * *   *   * * * * *    * ",
                " * * * * * * * **  *   **  *** **   * ",
                " *   * * *  ** *   *   * * * * *    * ",
                " *   * * *   * *** *** * * * * *    * "
            };
    private TitleScreen$LetterBlock[][] letterBlocks;
    private float ticks = 0.0F;
    private String splashText = "missingno";

    public TitleScreen() {
        try {
            ArrayList var1 = new ArrayList();
            BufferedReader var2 =
                    new BufferedReader(
                            new InputStreamReader(
                                    TitleScreen.class.getResourceAsStream("/title/splashes.txt")));
            String var3 = "";

            while ((var3 = var2.readLine()) != null) {
                var3 = var3.trim();
                if (var3.length() > 0) {
                    var1.add(var3);
                }
            }

            this.splashText = (String) var1.get(RANDOM.nextInt(var1.size()));
        } catch (Exception var4) {
        }
    }

    @Override
    public void tick() {
        this.ticks++;
        if (this.letterBlocks != null) {
            for (int var1 = 0; var1 < this.letterBlocks.length; var1++) {
                for (int var2 = 0; var2 < this.letterBlocks[var1].length; var2++) {
                    this.letterBlocks[var1][var2].tick();
                }
            }
        }
    }

    @Override
    protected void keyPressed(char chr, int key) {}

    @Override
    public void init() {
        Calendar var1 = Calendar.getInstance();
        var1.setTime(new Date());
        if (var1.get(2) + 1 == 11 && var1.get(5) == 9) {
            this.splashText = "Happy birthday, ez!";
        } else if (var1.get(2) + 1 == 6 && var1.get(5) == 1) {
            this.splashText = "Happy birthday, Notch!";
        } else if (var1.get(2) + 1 == 12 && var1.get(5) == 24) {
            this.splashText = "Merry X-mas!";
        } else if (var1.get(2) + 1 == 1 && var1.get(5) == 1) {
            this.splashText = "Happy new year!";
        }

        this.buttons.clear();
        this.buttons.add(
                new ButtonWidget(1, this.width / 2 - 100, this.height / 4 + 48, "Singleplayer"));
        this.buttons.add(
                new ButtonWidget(2, this.width / 2 - 100, this.height / 4 + 72, "Multiplayer"));
        this.buttons.add(
                new ButtonWidget(
                        3, this.width / 2 - 100, this.height / 4 + 96, "Play tutorial level"));
        this.buttons.add(
                new ButtonWidget(
                        0, this.width / 2 - 100, this.height / 4 + 120 + 12, "Options..."));
        ((ButtonWidget) this.buttons.get(2)).active = false;
        if (this.minecraft.session == null) {
            ((ButtonWidget) this.buttons.get(1)).active = false;
        }
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (button.id == 0) {
            this.minecraft.openScreen(new OptionsScreen(this, this.minecraft.options));
        }

        if (button.id == 1) {
            this.minecraft.openScreen(new SelectWorldScreen(this));
        }

        if (button.id == 2) {
            this.minecraft.openScreen(new JoinMultiplayerScreen(this));
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        Tesselator var4 = Tesselator.INSTANCE;
        this.renderLogo(tickDelta);
        GL11.glBindTexture(3553, this.minecraft.textureManager.load("/gui/logo.png"));
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        var4.color(16777215);
        GL11.glPushMatrix();
        GL11.glTranslatef(this.width / 2 + 90, 70.0F, 0.0F);
        GL11.glRotatef(-20.0F, 0.0F, 0.0F, 1.0F);
        float var5 =
                1.8F
                        - MathHelper.abs(
                                MathHelper.sin(
                                                (float) (System.currentTimeMillis() % 1000L)
                                                        / 1000.0F
                                                        * (float) Math.PI
                                                        * 2.0F)
                                        * 0.1F);
        var5 = var5 * 100.0F / (this.textRenderer.getWidth(this.splashText) + 32);
        GL11.glScalef(var5, var5, var5);
        this.drawCenteredString(this.textRenderer, this.splashText, 0, -8, 16776960);
        GL11.glPopMatrix();
        String var6 = "Copyright Mojang Specifications. Do not distribute.";
        this.drawString(
                this.textRenderer,
                var6,
                this.width - this.textRenderer.getWidth(var6) - 2,
                this.height - 10,
                16777215);
        long var7 = Runtime.getRuntime().maxMemory();
        long var9 = Runtime.getRuntime().totalMemory();
        long var11 = Runtime.getRuntime().freeMemory();
        long var13 = var7 - var11;
        var6 = "Free memory: " + var13 * 100L / var7 + "% of " + var7 / 1024L / 1024L + "MB";
        this.drawString(
                this.textRenderer,
                var6,
                this.width - this.textRenderer.getWidth(var6) - 2,
                2,
                8421504);
        var6 = "Allocated memory: " + var9 * 100L / var7 + "% (" + var9 / 1024L / 1024L + "MB)";
        this.drawString(
                this.textRenderer,
                var6,
                this.width - this.textRenderer.getWidth(var6) - 2,
                12,
                8421504);
        super.render(mouseX, mouseY, tickDelta);
    }

    private void renderLogo(float tickDelta) {
        if (this.letterBlocks == null) {
            this.letterBlocks =
                    new TitleScreen$LetterBlock[this.logo[0].length()][this.logo.length];

            for (int var2 = 0; var2 < this.letterBlocks.length; var2++) {
                for (int var3 = 0; var3 < this.letterBlocks[var2].length; var3++) {
                    this.letterBlocks[var2][var3] = new TitleScreen$LetterBlock(this, var2, var3);
                }
            }
        }

        GL11.glMatrixMode(5889);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        Window var14 = new Window(this.minecraft.width, this.minecraft.height);
        int var15 = 120 * var14.scale;
        GLU.gluPerspective(70.0F, (float) this.minecraft.width / var15, 0.05F, 100.0F);
        GL11.glViewport(0, this.minecraft.height - var15, this.minecraft.width, var15);
        GL11.glMatrixMode(5888);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glDisable(2884);
        GL11.glCullFace(1029);
        GL11.glDepthMask(true);

        for (int var4 = 0; var4 < 3; var4++) {
            GL11.glPushMatrix();
            GL11.glTranslatef(0.4F, 0.6F, -12.0F);
            if (var4 == 0) {
                GL11.glClear(256);
                GL11.glTranslatef(0.0F, -0.4F, 0.0F);
                GL11.glScalef(0.98F, 1.0F, 1.0F);
                GL11.glEnable(3042);
                GL11.glBlendFunc(770, 771);
            }

            if (var4 == 1) {
                GL11.glDisable(3042);
                GL11.glClear(256);
            }

            if (var4 == 2) {
                GL11.glEnable(3042);
                GL11.glBlendFunc(768, 1);
            }

            GL11.glScalef(1.0F, -1.0F, 1.0F);
            GL11.glRotatef(15.0F, 1.0F, 0.0F, 0.0F);
            GL11.glScalef(0.89F, 1.0F, 0.4F);
            GL11.glTranslatef(-this.logo[0].length() * 0.5F, -this.logo.length * 0.5F, 0.0F);
            GL11.glBindTexture(3553, this.minecraft.textureManager.load("/terrain.png"));
            if (var4 == 0) {
                GL11.glBindTexture(3553, this.minecraft.textureManager.load("/title/black.png"));
            }

            BlockRenderer var5 = new BlockRenderer();

            for (int var6 = 0; var6 < this.logo.length; var6++) {
                for (int var7 = 0; var7 < this.logo[var6].length(); var7++) {
                    char var8 = this.logo[var6].charAt(var7);
                    if (var8 != ' ') {
                        GL11.glPushMatrix();
                        TitleScreen$LetterBlock var9 = this.letterBlocks[var7][var6];
                        float var10 = (float) (var9.lastY + (var9.y - var9.lastY) * tickDelta);
                        float var11 = 1.0F;
                        float var12 = 1.0F;
                        float var13 = 0.0F;
                        if (var4 == 0) {
                            var11 = var10 * 0.04F + 1.0F;
                            var12 = 1.0F / var11;
                            var10 = 0.0F;
                        }

                        GL11.glTranslatef(var7, var6, var10);
                        GL11.glScalef(var11, var11, var11);
                        GL11.glRotatef(var13, 0.0F, 1.0F, 0.0F);
                        var5.tesselateGuiItem(Block.STONE, var12);
                        GL11.glPopMatrix();
                    }
                }
            }

            GL11.glPopMatrix();
        }

        GL11.glDisable(3042);
        GL11.glMatrixMode(5889);
        GL11.glPopMatrix();
        GL11.glMatrixMode(5888);
        GL11.glPopMatrix();
        GL11.glViewport(0, 0, this.minecraft.width, this.minecraft.height);
        GL11.glEnable(2884);
    }
}
