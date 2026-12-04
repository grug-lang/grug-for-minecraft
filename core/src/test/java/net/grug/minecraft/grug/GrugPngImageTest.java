package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
 */
class GrugPngImageTest {

    @TempDir Path dir;

    @BeforeEach
    @AfterEach
    void clear() {
        GrugPngImage.clear();
    }

    @Test
    void aCompletePngDecodesAndIsReadable() throws IOException {
        Path file = write("box.png", png());

        assertEquals(1, GrugPngImage.decode(file.toFile()).getWidth());
        assertTrue(GrugPngImage.readable(file.toFile()));
    }

    @Test
    void aPngWhoseDataIsTruncatedIsNeitherDecodedNorReadable() throws IOException {
        // The first 24 bytes are the signature and the header chunk's size, which is all
        // GrugPngSize reads, so this file passes a header check and fails a decoder.
        Path file = write("truncated.png", Arrays.copyOf(png(), 24));

        assertNull(GrugPngImage.decode(file.toFile()));
        assertFalse(GrugPngImage.readable(file.toFile()));
        assertFalse(
                GrugPngImage.readable(file.toFile()),
                "the answer is kept, so a frame does not decode the same broken file again");
    }

    @Test
    void aReplacedFileIsDecodedAgain() throws IOException {
        Path file = write("box.png", Arrays.copyOf(png(), 24));
        assertFalse(GrugPngImage.readable(file.toFile()));

        Files.write(file, png());

        assertTrue(
                GrugPngImage.readable(file.toFile()),
                "a corrected image has a new length or modification time, so it is read again");
    }

    @Test
    void aTouchedFileOfTheSameLengthIsDecodedAgain() throws IOException {
        Path file = write("box.png", png());
        assertTrue(GrugPngImage.readable(file.toFile()));

        // The same bytes at a later modification time is a replaced image, so the kept answer is
        // not this file's: the length alone does not decide it.
        assertTrue(file.toFile().setLastModified(file.toFile().lastModified() + 2000L));

        assertTrue(GrugPngImage.readable(file.toFile()));
    }

    @Test
    void aFileNoReaderClaimsIsNotAnImage() throws IOException {
        Path file = write("text.png", "not a png".getBytes(StandardCharsets.UTF_8));

        assertNull(GrugPngImage.decode(file.toFile()));
        assertFalse(GrugPngImage.readable(file.toFile()));
    }

    @Test
    void aFileTheGameMayNotReadIsNeitherDecodedNorReadable() throws IOException {
        Path file = write("box.png", png());
        assertTrue(
                file.toFile().setReadable(false, false),
                "the test can make its own file unreadable");
        assumeFalse(file.toFile().canRead(), "the test user can read the file anyway, as root can");

        assertNull(GrugPngImage.decode(file.toFile()));
        assertFalse(GrugPngImage.readable(file.toFile()));
    }

    @Test
    void aMissingFileIsNeitherDecodedNorReadable() {
        Path absent = dir.resolve("absent.png");

        assertNull(GrugPngImage.decode(absent.toFile()));
        assertFalse(GrugPngImage.readable(absent.toFile()));
        assertNull(GrugPngImage.decode(null));
        assertFalse(GrugPngImage.readable(null));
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
