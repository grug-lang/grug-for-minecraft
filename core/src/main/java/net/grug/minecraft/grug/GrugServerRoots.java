package net.grug.minecraft.grug;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugLightBatch;
import net.grug.minecraft.core.ModLoaderAdapter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The {@code Server} instance of each mod, made from its {@code code/main-Server.grug} (#1836).
 *
 * <p>A loader calls {@link #tick} at the end of each tick of its server, after the world's block
 * entities have ticked, and {@link #stop} when a client leaves its own world. The first tick of a
 * server makes the instances and runs their {@code init()}.
 */
public final class GrugServerRoots {

    /** The calls into the VM, which a unit test replaces. */
    interface Entities {
        long create(long fileId, List<GrugObject> owner);

        void call(long entityHandle, String function, List<GrugObject> owner);

        /** Calls an export that takes two entities, such as {@code item_crafted}. */
        void call(long entityHandle, String function, long first, long second);

        /** Calls an export that takes one entity, such as {@code craft_result}. */
        void call(long entityHandle, String function, long argument);

        /** Calls the {@code generate_chunk} export. */
        void generateChunk(long entityHandle, Object level, int chunkX, int chunkZ);

        void destroy(long entityHandle);
    }

    private static final Entities NATIVE =
            new Entities() {
                @Override
                @GrugGenerated("the call into the VM: a unit test cannot make a grug entity")
                public long create(long fileId, List<GrugObject> owner) {
                    return GrugEntities.createEntityWithOwner(fileId, owner, null);
                }

                @Override
                @GrugGenerated("the call into the VM: a unit test cannot make a grug entity")
                public void call(long entityHandle, String function, List<GrugObject> owner) {
                    GrugEntities.callExportFnWithOwner(
                            entityHandle, Grug.getExportFnId("Server", function), owner, null);
                }

                @Override
                @GrugGenerated("the call into the VM: a unit test cannot make a grug entity")
                public void call(long entityHandle, String function, long first, long second) {
                    Grug.callExportFn(
                            entityHandle, Grug.getExportFnId("Server", function), first, second);
                }

                @Override
                @GrugGenerated("the call into the VM: a unit test cannot make a grug entity")
                public void call(long entityHandle, String function, long argument) {
                    Grug.callExportFn(
                            entityHandle, Grug.getExportFnId("Server", function), argument);
                }

                @Override
                @GrugGenerated("the call into the VM: a unit test cannot make a grug entity")
                public void generateChunk(long entityHandle, Object level, int x, int z) {
                    GrugEntities.runWithOwner(
                            new ArrayList<GrugObject>(),
                            null,
                            () ->
                                    ExportFns.Server_generate_chunk(
                                            entityHandle,
                                            GrugEntities.addEntity(GrugEntityType.Level, level),
                                            x,
                                            z));
                }

                @Override
                @GrugGenerated("the call into the VM: a unit test cannot make a grug entity")
                public void destroy(long entityHandle) {
                    Grug.destroyEntity(entityHandle);
                }
            };

    private static Entities entities = NATIVE;

    private static final class Root {
        long handle;
        final List<GrugObject> owner = new ArrayList<>();
    }

    /** The server file of each mod, in name order, which is the order they are asked in. */
    private static final Map<String, Long> files = new TreeMap<>();

    private static final Map<String, Root> roots = new TreeMap<>();

    /** The server the instances belong to, or null while there are none. */
    private static Object owner = null;

    private static int[] recipesBefore = null;

    /** Owns roots a restart made before the server's first tick, which that tick then adopts. */
    private static final Object FIRST_SERVER = new Object();

    @GrugGenerated("utility class: never instantiated")
    private GrugServerRoots() {}

    static void useEntities(Entities replacement) {
        entities = replacement == null ? NATIVE : replacement;
    }

    static void forgetFiles() {
        files.clear();
    }

    /** Remembers each compiled {@code main-Server.grug}; other files are ignored. */
    static void register(FileInfo... compiled) {
        for (FileInfo file : compiled) {
            if (!"Server".equals(file.entityType())) continue;
            if (!"main".equals(GrugFileIndex.cleanEntityName(file.entityName()))) continue;
            files.put(file.modName(), file.fileId());
        }
    }

    /**
     * Ticks every mod's instance of {@code server}, making them first when this is a new server.
     * The state lock keeps the server thread and the runner from making them at once.
     */
    public static void tick(Object server) {
        GrugStateLock.lock();
        try {
            if (owner == FIRST_SERVER) {
                owner = server;
            } else if (server != owner) {
                stop();
                owner = server;
                recipesBefore = GrugModRecipes.sizes();
            }
            for (Root root : make()) {
                entities.call(root.handle, "tick", new ArrayList<GrugObject>());
            }
        } finally {
            GrugStateLock.unlock();
        }
    }

    /**
     * Replaces the instances of the running server with new ones whose {@code init()} has run, so
     * each test starts from the rows and the member state a fresh server has, as its empty store
     * does. A run's first test can start before the server's first tick, so this makes the
     * instances then too.
     */
    public static void restart() {
        GrugStateLock.lock();
        try {
            Object server = owner == null ? FIRST_SERVER : owner;
            stop();
            owner = server;
            recipesBefore = GrugModRecipes.sizes();
            make();
        } finally {
            GrugStateLock.unlock();
        }
    }

    /** Makes the instances that do not exist yet, and answers them all in mod order. */
    private static List<Root> make() {
        for (Map.Entry<String, Long> file : files.entrySet()) {
            if (roots.containsKey(file.getKey())) continue;
            Root root = new Root();
            root.handle = entities.create(file.getValue(), root.owner);
            roots.put(file.getKey(), root);
            entities.call(root.handle, "init", root.owner);
        }
        return new ArrayList<>(roots.values());
    }

    /**
     * Tells {@code mod}'s instance what a player did with a stack, through one of its exports. A
     * mod with no instance hears nothing.
     */
    static void tell(String mod, String function, long playerId, long stackId) {
        GrugStateLock.lock();
        try {
            Root root = roots.get(mod);
            if (root != null) entities.call(root.handle, function, playerId, stackId);
        } finally {
            GrugStateLock.unlock();
        }
    }

    /**
     * The stack the first mod's {@code craft_result} sets for a grid of nine stacks that no recipe
     * matches, row by row with null for an empty cell, or null when none does.
     */
    public static Object craftResult(Object[] cells) {
        GrugStateLock.lock();
        try {
            for (Root root : roots.values()) {
                GrugCraftingContext context = new GrugCraftingContext(cells);
                entities.call(
                        root.handle,
                        "craft_result",
                        GrugEntities.addEntity(GrugEntityType.CraftingContext, context));
                if (context.result != null) return context.result;
            }
            return null;
        } finally {
            GrugStateLock.unlock();
        }
    }

    /**
     * The tick of a client's own game, which holds the server of a singleplayer world: {@code
     * world} is null outside a world, {@code joined} says the world is another process's server.
     */
    public static void clientTick(Object world, boolean joined, boolean paused) {
        if (world == null) {
            stop();
        } else if (!joined && !paused) {
            tick(Boolean.TRUE);
        }
    }

    /** Chunks generated while {@code generate_chunk} itself ran, which run after it. */
    private static final Deque<Chunk> pending = new ArrayDeque<>();

    private static boolean generating;

    private static final class Chunk {
        final Object level;
        final int x;
        final int z;

        Chunk(Object level, int x, int z) {
            this.level = level;
            this.x = x;
            this.z = z;
        }
    }

    /**
     * The game's own world generation reached a chunk. A test run leaves it alone: the game
     * populates a chunk whenever something first loads its neighbours, which a test does not
     * choose, so a structure a mod started there would land in the middle of a test's area or among
     * the rows a test reads. A test generates the chunks it asks about itself.
     */
    public static void naturalChunkGenerated(Object level, int chunkX, int chunkZ) {
        if (GrugTestState.testRunActive) return;
        generateChunk(level, chunkX, chunkZ);
    }

    /**
     * Runs every mod's {@code generate_chunk} on a chunk the game just generated. The terrain
     * around a new world's spawn is generated before the server's first tick, so this makes the
     * instances when there are none. A block the export places can generate a neighbouring chunk,
     * which waits its turn rather than entering the instance again.
     */
    public static void generateChunk(Object level, int chunkX, int chunkZ) {
        GrugStateLock.lock();
        try {
            pending.add(new Chunk(level, chunkX, chunkZ));
            if (generating) return;
            generating = true;
            try {
                if (owner == null) {
                    owner = FIRST_SERVER;
                    recipesBefore = GrugModRecipes.sizes();
                }
                while (!pending.isEmpty()) {
                    Chunk chunk = pending.remove();
                    generate(chunk);
                }
            } finally {
                pending.clear();
                generating = false;
            }
        } finally {
            GrugStateLock.unlock();
        }
    }

    /**
     * Runs one chunk's exports with the light of their writes settled once at the end, because a
     * mod that builds a structure spends more than a script's time limit on a light update per
     * block. An open batch belongs to whoever opened it, who settles these writes too.
     */
    private static void generate(Chunk chunk) {
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        boolean batch = !GrugLightBatch.isOpen();
        if (batch) adapter.beginBatch(chunk.level);
        try {
            for (Root root : make()) {
                entities.generateChunk(root.handle, chunk.level, chunk.x, chunk.z);
            }
        } finally {
            if (batch) adapter.endBatch(chunk.level);
        }
    }

    /** Destroys the instances, and takes back the recipes their {@code init()} added. */
    public static void stop() {
        GrugStateLock.lock();
        try {
            if (owner == null) return;
            for (Root root : roots.values()) entities.destroy(root.handle);
            roots.clear();
            owner = null;
            GrugModRecipes.truncate(recipesBefore);
        } finally {
            GrugStateLock.unlock();
        }
    }
}
