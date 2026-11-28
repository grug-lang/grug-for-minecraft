package net.grug.minecraft.grug;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The mod whose script a call into the VM is running, so an entry that has no mod-relative literal
 * of its own, such as {@code String.translate}, can reach the calling mod's language file.
 *
 * <p>Most host entries learn the mod from the resource literal the compiler rewrote, as {@code
 * File.open(r"files")} does. A translated key names no such literal, so the mod is the one whose
 * overlay, screen or test export the call is in. Every dispatch that carries a mod sets it here for
 * the duration of the call and restores what was there before in a {@code finally}, so a call made
 * outside any script dispatch finds none and is refused rather than reading another mod's language
 * file.
 *
 * <p>The value is process-global rather than per thread because grug's calls are serialized by
 * {@link GrugStateLock}; a script call on the server thread and one on the render thread never run
 * together, so the dispatch that is running is the one that set the value. Restoring the previous
 * value rather than clearing it keeps a call that runs inside another, such as a screen's export
 * asked from an overlay's, answering for the inner script and then for the outer one again.
 *
 * <p>Two tables tell a dispatch that starts from an entity handle or a file id which mod the call
 * belongs to, because those are all a loader can hand over: {@link Grug#compileAllFiles} and {@link
 * GrugModsWatcher#applyReport} record the mod of every compiled file, and {@link Grug#createEntity}
 * records the mod of the entity it made. An entity is forgotten again when it is destroyed, because
 * the VM may hand its storage to an entity of another mod. Both are concurrent maps, so a record
 * and a lookup from different threads cannot corrupt them.
 *
 * <p>Do not confuse this with {@link GrugTestState#currentTestMod}: that is a mark the render
 * thread reads to tell whether the running test's own overlay drew, and it outlives a test call by
 * design.
 */
public final class GrugScriptDispatch {

    /** The mod whose script is running now, or null outside a dispatch of a mod's script. */
    private static volatile String runningMod = null;

    /** The mod that owns each compiled file, by the VM's file id. */
    private static final Map<Long, String> modsByFile = new ConcurrentHashMap<>();

    /**
     * The mod that owns each entity this side made, by the VM's entity handle. The VM may hand a
     * handle out again after a destroy, which is why {@link Grug#destroyEntity} forgets it.
     */
    private static final Map<Long, String> modsByEntity = new ConcurrentHashMap<>();

    @GrugGenerated("utility class: never instantiated")
    private GrugScriptDispatch() {}

    /** The mod whose script is running now, or null outside a dispatch of a mod's script. */
    public static String runningMod() {
        return runningMod;
    }

    /**
     * Says that {@code mod}'s script is running now and answers the mod that was running before,
     * which the caller hands back to {@link #end} when its call returns.
     */
    public static String begin(String mod) {
        String previous = runningMod;
        runningMod = mod;
        return previous;
    }

    /** Puts back the mod {@link #begin} answered, after the dispatch it opened has returned. */
    public static void end(String previous) {
        runningMod = previous;
    }

    /**
     * Starts a dispatch of the mod that owns {@code entityHandle}, and answers the mod to hand back
     * to {@link #end}.
     *
     * <p>A handle this side did not make, such as a host entity id, names no mod, and the running
     * dispatch is left alone: answering the current mod and restoring it is what keeps a nested
     * entry from losing the outer script's mod.
     */
    public static String beginForEntity(long entityHandle) {
        String mod = modsByEntity.get(entityHandle);
        return mod == null ? runningMod : begin(mod);
    }

    /**
     * {@link #beginForEntity} for a call that starts from a file id rather than a handle, as an
     * entity creation does.
     */
    public static String beginForFile(long fileId) {
        String mod = modsByFile.get(fileId);
        return mod == null ? runningMod : begin(mod);
    }

    /** Records {@code fileId} as one of {@code mod}'s compiled files. */
    static void registerFile(long fileId, String mod) {
        if (fileId == Grug.INVALID_GRUG_FILE_ID || mod == null) {
            return;
        }
        modsByFile.put(fileId, mod);
    }

    /** Records every compiled file of a compile or an update report that succeeded. */
    static void registerFiles(FileInfo[] files) {
        for (FileInfo file : files) {
            registerFile(file.fileId(), file.modName());
        }
    }

    /**
     * Records {@code entityHandle} as an entity of {@code mod}, or forgets it when {@code fileId}
     * names no mod this side has compiled.
     */
    static void registerEntity(long entityHandle, long fileId) {
        if (entityHandle == 0) {
            return;
        }
        String mod = modsByFile.get(fileId);
        if (mod == null) {
            modsByEntity.remove(entityHandle);
            return;
        }
        modsByEntity.put(entityHandle, mod);
    }

    /** Forgets {@code entityHandle}, whose storage the VM may hand to another mod's entity. */
    static void forgetEntity(long entityHandle) {
        modsByEntity.remove(entityHandle);
    }
}
