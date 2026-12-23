import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Patches the runtime so a test run can stop the world's random block ticks (#2252).
 *
 * <p>{@code World.tickBlocksAndAmbiance()V} samples three blocks in each random-ticking section of
 * every chunk in the player's vicinity. A grass spread or a decaying leaf there changes natural
 * terrain just outside a test room, and the chunks behind the room's wall are still inside the
 * camera's cull frustum, so each change marks a visible chunk dirty and a capture's world never
 * stops changing.
 *
 * <p>The loader's world is loaded by launchwrapper's parent loader and cannot see the mod's
 * classes, so, as {@code PatchWorldOverlay} does, the class gets a public static field holding a
 * {@link java.util.function.IntUnaryOperator} that both loaders can see. The loader sets it to
 * {@code GrugRandomTicks::samples} once, and the loop bound reads it instead of the constant 3. A
 * frozen run gets 0 and the loop does no work; a non-CI game gets 3, exactly as before. The
 * decision stays in core, where a unit test covers both answers, and the patched code adds no
 * branch of its own beyond the null guard every hook of this tool has.
 *
 * <p>The same tool patches the client's MCP-named runtime and the dedicated server's searge-named
 * jar, whose chunk tick has another name, so the method is found by the random-tick call it makes
 * rather than by its name.
 *
 * <p>The same pass also patches {@code EntityEnderman.teleportTo}, which 1.2.5 has no Forge event
 * for, so a test run can hold endermen where they are (#3091): a public static {@link
 * java.util.function.BooleanSupplier} field, which the loader sets to {@code
 * GrugEnderTeleports::hold}, makes the method answer false without moving.
 *
 * <p>Usage: PatchRandomTicks &lt;in.jar&gt; &lt;out.jar&gt;
 */
public final class PatchRandomTicks {

    private static final String WORLD = "net/minecraft/src/World";
    private static final String EXTENDED_BLOCK_STORAGE = "net/minecraft/src/ExtendedBlockStorage";

    /** The field the patched loop bound reads. */
    private static final String SAMPLES_FIELD = "grugRandomTickSamples";

    private static final String OPERATOR = "Ljava/util/function/IntUnaryOperator;";

    /** The client's MCP name and the server's searge name for {@code getNeedsRandomTick}. */
    private static final String[] RANDOM_TICK_MARKERS = {"getNeedsRandomTick", "func_48607_b"};

    private static final String ENDERMAN = "net/minecraft/src/EntityEnderman";

    /** The field the patched teleport asks. */
    private static final String HELD_FIELD = "grugTeleportHeld";

    private static final String SUPPLIER = "Ljava/util/function/BooleanSupplier;";

    public static void main(String[] args) throws IOException {
        File inJar = new File(args[0]);
        File outJar = new File(args[1]);

        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(inJar))) {
            ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = in.getNextEntry()) != null) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                int read;
                while ((read = in.read(buffer)) != -1) {
                    bytes.write(buffer, 0, read);
                }
                entries.put(entry.getName(), bytes.toByteArray());
            }
        }

        String entry = WORLD + ".class";
        byte[] original = entries.get(entry);
        if (original == null) {
            throw new IllegalStateException("No " + WORLD + " in the runtime jar");
        }
        entries.put(entry, patchWorld(original));

        String enderman = ENDERMAN + ".class";
        byte[] originalEnderman = entries.get(enderman);
        if (originalEnderman == null) {
            throw new IllegalStateException("No " + ENDERMAN + " in the runtime jar");
        }
        entries.put(enderman, patchEnderman(originalEnderman));

        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(outJar))) {
            for (Map.Entry<String, byte[]> patched : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(patched.getKey()));
                out.write(patched.getValue());
                out.closeEntry();
            }
        }
    }

    private static byte[] patchWorld(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, ClassReader.SKIP_FRAMES);
        node.fields.add(
                new FieldNode(
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                        SAMPLES_FIELD,
                        OPERATOR,
                        null,
                        null));

        MethodNode method = randomTickMethod(node);
        boolean patched = false;
        for (AbstractInsnNode instruction = method.instructions.getFirst();
                instruction != null;
                instruction = instruction.getNext()) {
            if (instruction.getOpcode() != Opcodes.ICONST_3) {
                continue;
            }
            AbstractInsnNode previous = instruction.getPrevious();
            AbstractInsnNode next = instruction.getNext();
            if (previous == null || previous.getOpcode() != Opcodes.ILOAD || next == null) {
                continue;
            }
            // The loop's own bound is the only constant 3 that a loop variable is compared
            // against; the other three are the updateLCG multiply's operand.
            if (next.getOpcode() != Opcodes.IF_ICMPGE && next.getOpcode() != Opcodes.IF_ICMPLT) {
                continue;
            }
            LabelNode normal = new LabelNode();
            LabelNode done = new LabelNode();
            InsnList replacement = new InsnList();
            replacement.add(new FieldInsnNode(Opcodes.GETSTATIC, WORLD, SAMPLES_FIELD, OPERATOR));
            replacement.add(new JumpInsnNode(Opcodes.IFNULL, normal));
            replacement.add(new FieldInsnNode(Opcodes.GETSTATIC, WORLD, SAMPLES_FIELD, OPERATOR));
            replacement.add(new InsnNode(Opcodes.ICONST_3));
            replacement.add(
                    new MethodInsnNode(
                            Opcodes.INVOKEINTERFACE,
                            "java/util/function/IntUnaryOperator",
                            "applyAsInt",
                            "(I)I",
                            true));
            replacement.add(new JumpInsnNode(Opcodes.GOTO, done));
            replacement.add(normal);
            replacement.add(new InsnNode(Opcodes.ICONST_3));
            replacement.add(done);
            method.instructions.insertBefore(instruction, replacement);
            method.instructions.remove(instruction);
            patched = true;
            break;
        }
        if (!patched) {
            throw new IllegalStateException(
                    "The random-tick pass in " + WORLD + " has no 3-sample loop");
        }
        return write(node);
    }

    private static byte[] patchEnderman(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, ClassReader.SKIP_FRAMES);
        node.fields.add(
                new FieldNode(
                        Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, HELD_FIELD, SUPPLIER, null, null));

        MethodNode method = teleportMethod(node);
        LabelNode move = new LabelNode();
        InsnList guard = new InsnList();
        guard.add(new FieldInsnNode(Opcodes.GETSTATIC, ENDERMAN, HELD_FIELD, SUPPLIER));
        guard.add(new JumpInsnNode(Opcodes.IFNULL, move));
        guard.add(new FieldInsnNode(Opcodes.GETSTATIC, ENDERMAN, HELD_FIELD, SUPPLIER));
        guard.add(
                new MethodInsnNode(
                        Opcodes.INVOKEINTERFACE,
                        "java/util/function/BooleanSupplier",
                        "getAsBoolean",
                        "()Z",
                        true));
        guard.add(new JumpInsnNode(Opcodes.IFEQ, move));
        guard.add(new InsnNode(Opcodes.ICONST_0));
        guard.add(new InsnNode(Opcodes.IRETURN));
        guard.add(move);
        method.instructions.insert(guard);
        return write(node);
    }

    /**
     * The one method every teleport ends in, found by the particle it spawns, since its name
     * differs between the client's MCP names and the server's searge names.
     */
    private static MethodNode teleportMethod(ClassNode node) {
        MethodNode found = null;
        for (Object methodObject : node.methods) {
            MethodNode method = (MethodNode) methodObject;
            if (!method.desc.equals("(DDD)Z")) {
                continue;
            }
            for (AbstractInsnNode instruction : method.instructions) {
                if (instruction instanceof LdcInsnNode
                        && "portal".equals(((LdcInsnNode) instruction).cst)) {
                    if (found != null && found != method) {
                        throw new IllegalStateException(ENDERMAN + " has two teleports");
                    }
                    found = method;
                }
            }
        }
        if (found == null) {
            throw new IllegalStateException(ENDERMAN + " has no teleport");
        }
        return found;
    }

    /** The one method that runs the random tick pass, which names its call into the section. */
    private static MethodNode randomTickMethod(ClassNode node) {
        MethodNode found = null;
        for (Object methodObject : node.methods) {
            MethodNode method = (MethodNode) methodObject;
            if (!callsRandomTickMarker(method)) {
                continue;
            }
            if (found != null) {
                throw new IllegalStateException(
                        WORLD
                                + " has two random-tick passes: "
                                + found.name
                                + " and "
                                + method.name);
            }
            found = method;
        }
        if (found == null) {
            throw new IllegalStateException(WORLD + " has no random-tick pass");
        }
        return found;
    }

    private static boolean callsRandomTickMarker(MethodNode method) {
        for (AbstractInsnNode instruction : method.instructions) {
            if (!(instruction instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) instruction;
            if (!call.owner.equals(EXTENDED_BLOCK_STORAGE)) {
                continue;
            }
            for (String marker : RANDOM_TICK_MARKERS) {
                if (call.name.equals(marker)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static byte[] write(ClassNode node) {
        ClassWriter writer =
                new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
                    @Override
                    protected String getCommonSuperClass(String type1, String type2) {
                        // The classes cannot be loaded here, and Object is always a valid answer.
                        return "java/lang/Object";
                    }
                };
        node.accept(writer);
        return writer.toByteArray();
    }

    private PatchRandomTicks() {}
}
