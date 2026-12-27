package net.grug.minecraft.ornithe.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.grug.GrugErrors;
import net.grug.minecraft.grug.GrugSpriteSlots;
import net.minecraft.block.Block;
import net.minecraft.item.Item;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * The parts of {@link GrugSheets} a headless test can reach: which atlas a stack's icon asks for,
 * and the sheet a sprite is written into.
 *
 * <p>{@code Sheets} needs no game object to hold or fill a sheet, only an image and the slot it
 * belongs in, so a corrupt stream and one that holds no image are handed to {@link
 * GrugSheets.Sheets#put} here rather than left to a run that never supplies them. The texture
 * manager is the one thing this cannot build headlessly: {@code upload} needs the game's own
 * manager to make and bind a texture id, so its two arms are drawn by a game run.
 *
 * <p>{@code bindItem} and the sheet binds need the running client too: a texture manager to bind
 * through, and a Tesselator to flush and begin. A counted run drops a grug block's item and draws a
 * grug block item's icon beside a grug item's, which is where those are measured.
 */
class GrugSheetsTest {

    /**
     * Drains the fatal a test provoked. {@code Grug.fatal} remembers the first error per thread and
     * rethrows it at the next native call boundary, so leaving one set would fail the next test on
     * this JVM that drives an export function, for a reason unrelated to that test.
     */
    @AfterEach
    void drainPendingFatal() {
        try {
            GrugErrors.throwPendingFatal();
        } catch (IllegalStateException expected) {
            // The fatal the test provoked, cleared so it cannot outlive the test.
        }
    }

    @Test
    void aSheetThatWasNeverUploadedHasNoTexture() {
        assertEquals(0, GrugSheets.blocks().texture(0), "no run has uploaded a sheet here");
    }

    @Test
    void anIconOutsideBothIdRangesAsksForNoSheet() {
        assertEquals(0, GrugSheets.itemSheet(-1), "a stack with no id has no sheet");
        assertEquals(
                0,
                GrugSheets.itemSheet(Item.BY_ID.length),
                "an id above the item range is not an item");
    }

    @Test
    void aVanillaBlockItemAndAVanillaItemAskForNoSheet() {
        assertEquals(0, GrugSheets.itemSheet(0), "air has no block item, so no sheet");
        assertEquals(
                0,
                GrugSheets.itemSheet(Block.BY_ID.length),
                "the first item id is a vanilla item, whose icon lives on the game's atlas");
    }

    @Test
    void theMiningOverlayAndTheLightingRecorderKeepTheGamesAtlas() {
        // The overlay draws only while a player mines and the recorder only while a model is lit,
        // so
        // a game run reaches these returns by timing (#3268). No block is needed: each call returns
        // before anything is bound.
        GrugSheets.bindBlockFace(240, null, 0);
        GrugSheets.bindBlockFace(-1, null, 0);
        GrugModelRenderer.recordingFaces = true;
        try {
            GrugSheets.bindBlockFace(-1, null, 0);
        } finally {
            GrugModelRenderer.recordingFaces = false;
        }
    }

    @Test
    void aSheetPastTheCapIsFatal() {
        IllegalStateException below =
                assertThrows(IllegalStateException.class, () -> GrugSheets.blocks().reserve(-1));
        assertTrue(below.getMessage().contains("past the cap"), below.getMessage());

        IllegalStateException above =
                assertThrows(
                        IllegalStateException.class,
                        () -> GrugSheets.blocks().reserve(GrugSpriteSlots.MAX_SHEETS));
        assertTrue(above.getMessage().contains("past the cap"), above.getMessage());
    }

    @Test
    void aTextureThatCannotBeReadIsFatal() {
        GrugSpriteSlots.Slot slot =
                new GrugSpriteSlots.Allocator(GrugSpriteSlots.FIRST_SLOT).next();
        // A PNG signature with nothing behind it, so ImageIO picks the reader and the read itself
        // fails, rather than finding no reader and answering null.
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};
        InputStream broken = new ByteArrayInputStream(signature);

        IllegalStateException error =
                assertThrows(
                        IllegalStateException.class,
                        () -> GrugSheets.blocks().put(slot, broken, null));

        assertNotNull(error.getCause(), error.getMessage());
        assertTrue(error.getMessage().contains(slot.toString()), error.getMessage());
    }

    @Test
    void aStreamHoldingNoImageIsFatal() {
        GrugSpriteSlots.Slot slot =
                new GrugSpriteSlots.Allocator(GrugSpriteSlots.FIRST_SLOT).next();
        InputStream garbage =
                new ByteArrayInputStream("not an image".getBytes(StandardCharsets.UTF_8));

        IllegalStateException error =
                assertThrows(
                        IllegalStateException.class,
                        () -> GrugSheets.blocks().put(slot, garbage, null));

        assertTrue(error.getMessage().contains("not a readable image"), error.getMessage());
        assertTrue(error.getMessage().contains(slot.toString()), error.getMessage());
    }
}
