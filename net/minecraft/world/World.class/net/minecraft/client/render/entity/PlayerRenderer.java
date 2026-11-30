package net.minecraft.client.render.entity;

import net.minecraft.block.Block;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.client.render.model.entity.HumanoidModel;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

public class PlayerRenderer extends MobRenderer {
    private HumanoidModel player = (HumanoidModel) this.model;
    private HumanoidModel armor1 = new HumanoidModel(1.0F);
    private HumanoidModel armor2 = new HumanoidModel(0.5F);
    private static final String[] ARMOR_VARIANTS =
            new String[] {"cloth", "chain", "iron", "diamond", "gold"};

    public PlayerRenderer() {
        super(new HumanoidModel(0.0F), 0.5F);
    }

    protected boolean bindTexture(PlayerEntity mob, int layer) {
        ItemStack var3 = mob.inventory.getArmor(3 - layer);
        if (var3 != null) {
            Item var4 = var3.getItem();
            if (var4 instanceof ArmorItem) {
                ArmorItem var5 = (ArmorItem) var4;
                this.bindTexture(
                        "/armor/"
                                + ARMOR_VARIANTS[var5.material]
                                + "_"
                                + (layer == 2 ? 2 : 1)
                                + ".png");
                HumanoidModel var6 = layer == 2 ? this.armor2 : this.armor1;
                var6.head.visible = layer == 0;
                var6.hat.visible = layer == 0;
                var6.body.visible = layer == 1 || layer == 2;
                var6.rightArm.visible = layer == 1;
                var6.leftArm.visible = layer == 1;
                var6.rightLeg.visible = layer == 2 || layer == 3;
                var6.leftLeg.visible = layer == 2 || layer == 3;
                this.setDecorationModel(var6);
                return true;
            }
        }

        return false;
    }

    public void render(
            PlayerEntity entity, double dx, double dy, double dz, float yaw, float tickDelta) {
        ItemStack var10 = entity.inventory.getSelectedItem();
        this.armor1.itemInRightHand =
                this.armor2.itemInRightHand = this.player.itemInRightHand = var10 != null;
        this.armor1.sneaking = this.armor2.sneaking = this.player.sneaking = entity.isSneaking();
        super.render((MobEntity) entity, dx, dy - entity.eyeHeight, dz, yaw, tickDelta);
        this.armor1.sneaking = this.armor2.sneaking = this.player.sneaking = false;
        this.armor1.itemInRightHand =
                this.armor2.itemInRightHand = this.player.itemInRightHand = false;
        TextRenderer var11 = this.getTextRenderer();
        float var12 = 1.6F;
        float var13 = 0.016666668F * var12;
        GL11.glPushMatrix();
        GL11.glTranslatef((float) dx + 0.0F, (float) dy + 2.3F, (float) dz);
        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-this.dispatcher.cameraYaw, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(this.dispatcher.cameraPitch, 1.0F, 0.0F, 0.0F);
        float var14 = entity.distanceTo(this.dispatcher.camera);
        var13 = (float) (var13 * (Math.sqrt(var14) / 2.0));
        GL11.glScalef(-var13, -var13, var13);
        String var15 = entity.name;
        GL11.glDisable(2896);
        GL11.glDepthMask(false);
        GL11.glDisable(2929);
        GL11.glEnable(3042);
        GL11.glBlendFunc(770, 771);
        Tesselator var16 = Tesselator.INSTANCE;
        GL11.glDisable(3553);
        var16.begin();
        int var17 = var11.getWidth(var15) / 2;
        var16.color(0.0F, 0.0F, 0.0F, 0.25F);
        var16.vertex(-var17 - 1, -1.0, 0.0);
        var16.vertex(-var17 - 1, 8.0, 0.0);
        var16.vertex(var17 + 1, 8.0, 0.0);
        var16.vertex(var17 + 1, -1.0, 0.0);
        var16.end();
        GL11.glEnable(3553);
        var11.draw(var15, -var11.getWidth(var15) / 2, 0, 553648127);
        GL11.glEnable(2929);
        GL11.glDepthMask(true);
        var11.draw(var15, -var11.getWidth(var15) / 2, 0, -1);
        GL11.glEnable(2896);
        GL11.glDisable(3042);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopMatrix();
    }

    protected void renderMore(PlayerEntity entity, float tickDelta) {
        ItemStack var3 = entity.inventory.getSelectedItem();
        if (var3 != null) {
            GL11.glPushMatrix();
            this.player.rightArm.transform(0.0625F);
            GL11.glTranslatef(-0.0625F, 0.4375F, 0.0625F);
            if (var3.id < 256 && BlockRenderer.isItem3d(Block.BY_ID[var3.id].getRenderType())) {
                float var6 = 0.5F;
                GL11.glTranslatef(0.0F, 0.1875F, -0.3125F);
                var6 *= 0.75F;
                GL11.glRotatef(20.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
                GL11.glScalef(var6, -var6, var6);
            } else if (Item.BY_ID[var3.id].isHandheld()) {
                float var4 = 0.625F;
                GL11.glTranslatef(0.0F, 0.1875F, 0.0F);
                GL11.glScalef(var4, -var4, var4);
                GL11.glRotatef(-100.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(45.0F, 0.0F, 1.0F, 0.0F);
            } else {
                float var5 = 0.375F;
                GL11.glTranslatef(0.25F, 0.1875F, -0.1875F);
                GL11.glScalef(var5, var5, var5);
                GL11.glRotatef(60.0F, 0.0F, 0.0F, 1.0F);
                GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
                GL11.glRotatef(20.0F, 0.0F, 0.0F, 1.0F);
            }

            this.dispatcher.itemInHandRenderer.render(var3);
            GL11.glPopMatrix();
        }
    }

    protected void applyScale(PlayerEntity entity, float scale) {
        float var3 = 0.9375F;
        GL11.glScalef(var3, var3, var3);
    }

    public void renderRightHand() {
        this.player.attackAnimationProgress = 0.0F;
        this.player.setupAnimation(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0625F);
        this.player.rightArm.render(0.0625F);
    }
}
