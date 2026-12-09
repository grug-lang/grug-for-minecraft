package net.grug.minecraft.core.grir;

/**
 * One class file compiled from one {@code .grir} file: its name and its bytes, before anything has
 * defined it. Keeping the two together lets a caller read the bytes back, and lets a later phase
 * cache them for a hot reload without recompiling.
 */
public final class GrirCompiled {
    private final String binaryName;
    private final byte[] bytes;

    GrirCompiled(String binaryName, byte[] bytes) {
        this.binaryName = binaryName;
        this.bytes = bytes;
    }

    /**
     * The binary name of the class, such as {@code
     * grir_ok_fibonacci_expected_grir_9ab6a086b960ecd3}.
     */
    public String binaryName() {
        return binaryName;
    }

    /** The class file, ready for {@link GrirClassLoader#define}. */
    public byte[] bytes() {
        return bytes;
    }
}
