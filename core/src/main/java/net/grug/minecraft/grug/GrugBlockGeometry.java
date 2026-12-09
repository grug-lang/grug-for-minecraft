package net.grug.minecraft.grug;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Runs a block entity's render pass and hands back the geometry it drew.
 *
 * <p>The pass belongs to the loader, because the geometry has to land in whatever the loader's
 * rendering stack is in the middle of building and only the loader knows what that is. What is here
 * is the game-independent half of it: open the pass, call the render function, close it, and report
 * a pass that produced nothing to draw.
 */
public final class GrugBlockGeometry {

    /**
     * The blocks already reported, so a player hears about a broken one once rather than on every
     * chunk rebuild. Keyed on the same description the report carries, which names the block and
     * where it is, so two different broken blocks are two lines and one broken block is one line
     * however often the game redraws it.
     *
     * <p>Never cleared, which is a trade and not a free win. The cost is real: in one session a
     * block can be fixed, break again, and render as nothing with nothing said. That is accepted
     * because the alternative is a report on every chunk rebuild for as long as the player keeps
     * the block in view, and a run has already ended at the first one anyway, since {@code
     * run-loader.sh} fails on the first {@code FAIL} line and stops the client. The audience for a
     * repeat is a player, not a test run.
     */
    private static final Set<String> REPORTED_BLOCKS = new HashSet<>();

    @GrugGenerated("utility class: never instantiated")
    private GrugBlockGeometry() {}

    /**
     * Draws {@code entityHandle}'s frame render function and returns the stacks it drew.
     *
     * <p>A frame pass runs every frame the block is in view, so it reports nothing when it drew
     * nothing: a machine with no item in flight has nothing to draw, and that is not a defect. The
     * partial tick and the camera direction are the loader's, not the script's, because only the
     * loader knows how much of the frame's tick has elapsed and where its camera looks.
     *
     * <p>The pass runs under the state lock for the same reason as {@link #draw(long, long,
     * String)}: two concurrent passes would interleave the static bookkeeping and draw one block's
     * stacks into another's frame.
     *
     * @param partialTick how much of the current tick has already elapsed, from 0 up to but not
     *     including 1
     * @param cameraYaw the direction the camera looks in, in degrees
     */
    public static GrugFrameGeometry drawFrame(
            long entityHandle, long frameRenderFnId, double partialTick, double cameraYaw) {
        GrugStateLock.lock();
        try {
            GrugRenderPass.openFrame(partialTick, cameraYaw);
            GrugFrameGeometry geometry;
            try {
                if (entityHandle != 0) {
                    callExport(
                            entityHandle,
                            frameRenderFnId,
                            GrugEntityType.RenderContext,
                            GrugRenderPass.context());
                }
            } finally {
                geometry = GrugRenderPass.closeFrame();
            }
            return geometry;
        } finally {
            GrugStateLock.unlock();
        }
    }

    /**
     * Draws the frame pass of a block entity that declared its own render bounds, after asking its
     * {@code render_bounds()} which volumes that pass covers.
     *
     * <p>The declaration is asked once per frame rather than cached across frames, because what a
     * mark draws depends on its state: a mark whose box is unset declares the box, and one that is
     * not powered declares no ray. A loader whose game culls the block entity by that declaration
     * has already asked it, and this reuses that answer, so the cull and the pass cannot disagree
     * about a declaration that changes the state it reads. A declaration runs as a pass of its own,
     * so the script cannot mix declaring with drawing: {@code declare} is legal only in {@code
     * render_bounds()}, and a draw is legal only in {@code render_frame()}.
     *
     * <p>The frame pass runs only when the union of the declared volumes is in view, which is what
     * lets a mark behind the camera draw a box that surrounds it. A pass that declared nothing has
     * no volume and is not run, so a block that has nothing to draw this frame costs a declaration
     * instead of a frame pass, and draws nothing even with the block itself on screen.
     *
     * <p>This is the same work the loader does with {@link GrugRenderBounds#visible}, in one place
     * so every loader decides the same way. A loader that culled the entity by its own native hook
     * before calling this has already asked the declaration, and the answer it kept is the one this
     * pass uses; a loader that did not ask it declares here instead, so every loader asks exactly
     * once per frame.
     *
     * <p>The frame pass asks the entity for its handle again after the bounds pass instead of
     * reusing the one the pass started with. A {@code render_bounds()} may replace its own block
     * with air, which on a loader that tears the tile down synchronously destroys the grug entity
     * before this method gets to the frame pass, and the destroyed handle is a pointer to an arena
     * entry that no longer holds an entity. A pass whose entity is gone therefore draws nothing
     * (#3098).
     *
     * @param entity the block entity the pass is for, which is what a kept answer must belong to
     *     and what answers for the handle after the bounds pass: a handle can be reused by a new
     *     entity after its owner is removed, and the new entity must declare for itself rather than
     *     draw inside the dead one's volume
     * @param boundsFnId the id of the {@code render_bounds} export, or {@link
     *     Grug#INVALID_GRUG_EXPORT_FN_ID} when the script has none, which declares nothing
     * @param blockX the block's world position, which moves the declared union into the world
     * @param view the frame's planes and eye, or {@link GrugRenderBounds.View#EVERYTHING} for a
     *     host with no camera
     * @return the stacks, models, liquids and boxes the frame pass drew, or an empty geometry when
     *     the pass declared no volume in view, or its entity was removed by the bounds pass, and it
     *     was not run
     */
    @GrugGenerated(
            "running render_bounds() and then render_frame() needs a live grug entity; the union"
                    + " and the visibility decision it turns on are GrugRenderPassTest and"
                    + " GrugRenderBoundsTest, the handle re-read and the skip of a removed entity"
                    + " are GrugBlockGeometryReuseTest, and the cull itself is the game test")
    public static GrugFrameGeometry drawFrame(
            GrugRenderEntity entity,
            long boundsFnId,
            long frameRenderFnId,
            double partialTick,
            double cameraYaw,
            double blockX,
            double blockY,
            double blockZ,
            GrugRenderBounds.View view) {
        GrugStateLock.lock();
        try {
            long entityHandle = entity.getGrugEntityHandle();
            GrugRenderBounds.Box union;
            if (GrugRenderPass.hasKeptBounds(entityHandle, entity)) {
                union = GrugRenderPass.takeKeptBounds(entity);
            } else {
                union = runBoundsPass(entityHandle, boundsFnId, blockX, blockY, blockZ);
            }
            // The bounds pass can remove the block that owns this entity, which tears the grug
            // entity down on the loaders that do that synchronously, so the handle above can be a
            // freed one by now. Ask the block entity again rather than handing the old handle to
            // the frame export.
            entityHandle = entity.getCurrentGrugEntityHandle();
            if (union == null || !GrugRenderBounds.visible(view, union) || entityHandle == 0) {
                return new GrugFrameGeometry(Collections.emptyList());
            }
            GrugRenderPass.openFrame(partialTick, cameraYaw);
            GrugFrameGeometry geometry;
            try {
                callExport(
                        entityHandle,
                        frameRenderFnId,
                        GrugEntityType.RenderContext,
                        GrugRenderPass.context());
            } finally {
                geometry = GrugRenderPass.closeFrame();
            }
            return geometry;
        } finally {
            GrugStateLock.unlock();
        }
    }

    /**
     * The union of the volumes {@code entity}'s {@code render_bounds()} declared, in world space,
     * or null when it declared none.
     *
     * <p>This is what a loader that can ask the game to cull a block entity by a larger box does:
     * 1.20.6 answers its {@code getRenderBoundingBox()} from this, so the game visits the entity
     * while any part of the declared volume is in view. The answer is kept for the frame pass the
     * game runs right after its cull, so one frame asks the declaration once and both the cull and
     * the pass read that answer.
     *
     * @param entity the block entity that declared it, kept beside the handle so a new entity that
     *     reuses the handle cannot take the dead entity's answer, and the source of the handle
     *     whose entity the declaration runs on
     */
    public static GrugRenderBounds.Box renderBounds(
            GrugRenderEntity entity, long boundsFnId, double blockX, double blockY, double blockZ) {
        GrugStateLock.lock();
        try {
            long entityHandle = entity.getGrugEntityHandle();
            GrugRenderBounds.Box union =
                    runBoundsPass(entityHandle, boundsFnId, blockX, blockY, blockZ);
            GrugRenderPass.keepBounds(entityHandle, entity, union);
            return union;
        } finally {
            GrugStateLock.unlock();
        }
    }

    /** Runs a bounds pass and moves its union into the world, under the state lock. */
    @GrugGenerated(
            "asking render_bounds() for its declaration needs a live grug entity; a JVM test"
                    + " reaches only the no-entity arm through renderBounds")
    private static GrugRenderBounds.Box runBoundsPass(
            long entityHandle, long boundsFnId, double blockX, double blockY, double blockZ) {
        GrugRenderPass.openBounds();
        GrugRenderBounds.Box union;
        try {
            if (entityHandle != 0) {
                callExport(
                        entityHandle,
                        boundsFnId,
                        GrugEntityType.RenderBoundsContext,
                        GrugRenderPass.boundsContext());
            }
        } finally {
            union = GrugRenderPass.closeBounds();
        }
        return union == null ? null : union.moved(blockX, blockY, blockZ);
    }

    /**
     * Draws {@code entityHandle}'s render function and returns the boxes it drew.
     *
     * @param blockDescription what to call this block in a report, which is how its author finds it
     * @return the boxes and model faces the render function drew, in the order it drew them
     *     <p>Reports, rather than throws, when there is nothing to draw. A block that declared
     *     custom rendering can end up with nothing to draw for two separate reasons, and each names
     *     the call that would fix it. Both are reported, because a block that renders as nothing is
     *     not a shape anyone chose and silence would let it ship. The sandbox is that the script
     *     carries on afterwards.
     *     <p>Neither report can go through {@link Grug#hostFunctionErrorHappened}. That reports
     *     against the grug call that made it, and by here the render function has returned and grug
     *     has already popped the frame it pushed, so there is no call to name this block in: the
     *     error would be recorded for the test runner and fail its test without saying which block
     *     rendered as nothing. {@link GrugModTreeDefect} is the reporting channel that works from
     *     outside a call and names the block.
     */
    public static GrugGeometry draw(long entityHandle, long renderFnId, String blockDescription) {
        // The whole pass runs under the state lock, because 1.20.6 rebuilds chunks on worker
        // threads and two concurrent passes would interleave open/record/close on the static
        // state, cross-contaminating one block's boxes into another's geometry. The lock is
        // reentrant, so the callExportFn inside callRender and any host function the render
        // function calls acquire it again on the same thread without deadlocking. This also
        // protects REPORTED_BLOCKS below, which is mutated from the same call path.
        GrugStateLock.lock();
        try {
            GrugRenderPass.open();

            // The pass closes even when the render call does not come back, because callExportFn
            // rethrows a fatal raised inside the script once the native call returns to Java. A
            // pass left open would make the next block's open() report a nesting invariant rather
            // than the defect that actually happened. The fatal still propagates: this is about
            // which message the player reads, not about swallowing anything.
            boolean ranRender;
            GrugGeometry geometry;
            try {
                // A block that declared custom rendering without a block entity script has no
                // entity to run a render function on, and passing the zero handle on would hand the
                // native side a null entity pointer.
                ranRender = false;
                if (entityHandle != 0) {
                    ranRender =
                            callExport(
                                    entityHandle,
                                    renderFnId,
                                    GrugEntityType.RenderContext,
                                    GrugRenderPass.context());
                }
            } finally {
                geometry = GrugRenderPass.close();
            }

            // Behind a method of its own, so that what is excluded is the choice between the
            // reports and not the pass bookkeeping around it, which every run reaches.
            reportNoGeometry(entityHandle, ranRender, geometry, blockDescription);

            return geometry;
        } finally {
            GrugStateLock.unlock();
        }
    }

    /**
     * Calls an engine-called render export with the pass's context, and answers whether it called
     * it.
     *
     * <p>The invalid-id check lives in here rather than in the caller because it cannot be false
     * today: grug builds its table of export ids from {@code mod_api.json}, so the id for {@code
     * render} resolves whatever any script exports. It stays as a guard rather than being dropped,
     * because the engine indexes that table with the id, so passing an invalid one indexes it out
     * of bounds and panics, and that would turn a future edit to {@code mod_api.json} into a crash
     * rather than a report.
     *
     * <p>The context is a grug entity of its own for exactly the duration of the call, so a script
     * that saves it in a member variable holds an entity that no longer exists, and the context's
     * methods refuse it. It is destroyed in the finally so a fatal raised inside the script cannot
     * leave it behind.
     *
     * <p>The context and every host entity the export creates are rooted in a list for this call
     * only. A frame export runs every frame, and a call such as {@code item} inside it would
     * otherwise add one more entity to the process-wide root list on every frame and keep it alive.
     *
     * <p>The method as a whole is excluded because the call needs a live grug entity, which only a
     * game has. The guard on the handle is in front of it, in {@link #draw}, and stays measured.
     */
    @GrugGenerated(
            "the call into the VM, its context entity, and the guard on an id that cannot be"
                    + " invalid while mod_api.json declares render and render_frame: exercising"
                    + " either needs a live grug entity")
    private static boolean callExport(
            long entityHandle, long exportFnId, GrugEntityType contextType, Object context) {
        if (exportFnId == Grug.INVALID_GRUG_EXPORT_FN_ID) {
            return false;
        }

        GrugEntities.withFreshOwner(
                () -> {
                    long contextHandle = GrugEntities.addEntity(contextType, context);
                    try {
                        Grug.callExportFn(entityHandle, exportFnId, contextHandle);
                    } finally {
                        GrugEntities.removeEntity(contextHandle);
                    }
                });
        return true;
    }

    /**
     * Reports the mistake that applies, if either does.
     *
     * <p>Both ways of arriving here need care in how they are worded, because one of them is a call
     * the author has already made and one is not:
     *
     * <ul>
     *   <li>No block entity at all, so {@code set_block_entity} is the fix.
     *   <li>A block entity whose script exports no {@code render()}. The engine declines that call
     *       without reporting, so it arrives here as a pass that ran and drew nothing, and the
     *       message names both possibilities: add the export, or, if it is there, make it call
     *       {@code draw_box}. It cannot say which, because nothing in the API asks whether this one
     *       script has a given export: grug builds its table of export ids from {@code
     *       mod_api.json} rather than from the files that are loaded, so the id for {@code render}
     *       resolves whatever any script exports.
     * </ul>
     *
     * <p>Excluded because the second arm needs a pass that ran, which means a live grug entity,
     * which only a game has. The arm a Java test can reach is the one for a block with no block
     * entity at all.
     */
    @GrugGenerated(
            "the report for a pass that ran and drew nothing: it needs a live grug entity to have"
                    + " run, so only a game reaches it; the no-block-entity arm is what"
                    + " GrugBlockGeometryTest covers")
    private static void reportNoGeometry(
            long entityHandle, boolean ranRender, GrugGeometry geometry, String blockDescription) {
        String report = null;
        if (!ranRender) {
            report =
                    "set_custom_render: "
                            + blockDescription
                            + " declared custom rendering, but it has no block entity, so there is"
                            + " no render() to draw with and the block renders as nothing. Either"
                            + " add the block entity with set_block_entity, or drop the"
                            + " set_custom_render() call.";
        } else if (geometry.isEmpty()) {
            // This cannot say which of four things happened, because it cannot tell them apart:
            // render() may be absent, may never call draw_box, may have every box refused, or may
            // have stopped early on another host function's error. The last two have already been
            // reported by the thing that refused or failed, and those say precisely which, so the
            // wording points at them rather than guessing. GrugRenderPass does not count refusals
            // and callRender does not read the result the native call gives it, so naming one cause
            // here would be naming a cause this report cannot distinguish from the other three.
            report =
                    "set_custom_render: "
                            + blockDescription
                            + " declared custom rendering, but its block entity's render() drew no"
                            + " geometry, so the block renders as nothing. If a draw_box,"
                            + " draw_model or other error was reported for it above, that says"
                            + " which of these it was and that is the one to fix: everything it"
                            + " drew was refused, or render() stopped early. Otherwise add an"
                            + " export render() to the block entity's script that calls draw_box or"
                            + " draw_model, or drop the set_custom_render() call.";
        }

        // Once per block rather than once per chunk compile. The game redraws a broken block every
        // time its chunk is rebuilt and every loader drains this queue into chat, so without this a
        // machine that renders as nothing would say so again on every rebuild, for as long as the
        // player kept it in view.
        if (report != null && REPORTED_BLOCKS.add(blockDescription)) {
            GrugModTreeDefect.report(report);
        }
    }
}
