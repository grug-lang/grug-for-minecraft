package net.minecraft.client.render.block.entity;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.texture.TextureManager;

public abstract class BlockEntityRenderer {
    protected BlockEntityRenderDispatcher dispatcher;

    public abstract void render(
            BlockEntity blockEntity, double dx, double dy, double dz, float tickDelta);

    protected void bindTexture(String path) {
        TextureManager var2 = this.dispatcher.textureManager;
        var2.bind(var2.load(path));
    }

    public void init(BlockEntityRenderDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    public TextRenderer getTextRenderer() {
        return this.dispatcher.getTextRenderer();
    }
}
