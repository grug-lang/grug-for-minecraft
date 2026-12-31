package net.grug.minecraft.grug;

import java.io.File;

/**
 * The Java bridge to one native grug state.
 *
 * <p>grug's state is not thread safe by design, so every entry takes {@link GrugStateLock}. A call
 * that blocks on another thread which enters the state releases the lock while it waits; see {@link
 * #runWithStateLockReleased(Runnable)}.
 */
public final class Grug {
    public static long statePtr = 0;
    public static final long INVALID_GRUG_FILE_ID = -1L;
    public static final long INVALID_GRUG_EXPORT_FN_ID = -1L;
    public static final long INVALID_GRUG_ENTITY_ID = -1L;

    @GrugGenerated("utility class: never instantiated")
    private Grug() {}

    public static void init(File modApiJson, File modsDir) {
        GrugStateLock.lock();
        try {
            if (statePtr != 0) return;

            GrugNative.load();
            statePtr =
                    GrugNative.nativeInit(modApiJson.getAbsolutePath(), modsDir.getAbsolutePath());
        } finally {
            GrugStateLock.unlock();
        }
    }

    /**
     * Compiles every grug file under the mods directory, in each mod's mode.
     *
     * <p>{@link GrugModModes} has read those modes before this call, and every file of a mod has to
     * compile in its mod's mode (#334). grug-rs has no per-file or per-mod mode in the pinned
     * revision, so this call compiles the whole tree in the VM's one mode, the safe one: a mod the
     * player granted unsafe mode runs safe until grug-rs takes a mode, and this call is where that
     * mode goes. See {@link GrugNative#nativeCompileAllFiles}.
     */
    public static FileInfo[] compileAllFiles() {
        FileInfo[] files;
        // A compile re-initializes the entities of a file it already tracks, which pushes a frame
        // on grug's call stack, so this is marked like the other entries that run script code
        // (#1134). A first compile runs no script code at all.
        int outerDepth = beginGrugCall();
        try {
            GrugStateLock.lock();
            try {
                if (statePtr == 0) throw new IllegalStateException("grug_state is not initialized");
                files = GrugNative.nativeCompileAllFiles(statePtr);
                // Every later call into one of these files, and every entity made from one, answers
                // for the file's mod, so a host entry such as String.translate can reach it.
                GrugScriptDispatch.registerFiles(files);
                GrugServerRoots.register(files);
            } finally {
                GrugStateLock.unlock();
            }
        } finally {
            endGrugCall(outerDepth);
        }
        // Outside the lock, so the shutdown it can start never waits on it.
        GrugBootOnly.finish(files);
        return files;
    }

    /**
     * Creates an entity from a compiled file, which runs the file's member scope in an initializer
     * on grug's call stack, so a host function error in it has that call to fail (#1134).
     *
     * <p>The initializer is the file's own script, so the file's mod is the running dispatch for as
     * long as it runs: a member initializer may call a host entry such as {@code String.translate},
     * which needs the mod to know whose language file to read.
     */
    public static long createEntity(long fileId) {
        int outerDepth = beginGrugCall();
        try {
            GrugStateLock.lock();
            try {
                String previousMod = GrugScriptDispatch.beginForFile(fileId);
                try {
                    long entityHandle = GrugNative.nativeCreateEntity(statePtr, fileId);
                    GrugScriptDispatch.registerEntity(entityHandle, fileId);
                    return entityHandle;
                } finally {
                    GrugScriptDispatch.end(previousMod);
                }
            } finally {
                GrugStateLock.unlock();
            }
        } finally {
            endGrugCall(outerDepth);
        }
    }

    /**
     * The id a grug entity's {@code me} holds, for one of its handles, or {@link
     * #INVALID_GRUG_ENTITY_ID} when the handle addresses no entity.
     *
     * <p>This is not the handle: the handle addresses the entity's storage, which the VM may hand
     * out again after a destroy, whereas the id is unique for the life of the state and is what a
     * script passes back to a host function. A host-created entity's id is this side's to choose,
     * but the id of an entity the VM created has to be asked for, to register the entity under the
     * id its {@code me} holds. See #604.
     */
    public static long getEntityId(long entityHandle) {
        GrugStateLock.lock();
        try {
            return GrugNative.nativeGetEntityId(statePtr, entityHandle);
        } finally {
            GrugStateLock.unlock();
        }
    }

    public static long getExportFnId(String entityType, String fnName) {
        GrugStateLock.lock();
        try {
            return GrugNative.nativeGetExportFnId(statePtr, entityType, fnName);
        } finally {
            GrugStateLock.unlock();
        }
    }

    /** Where the errors raised outside a call on this thread go, while it is collecting them. */
    private static final ThreadLocal<String[]> collectedError = new ThreadLocal<>();

    /**
     * Runs {@code task} and returns the first host function error it raised with no grug call on
     * this thread to fail, or null. A loader that does a test's work on another thread than the
     * test's call uses this to raise the error again on the thread that has the call.
     */
    public static String errorRaisedBy(Runnable task) {
        String[] outer = collectedError.get();
        String[] first = new String[1];
        collectedError.set(first);
        try {
            task.run();
        } finally {
            collectedError.set(outer);
        }
        return first[0];
    }

    /**
     * How many calls that pushed a frame on grug's call stack this thread is inside, which is what
     * {@link #hostFunctionErrorHappened} reads to tell an error that has a call to fail from one
     * that has none.
     *
     * <p>grug-rs reports a host function error against the frame on top of that stack, and it
     * pushes a frame only for a call that runs script code: an export call (through {@link
     * #callExportFn} or a generated {@code ExportFns} wrapper) and an entity initializer run by
     * {@link #createEntity} or a mods file update. Between calls the stack is empty, where the
     * native report panics across the JNI boundary and aborts the process (#1134). A render pass
     * calls an export from inside another export, hence a depth rather than a flag.
     */
    private static final ThreadLocal<Integer> grugCallDepth = ThreadLocal.withInitial(() -> 0);

    /**
     * Marks this thread as inside one call that pushed a frame on grug's call stack, and answers
     * the depth {@link #endGrugCall} has to put back. See {@link #grugCallDepth}.
     */
    static int beginGrugCall() {
        int outerDepth = grugCallDepth.get();
        grugCallDepth.set(outerDepth + 1);
        return outerDepth;
    }

    /**
     * Puts back the depth {@link #beginGrugCall} answered, so a call that ends by an exception
     * leaves the thread where it found it.
     */
    static void endGrugCall(int outerDepth) {
        grugCallDepth.set(outerDepth);
    }

    /**
     * Calls one of an entity's exports and answers whether the entity has it.
     *
     * <p>The bracket {@link GrugScriptDispatch#beginForEntity} opens is inside the state lock and
     * covers only the native call: the marker is process-global, so setting it before the lock
     * would let another thread's dispatch overwrite it while this one waits, and clearing it after
     * the unlock would do the same to a dispatch that has already started.
     */
    public static boolean callExportFn(long entityHandle, long exportFnId) {
        boolean result;
        int outerDepth = beginGrugCall();
        try {
            GrugStateLock.lock();
            try {
                String previousMod = GrugScriptDispatch.beginForEntity(entityHandle);
                try {
                    result = GrugNative.nativeCallExportFn(statePtr, entityHandle, exportFnId);
                } finally {
                    GrugScriptDispatch.end(previousMod);
                }
            } finally {
                GrugStateLock.unlock();
            }
        } finally {
            endGrugCall(outerDepth);
        }
        GrugErrors.throwPendingFatal();
        return result;
    }

    /**
     * Calls an export that takes one entity argument, which is how a render pass hands its context
     * to the export that draws through it.
     *
     * <p>The native call takes an argument array already; this is the Java side of the one shape a
     * render context needs. A second argument shape would have to add its own overload the same
     * way, until something actually needs one.
     */
    public static boolean callExportFn(long entityHandle, long exportFnId, long firstArgId) {
        boolean result;
        int outerDepth = beginGrugCall();
        try {
            GrugStateLock.lock();
            try {
                String previousMod = GrugScriptDispatch.beginForEntity(entityHandle);
                try {
                    result =
                            GrugNative.nativeCallExportFnWithId(
                                    statePtr, entityHandle, exportFnId, firstArgId);
                } finally {
                    GrugScriptDispatch.end(previousMod);
                }
            } finally {
                GrugStateLock.unlock();
            }
        } finally {
            endGrugCall(outerDepth);
        }
        GrugErrors.throwPendingFatal();
        return result;
    }

    /** Calls an export that takes two entity arguments, as {@code item_crafted} does. */
    public static boolean callExportFn(
            long entityHandle, long exportFnId, long firstArgId, long secondArgId) {
        boolean result;
        int outerDepth = beginGrugCall();
        try {
            GrugStateLock.lock();
            try {
                String previousMod = GrugScriptDispatch.beginForEntity(entityHandle);
                try {
                    result =
                            GrugNative.nativeCallExportFnWithIds(
                                    statePtr, entityHandle, exportFnId, firstArgId, secondArgId);
                } finally {
                    GrugScriptDispatch.end(previousMod);
                }
            } finally {
                GrugStateLock.unlock();
            }
        } finally {
            endGrugCall(outerDepth);
        }
        GrugErrors.throwPendingFatal();
        return result;
    }

    /**
     * For invariants that must never be broken. Use as {@code throw Grug.fatal("...")}. This
     * crashes the game, even when thrown inside a game function that a script called.
     */
    public static RuntimeException fatal(String message) {
        return GrugErrors.fatal(message);
    }

    public static RuntimeException fatal(String message, Throwable cause) {
        return GrugErrors.fatal(message, cause);
    }

    public static void destroyEntity(long entityHandle) {
        GrugStateLock.lock();
        try {
            GrugNative.nativeDestroyEntity(statePtr, entityHandle);
            GrugScriptDispatch.forgetEntity(entityHandle);
        } finally {
            GrugStateLock.unlock();
        }
    }

    /**
     * Runs a wait that blocks this thread on another thread's work with the state lock released,
     * then restores the lock. The blocked thread is not running grug code, so the other thread may
     * be the one active entry, which is how the client-thread marshalling in the loaders stays
     * within grug's one-active-thread contract.
     *
     * <p>The released task may run export functions, but it must not compile or update files. The
     * suspended call still holds the backend's file table borrow, so a nested compile would panic
     * against it instead of waiting for the outer call to return.
     */
    public static void runWithStateLockReleased(Runnable blockingWait) {
        GrugStateLock.runReleased(blockingWait);
    }

    /**
     * Like {@link #runWithStateLockReleased(Runnable)}, but only {@code admitted}, the thread the
     * wait is for, may enter the state meanwhile. Any other thread that asks, such as a chunk
     * worker drawing a block entity, waits without holding anything until the wait is over, and
     * enters between calls.
     *
     * <p>That is for a wait that does not need the other threads' work. The state's error flag is
     * one for the whole state, and an err that a thread reports inside the wait is folded into the
     * call that is suspended, which then stops for an err that is not its own. See #583 and #836.
     *
     * <p>{@code admitted} stays admitted for the whole wait, including before it has started its
     * task, because it may be the thread that has to run the task and must not wait for it.
     */
    public static void runWithStateLockReleased(Runnable blockingWait, Thread admitted) {
        GrugStateLock.runReleased(blockingWait, admitted);
    }

    /**
     * Reports a host function error against the grug call that made it, so that call fails and the
     * test that made it is named.
     *
     * <p>When no call is active on this thread there is none. That is the room build, which writes
     * blocks from the server tick between two calls, and a client thread that reports while the
     * server's call waits on it. grug-rs's call stack is empty in the first case, so its native
     * report would panic across the JNI boundary and abort the process (#1134). The error is handed
     * to {@link GrugErrors#hostFunctionErrorOutsideACall} instead, which records it for a running
     * test run and reports it to the log and chat otherwise; the owner is the test that is running,
     * or the one that is starting when the room build reported before its first call.
     */
    public static void hostFunctionErrorHappened(long statePtr, String message) {
        if (grugCallDepth.get() == 0) {
            String[] first = collectedError.get();
            if (first != null) {
                if (first[0] == null) first[0] = message;
                return;
            }
            GrugErrors.hostFunctionErrorOutsideACall(message);
            return;
        }
        GrugStateLock.lock();
        try {
            GrugNative.nativeHostFunctionErrorHappened(statePtr, message);
        } finally {
            GrugStateLock.unlock();
        }
    }
}
