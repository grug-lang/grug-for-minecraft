import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Hooks Forge Mod Loader into the vanilla 1.2.5 dedicated server, in searge names.
 *
 * <p>FML ships its server hooks as source patches against a Fernflower decompile, and this build
 * never decompiles the server (the client's MCP snapshot already holds a compiled client, but the
 * server was never built). The few calls those patches add to {@code MinecraftServer} are inserted
 * into the bytecode here instead, at the same places:
 *
 * <ul>
 *   <li>{@code FMLServerHandler.onPreLoad(this)} right after the "Starting minecraft server
 *       version" line of {@code startServer}, which finds and loads every mod;
 *   <li>{@code FMLServerHandler.onLoadComplete()} just before the server builds its {@code
 *       ServerConfigurationManager}, which initialises them;
 *   <li>{@code rescheduleTicks()} then {@code onPreServerTick()} and {@code onPostServerTick()}
 *       around the per-tick method.
 * </ul>
 *
 * <p>FML's patches also add a few public methods to vanilla classes, which FML's own sources call
 * (the registration tables a mod's {@code registerTileEntity} and {@code registerEntityID} reach,
 * {@code StatBase.getName}, the language getters). Those are added here as forwarders to the
 * private members the patches forwarded to. {@code WorldType.addNewBiome} and {@code removeBiome}
 * are empty: the patched world type keeps a biome array that the vanilla server's does not have,
 * and nothing here adds a biome.
 *
 * <p>The other FML server patches (login and packet handling, spawn tables, and so on) are for
 * features a mod using them needs; nothing here reaches them.
 *
 * <p>The joined client's dimension travel is tolerated too: a client that replaces its player at
 * the new level's world spawn after it answered the destination position would be kicked for moving
 * too quickly, so a far move after a test travel is answered with the destination again until the
 * client's moves are inside the limit, with a small budget after which the game's own kick happens,
 * and only the test's travel arms it (#2241). See {@link #tolerateDimensionMove(Map)}.
 *
 * <p>Usage: PatchServer &lt;in.jar&gt; &lt;out.jar&gt;, both in searge names.
 */
public final class PatchServer {

    private static final String SERVER = "net/minecraft/server/MinecraftServer";
    private static final String HANDLER = "cpw/mods/fml/server/FMLServerHandler";
    private static final String START = "func_6008_d";
    private static final String TICK = "func_6018_h";
    private static final String STARTING = "Starting minecraft server version 1.2.5";
    private static final String MANAGER = "net/minecraft/src/ServerConfigurationManager";
    private static final int TRAVEL_MOVES = 20;
    private static final int TRAVEL_CALM = 20;
    private static final String MOVE_ARMING = "net/grug/minecraft/forge125/GrugDimensionMoveArming";

    public static void main(String[] args) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(args[0]))) {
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
        String target = SERVER + ".class";
        byte[] original = entries.get(target);
        if (original == null) {
            throw new IllegalStateException("No " + target + " in " + args[0]);
        }
        entries.put(target, patch(original));
        addForwarders(entries);
        tolerateDimensionMove(entries);
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(args[1]))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
    }

    private static void addForwarders(Map<String, byte[]> entries) {
        String src = "net/minecraft/src/";
        String cls = "Ljava/lang/Class;";
        String str = "Ljava/lang/String;";
        // StatBase.getName(): the stat's name field.
        edit(
                entries,
                src + "StatBase",
                node -> {
                    InsnList code = new InsnList();
                    code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    code.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "field_25062_e", str));
                    code.add(new InsnNode(Opcodes.ARETURN));
                    add(node, Opcodes.ACC_PUBLIC, "getName", "()" + str, code);
                });
        edit(
                entries,
                src + "StringTranslate",
                node -> {
                    InsnList language = new InsnList();
                    language.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    language.add(
                            new FieldInsnNode(Opcodes.GETFIELD, node.name, "field_44012_d", str));
                    language.add(new InsnNode(Opcodes.ARETURN));
                    add(node, Opcodes.ACC_PUBLIC, "getCurrentLanguage", "()" + str, language);
                    InsnList table = new InsnList();
                    table.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    table.add(
                            new FieldInsnNode(
                                    Opcodes.GETFIELD,
                                    node.name,
                                    "field_25081_b",
                                    "Ljava/util/Properties;"));
                    table.add(new InsnNode(Opcodes.ARETURN));
                    add(
                            node,
                            Opcodes.ACC_PUBLIC,
                            "getCurrentLanguageTable",
                            "()Ljava/util/Properties;",
                            table);
                });
        edit(
                entries,
                src + "TileEntity",
                node -> {
                    InsnList code = new InsnList();
                    code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    code.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    code.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    node.name,
                                    "func_187_a",
                                    "(" + cls + str + ")V",
                                    false));
                    code.add(new InsnNode(Opcodes.RETURN));
                    add(
                            node,
                            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                            "addNewTileEntityMapping",
                            "(" + cls + str + ")V",
                            code);
                });
        edit(
                entries,
                src + "EntityList",
                node -> {
                    InsnList plain = new InsnList();
                    plain.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    plain.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    plain.add(new VarInsnNode(Opcodes.ILOAD, 2));
                    plain.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    node.name,
                                    "func_563_a",
                                    "(" + cls + str + "I)V",
                                    false));
                    plain.add(new InsnNode(Opcodes.RETURN));
                    add(
                            node,
                            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                            "addNewEntityListMapping",
                            "(" + cls + str + "I)V",
                            plain);
                    InsnList egg = new InsnList();
                    egg.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    egg.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    for (int i = 2; i <= 4; i++) {
                        egg.add(new VarInsnNode(Opcodes.ILOAD, i));
                    }
                    egg.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    node.name,
                                    "func_46122_a",
                                    "(" + cls + str + "III)V",
                                    false));
                    egg.add(new InsnNode(Opcodes.RETURN));
                    add(
                            node,
                            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                            "addNewEntityListMapping",
                            "(" + cls + str + "III)V",
                            egg);
                    InsnList map = new InsnList();
                    map.add(
                            new FieldInsnNode(
                                    Opcodes.GETSTATIC,
                                    node.name,
                                    "field_849_a",
                                    "Ljava/util/Map;"));
                    map.add(new InsnNode(Opcodes.ARETURN));
                    add(
                            node,
                            Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                            "getEntityToClassMapping",
                            "()Ljava/util/Map;",
                            map);
                    // The vanilla field is a raw Map, and FML's source reads it as a Map of
                    // classes.
                    ((MethodNode) node.methods.get(node.methods.size() - 1)).signature =
                            "()Ljava/util/Map<Ljava/lang/String;Ljava/lang/Class<+L"
                                    + src
                                    + "Entity;>;>;";
                });
        edit(
                entries,
                src + "WorldType",
                node -> {
                    String biome = "(L" + src + "BiomeGenBase;)V";
                    for (String name : new String[] {"addNewBiome", "removeBiome"}) {
                        InsnList code = new InsnList();
                        code.add(new InsnNode(Opcodes.RETURN));
                        add(node, Opcodes.ACC_PUBLIC, name, biome, code);
                    }
                });
    }

    /**
     * Tolerates the client position a dimension travel of the joined client leaves behind.
     *
     * <p>{@code ServerConfigurationManager.sendPlayerToOtherDimension} (searge {@code
     * func_28168_f}) sends a respawn packet and then the destination position. The joined client
     * reads the respawn first, replaces its player at the new level's world spawn and reports that
     * position every tick. Those moves are farther than the ten-block limit from the connection's
     * last position, and a run slow enough to keep them in flight past the teleport's answer read
     * the burst as a hack and kicked the test player (#2241).
     *
     * <p>{@code NetServerHandler.handleFlying} (searge {@code func_18_a}) now answers, rather than
     * kicks for, a move over the limit while a travel is armed, with the same {@code teleportTo}
     * the vanilla resync uses: the destination goes to the client again and the method returns.
     * Each queued spawn move therefore gets the destination, so the burst converges instead of
     * being swallowed. The arming lasts at most {@value #TRAVEL_MOVES} answered moves, after which
     * the game's own kick happens, and {@value #TRAVEL_CALM} in-limit moves in a row disarm it,
     * whether or not a far move was answered. A far move resets that run. The answer to the
     * travel's own teleport is itself an in-limit move, and a racing client's queued spawn moves
     * follow it, so a single in-limit move cannot end the travel. The first answered move per
     * travel logs one line, so a run's log shows this branch ran.
     *
     * <p>Only a test travel arms it. {@code Grug125ServerAdapter.setDimensionForTest} calls the
     * injected {@code grugArmDimensionTravel} on the player's handler immediately before the
     * server's travel, and no other path sets the field, so a normal client's distance check is
     * unchanged and a portal travel never sees the tolerance.
     */
    private static void tolerateDimensionMove(Map<String, byte[]> entries) {
        String src = "net/minecraft/src/";
        String handler = src + "NetServerHandler";
        String entity = src + "Entity";
        String player = src + "EntityPlayerMP";
        String state = "grugDimensionMove";
        String budget = "grugDimensionMoves";
        String calm = "grugDimensionCalm";
        String arm = "grugArmDimensionTravel";
        edit(
                entries,
                handler,
                node -> {
                    node.interfaces.add(MOVE_ARMING);
                    node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, state, "I", null, null));
                    node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, budget, "I", null, null));
                    node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, calm, "I", null, null));
                    InsnList set = new InsnList();
                    set.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    set.add(new InsnNode(Opcodes.ICONST_1));
                    set.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, state, "I"));
                    set.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    set.add(new IntInsnNode(Opcodes.BIPUSH, TRAVEL_MOVES));
                    set.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, budget, "I"));
                    set.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    set.add(new InsnNode(Opcodes.ICONST_0));
                    set.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, calm, "I"));
                    set.add(new InsnNode(Opcodes.RETURN));
                    add(node, Opcodes.ACC_PUBLIC, arm, "()V", set);

                    MethodNode flying =
                            find(node, "func_18_a", "(L" + src + "Packet10Flying;)V", handler);
                    JumpInsnNode limit = null;
                    for (AbstractInsnNode i = flying.instructions.getFirst();
                            i != null;
                            i = i.getNext()) {
                        if (i instanceof LdcInsnNode && ((LdcInsnNode) i).cst.equals(100.0d)) {
                            AbstractInsnNode compare = nextOpcode(i);
                            AbstractInsnNode jump = compare == null ? null : nextOpcode(compare);
                            if (compare == null
                                    || (compare.getOpcode() != Opcodes.DCMPL
                                            && compare.getOpcode() != Opcodes.DCMPG)
                                    || !(jump instanceof JumpInsnNode)
                                    || jump.getOpcode() != Opcodes.IFLE) {
                                throw new IllegalStateException(
                                        handler + "." + flying.name + " no longer tests 100.0");
                            }
                            limit = (JumpInsnNode) jump;
                            break;
                        }
                    }
                    if (limit == null) {
                        throw new IllegalStateException(
                                handler + "." + flying.name + " no longer tests 100.0");
                    }

                    // A move that would drop the test player under the height the run holds is
                    // answered with the seat before the game applies it, so the fall the packet
                    // would book is never booked (#2516). The game books that fall from the
                    // packet's own Y on the move that reaches func_9153_b below, after the run's
                    // per-tick hold has already run, so the answer has to come first: the call
                    // returns whether it answered, and the method then returns without applying
                    // the packet or reaching func_9153_b.
                    MethodInsnNode move = null;
                    for (AbstractInsnNode i = flying.instructions.getFirst();
                            i != null;
                            i = i.getNext()) {
                        if (i instanceof MethodInsnNode) {
                            MethodInsnNode call = (MethodInsnNode) i;
                            if (call.getOpcode() == Opcodes.INVOKEVIRTUAL
                                    && call.owner.equals(player)
                                    && call.name.equals("func_6095_b")
                                    && call.desc.equals("(DDDFF)V")) {
                                move = call;
                            }
                        }
                    }
                    if (move == null) {
                        throw new IllegalStateException(
                                handler
                                        + "."
                                        + flying.name
                                        + " no longer applies the packet's move");
                    }
                    // The call's arguments are already on the stack, so the answer goes in front
                    // of them, where the stack is empty and each branch of it is well formed.
                    AbstractInsnNode moveStart = move;
                    while (moveStart.getPrevious() != null) {
                        int opcode = moveStart.getPrevious().getOpcode();
                        boolean argument =
                                opcode == Opcodes.ALOAD
                                        || opcode == Opcodes.DLOAD
                                        || opcode == Opcodes.FLOAD
                                        || (moveStart.getPrevious() instanceof FieldInsnNode
                                                && ((FieldInsnNode) moveStart.getPrevious())
                                                        .name.equals("field_16_e"));
                        if (!argument) {
                            break;
                        }
                        moveStart = moveStart.getPrevious();
                    }
                    if (moveStart.getOpcode() != Opcodes.ALOAD
                            || !(moveStart.getNext() instanceof FieldInsnNode)
                            || !((FieldInsnNode) moveStart.getNext()).name.equals("field_16_e")) {
                        throw new IllegalStateException(
                                handler
                                        + "."
                                        + flying.name
                                        + " no longer loads the packet's move arguments");
                    }
                    LabelNode applied = new LabelNode();
                    InsnList seat = new InsnList();
                    seat.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    seat.add(
                            new FieldInsnNode(
                                    Opcodes.GETFIELD, node.name, "field_16_e", "L" + player + ";"));
                    seat.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    seat.add(
                            new FieldInsnNode(
                                    Opcodes.GETFIELD, src + "Packet10Flying", "field_66_h", "Z"));
                    seat.add(new VarInsnNode(Opcodes.ALOAD, 1));
                    seat.add(
                            new FieldInsnNode(
                                    Opcodes.GETFIELD, src + "Packet10Flying", "field_72_b", "D"));
                    seat.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKESTATIC,
                                    "net/grug/minecraft/forge125/GrugServerRun",
                                    "answerMoveUnderHold",
                                    "(L" + player + ";ZD)Z",
                                    false));
                    seat.add(new JumpInsnNode(Opcodes.IFEQ, applied));
                    seat.add(new InsnNode(Opcodes.RETURN));
                    seat.add(applied);
                    flying.instructions.insertBefore(moveStart, seat);

                    // Inside the branch the limit took: a far move after a travel is answered
                    // with the destination, and the game's own kick is left for the budget's end.
                    LabelNode kick = new LabelNode();
                    LabelNode logged = new LabelNode();
                    InsnList drop = new InsnList();
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, state, "I"));
                    drop.add(new JumpInsnNode(Opcodes.IFEQ, kick));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, budget, "I"));
                    drop.add(new JumpInsnNode(Opcodes.IFLE, kick));
                    // One line per travel, in the leg's log, so a run shows this branch ran.
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, state, "I"));
                    drop.add(new InsnNode(Opcodes.ICONST_1));
                    drop.add(new JumpInsnNode(Opcodes.IF_ICMPNE, logged));
                    drop.add(
                            new FieldInsnNode(
                                    Opcodes.GETSTATIC,
                                    node.name,
                                    "field_20_a",
                                    "Ljava/util/logging/Logger;"));
                    drop.add(
                            new LdcInsnNode(
                                    "answered a move over the limit for a test dimension travel"
                                            + " (#2241)"));
                    drop.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKEVIRTUAL,
                                    "java/util/logging/Logger",
                                    "info",
                                    "(Ljava/lang/String;)V",
                                    false));
                    drop.add(logged);
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new InsnNode(Opcodes.DUP));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, budget, "I"));
                    drop.add(new InsnNode(Opcodes.ICONST_1));
                    drop.add(new InsnNode(Opcodes.ISUB));
                    drop.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, budget, "I"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new InsnNode(Opcodes.ICONST_2));
                    drop.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, state, "I"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new InsnNode(Opcodes.ICONST_0));
                    drop.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, calm, "I"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "field_9009_g", "D"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "field_9008_h", "D"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "field_9007_i", "D"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(
                            new FieldInsnNode(
                                    Opcodes.GETFIELD, node.name, "field_16_e", "L" + player + ";"));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, entity, "field_316_r", "F"));
                    drop.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    drop.add(
                            new FieldInsnNode(
                                    Opcodes.GETFIELD, node.name, "field_16_e", "L" + player + ";"));
                    drop.add(new FieldInsnNode(Opcodes.GETFIELD, entity, "field_315_s", "F"));
                    drop.add(
                            new MethodInsnNode(
                                    Opcodes.INVOKEVIRTUAL,
                                    node.name,
                                    "func_41_a",
                                    "(DDDFF)V",
                                    false));
                    drop.add(new InsnNode(Opcodes.RETURN));
                    drop.add(kick);
                    flying.instructions.insertBefore(nextOpcode(limit), drop);

                    // An in-limit move ends the travel after a run of them in a row. The first
                    // one after arming can be the answer to the travel's own teleport, and a
                    // racing client's queued spawn moves follow that answer, so a single in-limit
                    // move proves nothing; a far move resets the run, and a run of in-limit moves
                    // ends it. This also disarms a travel that never raced, so the tolerance
                    // cannot outlive it.
                    LabelNode inLimit = new LabelNode();
                    InsnList clear = new InsnList();
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, state, "I"));
                    clear.add(new JumpInsnNode(Opcodes.IFEQ, inLimit));
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new InsnNode(Opcodes.DUP));
                    clear.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, calm, "I"));
                    clear.add(new InsnNode(Opcodes.ICONST_1));
                    clear.add(new InsnNode(Opcodes.IADD));
                    clear.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, calm, "I"));
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, calm, "I"));
                    clear.add(new IntInsnNode(Opcodes.BIPUSH, TRAVEL_CALM));
                    clear.add(new JumpInsnNode(Opcodes.IF_ICMPLT, inLimit));
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new InsnNode(Opcodes.ICONST_0));
                    clear.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, state, "I"));
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new InsnNode(Opcodes.ICONST_0));
                    clear.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, budget, "I"));
                    clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    clear.add(new InsnNode(Opcodes.ICONST_0));
                    clear.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, calm, "I"));
                    clear.add(inLimit);
                    flying.instructions.insertBefore(limit.label.getNext(), clear);
                });
    }

    private static void edit(
            Map<String, byte[]> entries,
            String name,
            java.util.function.Consumer<ClassNode> change) {
        byte[] original = entries.get(name + ".class");
        if (original == null) {
            throw new IllegalStateException("No " + name + ".class in the server jar");
        }
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        change.accept(node);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        entries.put(name + ".class", writer.toByteArray());
    }

    private static void add(ClassNode node, int access, String name, String desc, InsnList code) {
        MethodNode method = new MethodNode(access, name, desc, null, null);
        method.instructions = code;
        node.methods.add(method);
    }

    private static byte[] patch(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        MethodNode start = find(node, START, "()Z");
        MethodNode tick = find(node, TICK, "()V");

        // After the info call that follows the "Starting minecraft server version" constant.
        AbstractInsnNode starting = null;
        for (AbstractInsnNode i = start.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof LdcInsnNode && STARTING.equals(((LdcInsnNode) i).cst)) {
                starting = i;
                break;
            }
        }
        if (starting == null) {
            throw new IllegalStateException(START + " never logs \"" + STARTING + "\"");
        }
        AbstractInsnNode info = starting.getNext();
        if (!(info instanceof MethodInsnNode) || !((MethodInsnNode) info).name.equals("info")) {
            throw new IllegalStateException(
                    START + " does not call info after \"" + STARTING + "\"");
        }
        InsnList preLoad = new InsnList();
        preLoad.add(
                new MethodInsnNode(
                        Opcodes.INVOKESTATIC, HANDLER, "instance", "()L" + HANDLER + ";", false));
        preLoad.add(new VarInsnNode(Opcodes.ALOAD, 0));
        preLoad.add(
                new MethodInsnNode(
                        Opcodes.INVOKEVIRTUAL, HANDLER, "onPreLoad", "(L" + SERVER + ";)V", false));
        start.instructions.insert(info, preLoad);

        // Before `new ServerConfigurationManager(this)`.
        AbstractInsnNode manager = null;
        for (AbstractInsnNode i = start.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i.getOpcode() == Opcodes.NEW && ((TypeInsnNode) i).desc.equals(MANAGER)) {
                manager = i;
                break;
            }
        }
        if (manager == null) {
            throw new IllegalStateException(START + " never creates a " + MANAGER);
        }
        start.instructions.insertBefore(manager, handlerCall("onLoadComplete"));

        tick.instructions.insert(handlerCall("onPreServerTick"));
        // FML's own patch schedules the tick handlers first; without it none is ever due.
        InsnList reschedule = new InsnList();
        reschedule.add(
                new MethodInsnNode(
                        Opcodes.INVOKESTATIC,
                        "cpw/mods/fml/common/FMLCommonHandler",
                        "instance",
                        "()Lcpw/mods/fml/common/FMLCommonHandler;",
                        false));
        reschedule.add(
                new MethodInsnNode(
                        Opcodes.INVOKEVIRTUAL,
                        "cpw/mods/fml/common/FMLCommonHandler",
                        "rescheduleTicks",
                        "()V",
                        false));
        tick.instructions.insert(reschedule);
        for (AbstractInsnNode i = tick.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i.getOpcode() == Opcodes.RETURN) {
                tick.instructions.insertBefore(i, handlerCall("onPostServerTick"));
            }
        }

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static InsnList handlerCall(String name) {
        InsnList list = new InsnList();
        list.add(
                new MethodInsnNode(
                        Opcodes.INVOKESTATIC, HANDLER, "instance", "()L" + HANDLER + ";", false));
        list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, HANDLER, name, "()V", false));
        return list;
    }

    /**
     * The next instruction that runs, skipping the line numbers and labels a decompiled method
     * carries.
     */
    private static AbstractInsnNode nextOpcode(AbstractInsnNode node) {
        AbstractInsnNode next = node.getNext();
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();
        }
        return next;
    }

    private static MethodNode find(ClassNode node, String name, String desc, String owner) {
        for (Object o : node.methods) {
            MethodNode method = (MethodNode) o;
            if (method.name.equals(name) && method.desc.equals(desc)) {
                return method;
            }
        }
        throw new IllegalStateException(owner + "." + name + desc + " not found");
    }

    private static MethodNode find(ClassNode node, String name, String desc) {
        for (Object o : node.methods) {
            MethodNode method = (MethodNode) o;
            if (method.name.equals(name) && method.desc.equals(desc)) {
                return method;
            }
        }
        throw new IllegalStateException(SERVER + "." + name + desc + " not found");
    }
}
