package net.minecraft.client.gui;

import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.platform.Lighting;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class GameGui extends GuiElement {
    private static ItemRenderer ITEM_RENDERER = new ItemRenderer();
    private List chatMessages = new ArrayList();
    private Random random = new Random();
    private Minecraft minecraft;
    public String selectedName = null;
    private int ticks = 0;
    private String overlayMessage = "";
    private int overlayMessageCooldown = 0;
    public float progress;
    float vignetteBrightness = 1.0F;

    public GameGui(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    public void render(float tickDelta, boolean screenOpen, int mouseX, int mouseY) {
        Window var5 = new Window(this.minecraft.width, this.minecraft.height);
        int var6 = var5.getWidth();
        int var7 = var5.getHeight();
        TextRenderer var8 = this.minecraft.textRenderer;
        this.minecraft.gameRenderer.setupGuiState();
        GL11.glEnable(3042);
        if (this.minecraft.options.fancyGraphics) {
            this.renderVignette(this.minecraft.player.getBrightness(tickDelta), var6, var7);
        }

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glBindTexture(3553, this.minecraft.textureManager.load("/gui/gui.png"));
        PlayerInventory var9 = this.minecraft.player.inventory;
        this.drawOffset = -90.0F;
        this.drawTexture(var6 / 2 - 91, var7 - 22, 0, 0, 182, 22);
        this.drawTexture(var6 / 2 - 91 - 1 + var9.selectedSlot * 20, var7 - 22 - 1, 0, 22, 24, 22);
        GL11.glBindTexture(3553, this.minecraft.textureManager.load("/gui/icons.png"));
        GL11.glEnable(3042);
        GL11.glBlendFunc(775, 769);
        this.drawTexture(var6 / 2 - 7, var7 / 2 - 7, 0, 0, 16, 16);
        GL11.glDisable(3042);
        boolean var10 = this.minecraft.player.invulnerableTimer / 3 % 2 == 1;
        if (this.minecraft.player.invulnerableTimer < 10) {
            var10 = false;
        }

        int var11 = this.minecraft.player.health;
        int var12 = this.minecraft.player.prevHealth;
        this.random.setSeed(this.ticks * 312871);
        if (this.minecraft.interactionManager.hasStatusBars()) {
            int var13 = this.minecraft.player.getDisplayArmorProtection();

            for (int var14 = 0; var14 < 10; var14++) {
                int var15 = var7 - 32;
                if (var13 > 0) {
                    int var16 = var6 / 2 + 91 - var14 * 8 - 9;
                    if (var14 * 2 + 1 < var13) {
                        this.drawTexture(var16, var15, 34, 9, 9, 9);
                    }

                    if (var14 * 2 + 1 == var13) {
                        this.drawTexture(var16, var15, 25, 9, 9, 9);
                    }

                    if (var14 * 2 + 1 > var13) {
                        this.drawTexture(var16, var15, 16, 9, 9, 9);
                    }
                }

                byte var35 = 0;
                if (var10) {
                    var35 = 1;
                }

                int var17 = var6 / 2 - 91 + var14 * 8;
                if (var11 <= 4) {
                    var15 += this.random.nextInt(2);
                }

                this.drawTexture(var17, var15, 16 + var35 * 9, 0, 9, 9);
                if (var10) {
                    if (var14 * 2 + 1 < var12) {
                        this.drawTexture(var17, var15, 70, 0, 9, 9);
                    }

                    if (var14 * 2 + 1 == var12) {
                        this.drawTexture(var17, var15, 79, 0, 9, 9);
                    }
                }

                if (var14 * 2 + 1 < var11) {
                    this.drawTexture(var17, var15, 52, 0, 9, 9);
                }

                if (var14 * 2 + 1 == var11) {
                    this.drawTexture(var17, var15, 61, 0, 9, 9);
                }
            }

            if (this.minecraft.player.isSubmergedIn(Material.WATER)) {
                int var26 = (int) Math.ceil((this.minecraft.player.breath - 2) * 10.0 / 300.0);
                int var30 = (int) Math.ceil(this.minecraft.player.breath * 10.0 / 300.0) - var26;

                for (int var36 = 0; var36 < var26 + var30; var36++) {
                    if (var36 < var26) {
                        this.drawTexture(var6 / 2 - 91 + var36 * 8, var7 - 32 - 9, 16, 18, 9, 9);
                    } else {
                        this.drawTexture(var6 / 2 - 91 + var36 * 8, var7 - 32 - 9, 25, 18, 9, 9);
                    }
                }
            }
        }

        GL11.glDisable(3042);
        GL11.glEnable(32826);
        GL11.glPushMatrix();
        GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
        Lighting.turnOn();
        GL11.glPopMatrix();

        for (int var22 = 0; var22 < 9; var22++) {
            int var27 = var6 / 2 - 90 + var22 * 20 + 2;
            int var31 = var7 - 16 - 3;
            this.renderInventorySlot(var22, var27, var31, tickDelta);
        }

        Lighting.turnOff();
        GL11.glDisable(32826);
        if (Keyboard.isKeyDown(61)) {
            var8.drawWithShadow(
                    "Minecraft Alpha v1.1.2_01 (" + this.minecraft.fpsDebugInfo + ")",
                    2,
                    2,
                    16777215);
            var8.drawWithShadow(this.minecraft.getRenderChunkDebugInfo(), 2, 12, 16777215);
            var8.drawWithShadow(this.minecraft.getRenderEntityDebugInfo(), 2, 22, 16777215);
            var8.drawWithShadow(this.minecraft.getWorldDebugInfo(), 2, 32, 16777215);
            long var23 = Runtime.getRuntime().maxMemory();
            long var32 = Runtime.getRuntime().totalMemory();
            long var41 = Runtime.getRuntime().freeMemory();
            long var19 = var32 - var41;
            String var21 =
                    "Used memory: "
                            + var19 * 100L / var23
                            + "% ("
                            + var19 / 1024L / 1024L
                            + "MB) of "
                            + var23 / 1024L / 1024L
                            + "MB";
            this.drawString(var8, var21, var6 - var8.getWidth(var21) - 2, 2, 14737632);
            var21 =
                    "Allocated memory: "
                            + var32 * 100L / var23
                            + "% ("
                            + var32 / 1024L / 1024L
                            + "MB)";
            this.drawString(var8, var21, var6 - var8.getWidth(var21) - 2, 12, 14737632);
        } else {
            var8.drawWithShadow("Minecraft Alpha v1.1.2_01", 2, 2, 16777215);
        }

        if (this.overlayMessageCooldown > 0) {
            float var24 = this.overlayMessageCooldown - tickDelta;
            int var28 = (int) (var24 * 256.0F / 20.0F);
            if (var28 > 255) {
                var28 = 255;
            }

            if (var28 > 0) {
                GL11.glPushMatrix();
                GL11.glTranslatef(var6 / 2, var7 - 48, 0.0F);
                GL11.glEnable(3042);
                GL11.glBlendFunc(770, 771);
                int var33 = Color.HSBtoRGB(var24 / 50.0F, 0.7F, 0.6F) & 16777215;
                var8.draw(
                        this.overlayMessage,
                        -var8.getWidth(this.overlayMessage) / 2,
                        -4,
                        var33 + (var28 << 24));
                GL11.glDisable(3042);
                GL11.glPopMatrix();
            }
        }

        byte var25 = 10;
        boolean var29 = false;
        if (this.minecraft.screen instanceof ChatScreen) {
            var25 = 20;
            var29 = true;
        }

        GL11.glEnable(3042);
        GL11.glBlendFunc(770, 771);
        GL11.glDisable(3008);
        GL11.glPushMatrix();
        GL11.glTranslatef(0.0F, var7 - 48, 0.0F);

        for (int var34 = 0; var34 < this.chatMessages.size() && var34 < var25; var34++) {
            if (((ChatMessage) this.chatMessages.get(var34)).age < 200 || var29) {
                double var37 = ((ChatMessage) this.chatMessages.get(var34)).age / 200.0;
                var37 = 1.0 - var37;
                var37 *= 10.0;
                if (var37 < 0.0) {
                    var37 = 0.0;
                }

                if (var37 > 1.0) {
                    var37 = 1.0;
                }

                var37 *= var37;
                int var18 = (int) (255.0 * var37);
                if (var29) {
                    var18 = 255;
                }

                if (var18 > 0) {
                    byte var42 = 2;
                    int var20 = -var34 * 9;
                    String var44 = ((ChatMessage) this.chatMessages.get(var34)).text;
                    this.fill(var42, var20 - 1, var42 + 320, var20 + 8, var18 / 2 << 24);
                    GL11.glEnable(3042);
                    var8.drawWithShadow(var44, var42, var20, 16777215 + (var18 << 24));
                }
            }
        }

        GL11.glPopMatrix();
        GL11.glEnable(3008);
        GL11.glDisable(3042);
    }

    private void renderVignette(float brightnessAtEyes, int width, int height) {
        brightnessAtEyes = 1.0F - brightnessAtEyes;
        if (brightnessAtEyes < 0.0F) {
            brightnessAtEyes = 0.0F;
        }

        if (brightnessAtEyes > 1.0F) {
            brightnessAtEyes = 1.0F;
        }

        this.vignetteBrightness =
                (float)
                        (this.vignetteBrightness
                                + (brightnessAtEyes - this.vignetteBrightness) * 0.01);
        GL11.glDisable(2929);
        GL11.glDepthMask(false);
        GL11.glBlendFunc(0, 769);
        GL11.glColor4f(
                this.vignetteBrightness, this.vignetteBrightness, this.vignetteBrightness, 1.0F);
        GL11.glBindTexture(3553, this.minecraft.textureManager.load("/misc/vignette.png"));
        Tesselator var4 = Tesselator.INSTANCE;
        var4.begin();
        var4.vertex(0.0, height, -90.0, 0.0, 1.0);
        var4.vertex(width, height, -90.0, 1.0, 1.0);
        var4.vertex(width, 0.0, -90.0, 1.0, 0.0);
        var4.vertex(0.0, 0.0, -90.0, 0.0, 0.0);
        var4.end();
        GL11.glDepthMask(true);
        GL11.glEnable(2929);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glBlendFunc(770, 771);
    }

    private void renderInventorySlot(int slot, int x, int z, float tickDelta) {
        ItemStack var5 = this.minecraft.player.inventory.items[slot];
        if (var5 != null) {
            float var6 = var5.popAnimationTime - tickDelta;
            if (var6 > 0.0F) {
                GL11.glPushMatrix();
                float var7 = 1.0F + var6 / 5.0F;
                GL11.glTranslatef(x + 8, z + 12, 0.0F);
                GL11.glScalef(1.0F / var7, (var7 + 1.0F) / 2.0F, 1.0F);
                GL11.glTranslatef(-(x + 8), -(z + 12), 0.0F);
            }

            ITEM_RENDERER.renderGuiItem(
                    this.minecraft.textRenderer, this.minecraft.textureManager, var5, x, z);
            if (var6 > 0.0F) {
                GL11.glPopMatrix();
            }

            ITEM_RENDERER.renderGuiItemDecoration(
                    this.minecraft.textRenderer, this.minecraft.textureManager, var5, x, z);
        }
    }

    public void tick() {
        if (this.overlayMessageCooldown > 0) {
            this.overlayMessageCooldown--;
        }

        this.ticks++;

        for (int var1 = 0; var1 < this.chatMessages.size(); var1++) {
            ((ChatMessage) this.chatMessages.get(var1)).age++;
        }
    }

    public void addChatMessage(String text) {
        while (this.minecraft.textRenderer.getWidth(text) > 320) {
            int var2 = 1;

            while (var2 < text.length()
                    && this.minecraft.textRenderer.getWidth(text.substring(0, var2 + 1)) <= 320) {
                var2++;
            }

            this.addChatMessage(text.substring(0, var2));
            text = text.substring(var2);
        }

        this.chatMessages.add(0, new ChatMessage(text));

        while (this.chatMessages.size() > 50) {
            this.chatMessages.remove(this.chatMessages.size() - 1);
        }
    }

    public void setRecordPlayingOverlay(String record) {
        this.overlayMessage = "Now playing: " + record;
        this.overlayMessageCooldown = 60;
    }
}
