package net.grug.minecraft.forge.mixin;

import it.unimi.dsi.fastutil.objects.ObjectList;

import net.grug.minecraft.forge.GrugLightEngineState;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.util.thread.ProcessorMailbox;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Answers what the integrated server's light engine still has to do, for the settle answer.
 *
 * <p>The engine's public {@code hasLightWork} counts only its propagation queues. The block and
 * section checks it has taken sit in a private list, at most a thousand of which run per batch with
 * one propagation run between batches, and the flag that says a batch is already scheduled on the
 * light thread is private too. So the engine answers idle while a rebuild's light is still waiting
 * in that list, and a settle answer built on the public answer alone lets a capture read a client
 * that has not been told about the room at all. See #686.
 *
 * <p>None of those three reads sees a check the engine has not been handed yet either. {@code
 * ThreadedLevelLightEngine.checkBlock} posts the check through {@code
 * ChunkTaskPriorityQueueSorter}, which hands it to this engine's own mailbox, and only that
 * mailbox's task adds it to {@code lightTasks}. The check therefore waits in the sorter's queue, or
 * in the mailbox between the sorter's pop and its task, with all three older reads idle, so the
 * world's stored light is still the previous room's while the rebuild's light is uncomputed. See
 * #3061.
 *
 * <p>The list's own element type mentions a private nested enum, so the shadow is typed by its
 * erasure: the descriptor is the only thing Mixin reads.
 */
@Mixin(ThreadedLevelLightEngine.class)
public abstract class ThreadedLevelLightEngineMixin implements GrugLightEngineState {

    @Shadow @Final private ObjectList<?> lightTasks;

    @Shadow private AtomicBoolean scheduled;

    @Shadow @Final private ProcessorMailbox<Runnable> taskMailbox;

    @Shadow @Final private ChunkMap chunkMap;

    @Override
    public boolean grug$hasQueuedLightTasks() {
        return !this.lightTasks.isEmpty();
    }

    @Override
    public boolean grug$isUpdateScheduled() {
        return this.scheduled.get();
    }

    @Override
    public boolean grug$hasInboundLightChecks() {
        // The sorter's mailbox and the per-engine queue it sorts into, then this engine's mailbox
        // between the sorter's pop and the task that adds to lightTasks. The sorter is shared with
        // worldgen, so a chunk task that is not light work also answers true here: waiting for it
        // delays a settle answer, where missing a light check would let a capture read the room
        // before it was lit (#3061).
        return ((ChunkMapAccessor) this.chunkMap).grug$queueSorter().hasWork()
                || this.taskMailbox.hasWork();
    }
}
