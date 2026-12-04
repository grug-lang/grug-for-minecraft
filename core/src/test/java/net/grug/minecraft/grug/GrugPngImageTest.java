package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

/**
 * Covers the whole-image decode a PNG header cannot prove: a header that names a size can still be
 * followed by truncated data, which is what used to abort a frame inside a loader. See #2077.
 *
 * <p>The file is decoded from disk on every ask, so a texture replaced by one of the same byte
 * length within the same timestamp tick still answers the image now on disk.
 */
class GrugPngImageTest {

    @TempDir Path dir;

    @Test
    void aCompletePngDecodes() throws IOException {
        Path file = write("box.png", png());

        assertEquals(1, GrugPngImage.decode(file.toFile()).getWidth());
    }

    @Test
    void aPngWhoseDataIsTruncatedIsNotDecoded() throws IOException {
        // The first 24 bytes are the signature and the header chunk's size, which is all
        // GrugPngSize reads, so this file passes a header check and fails a decoder.
        Path file = write("truncated.png", Arrays.copyOf(png(), 24));

        assertNull(GrugPngImage.decode(file.toFile()));
    }

    @Test
    void aReplacedImageDecodes() throws IOException {
        Path file = write("box.png", Arrays.copyOf(png(), 24));
        assertNull(GrugPngImage.decode(file.toFile()));

        Files.write(file, png());

        assertNotNull(
                GrugPngImage.decode(file.toFile()), "a corrected image decodes on the next ask");
    }

    @Test
    void anImageOfTheSameLengthAndTimestampDecodes() throws IOException {
        // The replacement is made the same byte length as the file it replaces and given back that
        // file's modification time, which is every signal a kept answer could be keyed by. Only the
        // bytes differ, which is what a texture replaced in place within one timestamp tick looks
        // like, so the answer has to come from the file now on disk.
        Path file = dir.resolve("box.png");
        byte[] image = png();
        byte[] truncated = new byte[image.length];
        System.arraycopy(image, 0, truncated, 0, 24);
        Files.write(file, truncated);
        assertNull(GrugPngImage.decode(file.toFile()));
        long length = file.toFile().length();
        long modified = file.toFile().lastModified();

        Files.write(file, image);
        assertTrue(
                file.toFile().setLastModified(modified),
                "the test can set its own file's timestamp");
        assertEquals(length, file.toFile().length(), "the replacement kept the byte length");

        assertNotNull(
                GrugPngImage.decode(file.toFile()),
                "an image whose length and timestamp both match the undecodable file before it");
    }

    @Test
    void aFileNoReaderClaimsIsNotAnImage() throws IOException {
        Path file = write("text.png", "not a png".getBytes(StandardCharsets.UTF_8));

        assertNull(GrugPngImage.decode(file.toFile()));
    }

    @Test
    void aFileTheGameMayNotReadIsNotDecoded() throws IOException {
        Path file = write("box.png", png());
        assertTrue(
                file.toFile().setReadable(false, false),
                "the test can make its own file unreadable");
        assumeFalse(file.toFile().canRead(), "the test user can read the file anyway, as root can");

        assertNull(GrugPngImage.decode(file.toFile()));
    }

    @Test
    void aMissingFileIsNotDecoded() {
        Path absent = dir.resolve("absent.png");

        assertNull(GrugPngImage.decode(absent.toFile()));
        assertNull(GrugPngImage.decode(null));
    }

    /** A one-pixel PNG, complete with its image data. */
    private static byte[] png() throws IOException {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", bytes), "The JDK has a PNG writer.");
        return bytes.toByteArray();
    }

    private Path write(String name, byte[] content) throws IOException {
        Path file = dir.resolve(name);
        Files.write(file, content);
        return file;
    }
}
