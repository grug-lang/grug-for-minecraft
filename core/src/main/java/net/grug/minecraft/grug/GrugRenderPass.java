package net.grug.minecraft.grug;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The one block entity's geometry being built right now, and the boxes the draw_box host function
 * recorded while it was.
 *
 * <p>A render pass belongs to the loader, not to a script: the loader opens one before it calls a
 * block entity's render function, closes it afterwards, and draws what was recorded. That is the
 * only place a draw call can go, because the geometry has to end up in whatever the loader's
 * rendering stack is in the middle of building, and only the loader knows what that is.
 *
 * <p>There are three kinds of pass. A chunk pass is opened for {@code render()} and records the
 * shapes the game bakes into a chunk's geometry. A frame pass is opened for {@code render_frame()}
 * and records the stacks, models, liquids and boxes drawn on top of that geometry every frame; it
 * carries the frame's partial tick and the direction the camera looks in, which is what lets a mod
 * interpolate between ticks and turn a sprite towards the player. A bounds pass is opened for
 * {@code render_bounds()} and records no geometry at all: it records the union of the volumes the
 * frame pass would draw, which is one box the loader tests against its view before running that
 * frame pass, so a volume larger than the block keeps drawing while any part of it is on screen.
 * The kinds cannot be mixed: a chunk pass refuses draw_item, because a stack baked into a chunk
 * could not turn to face the player, and a chunk pass's liquid and frame-only draws have nowhere to
 * go either. Both accept draw_model and draw_box, which are the same shapes drawn where each pass
 * can put them: a frame pass keeps a model's vertices and a box's faces near the block, which is
 * what a reference that draws them from a block entity renderer does, and a chunk pass bakes them
 * at the block's place in the world.
 *
 * <p>There is at most one open pass at a time. The caller ({@link GrugBlockGeometry}) holds {@link
 * GrugStateLock} across the whole pass, so two loaders on different threads cannot interleave their
 * open/record/close even on a version that rebuilds chunks on worker threads. A script cannot start
 * a loader's render. Opening a second pass anyway is a broken engine invariant rather than a mod
 * mistake, so it throws.
 *
 * <p>Nothing here reports an error itself. A JVM test cannot call into the native adapter that
 * carries {@code Grug.hostFunctionErrorHappened}, so the reporting lives in the caller that can:
 * {@link HostFunctions} for a draw call outside a pass, and {@link GrugBlockGeometry} for a chunk
 * pass that drew nothing.
 */
public final class GrugRenderPass {
    /**
     * The context a pass hands its export, which is what the context's methods check before they
     * draw.
     *
     * <p>A new one is made for every pass and cleared when the pass closes, so a script that saves
     * the context in a member variable and uses it in a later call is refused: the context is no
     * longer the one the open pass was given. The whole point is that the check is about the call,
     * not about the script's good behaviour.
     */
    public static final class Context {
        @GrugGenerated("marker: only a pass makes one")
        private Context() {}
    }

    /**
     * The context a bounds pass hands its export.
     *
     * <p>It is a type of its own rather than a {@link Context}, so a script cannot pass a bounds
     * context where a draw expects a frame context or the other way round: the methods check the
     * object the open pass was given, and a bounds pass is given one of these.
     */
    public static final class BoundsContext {
        @GrugGenerated("marker: only a pass makes one")
        private BoundsContext() {}
    }

    private static final List<GrugBox> BOXES = new ArrayList<>();
    private static final List<GrugQuad> QUADS = new ArrayList<>();
    private static final List<GrugBlockBox> BLOCK_BOXES = new ArrayList<>();
    private static final List<GrugFrameDraw> FRAME_DRAWS = new ArrayList<>();
    // What set_model_texture and set_full_bright asked for in the open pass.
    private static final Map<String, String> MODEL_TEXTURES = new HashMap<>();
    private static boolean fullBright = false;

    private static boolean open = false;
    private static boolean frame = false;
    private static boolean bounds = false;
    private static Context context = null;
    private static BoundsContext boundsContext = null;
    private static double partialTick = 0.0;
    private static double cameraYaw = 0.0;
    private static long frameCubes = 0;

    // The union of the boxes the open bounds pass declared, in the block's own coordinates. A pass
    // that declared none has no union, which is how a block that draws nothing in this frame is
    // told
    // apart from one whose volume merely sits off screen.
    private static boolean hasBounds = false;
    private static double boundsX1 = 0.0;
    private static double boundsY1 = 0.0;
    private static double boundsZ1 = 0.0;
    private static double boundsX2 = 0.0;
    private static double boundsY2 = 0.0;
    private static double boundsZ2 = 0.0;

    // The union one block entity's render_bounds() declared this frame, kept between the game's own
    // cull and the frame pass that follows it. One slot is enough because the game asks one block
    // entity's bounding box immediately before it renders that entity, so at most one answer waits
    // at a time. It is deliberately not part of the open pass's state: a chunk pass is built on a
    // worker thread and would drop an answer the render thread is about to read. The entity's next
    // cull replaces a stale answer from a frame whose pass was skipped, which is what keeps a kept
    // answer from being read a frame late.
    //
    // The entity object is kept beside the handle because the handle is not the entity: a removed
    // entity's handle can be reused by a new one, and a box kept for the dead entity must not be
    // drawn inside by its successor. A strong reference for the length of one frame is fine, and
    // the take requires it, so a reused handle finds no answer of its own and declares again.
    private static boolean keptBounds = false;
    private static long keptBoundsHandle = 0;
    private static Object keptBoundsEntity = null;
    private static GrugRenderBounds.Box keptBoundsUnion = null;

    /**
     * The most unit cubes one frame pass may draw in all.
     *
     * <p>{@link GrugBoxDraw#MAX_CUBES} bounds one call, and a script can record many calls in one
     * {@code render_frame()}, so without a total a block entity could submit an unbounded number of
     * cube loops every frame. A frame pass belongs to one block entity's own shape, so the same
     * 4096 cubes one maximal box may cover is generous for the whole pass, while a box that would
     * pass it is refused and reported like one that passes the per-call limit.
     */
    public static final int MAX_FRAME_CUBES = GrugBoxDraw.MAX_CUBES;

    @GrugGenerated("utility class: never instantiated")
    private GrugRenderPass() {}

    /** Whether a render pass is open, which is the only state draw_box is legal in. */
    public static boolean isOpen() {
        return open;
    }

    /** Whether the open pass is a frame pass, which is the only state draw_item is legal in. */
    public static boolean isFrame() {
        return open && frame;
    }

    /** Whether the open pass is a bounds pass, which is the only state declare is legal in. */
    public static boolean isBounds() {
        return open && bounds;
    }

    /**
     * Opens a chunk pass, with nothing recorded in it. Nesting is impossible from a script and
     * unreachable from a loader, so reaching it means the engine is broken, and that is reported as
     * an invariant rather than recovered from: a second pass would cross-contaminate one block's
     * boxes into another's geometry, and quietly dropping the first one's boxes would draw the
     * wrong shape without saying so.
     */
    public static void open() {
        open(false, 0.0, 0.0);
    }

    /**
     * Opens a frame pass for one frame, with nothing recorded in it.
     *
     * @param partialTick how much of the current tick has already elapsed, from 0 up to but not
     *     including 1
     * @param cameraYaw the direction the camera looks in, in degrees, as the game's own yaw
     */
    public static void openFrame(double partialTick, double cameraYaw) {
        open(true, partialTick, cameraYaw);
    }

    /**
     * Opens a bounds pass, with nothing declared in it.
     *
     * <p>The pass records no geometry: it records the union of the volumes the block entity's
     * {@code render_bounds()} says its frame pass would draw, which the loader uses to decide
     * whether to run that frame pass at all.
     */
    public static void openBounds() {
        open(false, 0.0, 0.0);
        bounds = true;
        context = null;
        boundsContext = new BoundsContext();
    }

    private static void open(boolean isFrame, double framePartialTick, double frameCameraYaw) {
        if (open) {
            throw Grug.fatal("A block entity render pass is already open.");
        }
        BOXES.clear();
        QUADS.clear();
        BLOCK_BOXES.clear();
        FRAME_DRAWS.clear();
        MODEL_TEXTURES.clear();
        fullBright = false;
        viewerAsked = false;
        frameCubes = 0;
        frame = isFrame;
        bounds = false;
        hasBounds = false;
        context = new Context();
        boundsContext = null;
        partialTick = framePartialTick;
        cameraYaw = frameCameraYaw;
        open = true;
    }

    /**
     * The context the open pass was given, which a loader hands to the pass's export, or null when
     * no pass is open.
     */
    public static Context context() {
        return context;
    }

    /**
     * The context a bounds pass was given, which is what {@code RenderBoundsContext.declare}
     * checks, or null when no bounds pass is open.
     */
    public static BoundsContext boundsContext() {
        return boundsContext;
    }

    /** How much of the current tick has already elapsed, in a frame pass. */
    public static double partialTick() {
        return partialTick;
    }

    /** The direction the camera looks in, in degrees, in a frame pass. */
    public static double cameraYaw() {
        return cameraYaw;
    }

    /**
     * Declares one box of the open bounds pass's union, in the block's own coordinates.
     *
     * <p>Each declared box joins the union, so a frame pass that draws several separate volumes
     * keeps running while any of them is on screen, and the loader needs one intersection test
     * rather than one per box. That is conservative by a gap: two volumes with only the space
     * between them visible run the frame pass, which costs a pass and draws nothing. That is
     * accepted, because the alternative is a cut that follows the volumes and a frame pass that
     * starts and stops as the camera crosses between them.
     *
     * <p>A pass that declares nothing has no union, which the loader reads as nothing to draw: a
     * mark that draws its box right now declares the box right now, and one that draws nothing
     * declares nothing rather than falling back to its block.
     *
     * @return null when the box joined the union, or what stopped it, which the caller reports. The
     *     corners are checked the same way as a box a draw records, and for the same reason: a pair
     *     the wrong way round, or a corner that is not finite, is not a volume anyone chose.
     */
    public static String declareBounds(
            double x1, double y1, double z1, double x2, double y2, double z2) {
        if (!isBounds()) {
            return "It can only be called while a block entity's render_bounds() is running.";
        }
        String problem = cornerProblem(x1, y1, z1, x2, y2, z2);
        if (problem != null) {
            return "The volume was not declared. " + problem;
        }
        if (!hasBounds) {
            hasBounds = true;
            boundsX1 = x1;
            boundsY1 = y1;
            boundsZ1 = z1;
            boundsX2 = x2;
            boundsY2 = y2;
            boundsZ2 = z2;
        } else {
            boundsX1 = Math.min(boundsX1, x1);
            boundsY1 = Math.min(boundsY1, y1);
            boundsZ1 = Math.min(boundsZ1, z1);
            boundsX2 = Math.max(boundsX2, x2);
            boundsY2 = Math.max(boundsY2, y2);
            boundsZ2 = Math.max(boundsZ2, z2);
        }
        return null;
    }

    /**
     * Closes a bounds pass and returns its union in the block's own coordinates, or null when it
     * declared nothing.
     *
     * <p>The union is a {@link GrugRenderBounds.Box} rather than a rendered shape, so a loader
     * moves it to the block's place in the world and tests it against its own view with {@link
     * GrugRenderBounds#visible}.
     */
    public static GrugRenderBounds.Box closeBounds() {
        if (!bounds) {
            throw Grug.fatal(
                    "A block entity render pass was closed as a bounds pass while it was not a"
                            + " bounds pass.");
        }
        GrugRenderBounds.Box union = null;
        if (hasBounds) {
            union =
                    new GrugRenderBounds.Box(
                            boundsX1, boundsY1, boundsZ1, boundsX2, boundsY2, boundsZ2);
        }
        finish();
        return union;
    }

    /**
     * Keeps the union a block entity's {@code render_bounds()} declared, so the frame pass the game
     * runs after its own cull reads the same answer instead of asking the declaration again.
     *
     * <p>Called by {@link GrugBlockGeometry#renderBounds}, which is what a loader whose game culls
     * a block entity by the declared volume answers its bounding box from. A {@code null} union is
     * kept too: a pass that follows a declaration of nothing must not ask again and be told
     * something else.
     *
     * <p>Nothing here locks: the caller holds {@link GrugStateLock} for the declaration and for the
     * pass, so the answer cannot move between them.
     *
     * @param entity the block entity that declared it. The handle alone is not enough: a removed
     *     entity's handle can be reused, and its successor must not take this answer. The object is
     *     held until the answer is taken or replaced, which is at most one frame.
     */
    public static void keepBounds(long entityHandle, Object entity, GrugRenderBounds.Box union) {
        keptBounds = true;
        keptBoundsHandle = entityHandle;
        keptBoundsEntity = entity;
        keptBoundsUnion = union;
    }

    /**
     * Whether the frame pass about to run for {@code entity} can reuse the answer this frame's cull
     * kept, rather than asking {@code render_bounds()} again.
     *
     * <p>An answer kept for another entity is dropped here: the game asks one entity's cull
     * immediately before rendering that entity, so a kept answer belongs to the frame pass that
     * comes next, and a pass for a different entity declares its own. The entity is compared by
     * identity as well as by handle, because a removed entity's handle can be reused and the new
     * entity has declared nothing.
     */
    public static boolean hasKeptBounds(long entityHandle, Object entity) {
        if (keptBounds && keptBoundsHandle == entityHandle && keptBoundsEntity == entity) {
            return true;
        }
        clearKeptBounds();
        return false;
    }

    /**
     * Takes the union {@link #keepBounds} kept for the frame pass about to run, and forgets it, so
     * a later pass cannot draw inside a frame that has gone by.
     *
     * <p>Taking is separate from {@link #hasKeptBounds} so the caller can declare when nothing was
     * kept without handing this class a callback: the caller is what asks {@code render_bounds()},
     * and it does so only on the arm where no answer waits.
     *
     * @param entity the block entity the pass is for, which must be the instance that kept the
     *     answer. A reused handle therefore cannot take the dead entity's box even if the caller
     *     skipped {@link #hasKeptBounds}.
     */
    public static GrugRenderBounds.Box takeKeptBounds(Object entity) {
        if (!keptBounds || keptBoundsEntity != entity) {
            throw Grug.fatal(
                    "A kept render bounds answer was taken for another entity or while none was"
                            + " kept.");
        }
        GrugRenderBounds.Box union = keptBoundsUnion;
        clearKeptBounds();
        return union;
    }

    private static void clearKeptBounds() {
        keptBounds = false;
        keptBoundsHandle = 0;
        keptBoundsEntity = null;
        keptBoundsUnion = null;
    }

    /**
     * Closes a chunk pass and returns what the render function recorded, in the order it drew it.
     *
     * <p>Copies, so the geometry a loader is about to draw cannot be changed by the next pass, and
     * so that closing the pass does not hand out the live lists.
     */
    public static GrugGeometry close() {
        if (bounds) {
            throw Grug.fatal(
                    "A block entity render pass was closed as a chunk pass while it was a bounds"
                            + " pass.");
        }
        if (frame) {
            throw Grug.fatal(
                    "A block entity render pass was closed as a chunk pass while it was a frame"
                            + " pass.");
        }
        GrugGeometry geometry =
                new GrugGeometry(
                        new ArrayList<>(BOXES),
                        new ArrayList<>(QUADS),
                        new ArrayList<>(BLOCK_BOXES));
        finish();
        return geometry;
    }

    /**
     * Closes a frame pass and returns the draws it recorded, in the order it drew them.
     *
     * <p>Copies for the same reason as {@link #close()}.
     */
    public static GrugFrameGeometry closeFrame() {
        if (bounds) {
            throw Grug.fatal(
                    "A block entity render pass was closed as a frame pass while it was a bounds"
                            + " pass.");
        }
        if (!frame) {
            throw Grug.fatal(
                    "A block entity render pass was closed as a frame pass while it was a chunk"
                            + " pass.");
        }
        GrugFrameGeometry geometry = new GrugFrameGeometry(new ArrayList<>(FRAME_DRAWS));
        finish();
        return geometry;
    }

    private static void finish() {
        BOXES.clear();
        QUADS.clear();
        BLOCK_BOXES.clear();
        FRAME_DRAWS.clear();
        frameCubes = 0;
        frame = false;
        bounds = false;
        hasBounds = false;
        context = null;
        boundsContext = null;
        partialTick = 0.0;
        cameraYaw = 0.0;
        open = false;
    }

    /** Gives the models the open pass draws from now on another texture for a variable. */
    private static boolean viewerAsked;

    /** Records that the open pass's export asked who is looking. */
    public static void askViewer() {
        viewerAsked = true;
    }

    /** Whether the last pass asked who is looking, so its block is redrawn when that changes. */
    public static boolean viewerAsked() {
        return viewerAsked;
    }

    public static void setModelTexture(String key, String textureRef) {
        MODEL_TEXTURES.put(key, textureRef);
    }

    /** Draws the models the open pass draws from now on at full brightness, or stops. */
    public static void setFullBright(boolean full) {
        fullBright = full;
    }

    /**
     * Reads the model at {@code modelPath} and records its faces turned about the block's centre,
     * about z first, then y, then x, clockwise seen from the positive end of each axis, and moved
     * by the offsets. See {@link GrugQuad#turned}. The turned faces land in the chunk's geometry.
     *
     * @return null when the faces were recorded, or what stopped them, which the caller reports. An
     *     angle that is not a multiple of 90 degrees is refused, since a face cannot be turned by
     *     less than a quarter turn without leaving the block's grid.
     */
    public static String recordModel(
            File modsDir,
            String modelPath,
            double xDegrees,
            double yDegrees,
            double zDegrees,
            double dx,
            double dy,
            double dz) {
        if (!open || frame) {
            return "It can only be called while a block entity's render() is drawing.";
        }
        String problem = modelProblem(xDegrees, yDegrees, zDegrees, dx, dy, dz);
        if (problem != null) {
            return problem;
        }
        try {
            for (GrugQuad quad : GrugModels.load(modsDir, modelPath)) {
                QUADS.add(
                        quad.dressed(MODEL_TEXTURES, fullBright)
                                .turned(
                                        (int) (xDegrees / 90),
                                        (int) (yDegrees / 90),
                                        (int) (zDegrees / 90))
                                .moved(dx, dy, dz));
            }
            return null;
        } catch (GrugModels.Defect defect) {
            return defect.getMessage();
        }
    }

    /**
     * Reads the model at {@code modelPath} and records its faces for the frame pass to draw every
     * frame. The faces are turned the same way as {@link #recordModel}'s, but the offsets are kept
     * apart from the corners rather than added to them, because a loader places the whole model
     * where the reference translates its matrix, and a vertex near the block is what keeps the
     * rounding of an edge that moves every tick out of the picture.
     *
     * @return null when the faces were recorded, or what stopped them, which the caller reports.
     */
    public static String recordFrameModel(
            File modsDir,
            String modelPath,
            double xDegrees,
            double yDegrees,
            double zDegrees,
            double dx,
            double dy,
            double dz) {
        if (!isFrame()) {
            return "It can only be called while a block entity's render_frame() is drawing.";
        }
        String problem = modelProblem(xDegrees, yDegrees, zDegrees, dx, dy, dz);
        if (problem != null) {
            return problem;
        }
        try {
            List<GrugQuad> turned = new ArrayList<>();
            for (GrugQuad quad : GrugModels.loadFrame(modsDir, modelPath)) {
                turned.add(
                        quad.dressed(MODEL_TEXTURES, fullBright)
                                .turned(
                                        (int) (xDegrees / 90),
                                        (int) (yDegrees / 90),
                                        (int) (zDegrees / 90)));
            }
            FRAME_DRAWS.add(new GrugModelDraw(turned, dx, dy, dz));
            return null;
        } catch (GrugModels.Defect defect) {
            return defect.getMessage();
        }
    }

    /**
     * {@link #recordFrameModel} for any finite turns, which the frame pass can draw because it
     * lights nothing by the face's side.
     */
    static String recordTurnedFrameModel(
            File modsDir,
            String modelPath,
            double xDegrees,
            double yDegrees,
            double zDegrees,
            double dx,
            double dy,
            double dz) {
        if (!isFrame()) {
            return "It can only be called while a block entity's render_frame() is drawing.";
        }
        if (!(Double.isFinite(xDegrees) && Double.isFinite(yDegrees) && Double.isFinite(zDegrees))
                || !(Double.isFinite(dx) && Double.isFinite(dy) && Double.isFinite(dz))) {
            return "The angles and offsets have to be finite numbers.";
        }
        try {
            List<GrugQuad> turned = new ArrayList<>();
            for (GrugQuad quad : GrugModels.loadFrame(modsDir, modelPath)) {
                turned.add(
                        quad.dressed(MODEL_TEXTURES, fullBright)
                                .rotated(2, zDegrees)
                                .rotated(1, yDegrees)
                                .rotated(0, xDegrees));
            }
            FRAME_DRAWS.add(new GrugModelDraw(turned, dx, dy, dz));
            return null;
        } catch (GrugModels.Defect defect) {
            return defect.getMessage();
        }
    }

    /** A model spun about its vertical axis and then turned by whole quarter turns. */
    static String recordOrientedFrameModel(
            File modsDir, String modelPath, double spin, int[] turns) {
        if (!isFrame()) {
            return "It can only be called while a block entity's render_frame() is drawing.";
        }
        if (!Double.isFinite(spin)) {
            return "The spin has to be a finite number, but it was " + spin + ".";
        }
        try {
            List<GrugQuad> turned = new ArrayList<>();
            for (GrugQuad quad : GrugModels.loadFrame(modsDir, modelPath)) {
                turned.add(
                        quad.dressed(MODEL_TEXTURES, fullBright)
                                .rotated(1, spin)
                                .turned(turns[0], turns[1], turns[2]));
            }
            FRAME_DRAWS.add(new GrugModelDraw(turned, 0, 0, 0));
            return null;
        } catch (GrugModels.Defect defect) {
            return defect.getMessage();
        }
    }

    /** What is wrong with a draw_model call's numbers, or null when they can be drawn. */
    private static String modelProblem(
            double xDegrees, double yDegrees, double zDegrees, double dx, double dy, double dz) {
        if (!isQuarterTurns(xDegrees) || !isQuarterTurns(yDegrees) || !isQuarterTurns(zDegrees)) {
            return "The angles have to be multiples of 90 degrees, but they were "
                    + xDegrees
                    + ", "
                    + yDegrees
                    + " and "
                    + zDegrees
                    + ".";
        }
        if (!Double.isFinite(dx) || !Double.isFinite(dy) || !Double.isFinite(dz)) {
            return "The offsets have to be finite numbers, but they were "
                    + dx
                    + ", "
                    + dy
                    + " and "
                    + dz
                    + ".";
        }
        return null;
    }

    private static boolean isQuarterTurns(double degrees) {
        return degrees % 90.0 == 0.0 && Math.abs(degrees) < 1e6;
    }

    /**
     * Records one box.
     *
     * <p>A box whose far corner is nearer than its near corner is refused rather than drawn,
     * because nothing else would say so. The engine reads the shape as it stands and builds each
     * face quad straight from it, so on a reversed axis the four faces that span it come out wound
     * backwards and back-face culling discards them, while the two faces at its ends survive at
     * swapped depths. The author asked for a box and gets two loose faces where the other four used
     * to be: visibly wrong, and undiagnosed, since the caller's report of a pass that drew nothing
     * cannot catch it either, a reversed box being a box and the pass having recorded something.
     *
     * @return false when there is no open chunk pass, or when the box is the wrong way round. The
     *     caller reports that rather than this class, and nothing is recorded either way. Refusing
     *     does not silence the caller's other report: a pass whose only box was refused records
     *     nothing, so the author reads about the refusal and about the empty result, and both are
     *     true.
     */
    /** Records a box drawn with another block's textures, under {@link #record}'s rules. */
    public static boolean recordBlockBox(
            Object block,
            int damage,
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2) {
        GrugBox box = new GrugBox(x1, y1, z1, x2, y2, z2);
        if (!open || frame || !isOrdered(box)) {
            return false;
        }
        BLOCK_BOXES.add(new GrugBlockBox(block, damage, box));
        return true;
    }

    /** Records a textured square for the chunk's geometry, and answers false outside one. */
    public static boolean recordDecal(
            String texture,
            int face,
            double u,
            double v,
            double half,
            double inset,
            int rgb,
            boolean glowing) {
        if (!open || frame || bounds) {
            return false;
        }
        QUADS.add(
                GrugModels.decal(texture, face, u, v, half, inset)
                        .tinted(rgb, glowing || fullBright));
        return true;
    }

    public static boolean record(double x1, double y1, double z1, double x2, double y2, double z2) {
        if (!open || frame) {
            return false;
        }

        GrugBox box = new GrugBox(x1, y1, z1, x2, y2, z2);
        if (!isOrdered(box)) {
            return false;
        }

        BOXES.add(box);
        return true;
    }

    /**
     * Records one stack for the frame pass to draw.
     *
     * @return false when no frame pass is open. The caller reports that rather than this class, so
     *     the message names the call and where it is legal.
     */
    public static boolean recordItem(
            Object item, int damage, int count, double x, double y, double z) {
        if (!isFrame()) {
            return false;
        }

        FRAME_DRAWS.add(new GrugItemDraw(item, damage, count, x, y, z));
        return true;
    }

    /** Records an icon or a line of text on a block face for the frame pass. */
    static void recordFace(GrugFaceDraw draw) {
        FRAME_DRAWS.add(draw);
    }

    /**
     * Records a liquid's still texture on one box for the frame pass to draw.
     *
     * @return null when the box was recorded, or what stopped it, which the caller reports.
     */
    public static String recordLiquid(
            String liquid, double x1, double y1, double z1, double x2, double y2, double z2) {
        if (!isFrame()) {
            return "It can only be called while a block entity's render_frame() is drawing.";
        }
        GrugBox box = new GrugBox(x1, y1, z1, x2, y2, z2);
        if (!cornersFinite(x1, y1, z1, x2, y2, z2)) {
            return "The box was not recorded. Its corners have to be finite numbers.";
        }
        if (!isOrdered(box)) {
            return "The box was not recorded. Its corners have to be the right way round: the"
                    + " first of each pair is the near corner and must be no greater than the"
                    + " second, so draw_liquid(..., 0, 0, 0, 1, 1, 1) and not"
                    + " draw_liquid(..., 1, 0, 0, 0, 1, 1).";
        }
        FRAME_DRAWS.add(new GrugLiquidDraw(liquid, x1, y1, z1, x2, y2, z2));
        return null;
    }

    /**
     * Records a box drawn with one of the mod's own textures for the frame pass to draw.
     *
     * <p>A box whose corners are the wrong way round is refused and the pair that is wrong is
     * named, for the reason {@link #record} gives. A box with no extent on an axis is accepted: a
     * plate is a shape, and a loader's cube loop draws nothing for that axis rather than a face
     * grug chose. A box covering more than {@link GrugBoxDraw#MAX_CUBES} unit cubes is refused,
     * because a loader draws the box one cube at a time on every frame and an unbounded product
     * would stall the client; the limit is 16 blocks on each axis. A call that would carry the
     * whole frame past {@link #MAX_FRAME_CUBES} is refused for the same reason, since a script can
     * record many calls in one pass.
     *
     * @return null when the box was recorded, or what stopped it, which the caller reports.
     */
    public static String recordBox(
            String texture, double x1, double y1, double z1, double x2, double y2, double z2) {
        if (!isFrame()) {
            return "It can only be called while a block entity's render_frame() is drawing.";
        }
        String problem = cornerProblem(x1, y1, z1, x2, y2, z2);
        if (problem != null) {
            return "The box was not recorded. " + problem;
        }
        GrugBoxDraw draw = new GrugBoxDraw(texture, x1, y1, z1, x2, y2, z2);
        long cubeCount = draw.cubeCount();
        if (cubeCount > GrugBoxDraw.MAX_CUBES) {
            if (cubeCount == Long.MAX_VALUE) {
                return "The box was not recorded. It covers more unit cubes than the "
                        + GrugBoxDraw.MAX_CUBES
                        + " a draw_box call may cover, which is 16 by 16 by 16 cubes.";
            }
            return "The box was not recorded. It covers "
                    + cubeCount
                    + " unit cubes, and a draw_box call may cover at most "
                    + GrugBoxDraw.MAX_CUBES
                    + ", which is 16 by 16 by 16 cubes.";
        }
        if (frameCubes + cubeCount > MAX_FRAME_CUBES) {
            return "The box was not recorded. This render_frame() has already covered "
                    + frameCubes
                    + " unit cubes, and a frame may cover at most "
                    + MAX_FRAME_CUBES
                    + " in all, because every loader draws a box one cube at a time on every"
                    + " frame.";
        }
        frameCubes += cubeCount;
        FRAME_DRAWS.add(draw);
        return null;
    }

    /** What is wrong with a box's corners, or null when it can be drawn. */
    private static String cornerProblem(
            double x1, double y1, double z1, double x2, double y2, double z2) {
        if (!cornersFinite(x1, y1, z1, x2, y2, z2)) {
            // A NaN fails every order comparison, and an infinite corner can satisfy one, so the
            // order check alone would record a shape no mesh can hold. Refuse it by its own name.
            return "Its corners have to be finite numbers, and were "
                    + x1
                    + ", "
                    + y1
                    + ", "
                    + z1
                    + ", "
                    + x2
                    + ", "
                    + y2
                    + ", "
                    + z2
                    + ".";
        }
        if (x1 > x2) return "x1 has to be at most x2, and " + x1 + " is past " + x2 + ".";
        if (y1 > y2) return "y1 has to be at most y2, and " + y1 + " is past " + y2 + ".";
        if (z1 > z2) return "z1 has to be at most z2, and " + z1 + " is past " + z2 + ".";
        return null;
    }

    /**
     * Whether a box's corners are the right way round, which is what makes it a box.
     *
     * <p>The first of each pair is the near corner and has to be no greater than the second.
     *
     * <p>The range is deliberately not part of this. The game draws a box reaching past its block
     * unclipped, so an author gets the arithmetic they wrote rather than a shape grug chose, which
     * is the one thing this API never does. Zero thickness on an axis is not a mistake either: a
     * plate is a shape, and this rule is about which corner comes first, not about how far apart
     * the two are. A corner that is not a finite number is refused, because no mesh holds one and
     * an infinite pair can pass the order check.
     */
    public static boolean isOrdered(GrugBox box) {
        return cornersFinite(box.x1(), box.y1(), box.z1(), box.x2(), box.y2(), box.z2())
                && box.x1() <= box.x2()
                && box.y1() <= box.y2()
                && box.z1() <= box.z2();
    }

    /** Whether every corner is a finite number, which no mesh can hold otherwise. */
    private static boolean cornersFinite(
            double x1, double y1, double z1, double x2, double y2, double z2) {
        return Double.isFinite(x1)
                && Double.isFinite(y1)
                && Double.isFinite(z1)
                && Double.isFinite(x2)
                && Double.isFinite(y2)
                && Double.isFinite(z2);
    }

    /**
     * The boxes recorded so far, in the order they were drawn.
     *
     * <p>What a loader draws, and what a shape is built from one box at a time.
     */
    public static List<GrugBox> recorded() {
        return Collections.unmodifiableList(new ArrayList<>(BOXES));
    }
}
