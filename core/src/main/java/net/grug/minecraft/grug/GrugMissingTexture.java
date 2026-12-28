package net.grug.minecraft.grug;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

/**
 * What a block with no texture draws on the loaders whose game has no missing texture of its own
 * for a block (#3270): the magenta and black checkerboard of the versions that have one.
 *
 * <p>Alpha, Beta and 1.2.5 would draw whatever tile the block's sprite index happens to name, which
 * on grug's own sheets is an empty one, so nothing at all.
 */
public final class GrugMissingTexture {

    /** The side of the image in pixels, one atlas tile. */
    private static final int SIZE = 16;

    private static final int BLACK = 0xFF000000;
    private static final int MAGENTA = 0xFFF800F8;

    @GrugGenerated("utility class: never instantiated")
    private GrugMissingTexture() {}

    /** A new copy of the image, black at the top left as the game's own missing texture is. */
    public static BufferedImage image() {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                boolean sameHalf = (x < SIZE / 2) == (y < SIZE / 2);
                image.setRGB(x, y, sameHalf ? BLACK : MAGENTA);
            }
        }
        return image;
    }

    /** The image as a PNG file, for a loader whose atlas reads its textures from a resource. */
    public static InputStream png() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        encode(image(), out);
        return new ByteArrayInputStream(out.toByteArray());
    }

    @GrugGenerated("writing to a byte array cannot fail")
    private static void encode(BufferedImage image, ByteArrayOutputStream out) {
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            throw Grug.fatal("Failed to encode the missing texture.", e);
        }
    }
}
