package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureUtil;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Holds the game's animated sprites on their first frame while a capture run owns the client, so
 * that a capture of water or lava does not depend on the tick it lands on (#1771). The game has no
 * switch for it, so the atlas's list of animated sprites is emptied, which a resource reload fills
 * again.
 */
@GrugGenerated("only a CI run freezes, so no run takes the other arm")
public final class GrugFrozenTextures1122 {

    private GrugFrozenTextures1122() {}

    /** Called before each client tick's own texture tick. */
    public static void freeze(Minecraft minecraft) {
        TextureMap map = minecraft.getTextureMapBlocks();
        if (!GrugReference.isAnimationFrozen() || map == null) return;
        List<TextureAtlasSprite> animated = animatedSprites(map);
        if (animated.isEmpty()) return;
        GlStateManager.bindTexture(map.getGlTextureId());
        for (TextureAtlasSprite sprite : animated) {
            TextureUtil.uploadTextureMipmap(
                    sprite.getFrameTextureData(0),
                    sprite.getIconWidth(),
                    sprite.getIconHeight(),
                    sprite.getOriginX(),
                    sprite.getOriginY(),
                    false,
                    false);
        }
        animated.clear();
    }

    @SuppressWarnings("unchecked")
    private static List<TextureAtlasSprite> animatedSprites(TextureMap map) {
        // The name this class compiled against, then the one a launched game carries.
        for (String name : new String[] {"listAnimatedSprites", "field_94258_i"}) {
            try {
                Field field = TextureMap.class.getDeclaredField(name);
                field.setAccessible(true);
                return (List<TextureAtlasSprite>) field.get(map);
            } catch (NoSuchFieldException e) {
                // The other name.
            } catch (IllegalAccessException e) {
                throw Grug.fatal("could not read the atlas's animated sprites", e);
            }
        }
        throw Grug.fatal("The texture atlas has no animated sprite list under either name.");
    }
}
