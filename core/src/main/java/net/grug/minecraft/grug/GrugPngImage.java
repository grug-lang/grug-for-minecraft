package net.grug.minecraft.grug;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import javax.imageio.ImageIO;

/**
 * A mod's PNG decoded in full, which is the check its header cannot make.
 *
 * <p>{@link GrugPngSize} reads the first 24 bytes to learn an image's tile size without opening the
 * whole file. A PNG with an intact header can still have its image data truncated, and a decoder
 * then fails on it. A loader that reached that failure inside a render pass aborted the frame, so
 * one broken asset could crash the client instead of leaving its box or faces out. This is the
 * shared check: {@link #decode} hands the image to a caller, or answers null so it reports the
 * mod-tree defect and draws nothing.
 *
 * <p>The file is decoded on every ask and no answer is kept. A kept answer cannot be keyed safely
 * by the file's path, byte length and modification time: two images of one byte length written
 * within the filesystem's timestamp tick share every one of those, and {@link File#lastModified}
 * truncates them to milliseconds on top of that, so a texture replaced in place could keep the
 * previous image's answer. The only signal that cannot collide is the decoded image itself, which
 * is what an ask costs anyway, so an entry would buy nothing. A file that cannot be read is
 * answered like one whose image does not decode: the caller's report is the same defect.
 */
public final class GrugPngImage {
    private GrugPngImage() {}

    /**
     * The decoded image, or null when the file is missing or not a PNG this game can decode.
     *
     * @param file the mod's image file
     */
    public static BufferedImage decode(File file) {
        if (file == null || !file.isFile()) {
            return null;
        }
        try {
            return ImageIO.read(file);
        } catch (IOException e) {
            return null;
        }
    }
}
