package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Covers the two tables that tell a dispatch starting from an entity handle or a file id which mod
 * it belongs to, which is what a host entry such as {@code String.translate} needs when the call
 * has no mod-relative literal of its own.
 *
 * <p>{@link StringTranslateTest} pins the marker itself; this pins how it is found from a handle or
 * a file id, including the two cases a game cannot reach on purpose, an unknown handle and an
 * unknown file id, since every script entity this side calls in was made by {@code
 * Grug#createEntity}.
 */
class GrugScriptDispatchTest {

    @AfterEach
    void clearMark() {
        GrugScriptDispatch.begin(null);
    }

    @Test
    void anEntityAnswersItsOwnModAndForgetsItWhenDestroyed() {
        GrugScriptDispatch.registerFile(9001L, "mymod");
        GrugScriptDispatch.registerEntity(5001L, 9001L);

        assertEquals("mymod", dispatchAs(5001L));
        // The VM may hand an entity's storage to another mod's entity, so a destroyed one names no
        // mod rather than keeping the answer of the entity it used to be.
        GrugScriptDispatch.forgetEntity(5001L);
        assertNull(dispatchAs(5001L));
    }

    @Test
    void anEntityMadeFromAnUnknownFileNamesNoMod() {
        // A file this side never compiled: the entity names no mod, so the running dispatch is left
        // alone rather than being cleared, which a nested call would otherwise lose.
        GrugScriptDispatch.begin("outer");
        GrugScriptDispatch.registerEntity(5002L, 9002L);

        assertEquals("outer", dispatchAs(5002L));
    }

    @Test
    void anEntityWhoseFileWasCompiledAgainUnderAnotherModIsForgotten() {
        GrugScriptDispatch.registerFile(9003L, "oldmod");
        GrugScriptDispatch.registerEntity(5003L, 9003L);
        GrugScriptDispatch.registerFile(9004L, "newmod");
        // The same handle, made from a file with no mod recorded: the handle is forgotten rather
        // than left answering for the mod it used to have.
        GrugScriptDispatch.registerEntity(5003L, 9005L);

        assertNull(dispatchAs(5003L));
        assertEquals("newmod", dispatchAsFile(9004L));
    }

    @Test
    void aFileAnswersItsOwnModAndAnUnusableOneIsIgnored() {
        GrugScriptDispatch.registerFile(9006L, "filemod");
        GrugScriptDispatch.registerFile(Grug.INVALID_GRUG_FILE_ID, "ignored");
        // A valid id with no mod names nothing either, and records no file that could answer later.
        GrugScriptDispatch.registerFile(9009L, null);

        assertEquals("filemod", dispatchAsFile(9006L));
        assertNull(GrugScriptDispatch.beginForFile(Grug.INVALID_GRUG_FILE_ID));
        assertNull(GrugScriptDispatch.beginForFile(9009L));
        // The running dispatch was null, so beginForFile answered null and left nothing behind.
        assertNull(GrugScriptDispatch.runningMod());
    }

    @Test
    void aCompileRecordsEveryFileItCompiled() {
        GrugScriptDispatch.registerFiles(
                new FileInfo[] {
                    new FileInfo(
                            "first/code/a.grug", "a-Block.grug", "first", "Block", "a", 9007L, ""),
                    new FileInfo(
                            "second/code/b.grug",
                            "b-BlockEntity.grug",
                            "second",
                            "BlockEntity",
                            "b",
                            9008L,
                            "")
                });

        assertEquals("first", dispatchAsFile(9007L));
        assertEquals("second", dispatchAsFile(9008L));
    }

    /** The mod a dispatch that starts from {@code handle} runs as, put back afterwards. */
    private static String dispatchAs(long handle) {
        String previous = GrugScriptDispatch.beginForEntity(handle);
        String running = GrugScriptDispatch.runningMod();
        GrugScriptDispatch.end(previous);
        return running;
    }

    /** The mod a dispatch that starts from {@code fileId} runs as, put back afterwards. */
    private static String dispatchAsFile(long fileId) {
        String previous = GrugScriptDispatch.beginForFile(fileId);
        String running = GrugScriptDispatch.runningMod();
        GrugScriptDispatch.end(previous);
        return running;
    }
}
