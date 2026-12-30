package net.grug.minecraft.forge1710.client;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureClock;
import net.minecraft.client.renderer.texture.TextureCompass;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.util.ResourceLocation;

import java.lang.reflect.Field;
import java.util.Iterator;
import java.util.List;

/**
 * Holds the game's animated sprites on their first frame while a capture run owns the client, since
 * a capture of a scene or an item list holding water, lava, fire or a portal would otherwise depend
 * on how many ticks the run had lived. See {@code GrugReference.isAnimationFrozen()} and #1771.
 *
 * <p>The compass and the clock stay, as on the other loaders: they follow the player and the clock
 * rather than the number of ticks. 1.7.10 has no Mixin, so each other sprite has its first frame
 * uploaded and is then taken out of the atlas's list of animated sprites, which a resource reload
 * fills again.
 *
 * <p>Excluded from coverage because the class carries {@link GrugGenerated}: it names Minecraft
 * types, so FML rewrites it as the mod jar loads and a run's exec data matches no file the report
 * can analyse (#2438). The golden captures of water and lava are what check it.
 */
@GrugGenerated("FML rewrites it as it loads, so no run's exec data matches the analysed bytes")
public final class GrugFrozenTextures {

    private static final Field ANIMATED = animatedSprites();

    private GrugFrozenTextures() {}

    public static void pin(Minecraft minecraft) {
        pin(minecraft, TextureMap.locationBlocksTexture);
        pin(minecraft, TextureMap.locationItemsTexture);
    }

    private static void pin(Minecraft minecraft, ResourceLocation atlas) {
        ITextureObject texture = minecraft.getTextureManager().getTexture(atlas);
        if (!(texture instanceof TextureMap)) return;
        boolean bound = false;
        for (Iterator<?> sprites = read(texture).iterator(); sprites.hasNext(); ) {
            TextureAtlasSprite sprite = (TextureAtlasSprite) sprites.next();
            if (sprite instanceof TextureCompass || sprite instanceof TextureClock) continue;
            if (!bound) {
                minecraft.getTextureManager().bindTexture(atlas);
                bound = true;
            }
            TextureUtil.uploadTextureMipmap(
                    sprite.getFrameTextureData(0),
                    sprite.getIconWidth(),
                    sprite.getIconHeight(),
                    sprite.getOriginX(),
                    sprite.getOriginY(),
                    false,
                    false);
            sprites.remove();
        }
    }

    /** The field by its MCP name, or by the SRG name the reobfuscated jar has, as in GuiAccess. */
    private static Field animatedSprites() {
        try {
            Field field;
            try {
                field = TextureMap.class.getDeclaredField("listAnimatedSprites");
            } catch (NoSuchFieldException missing) {
                field = TextureMap.class.getDeclaredField("field_94258_i");
            }
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static List<?> read(ITextureObject atlas) {
        try {
            return (List<?>) ANIMATED.get(atlas);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
