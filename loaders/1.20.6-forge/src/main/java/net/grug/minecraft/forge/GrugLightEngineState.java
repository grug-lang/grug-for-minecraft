package net.grug.minecraft.forge;

/**
 * What a {@code ThreadedLevelLightEngine} still has to do, which the settle answer asks for and the
 * engine does not answer publicly. The mixin next to this interface is the implementation. See #686
 * and #3061.
 */
public interface GrugLightEngineState {
    /** Whether the engine holds checks or batch runs it has not run yet. */
    boolean grug$hasQueuedLightTasks();

    /** Whether a batch is already scheduled on the engine's light thread. */
    boolean grug$isUpdateScheduled();

    /**
     * Whether a light check the engine has not taken yet is still on its way: in the chunk sorter's
     * queue, or in this engine's mailbox between the sorter's hand-off and the task that adds it to
     * the engine's own list. See #3061.
     */
    boolean grug$hasInboundLightChecks();
}
