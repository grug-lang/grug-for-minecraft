package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import javax.imageio.ImageIO;

/**
 * Pins how a mod's PNG size is read, which a nine-slice asks for on every frame.
 *
 * <p>The size is read from the image's own header rather than by decoding it, and it is read from
 * the file on every ask, so a texture replaced by one of the same byte length within the same
 * timestamp tick still answers the size of the image now on disk. A file that is not a PNG this
 * game reads answers null rather than throwing.
 */
class GrugPngSizeTest {

    /** The 8 bytes every PNG starts with, which the header cases below build their bytes from. */
    private static final byte[] SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    @TempDir File directory;

    @Test
    void aPngAnswersItsOwnSize() throws IOException {
        File file = writePng("icon.png", 5, 7);

        assertArrayEquals(new int[] {5, 7}, GrugPngSize.of(file));
    }

    @Test
    void aFileNoImageCanBeReadFromAnswersNull() throws IOException {
        assertNull(GrugPngSize.of(null), "nothing was named");
        assertNull(GrugPngSize.of(directory), "a directory is not an image");

        File notAnImage = new File(directory, "notes.png");
        Files.write(notAnImage.toPath(), new byte[32]);
        assertNull(GrugPngSize.of(notAnImage), "32 bytes that are not a PNG are not an image");

        // A file that stops inside the header is read to its own end and answers no size: this is
        // the header read that ends in more bytes than the file holds.
        File truncated = new File(directory, "truncated.png");
        Files.write(truncated.toPath(), SIGNATURE);
        assertNull(GrugPngSize.of(truncated), "a signature alone holds no size");

        File empty = new File(directory, "empty.png");
        Files.write(empty.toPath(), new byte[0]);
        assertNull(GrugPngSize.of(empty), "an empty file holds no header at all");
    }

    @Test
    void aHeaderTooShortToHoldASizeAnswersNull() {
        assertNull(GrugPngSize.sizeOf(new byte[0]), "no bytes hold no header");
        assertNull(GrugPngSize.sizeOf(new byte[23]), "23 bytes stop before the height");
    }

    @Test
    void aHeaderWhoseSignatureIsNotAPngsAnswersNull() {
        byte[] header = headerFor(4, 6);
        header[1] = 'Q';

        assertNull(GrugPngSize.sizeOf(header));
    }

    @Test
    void aHeaderWhoseChunkIsNotTheSizeHeaderAnswersNull() {
        // The type IHDR is what makes the bytes after the length the width and height; another
        // chunk type in its place is a file no decoder here reads, however plausible the sizes are.
        byte[] wrongType = headerFor(4, 6);
        wrongType[13] = 'X';

        assertNull(GrugPngSize.sizeOf(wrongType), "a first chunk that is not IHDR names no size");
    }

    @Test
    void aHeaderWhoseChunkIsNotTheLengthTheHeaderHoldsAnswersNull() {
        byte[] wrongLength = headerFor(4, 6);
        writeInt(wrongLength, 8, 12);

        assertNull(
                GrugPngSize.sizeOf(wrongLength), "an IHDR chunk of another length is not a header");
    }

    @Test
    void aFileWhoseChunkIsNotTheSizeHeaderAnswersNull() throws IOException {
        byte[] header = headerFor(4, 6);
        header[12] = 'X';
        File file = new File(directory, "not-ihdr.png");
        Files.write(file.toPath(), header);

        assertNull(GrugPngSize.of(file), "24 bytes whose first chunk is not IHDR are not a PNG");
    }

    @Test
    void aHeaderClaimingNoSizeAnswersNull() {
        assertNull(GrugPngSize.sizeOf(headerFor(0, 6)), "a width of no pixels");
        assertNull(GrugPngSize.sizeOf(headerFor(4, 0)), "a height of no pixels");
        // A size over 2^31 wraps negative rather than naming a rectangle no image can hold.
        assertNull(GrugPngSize.sizeOf(headerFor(-1, 6)));
    }

    @Test
    void aHeaderReadsBothSizesAsBigEndianInts() {
        // 0x01020304 and 0x05060708, a byte at a time, so the shift of each byte is pinned.
        byte[] header = headerFor(0x01020304, 0x05060708);

        assertArrayEquals(new int[] {0x01020304, 0x05060708}, GrugPngSize.sizeOf(header));
    }

    @Test
    void aFileTheGameMayNotReadAnswersNull() throws IOException {
        File file = writePng("icon.png", 4, 6);
        assertTrue(file.setReadable(false, false), "the test can make its own file unreadable");
        assumeFalse(file.canRead(), "the test user can read the file anyway, as root can");

        assertNull(GrugPngSize.of(file));
    }

    @Test
    void anUnchangedImageAnswersTheSameSize() throws IOException {
        File file = writePng("icon.png", 4, 6);

        assertArrayEquals(new int[] {4, 6}, GrugPngSize.of(file));
        assertArrayEquals(new int[] {4, 6}, GrugPngSize.of(file));
    }

    @Test
    void aReplacedImageAnswersItsOwnSize() throws IOException {
        File file = writePng("icon.png", 4, 6);
        assertArrayEquals(new int[] {4, 6}, GrugPngSize.of(file));

        // A file of another length is another image, and answers its own size.
        writePng("icon.png", 9, 9);
        assertArrayEquals(new int[] {9, 9}, GrugPngSize.of(file));
    }

    @Test
    void anImageOfTheSameLengthAndTimestampAnswersItsOwnSize() throws IOException {
        // Length and modification time are made identical on purpose, which is the collision a
        // kept size could not tell apart: the two images share every metadata signal, and only
        // their header bytes differ. The timestamp is set explicitly rather than left to the
        // clock, so two writes landing in one millisecond tick is not needed for the collision.
        File file = new File(directory, "icon.png");
        Files.write(file.toPath(), paddedHeader(4, 6));
        assertArrayEquals(new int[] {4, 6}, GrugPngSize.of(file));
        long length = file.length();
        long modified = file.lastModified();

        Files.write(file.toPath(), paddedHeader(9, 9));
        assertTrue(file.setLastModified(modified), "the test can set its own file's timestamp");
        assertTrue(file.length() == length, "the replacement kept the byte length");

        assertArrayEquals(
                new int[] {9, 9},
                GrugPngSize.of(file),
                "an image whose length and timestamp both match the one before it");
    }

    /** A 64 byte image stub: the header of the size given, then bytes that are not read. */
    private static byte[] paddedHeader(int width, int height) {
        byte[] image = new byte[64];
        System.arraycopy(headerFor(width, height), 0, image, 0, 24);
        return image;
    }

    /** The first 24 bytes of a PNG of the size given, whether or not the rest exists. */
    private static byte[] headerFor(int width, int height) {
        byte[] header = new byte[24];
        System.arraycopy(SIGNATURE, 0, header, 0, SIGNATURE.length);
        // The header chunk's own length, 13 for the width, height and five bytes it carries.
        writeInt(header, 8, 13);
        header[12] = 'I';
        header[13] = 'H';
        header[14] = 'D';
        header[15] = 'R';
        writeInt(header, 16, width);
        writeInt(header, 20, height);
        return header;
    }

    private static void writeInt(byte[] header, int offset, int value) {
        header[offset] = (byte) (value >>> 24);
        header[offset + 1] = (byte) (value >>> 16);
        header[offset + 2] = (byte) (value >>> 8);
        header[offset + 3] = (byte) value;
    }

    private File writePng(String name, int width, int height) throws IOException {
        File file = new File(directory, name);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        assertTrue(ImageIO.write(image, "png", file), "the JDK writes a PNG");
        return file;
    }
}
