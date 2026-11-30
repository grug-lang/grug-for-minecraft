package net.minecraft.client.render.block.entity;

import net.minecraft.block.Block;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.model.block.entity.SignModel;

import org.lwjgl.opengl.GL11;

public class SignRenderer extends BlockEntityRenderer {
    private SignModel model = new SignModel();

    public void render(
            SignBlockEntity blockEntity, double dx, double dy, double dz, float tickDelta) {
        Block var9 = blockEntity.getBlock();
        GL11.glPushMatrix();
        float var10 = 0.6666667F;
        if (var9 == Block.STANDING_SIGN) {
            GL11.glTranslatef((float) dx + 0.5F, (float) dy + 0.75F * var10, (float) dz + 0.5F);
            float var11 = blockEntity.getBlockMetadata() * 360 / 16.0F;
            GL11.glRotatef(-var11, 0.0F, 1.0F, 0.0F);
            this.model.pole.visible = true;
        } else {
            int var16 = blockEntity.getBlockMetadata();
            float var12 = 0.0F;
            if (var16 == 2) {
                var12 = 180.0F;
            }

            if (var16 == 4) {
                var12 = 90.0F;
            }

            if (var16 == 5) {
                var12 = -90.0F;
            }

            GL11.glTranslatef((float) dx + 0.5F, (float) dy + 0.75F * var10, (float) dz + 0.5F);
            GL11.glRotatef(-var12, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(0.0F, -0.3125F, -0.4375F);
            this.model.pole.visible = false;
        }

        this.bindTexture("/item/sign.png");
        GL11.glPushMatrix();
        GL11.glScalef(var10, -var10, -var10);
        this.model.render();
        GL11.glPopMatrix();
        TextRenderer var17 = this.getTextRenderer();
        float var18 = 0.016666668F * var10;
        GL11.glTranslatef(0.0F, 0.5F * var10, 0.07F * var10);
        GL11.glScalef(var18, -var18, var18);
        GL11.glNormal3f(0.0F, 0.0F, -1.0F * var18);
        GL11.glDepthMask(false);
        byte var13 = 0;

        for (int var14 = 0; var14 < blockEntity.lines.length; var14++) {
            String var15 = blockEntity.lines[var14];
            if (var14 == blockEntity.currentRow) {
                var15 = "> " + var15 + " <";
                var17.draw(
                        var15,
                        -var17.getWidth(var15) / 2,
                        var14 * 10 - blockEntity.lines.length * 5,
                        var13);
            } else {
                var17.draw(
                        var15,
                        -var17.getWidth(var15) / 2,
                        var14 * 10 - blockEntity.lines.length * 5,
                        var13);
            }
        }

        GL11.glDepthMask(true);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopMatrix();
    }
}
