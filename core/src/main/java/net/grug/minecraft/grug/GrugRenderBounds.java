package net.grug.minecraft.grug;

/**
 * Whether a block entity's declared render volume can be seen, as one pure function over the
 * frame's clipping planes and a box.
 *
 * <p>A loader hands the volume its block entity's {@code render_bounds()} declared to this function
 * with the six planes its own frustum holds, and runs {@code render_frame()} only when this answers
 * true. That is what lets a frame pass draw while any part of its declared volume is in view, not
 * only while the block that draws it is: a camera inside a marked area sees the box even though the
 * mark that draws it stands behind the camera, which is the whole point of the declaration.
 *
 * <p>The planes are in eye space, which is what every version's frustum holds: a point {@code p} is
 * inside a plane when {@code nx * (p.x - eye.x) + ny * (p.y - eye.y) + nz * (p.z - eye.z) + d >=
 * 0}. A loader with camera-relative planes passes the eye it read them at, which is zero for a
 * frustum computed from the view matrix. The box is in the coordinates the caller read, so a
 * world-space box is tested against the camera position and a camera-relative one against zero.
 *
 * <p>Each plane is tested at its p-vertex, the box corner farthest along that plane's normal: when
 * even that corner is outside, every point of the box is, and the box cannot be seen. A box that is
 * the wrong way round on any axis has no inside to test, and a box with a corner that is not finite
 * is not a volume, so both answer false rather than a guess.
 */
public final class GrugRenderBounds {

    @GrugGenerated("utility class: never instantiated")
    private GrugRenderBounds() {}

    /**
     * One axis-aligned volume, in the coordinates its loader reads it in.
     *
     * <p>The near corner is the smaller of each pair, and a box whose corners coincide on an axis
     * is a plate or a line rather than an empty box: the game draws one, so it is tested like any
     * other volume. A pair the wrong way round is not a box the game could have drawn, and answers
     * {@link #isEmpty()}.
     */
    public static final class Box {
        public final double x1;
        public final double y1;
        public final double z1;
        public final double x2;
        public final double y2;
        public final double z2;

        public Box(double x1, double y1, double z1, double x2, double y2, double z2) {
            this.x1 = x1;
            this.y1 = y1;
            this.z1 = z1;
            this.x2 = x2;
            this.y2 = y2;
            this.z2 = z2;
        }

        /**
         * Whether this has no inside: a pair the wrong way round, or a corner that is not finite,
         * which no comparison can order.
         */
        public boolean isEmpty() {
            return !(x1 <= x2 && y1 <= y2 && z1 <= z2)
                    || !Double.isFinite(x1)
                    || !Double.isFinite(y1)
                    || !Double.isFinite(z1)
                    || !Double.isFinite(x2)
                    || !Double.isFinite(y2)
                    || !Double.isFinite(z2);
        }

        /**
         * This box moved by the offsets, which is how a union declared in a block's own coordinates
         * becomes the volume the loader tests in the world.
         */
        public Box moved(double dx, double dy, double dz) {
            return new Box(x1 + dx, y1 + dy, z1 + dz, x2 + dx, y2 + dy, z2 + dz);
        }
    }

    /**
     * The frame's view: the planes its frustum holds and the eye they were computed at.
     *
     * <p>This is what the renderer reads, passed on unchanged so the decision is the same in core
     * as it would be in the loader. A loader without a camera passes {@link #EVERYTHING}, which
     * puts every volume in view; only a test host has nothing to draw from.
     */
    public static final class View {
        /** The view of a host with no camera, in which every volume counts as in view. */
        public static final View EVERYTHING = new View(null, 0.0, 0.0, 0.0);

        private final float[][] planes;
        private final double eyeX;
        private final double eyeY;
        private final double eyeZ;

        /**
         * @param planes six or more rows of {@code nx, ny, nz, d}, or null for a view with no
         *     planes, in which nothing is culled
         * @param eyeX the camera position the planes were computed at
         */
        public View(float[][] planes, double eyeX, double eyeY, double eyeZ) {
            this.planes = planes;
            this.eyeX = eyeX;
            this.eyeY = eyeY;
            this.eyeZ = eyeZ;
        }
    }

    /**
     * Whether any part of {@code box} is inside every plane of {@code view}.
     *
     * <p>A view without planes culls nothing, which is what a host with no camera sees.
     */
    public static boolean visible(View view, Box box) {
        return view == null
                ? visible((float[][]) null, 0.0, 0.0, 0.0, box)
                : visible(view.planes, view.eyeX, view.eyeY, view.eyeZ, box);
    }

    /**
     * Whether any part of {@code box} is inside every plane.
     *
     * <p>{@code planes} holds six or more rows of {@code nx, ny, nz, d}, in the order the version's
     * frustum holds them; a row past the sixth is tested too, so a loader that knows more planes
     * gets their benefit. A null {@code planes} culls nothing, which is the view of a host with no
     * camera.
     */
    public static boolean visible(
            float[][] planes, double eyeX, double eyeY, double eyeZ, Box box) {
        if (box.isEmpty()) {
            return false;
        }
        if (planes == null) {
            return true;
        }

        // The camera position only moves the box into the planes' space, so it is spent once here
        // rather than once per plane.
        double x1 = box.x1 - eyeX;
        double y1 = box.y1 - eyeY;
        double z1 = box.z1 - eyeZ;
        double x2 = box.x2 - eyeX;
        double y2 = box.y2 - eyeY;
        double z2 = box.z2 - eyeZ;

        for (float[] plane : planes) {
            double nx = plane[0];
            double ny = plane[1];
            double nz = plane[2];
            // The p-vertex: the corner farthest along this plane's normal. When it is behind the
            // plane the whole box is, since every other corner is no farther along.
            double px = nx >= 0 ? x2 : x1;
            double py = ny >= 0 ? y2 : y1;
            double pz = nz >= 0 ? z2 : z1;
            if (nx * px + ny * py + nz * pz + plane[3] < 0) {
                return false;
            }
        }
        return true;
    }
}
