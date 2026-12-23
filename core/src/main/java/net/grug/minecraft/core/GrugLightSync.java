package net.grug.minecraft.core;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * The block light a test's room rebuild changed, and whether the client holds it yet.
 *
 * <p>Building the room clears the test area and puts the room back, which changes the block light
 * of every section it touches. On 1.20.6 the light is computed by the integrated server and the
 * client learns of it from a packet it reads on a later frame, so a settle answer built from the
 * client's queues alone can describe a client that has not been told about the rebuild yet: the
 * client's light still holds what the world was before it, and a capture that follows shows the
 * room meshed from that older light. The sections the build touched are therefore owed to the
 * client, and the world is not settled again until the client's block light for every one of them
 * is the simulated world's. See #686.
 *
 * <p>What the client owes is the simulated world's light as it is now, not the light the rebuild
 * asked for: the light engine's answer for a section is the truth, and a second change can land on
 * top of the first. So the expected side is read from the world at the moment of the question, the
 * way {@link GrugBlockSync} reads the block it is owed.
 *
 * <p>The comparison is also what catches a light packet that is in flight. Everything else in the
 * settle answer describes a queue, and a packet the client has not read is in no queue on either
 * side; a section whose light the world has and the client has not compares unequal until the
 * client has applied it, whatever the queues say.
 *
 * <p>The debt is not forgotten on the first answer that matches, because the light a rebuild sends
 * can arrive in more than one batch: the engine can publish a second one after the client has
 * caught up with the first, or a packet can still be on its way, and a debt cleared on that first
 * match would leave the room's light uncompared for every answer after it until the next rebuild.
 * The owed sections therefore stay compared until the client's light has been equal to the world's
 * and unchanged through {@link #STABLE_ANSWERS} fully settled answers in a row, and an answer in
 * which a section changed starts that run again.
 *
 * <p>A fully settled answer is the whole settle answer, not the light comparison alone: the caller
 * compares the light, then reads the server's queues, the hand and the client's frames, and reports
 * the rest with {@link #settledAnswer}. Counting the comparison on its own would advance the run on
 * the ten test ticks a frame can run, and the two idle frames a capture waits for would find the
 * debt already forgotten before the wait's own answers began. See #3061.
 */
public final class GrugLightSync {
    /**
     * How many fully settled answers in a row every owed section must hold the world's light
     * without the client's bytes changing before the debt is forgotten.
     *
     * <p>One answer is not the end of a rebuild's light: the light engine can publish a second
     * batch after the client has caught up with the first, and on 1.20.6 a section's packet is
     * applied on the client tick after the engine sends it, so a second batch or a late packet
     * lands a few answers after the match. A capture's own wait reads five fully settled answers in
     * a row before it captures (see {@code coverage_far_wall-Test.grug}), and all five of them have
     * to compare light, so the run has to be longer than five; eight leaves three answers for a
     * packet that is a few ticks behind. A wait that stops at its first true answer leaves the debt
     * for the next build, which owes the same room again and completes the run there; that is why a
     * run does not need to be longer, since it must not outlive the room it describes. See #3061.
     */
    static final int STABLE_ANSWERS = 8;

    /** One section's block light as 2048 bytes, or null when the level has none stored. */
    @FunctionalInterface
    public interface SectionLight {
        byte[] layerAt(int sectionX, int sectionY, int sectionZ);
    }

    /**
     * The sections a rebuild left light in, packed one per entry. A set rather than a range because
     * a loader with no separate copy of the world never owes anything, and a handful of sections
     * compared per tick is cheaper than the bookkeeping that would skip an unchanged rebuild.
     */
    private final Set<Long> owed = new LinkedHashSet<>();

    /**
     * The client's light for every owed section at the previous answer, so that an answer can tell
     * a section that changed again from one that held still. Only owed sections are kept and the
     * map is dropped with the debt, so a long run never accumulates a room's bytes per test, and a
     * section that keeps changing does not grow it beyond the boxes owed now.
     */
    private Map<Long, byte[]> clientBefore = new HashMap<>();

    /** Consecutive fully settled answers in which every owed section matched and held still. */
    private int stableAnswers;

    /**
     * Whether the comparison {@link #settled} just made matched and held still, so this answer can
     * count toward the run once {@link #settledAnswer} says the rest of it held too.
     */
    private boolean comparisonHoldsStill;

    /** The first section the last {@link #settled} found different, for a failure message. */
    private String difference = "none";

    /**
     * Records that the client has to hold the world's block light for every section the box covers
     * before the world is settled again.
     *
     * <p>Called on the thread that builds the room: the server thread on 1.20.6, and the client's
     * own on the loaders that share one world. The box is the one the light can change in, which is
     * the build's own box plus the block around it that the torches' light reaches.
     */
    public synchronized void oweBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        for (int sectionY = minY >> 4; sectionY <= maxY >> 4; sectionY++) {
            for (int sectionZ = minZ >> 4; sectionZ <= maxZ >> 4; sectionZ++) {
                for (int sectionX = minX >> 4; sectionX <= maxX >> 4; sectionX++) {
                    owed.add(pack(sectionX, sectionY, sectionZ));
                }
            }
        }
    }

    /**
     * The one client copy a run has, owed by the room build and read by the settle answer. Static
     * because exactly one client runs per process, the same way the loader that owns the settle
     * answer owns its single set of counted frames.
     */
    private static final GrugLightSync ROOM = new GrugLightSync();

    /**
     * Records that the running client owes the room build at this box its light. See {@link
     * #oweBox}.
     */
    public static void oweRoom(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        ROOM.oweBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /** The first section of the room the last comparison found different. See #3130. */
    public static String roomDifference() {
        return ROOM.difference();
    }

    /** The first section the last comparison found different, and how many levels differ. */
    private synchronized String difference() {
        return difference;
    }

    /** Whether the running client holds the world's light for the room build's sections. */
    public static boolean roomSettled(SectionLight simulated, SectionLight client) {
        return ROOM.settled(simulated, client);
    }

    /**
     * Completes the room's settle answer whose light {@link #roomSettled} just compared: the run of
     * fully settled answers advances only when the light matched, its bytes held still, and the
     * rest of the answer (the server's queues, the hand and the client's frames) held too. A false
     * here does not restart the run; only a light that differs or moves does. See {@link
     * #settledAnswer}.
     */
    public static void roomSettledAnswer(boolean restOfAnswerSettled) {
        ROOM.settledAnswer(restOfAnswerSettled);
    }

    /**
     * Forgets every section the room build owed, for a travel that leaves the world the room is in:
     * the client no longer holds that level, so it can never answer for those sections, and the
     * next rebuild in the level the player came back to owes its own. See #2158.
     */
    public static void forgetRoom() {
        ROOM.forgetAll();
    }

    /** Forgets the debt, for a travel that leaves the world the room is in. */
    public synchronized void forgetAll() {
        owed.clear();
        clientBefore.clear();
        stableAnswers = 0;
        comparisonHoldsStill = false;
    }

    /** How many sections the client is still owed, for a diagnostic line. */
    public static int pendingRoomSections() {
        return ROOM.pendingSections();
    }

    /** How many sections the client is still owed, for a diagnostic line. */
    public synchronized int pendingSections() {
        return owed.size();
    }

    /**
     * Whether the client holds the world's block light for every owed section.
     *
     * <p>Called on the server thread while it is free to tick, which is the test's own settle wait.
     * The world's side is read from the simulated world and the client's from the client's copy,
     * which the client thread writes. A read that races an update can therefore report the light
     * from before it, which makes this answer wait another tick; what is compared is the bytes each
     * side holds, so a section the client has not been sent yet compares unequal rather than
     * passing early. A section either side has no layer for is one at block light 0, which is why a
     * missing layer and an all-zero one are the same light.
     *
     * <p>A match does not forget the debt on its own, and this comparison alone does not advance
     * the run: the rebuild's light can arrive in a second batch after this one, or a packet that
     * copies the first can still be in flight, and the run counts only fully settled answers, which
     * the caller completes with {@link #settledAnswer} after the server's queues, the hand and the
     * client's frames are read. An answer in which a section differs, or in which the client's
     * bytes moved since the previous answer, starts that run again and answers false only in the
     * differing case: a client that holds the world's light now is settled now, and it is the
     * forgetting that waits. A section owed since the previous answer has no bytes to compare with,
     * so its first answer starts the run rather than repeating it.
     *
     * <p>Forgetting the debt is what makes the answer cheap once the light has settled: the
     * sections are compared while a rebuild's light is arriving and for the fully settled answers
     * after it, not for the rest of the run. Each answer compares every owed section twice, against
     * the world and against the previous answer, allocates a map and a node per owed section, and
     * clones the client's layer of a section that changed; the copies and the map are dropped with
     * the debt.
     */
    public synchronized boolean settled(SectionLight simulated, SectionLight client) {
        if (owed.isEmpty()) {
            comparisonHoldsStill = false;
            return true;
        }
        Map<Long, byte[]> now = new HashMap<>(owed.size() * 2);
        boolean matched = true;
        boolean unchanged = true;
        for (Long section : owed) {
            int sectionX = unpackX(section);
            int sectionY = unpackY(section);
            int sectionZ = unpackZ(section);
            byte[] world = simulated.layerAt(sectionX, sectionY, sectionZ);
            byte[] copy = client.layerAt(sectionX, sectionY, sectionZ);
            if (!lightsMatch(world, copy)) {
                if (matched) {
                    difference =
                            "section "
                                    + sectionX
                                    + " "
                                    + sectionY
                                    + " "
                                    + sectionZ
                                    + ", "
                                    + differingLevels(world, copy)
                                    + " levels";
                }
                matched = false;
            }
            boolean owedBefore = clientBefore.containsKey(section);
            byte[] before = clientBefore.get(section);
            byte[] kept;
            if (owedBefore && lightsMatch(before, copy)) {
                // The same light as the previous answer: keep the copy this class owns, so an
                // answer that changes nothing allocates no section bytes at all.
                kept = before;
            } else {
                unchanged = false;
                kept = copy == null ? null : copy.clone();
            }
            now.put(section, kept);
        }
        clientBefore = now;
        comparisonHoldsStill = matched && unchanged;
        if (!comparisonHoldsStill) {
            stableAnswers = 0;
        }
        return matched;
    }

    /**
     * Completes the settle answer whose light {@link #settled} just compared, with whether the rest
     * of it held: the server's queues, the hand and the client's frames. The run of fully settled
     * answers advances when that is true and this answer's light matched and held still, and it
     * clears the debt once every owed section has done so for {@link #STABLE_ANSWERS} answers in a
     * row. A false here neither advances nor restarts the run, because a client that holds the
     * world's light while a frame is still owed is one the next answer will see again; only a light
     * that differs or moves restarts it, in {@link #settled}.
     *
     * <p>Called once per {@link #settled}, which is once per settle poll, so a poll whose rest did
     * not hold does not count the ten test ticks one frame can run. This is the half that keeps the
     * two idle frames before a capture from clearing the debt before the capture's own answers.
     */
    public synchronized void settledAnswer(boolean restOfAnswerSettled) {
        boolean counts = comparisonHoldsStill && restOfAnswerSettled;
        comparisonHoldsStill = false;
        if (!counts) {
            return;
        }
        stableAnswers++;
        if (stableAnswers >= STABLE_ANSWERS) {
            owed.clear();
            clientBefore = new HashMap<>();
            stableAnswers = 0;
        }
    }

    /**
     * Whether two sections hold the same block light, where a missing layer is the zero light of a
     * section nothing has lit.
     *
     * <p>Pure, so that its unit test covers every combination of the four answers a loader can give
     * (both missing, one missing, an all-zero layer, a lit one) instead of each loader carrying a
     * null check whose arm only a section the light engine never wrote meets. See #686.
     */
    public static boolean lightsMatch(byte[] simulated, byte[] client) {
        if (simulated == null || client == null) {
            return allZero(simulated) && allZero(client);
        }
        return Arrays.equals(simulated, client);
    }

    /**
     * Whether a dedicated server may ask its joined client about a section's light: the server's
     * own copy has to exist ({@code simulated} is not the {@code -1} of a position with no section)
     * and a client has to have started the run, or nobody holds a frame this answer protects.
     */
    public static boolean mayAsk(long simulated, boolean hasStarter) {
        return simulated >= 0 && hasStarter;
    }

    /**
     * Whether a client's copy of a section holds the world's light, from the world's light sampled
     * either side of the client's answer, with a check that the light engine has no work left
     * before and after them.
     *
     * <p>A single sample is not enough, and taking it before the settled check is wrong: on 1.20.6
     * the light is computed on a thread of its own, so a batch the engine had already scheduled can
     * publish between two reads of the query. The wait that sampled the world before asking the
     * engine answered true when that happened: its sample held the light from before the batch, the
     * check after it reported the batch finished, and the client, which learns of the batch from a
     * packet, still held those same older bytes. That is the capture the wait exists to prevent
     * (#1248). The settled check therefore comes first, so a batch already scheduled when the wait
     * began answers false rather than being sampled.
     *
     * <p>The two samples cover the batch that was scheduled when the first was taken and published
     * between them: they differ, and the answer waits another tick instead of comparing either.
     * They do not cover a change the engine takes on after the check, which is one that arrived
     * during this wait rather than light the world already owed: one that publishes before the
     * second sample makes the samples differ, and one that publishes after it is in neither. The
     * engine is asked once more after both samples, so a batch still pending then is not read as
     * idle either.
     *
     * <p>A client answer of {@link GrugClientLight#CANNOT_VERIFY} means the client cannot verify
     * its copy, which is read as applied rather than as a mismatch, the same way {@code
     * GrugClientLight.Forwarded} reads it: a client whose light engine cannot reproduce the world's
     * would otherwise wait until its deadline over a difference that is not its fault (#1240). A
     * client answer of {@link GrugClientLight#NOT_RECEIVED} is the opposite case and answers false,
     * because a column the client was never sent cannot hold the world's light: two empty sections
     * would otherwise agree and call a room the client has never seen settled (#1242). A world with
     * no level to sample holds no section, so -1 there still answers false.
     *
     * <p>Pure, and unit-tested in every combination, because the moment the light thread publishes
     * a batch is not one a test can force: a game test can place a block and wait, but it cannot
     * make the batch land between two reads of the same tick.
     *
     * @param engineSettled whether the engine had no work left after both samples
     * @param before the world's light sampled after the first settled check
     * @param after the world's light sampled after the client's answer
     * @param client the client's copy of the same section, or {@link GrugClientLight#CANNOT_VERIFY}
     *     or {@link GrugClientLight#NOT_RECEIVED} where it has no fingerprint to give
     */
    public static boolean lightApplied(
            boolean engineSettled, long before, long after, long client) {
        if (!engineSettled || before < 0 || before != after) {
            return false;
        }
        if (client == GrugClientLight.NOT_RECEIVED) {
            return false;
        }
        return client == GrugClientLight.CANNOT_VERIFY || client == before;
    }

    /**
     * A fingerprint of one section's block light, the same for two sections that hold the same
     * light, with a missing layer and an all-zero one both giving 0.
     *
     * <p>This is {@link #lightsMatch} for a copy that is not in this process: a run on a dedicated
     * server compares its own section with the one its joined client answers, and 2048 bytes do not
     * fit a control message's number. The fingerprint is 53 bits, which a double carries exactly,
     * and two sections of a room differ in many bytes, so a stale copy does not collide with the
     * copy the world holds. A caller that wants whole bytes compares them with {@link #lightsMatch}
     * instead.
     */
    public static long lightFingerprint(byte[] layer) {
        if (allZero(layer)) {
            return 0;
        }
        // FNV-1a, whose 64-bit form is simple enough to read and whose low 53 bits vary with every
        // byte, unlike a sum or a polynomial that a uniform light step can leave unchanged.
        long hash = 0xcbf29ce484222325L;
        for (byte value : layer) {
            hash ^= value & 0xFF;
            hash *= 0x100000001b3L;
        }
        return hash & 0x1FFFFFFFFFFFFFL;
    }

    /** One block's block-light level, read from a loader's own light query. */
    @FunctionalInterface
    public interface BlockLight {
        int levelAt(int x, int y, int z);
    }

    /**
     * A fingerprint of one section's block light read one level at a time, for a loader whose light
     * query answers an integer level rather than a stored layer (#1240).
     *
     * <p>The byte fingerprint above assumes a loader hands over the section's own nibble layout.
     * Every older loader answers light at a block position instead, so this fold takes the level
     * the loader returns and hashes it, which keeps each adapter from reimplementing a nibble
     * layout it does not own. The result has the same properties as {@link
     * #lightFingerprint(byte[])}: it is 53 bits, it is the same for two sections that hold the same
     * light, and a section with no light at all is 0.
     */
    public static long lightFingerprint(
            int sectionX, int sectionY, int sectionZ, BlockLight light) {
        return lightFingerprint(sectionX, sectionY, sectionZ, light, (x, y, z) -> 0);
    }

    /**
     * {@link #lightFingerprint(int, int, int, BlockLight)} over both light fields: each position
     * hashes its block level in the low four bits and its sky level in the next four.
     *
     * <p>A loader whose renderer draws a position with the larger of its sky and block light has to
     * compare both, or a joined client whose sky field is stale (open sky where the server's room
     * is enclosed) fingerprints equal to the server's while its frame is drawn at full brightness.
     * A section with neither field lit is 0, as in the one-field form. See #1695 and #1496.
     */
    public static long lightFingerprint(
            int sectionX, int sectionY, int sectionZ, BlockLight light, BlockLight sky) {
        long hash = 0xcbf29ce484222325L;
        int originX = sectionX << 4;
        int originY = sectionY << 4;
        int originZ = sectionZ << 4;
        boolean lit = false;
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int level =
                            (light.levelAt(originX + x, originY + y, originZ + z) & 0xF)
                                    | ((sky.levelAt(originX + x, originY + y, originZ + z) & 0xF)
                                            << 4);
                    if (level != 0) {
                        lit = true;
                    }
                    hash ^= level;
                    hash *= 0x100000001b3L;
                }
            }
        }
        return lit ? hash & 0x1FFFFFFFFFFFFFL : 0;
    }

    /** How many of a section's 4096 levels differ, where a missing layer is all zero. */
    private static int differingLevels(byte[] simulated, byte[] client) {
        int levels = 0;
        for (int i = 0; i < 2048; i++) {
            int differing = byteAt(simulated, i) ^ byteAt(client, i);
            levels += (differing & 0xF) == 0 ? 0 : 1;
            levels += (differing & 0xF0) == 0 ? 0 : 1;
        }
        return levels;
    }

    private static int byteAt(byte[] layer, int index) {
        return layer == null ? 0 : layer[index];
    }

    /** Whether a layer is missing or holds no light at all. */
    private static boolean allZero(byte[] layer) {
        if (layer == null) {
            return true;
        }
        for (byte value : layer) {
            if (value != 0) {
                return false;
            }
        }
        return true;
    }

    /** Packs a section position, whose coordinates fit the same bits a block position does. */
    private static long pack(int sectionX, int sectionY, int sectionZ) {
        return ((long) (sectionX & 0x3FFFFFF) << 38)
                | ((long) (sectionY & 0xFFF) << 26)
                | (sectionZ & 0x3FFFFFF);
    }

    private static int unpackX(long key) {
        return (int) (key >> 38);
    }

    private static int unpackY(long key) {
        return (int) (key << 26 >> 52);
    }

    private static int unpackZ(long key) {
        return (int) (key << 38 >> 38);
    }
}
