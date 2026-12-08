package net.grug.minecraft.core.grir;

/**
 * A class loader that defines a class from bytes, which is the only way to hand the JVM a class it
 * cannot fetch from a file. The parent is the loader that holds the host functions the generated
 * class calls, so a test passes the loader that holds its stubs and the game will pass its own.
 */
public final class GrirClassLoader extends ClassLoader {
    public GrirClassLoader(ClassLoader parent) {
        super(parent);
    }

    /**
     * Defines {@code binaryName} from {@code bytes}, which must have been compiled for that name.
     */
    public Class<?> define(String binaryName, byte[] bytes) {
        return defineClass(binaryName, bytes, 0, bytes.length);
    }
}
