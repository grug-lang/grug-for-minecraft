package net.grug.minecraft.forge;

import com.mojang.logging.LogUtils;

import net.grug.minecraft.core.GrugChat;
import net.grug.minecraft.core.GrugCiWorldWait;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugDevHotkey;
import net.grug.minecraft.core.GrugEnderTeleports;
import net.grug.minecraft.core.GrugLocalRun;
import net.grug.minecraft.core.GrugRunWindow;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.forge.block.GrugBakedModel;
import net.grug.minecraft.forge.block.GrugBlock;
import net.grug.minecraft.forge.block.GrugFacedBlock;
import net.grug.minecraft.forge.block.GrugItemBakedModel;
import net.grug.minecraft.forge.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge.block.entity.GrugBlockEntityRenderer;
import net.grug.minecraft.forge.block.entity.GrugBlockEntitySync;
import net.grug.minecraft.forge.gui.GrugMenu;
import net.grug.minecraft.forge.gui.GrugScreen;
import net.grug.minecraft.forge.item.GrugDeclaredItem;
import net.grug.minecraft.forge.resource.GrugPackResources;
import net.grug.minecraft.grug.FileInfo;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugErrors;
import net.grug.minecraft.grug.GrugFileIndex;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.grug.minecraft.grug.GrugReference;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The 1.20.6 Forge layer. Not a {@code @Mod} itself: the universal jar's one {@code @Mod} is core's
 * {@code GrugForgeMod}, which constructs this class only on Minecraft 1.20.6 (#493). Every Forge
 * from 1.20.1 on can read this Java 21 class, so an annotation here would make them load it on any
 * version.
 */
public class GrugModLoader {
    public static final String MODID = "grug";
    public static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Whether a screenshot test run (the R hotkey, CI, or a server's run that captures this joined
     * client) currently owns the client, so the capture settings below apply to it.
     */
    public static boolean isTestRunActive() {
        return ClientForgeEvents.grug$testRunner != null
                || ClientForgeEvents.grug$controlRunStarted;
    }

    /**
     * Whether this client started a run on the server it joined (#1040), which owns the client as a
     * run it drove itself does. The adapter reads it for the view a capture needs (#1161).
     */
    public static boolean isControlRunActive() {
        return ClientForgeEvents.grug$controlRunStarted;
    }

    /**
     * Ends a joined client's run after the server ends it or the client leaves its server, putting
     * back the settings the run changed. See {@link ClientForgeEvents#endControlRun}.
     */
    static void endControlRun(Minecraft mc) {
        ClientForgeEvents.endControlRun(mc);
    }

    /**
     * The section buffer pool's size, recorded by {@link SectionBufferBuilderPoolMixin} when the
     * pool is built, or 0 before that.
     *
     * <p>Each section compile a worker is running holds one of the pool's buffers, so a free count
     * below this size means a compile is in flight. The settle answer needs that phase: {@code
     * LevelRenderer.hasRenderedAllSections}, the queue check alone it used to rest on, counts
     * queued and finished compiles only, so it can say yes while a worker is still compiling the
     * section a capture is about to read. It is volatile because the mixin writes it on the client
     * thread while the settle answer reads it on the integrated server thread: the write happens
     * before that thread starts today, but nothing in the code says the pool is only built once,
     * and a stale 0 would never let the wait succeed. See #259.
     */
    private static volatile int sectionBufferPoolSize = 0;

    public static void recordSectionBufferPoolSize(int size) {
        sectionBufferPoolSize = size;
    }

    public static int getSectionBufferPoolSize() {
        return sectionBufferPoolSize;
    }

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MODID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, MODID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    // Sorted by name, so the registries get their entries in the same order on every run (#599).
    private static final Map<String, Long> blockFiles = new TreeMap<>();
    private static final Map<String, Long> itemFiles = new TreeMap<>();
    private static final Map<String, Long> overlayFiles = new TreeMap<>();
    private static final Map<String, String> overlayMods = new TreeMap<>();
    private static final List<RegistryObject<GrugBlock>> registeredGrugBlocks = new ArrayList<>();
    private static final List<RegistryObject<? extends Item>> registeredGrugItems =
            new ArrayList<>();

    public static volatile boolean reloadClientResources = false;

    /**
     * The batches of reported paths that reloads were started for, oldest first, and the batches
     * whose apply stage has finished but whose frame has not been rendered yet.
     *
     * <p>{@link GrugReloadListener} takes the oldest batch when a reload starts and adds it to the
     * applied queue once that reload's apply stage has run; the render tick's end then reports
     * every applied batch to {@link Grug}, so a test that waits on reload_count captures a frame
     * the reload is in. A batch belongs to the reload that was started for it, not to whichever
     * reload happens to finish, because reloads overlap here. Both queues are only touched on the
     * client thread.
     */
    private static final Deque<String[]> reloadBatches = new ArrayDeque<>();

    private static final Deque<String[]> appliedReloadBatches = new ArrayDeque<>();

    /**
     * Reloads the client has started and not yet reported finished. Raised where a reload is
     * started and lowered where its finish is reported, so it covers the whole reload, including
     * the render-tick wait between its apply stage and the report. Read from the test thread.
     */
    private static final AtomicInteger reloadsOutstanding = new AtomicInteger();

    /**
     * Whether a resource reload is waiting to start or has not finished, so a frame drawn now is
     * not one a test can settle on: the render thread spends the reload stitching atlases instead
     * of processing what the server sent, and frames drawn meanwhile end idle because the client
     * has not yet seen the test's own setup. See #328.
     */
    public static boolean isReloading() {
        return reloadClientResources || reloadsOutstanding.get() > 0;
    }

    /**
     * Called by {@link GrugReloadListener} as its reload starts; empty when no batch was queued.
     */
    static String[] pollReloadBatch() {
        return reloadBatches.isEmpty() ? new String[0] : reloadBatches.pollFirst();
    }

    /** Called by {@link GrugReloadListener} once a reload's apply stage has finished. */
    static void markReloadApplied(String[] batch) {
        appliedReloadBatches.addLast(batch);
    }

    /**
     * The client's key mappings, in a class of their own because a {@link KeyMapping} is a client
     * class that a dedicated server refuses to load, and a static field of {@code GrugModLoader}
     * itself would be built when the server loads this class. Nothing names this class on a server.
     * See #167.
     */
    public static final class ClientKeys {
        private ClientKeys() {}

        public static final KeyMapping RUN_TESTS_KEY =
                new KeyMapping("key.grug.run_tests", GLFW.GLFW_KEY_R, "key.categories.grug");

        public static final KeyMapping FORCE_RESOLUTION_KEY =
                new KeyMapping(
                        "key.grug.force_test_resolution", GLFW.GLFW_KEY_M, "key.categories.grug");
    }

    public static final RegistryObject<MenuType<GrugMenu>> GRUG_MENU =
            MENUS.register(
                    "grug_menu",
                    () ->
                            IForgeMenuType.create(
                                    (windowId, inv, data) -> {
                                        net.minecraft.core.BlockPos pos = data.readBlockPos();
                                        GrugGuiBuilder builder = GrugMenu.readBuilder(data);
                                        net.minecraft.world.Container container =
                                                GrugMenu.clientContainer(
                                                        inv.player.level().getBlockEntity(pos),
                                                        builder);
                                        // The menu carries its position, so a bar reads the
                                        // block entity the client holds now rather than the
                                        // placeholder it opened on (#3037).
                                        return new GrugMenu(
                                                null,
                                                windowId,
                                                inv,
                                                container,
                                                builder,
                                                inv.player.level(),
                                                pos);
                                    }));

    public static final RegistryObject<CreativeModeTab> GRUG_TAB =
            CREATIVE_MODE_TABS.register(
                    "grug_tab",
                    () ->
                            CreativeModeTab.builder()
                                    .title(Component.literal("Grug Mods"))
                                    .icon(
                                            () ->
                                                    !registeredGrugItems.isEmpty()
                                                            ? new ItemStack(
                                                                    registeredGrugItems
                                                                            .get(0)
                                                                            .get())
                                                            : new ItemStack(Blocks.STONE))
                                    .displayItems(
                                            (parameters, output) -> {
                                                for (var itemReg : registeredGrugItems) {
                                                    output.accept(itemReg.get());
                                                }
                                            })
                                    .build());

    public static RegistryObject<BlockEntityType<GrugBlockEntity>> GRUG_BLOCK_ENTITY;

    public GrugModLoader() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        initializeGrug();

        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        MENUS.register(modEventBus);
        CREATIVE_MODE_TABS.register(modEventBus);

        GRUG_BLOCK_ENTITY =
                BLOCK_ENTITIES.register(
                        "grug_block_entity",
                        () -> {
                            Block[] blockArray =
                                    registeredGrugBlocks.stream()
                                            .map(RegistryObject::get)
                                            .toArray(Block[]::new);
                            return BlockEntityType.Builder.of(GrugBlockEntity::new, blockArray)
                                    .build(null);
                        });
        BLOCK_ENTITIES.register(modEventBus);

        modEventBus.addListener(this::onAddPackFinders);

        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);

        // The test-control channel (#1040) ships in the mod and works on a live server, so it is
        // registered on both sides, in a CI run or not.
        GrugControlForge.init();

        // The client keeps its own copy of a grug block entity, so a saved number the script writes
        // on the server is sent to it, on both sides of a singleplayer game alike.
        GrugSavedDataSync.install(new GrugBlockEntitySync());

        // Registered here rather than through an event bus subscriber annotation, which Forge would
        // act on in any version that scans this class, not only the one this layer targets.
        // The suite of a dedicated server is driven from the server's tick, since there is no
        // client tick to drive it. See GrugServerRun and #167.
        if (FMLEnvironment.dist == Dist.DEDICATED_SERVER
                && "true".equals(System.getenv("GRUG_CI"))) {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new GrugServerRun());
        }

        if (FMLEnvironment.dist == Dist.CLIENT) {
            modEventBus.register(ClientModEvents.class);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(ClientForgeEvents.class);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(GrugOverlayHost.class);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(
                    net.grug.minecraft.forge.gui.GrugTitleButton.class);
        }
    }

    /**
     * A test run refuses enderman teleports, which would otherwise move one into the sealed test
     * room and into a capture. Forge fires this event for shulkers too, which are left alone. See
     * {@link GrugEnderTeleports} and #3091.
     */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public void onEnderTeleport(
            net.minecraftforge.event.entity.EntityTeleportEvent.EnderEntity event) {
        event.setCanceled(
                GrugEnderTeleports.cancel(
                        event.getEntityLiving()
                                instanceof net.minecraft.world.entity.monster.EnderMan,
                        event.isCanceled()));
    }

    public static File getActiveGrugModsDir() {
        return GrugModsDirectory.resolve(
                FMLLoader.getGamePath().toFile(), !FMLEnvironment.production);
    }

    private void onAddPackFinders(AddPackFindersEvent event) {
        PackType type = event.getPackType();
        PackLocationInfo info =
                new PackLocationInfo(
                        "grug_resources_" + type.name(),
                        Component.literal(
                                "Grug Mod "
                                        + (type == PackType.CLIENT_RESOURCES
                                                ? "Resources"
                                                : "Data")),
                        PackSource.BUILT_IN,
                        Optional.empty());
        Pack pack =
                Pack.readMetaAndCreate(
                        info,
                        new Pack.ResourcesSupplier() {
                            @Override
                            public PackResources openPrimary(PackLocationInfo locationInfo) {
                                return new GrugPackResources(locationInfo);
                            }

                            @Override
                            public PackResources openFull(
                                    PackLocationInfo locationInfo, Pack.Metadata metadata) {
                                return openPrimary(locationInfo);
                            }
                        },
                        type,
                        new PackSelectionConfig(true, Pack.Position.TOP, false));
        if (pack != null) {
            event.addRepositorySource(consumer -> consumer.accept(pack));
        }
    }

    private void initializeGrug() {
        File gameDir = FMLLoader.getGamePath().toFile();
        File activeGrugDir = GrugModsDirectory.prepare(gameDir, !FMLEnvironment.production);
        File modApiJson = GrugModsDirectory.modApiJson(gameDir);

        // mods.toml declares this mod BOTH, so this class runs on a client and on a dedicated
        // server, and the adapter that answers for the level and player handles differs between
        // them. See #162.
        GrugCore.initialize(ForgeAdapter.forCurrentEnvironment(), modApiJson, activeGrugDir);

        FileInfo[] files = Grug.compileAllFiles();
        LOGGER.info("Compiled " + files.length + " grug files successfully.");

        for (GrugFileIndex.Entry entry : GrugFileIndex.classify(files)) {
            FileInfo file = entry.file();
            GrugModsWatcher.fileIds.put(file.path(), file.fileId());

            switch (entry.entityType()) {
                case "Block" -> blockFiles.put(entry.cleanName(), file.fileId());
                case "BlockEntity" ->
                        GrugEntities.entityFileIdsByName.put(entry.cleanName(), file.fileId());
                case "Item" -> itemFiles.put(entry.cleanName(), file.fileId());
                case "Overlay" -> {
                    overlayFiles.put(entry.cleanName(), file.fileId());
                    overlayMods.put(entry.cleanName(), entry.mod());
                }
                default -> {}
            }
        }

        registerDiscoveredBlocksAndItems();

        // Only the client draws screens, so only it creates the overlay's entity. The entity is
        // created on the first eligible screen rather than here, after every item is registered;
        // see GrugOverlayHost.
        if (FMLEnvironment.dist == Dist.CLIENT) {
            GrugOverlayHost.init(overlayFiles, overlayMods);
        }
    }

    private void registerDiscoveredBlocksAndItems() {
        for (Map.Entry<String, Long> entry : blockFiles.entrySet()) {
            String cleanName = entry.getKey();
            long blockFileId = entry.getValue();

            GrugBlockData blockData = new GrugBlockData(MODID + ":" + cleanName);
            GrugDeclarations.initializeBlock(blockData, blockFileId);

            GrugDeclarations.declaredBlocks.put(blockData.id, blockData);
            GrugDeclarations.blockDataByFileId.put(blockFileId, blockData);

            var blockReg =
                    BLOCKS.register(
                            cleanName,
                            () -> {
                                BlockBehaviour.Properties properties =
                                        GrugBlock.lightProperties(
                                                customRenderProperties(
                                                        GrugBlock.explosionResistanceProperties(
                                                                BlockBehaviour.Properties.of()
                                                                        .mapColor(MapColor.STONE)
                                                                        .strength(
                                                                                blockData.hardness),
                                                                blockData),
                                                        blockData),
                                                blockData);
                                return blockData.faceMetadata
                                        ? new GrugFacedBlock(properties, blockFileId)
                                        : new GrugBlock(properties, blockFileId);
                            });
            registeredGrugBlocks.add(blockReg);

            var itemReg =
                    ITEMS.register(
                            cleanName, () -> new BlockItem(blockReg.get(), new Item.Properties()));
            registeredGrugItems.add(itemReg);
        }

        for (Map.Entry<String, Long> entry : itemFiles.entrySet()) {
            String cleanName = entry.getKey();
            long itemFileId = entry.getValue();

            GrugItemData itemData = new GrugItemData(MODID + ":" + cleanName);

            GrugDeclarations.initializeItem(itemData, itemFileId);

            GrugDeclarations.declaredItems.put(itemData.id, itemData);
            GrugDeclarations.itemDataByFileId.put(itemFileId, itemData);

            var itemReg =
                    ITEMS.register(cleanName, () -> GrugDeclaredItem.create(itemData, itemFileId));
            registeredGrugItems.add(itemReg);
        }
    }

    /**
     * The game skips a block's use for a sneaking player who holds an item. A grug block gets it.
     */
    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Block block = event.getLevel().getBlockState(event.getPos()).getBlock();
        if (block instanceof net.grug.minecraft.forge.block.GrugBlock) {
            event.setUseBlock(Event.Result.ALLOW);
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            net.grug.minecraft.grug.GrugServerRoots.tick(event.getServer());
        }
        if (event.phase == TickEvent.Phase.START) {
            String[] updatedResources =
                    GrugModsWatcher.update(
                            errorMsg -> {
                                // A contained mod err from the hot-reload path: the file that
                                // failed to compile is reported to the player, and the run carries
                                // on with the version it last had, exactly as the JNI layer lets a
                                // script carry on after a host error.
                                LOGGER.error(errorMsg);
                                synchronized (GrugErrors.runtimeErrorQueue) {
                                    GrugErrors.runtimeErrorQueue.add(errorMsg);
                                }
                            });
            for (String resource : updatedResources) {
                LOGGER.info("Reloading changed resource: {}", resource);
                reloadClientResources = true;
            }
        }
    }

    /**
     * Adds a mod's chat line to the client's HUD, or to the log alone in a CI run.
     *
     * <p>A CI run is not watched, and the chat HUD is drawn into every capture whose crop reaches
     * down to it, so the log is all the line gets there, as it is for this run's own readout
     * (#412). A line a test sent therefore cannot darken a later capture at whatever age it had on
     * the frame (#1944). The branch lives here, with the loader's other client wiring, because the
     * adapter is a measured class and no CI run reaches the arm that draws the line.
     */
    public static void sendChatLine(String text) {
        if (GrugReference.isCiChatSilenced()) {
            LOGGER.info(text);
            return;
        }
        // The chat HUD belongs to the client thread, and a test calls this from the server's.
        ClientForgeAdapter.onClientThread(
                () -> Minecraft.getInstance().gui.getChat().addMessage(Component.literal(text)));
    }

    /** Mod bus events of the client, registered by the constructor. */
    public static class ClientModEvents {
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(
                    () -> {
                        MenuScreens.register(
                                GRUG_MENU.get(),
                                (GrugMenu menu, Inventory inv, Component title) ->
                                        new GrugScreen(menu, inv, title, menu.layout));
                        BlockEntityRenderers.register(
                                GRUG_BLOCK_ENTITY.get(), context -> new GrugBlockEntityRenderer());
                    });
        }

        @SubscribeEvent
        public static void onKeyRegister(RegisterKeyMappingsEvent event) {
            event.register(ClientKeys.RUN_TESTS_KEY);
            event.register(ClientKeys.FORCE_RESOLUTION_KEY);
            GrugOverlayHost.registerDeclaredBindings(event);
        }

        /**
         * Replaces the baked model of every block that declared custom rendering with one that
         * draws its block entity's geometry instead of its cube.
         *
         * <p>The map is keyed by the model location the blockstate resolves to, which for a block
         * state is the block's registry name and its properties rather than the model file the
         * blockstate names, so the lookup does not depend on how a mod's blockstate JSON points at
         * its model. The original model stays inside the wrapper, which is where the sprite of each
         * face and the particle icon still come from.
         *
         * <p>A flat block's item model is wrapped too, at the location the item renderer looks it
         * up under, its registry name and the inventory variant, so its item form is drawn with a
         * block sheet rather than the shaded entity sheet. See {@link GrugItemBakedModel}.
         *
         * <p>This runs on a model-baking worker thread, so it touches only the registry and the
         * already compiled block data, which is what the event's own contract asks for.
         */
        @SubscribeEvent
        public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
            for (RegistryObject<GrugBlock> blockReg : registeredGrugBlocks) {
                GrugBlock block = blockReg.get();

                if (block.drawsFlatLighting()) {
                    ModelResourceLocation itemLocation =
                            new ModelResourceLocation(
                                    BuiltInRegistries.ITEM.getKey(block.asItem()), "inventory");
                    BakedModel itemModel = event.getModels().get(itemLocation);
                    if (itemModel != null) {
                        event.getModels().put(itemLocation, new GrugItemBakedModel(itemModel));
                    }
                }

                if (!block.drawsCustomGeometry()) continue;

                // A block with a property has a model location per state.
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    ModelResourceLocation location = BlockModelShaper.stateToModelLocation(state);
                    BakedModel original = event.getModels().get(location);
                    if (original == null) continue;
                    event.getModels().put(location, new GrugBakedModel(original));
                }
            }
        }
    }

    /** Forge bus events of the client, registered by the constructor. */
    public static class ClientForgeEvents {

        private static boolean grug$titleSet = false;
        private static boolean grug$testsRan = false;

        /**
         * The CI world-ready deadline, armed by the first tick of the wait and enforced on every
         * tick after it, player or no player. See {@link GrugCiWorldWait} and #3151.
         */
        private static final GrugCiWorldWait grug$ciWorldWait = GrugCiWorldWait.create();

        private static GrugTestRunner grug$testRunner = null;
        private static boolean grug$testRunnerFromCI = false;

        /**
         * The number of tests the runner had started when the click counts were last reset. A
         * change means a test started, which abandons any click the previous one still expected; -1
         * before the first tick, so a run starts from a known count (#1094).
         */
        private static long grug$clicksTestMark = -1;

        private static int grug$lastCursorX = Integer.MIN_VALUE;
        private static int grug$lastCursorY = Integer.MIN_VALUE;
        private static volatile boolean grug$testRunFinished = false;

        /**
         * Guards the two places that clear a run, so a check and its clear happen together and a
         * run ended on one thread is not ended again on the other.
         *
         * <p>Not a guard against a tick in flight: {@code Minecraft.disconnect} waits in {@code
         * runTick(false)}, which skips the client tick until the integrated server is shut down, so
         * by the time the client thread sees no server, no queued runner tick can still be running.
         * The monitor is what keeps the normal finish and the lost-server end in one place (#1276).
         */
        private static final Object grug$runnerLock = new Object();

        /**
         * Whether {@link GrugReloadListener} has been registered with the client's resource
         * manager. Registered on the first client tick, once the manager exists, so every reload
         * this loader starts from then on reports its finish to {@link Grug}.
         */
        private static boolean grug$reloadListenerRegistered = false;

        /**
         * The 1.20.6 half of the shared run state machine: the GLFW side of resizing the window and
         * moving the cursor. 1.20.6 never managed GL dithering, so that half is inert here and a
         * run behaves exactly as it did before. The save/force/restore transitions themselves live
         * in core's GrugRunWindow, which is where they are measured.
         */
        private static final GrugRunWindow.Display DISPLAY =
                new GrugRunWindow.Display() {
                    @Override
                    public int width() {
                        return Minecraft.getInstance().getWindow().getScreenWidth();
                    }

                    @Override
                    public int height() {
                        return Minecraft.getInstance().getWindow().getScreenHeight();
                    }

                    @Override
                    public void setSize(int width, int height) {
                        applyWindowSize(Minecraft.getInstance(), width, height);
                    }

                    @Override
                    public boolean ditherOn() {
                        return false;
                    }

                    @Override
                    public void setDither(boolean on) {
                        // This loader does not touch GL dithering.
                    }

                    @Override
                    public double[] cursorPos() {
                        return readCursorPos();
                    }

                    @Override
                    public void setCursor(double x, double y) {
                        GLFW.glfwSetCursorPos(
                                Minecraft.getInstance().getWindow().getWindow(), x, y);
                    }
                };

        /** The R and M presses, consumed as the shared state machine polls them. */
        private static final GrugRunWindow.Keys KEYS =
                new GrugRunWindow.Keys() {
                    @Override
                    public boolean runPressed() {
                        return ClientKeys.RUN_TESTS_KEY.consumeClick();
                    }

                    @Override
                    public boolean forceResolutionPressed() {
                        return ClientKeys.FORCE_RESOLUTION_KEY.consumeClick();
                    }
                };

        /** The shared state machine for the run's window and cursor, driven by the glue above. */
        private static final GrugRunWindow WINDOW = new GrugRunWindow(DISPLAY);

        /** The cursor in window pixels, the way this loader always read it. */
        private static double[] readCursorPos() {
            double[] x = new double[1];
            double[] y = new double[1];
            GLFW.glfwGetCursorPos(Minecraft.getInstance().getWindow().getWindow(), x, y);
            return new double[] {x[0], y[0]};
        }

        /** Leaves the first-person hand undrawn behind a screen a run captures. */
        @SubscribeEvent
        public static void onRenderHand(RenderHandEvent event) {
            if (GrugTestScreens.hidesHand(
                    isTestRunActive(), GrugCore.getAdapter().screenIdentityForTest())) {
                event.setCanceled(true);
            }
        }

        /**
         * Reports each finished reload once the frame that shows it has been rendered.
         *
         * <p>The listener's apply stage uploads the atlases before the frame is drawn, so reporting
         * there would let a test capture the previous frame, which still has the old resources in
         * it. The render tick's end runs after the frame, so the frame a test reads next is the one
         * the reload is in.
         *
         * <p>The same moment serves a capture a test is waiting for, which needs the frame to be
         * complete and its save indicator to describe that frame. See {@link
         * ClientForgeAdapter#onFrameEnded}.
         */
        @SubscribeEvent
        public static void onRenderTick(TickEvent.RenderTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            while (!GrugModLoader.appliedReloadBatches.isEmpty()) {
                GrugModsWatcher.noteLoaderReloadFinished(
                        GrugModLoader.appliedReloadBatches.pollFirst());
                GrugModLoader.reloadsOutstanding.decrementAndGet();
            }
            ClientForgeAdapter.onFrameEnded();
        }

        /**
         * One completed frame, for {@link ClientForgeAdapter#onFrameRendered}.
         *
         * <p>{@code AFTER_LEVEL} fires once per frame, after the level's sections were uploaded and
         * drawn, which is the moment a capture's frame rule waits for. It is deliberately not a
         * client-tick event: a tick is not a frame, and the queues can empty between two frames.
         */
        @SubscribeEvent
        public static void onRenderLevelStage(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                GrugCore.getAdapter().onFrameRendered();
            }
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                // Held again after the world's physics, which is when a mob's push has moved the
                // player.
                ClientForgeAdapter.holdPlayerForTest(Minecraft.getInstance().player);
                // After the tick, so it includes GameRenderer.tick's ItemInHandRenderer.tick, which
                // is where the hand's equip pair moves. See ClientForgeAdapter.noteClientTickHand.
                ClientForgeAdapter.noteClientTickHand();
                ClientForgeAdapter.levelViewAfterTick(
                        Minecraft.getInstance().player, GrugControlClientForge.capturePending());
                return;
            }
            if (event.phase == TickEvent.Phase.START) {
                Minecraft mc = Minecraft.getInstance();
                ClientForgeAdapter.noteClientThread();
                ClientForgeAdapter.holdPlayerForTest(mc.player);
                // A world reload the runner asked for at a repeat boundary is client work, so it
                // runs here, before this tick's runner tick can be queued against the old world.
                ClientForgeAdapter.tickLevelReload(mc);

                if (mc.getWindow() != null && !grug$titleSet) {
                    mc.getWindow().setTitle("Minecraft 1.20.6 - Forge with grug");
                    grug$titleSet = true;

                    if ("true".equals(System.getenv("GRUG_CI"))) {
                        GrugModLoader.LOGGER.info("[GRUG CI] BOOT TO TITLE SCREEN SUCCESSFUL");

                        File savesDir = new File(mc.gameDirectory, "saves");
                        File[] saves = savesDir.listFiles(File::isDirectory);
                        if (saves != null && saves.length > 0) {
                            String saveName = saves[0].getName();
                            ClientForgeAdapter.levelReloadOpenedWorld(saveName);
                            mc.createWorldOpenFlows().openWorld(saveName, () -> mc.setScreen(null));
                        }
                    }
                }

                handleDevHotkeys(mc);

                startControlRun(mc);
                GrugControlClientForge.onClientTick(mc);

                if ("true".equals(System.getenv("GRUG_CI")) && !grug$testsRan) {
                    // The runner starts as soon as the player exists, which can be before the
                    // client
                    // has received the chunks the tests build in. Wait for them; a world that never
                    // arrives fails the run instead of starting tests against placeholder chunks.
                    //
                    // The deadline arms on this wait's first tick and is enforced on every tick
                    // after it, player or no player, so a client that never joins fails here
                    // instead of waiting for the job's run cap (#3151). The ready check needs a
                    // player and the integrated server, so it reads false on the playerless ticks,
                    // which is exactly what the timeout now runs on.
                    boolean worldReady =
                            mc.player != null
                                    && mc.getSingleplayerServer() != null
                                    && GrugCore.getAdapter().isWorldReady(mc.player);
                    long now = System.currentTimeMillis();
                    GrugCiWorldWait.Decision decision = grug$ciWorldWait.decide(worldReady, now);
                    if (decision == GrugCiWorldWait.Decision.START_TESTS) {
                        System.out.println(
                                "[GRUG CI] CI mode active & player loaded after "
                                        + grug$ciWorldWait.elapsedMillis(now)
                                        + " ms. Firing tests!");
                        grug$testsRan = true;
                        if (WINDOW.beginRun()) {
                            stopTutorialForRun(mc);
                            shrinkViewForRun(mc);
                            minimiseParticlesForRun(mc);
                            grug$testRunner = new GrugTestRunner();
                            grug$testRunnerFromCI = true;
                            advanceTestRunner(mc);
                        }
                    } else if (decision == GrugCiWorldWait.Decision.FAIL_TIMEOUT) {
                        System.out.println("[GRUG CI] FAIL world readiness");
                        System.out.println(
                                "[GRUG CI] The client did not receive the world within "
                                        + (GrugCiWorldWait.TIMEOUT_MILLIS / 1000)
                                        + " seconds, so the tests were not started.");
                        grug$testsRan = true;
                    }
                }

                // The runner does one Test.tick() call per real tick, so that real ticks (and real
                // rendered frames) elapse between a test's own invocations.
                advanceTestRunner(mc);

                // A local run advances against the integrated server, so a server that goes away
                // mid-run, by quitting to title for example, cannot advance it again: the runner
                // would stay set and the end below would never be reached, leaving the window, the
                // dither, the particles, the tutorial, the view and the parked cursor behind for
                // the client's life (#1276). Ending it here routes it through the same restore a
                // finished run uses.
                GrugTestRunner localRunner = grug$testRunner;
                if (GrugLocalRun.endsOnLostServer(
                        mc.getSingleplayerServer() != null,
                        localRunner != null,
                        ClientForgeAdapter.levelReloadPendingFlag())) {
                    // The run will never tick again, so it lets go of what a live run owns before
                    // the end below clears it.
                    localRunner.abandon();
                    noteRunnerEnded(mc, localRunner);
                }

                // The run finishes on the server thread; restoring the window has to happen here on
                // the client thread.
                if (grug$testRunFinished) {
                    grug$testRunFinished = false;
                    WINDOW.endRun();
                    restoreTutorialAfterRun(mc);
                    restoreViewAfterRun(mc);
                    restoreParticlesAfterRun(mc);
                }

                updateCursorReadout(mc);

                // A captured frame must not depend on where the invisible cursor happens to be: the
                // game highlights the slot under the mouse and tooltips follow it, so park the
                // cursor in a corner outside the centered GUI for the duration of a run. The cursor
                // isn't drawn into the framebuffer, so this only removes that incidental state. A
                // joined client has no runner, but the server's tests capture its screen, so it
                // parks too (#1098).
                if ((grug$testRunner != null || grug$controlRunStarted) && mc.screen != null) {
                    WINDOW.parkCursor();
                }

                // A toast is transient client state that has nothing to do with the mod under test,
                // and a joined client is shown one nobody asked for: the "messages may be modified"
                // warning an unverified (offline) server produces. It sits in the corner for a few
                // seconds and lands in a capture, so a run clears them. See #1098.
                if (grug$testRunner != null || grug$controlRunStarted) {
                    mc.getToasts().clear();
                }

                // Registered once the manager exists, which is before any hot reload, so every
                // reload the flag below starts reports its finish through GrugReloadListener.
                if (!grug$reloadListenerRegistered
                        && mc.getResourceManager() instanceof ReloadableResourceManager manager) {
                    grug$reloadListenerRegistered = true;
                    manager.registerReloadListener(new GrugReloadListener());
                }

                // A client joined to a dedicated server has no server tick of its own, so nothing
                // polls its mods tree: poll it here, the way the 1.2.5 and StationAPI clients do,
                // so a file the test changed on the server's behalf reaches this client's reload.
                if (mc.level != null && mc.getSingleplayerServer() == null) {
                    for (String resource :
                            GrugModsWatcher.update(
                                    errorMsg -> {
                                        synchronized (GrugErrors.runtimeErrorQueue) {
                                            GrugErrors.runtimeErrorQueue.add(errorMsg);
                                        }
                                    })) {
                        LOGGER.info("Reloading changed resource: {}", resource);
                        GrugModLoader.reloadClientResources = true;
                    }
                }

                // Intercept the flag from the server tick thread
                // to trigger a client-side reload
                if (GrugModLoader.reloadClientResources) {
                    GrugModLoader.reloadClientResources = false;

                    // Trigger the reload and immediately clear the LoadingOverlay it creates. The
                    // overlay is what would complete the returned future, so the listener is the
                    // finish signal rather than that future.
                    GrugModLoader.reloadsOutstanding.incrementAndGet();
                    GrugModLoader.reloadBatches.addLast(GrugModsWatcher.takePendingReloadPaths());
                    mc.reloadResourcePacks();
                    mc.setOverlay(null);
                }

                // Process standard message queues directly in the local player's chat
                if (mc.player != null) {
                    synchronized (GrugErrors.runtimeErrorQueue) {
                        while (!GrugErrors.runtimeErrorQueue.isEmpty()) {
                            sendRedMessage(mc.player, GrugErrors.runtimeErrorQueue.poll());
                        }
                    }

                    synchronized (GrugErrors.printQueue) {
                        while (!GrugErrors.printQueue.isEmpty()) {
                            sendMessage(mc.player, GrugErrors.printQueue.poll(), "");
                        }
                    }
                }
            }
        }

        /**
         * The stand-in for the hotkey that starts a run on a server (#1040): a client launched with
         * GRUG_CI_CONNECT starts its run once it is in the world. Starting a run is the operator's
         * consent, so the client sets the run flag and tells the server, and does what a run's
         * start does to the window.
         */
        @GrugGenerated(
                "a joined client: no test the coverage gate counts can reach it, since only the"
                        + " multiplayer job launches one")
        private static void startControlRun(Minecraft mc) {
            if (GrugControlClientForge.connectionRunStarted()
                    || System.getenv("GRUG_CI_CONNECT") == null
                    || mc.player == null
                    || mc.level == null
                    || mc.getSingleplayerServer() != null
                    || !GrugCore.getAdapter().isWorldReady(mc.player)) {
                return;
            }
            // The second player of the 1.20.6 leg (#1027) joins before the starting client and
            // waits
            // for a file the run script writes once the server has accepted the first start. That
            // ordering is what makes the two real starts deterministic: the second player's start
            // arrives while a starter exists, so the server ignores it, and the player list's first
            // entry is not the starter the room is built for. It is set only on that client.
            String startFile = System.getenv("GRUG_CI_CONTROL_START_FILE");
            if (startFile != null) {
                if (!grug$controlRunWaited) {
                    grug$controlRunWaited = true;
                    System.out.println(
                            "[GRUG MULTIPLAYER] the second client is in the world and waits for"
                                    + " its start file");
                }
                if (!new java.io.File(startFile).isFile()) {
                    return;
                }
            }
            // A run this client started by hand owns the window until it ends, so this start is
            // refused and the client tries again on its next tick (#1213). Nothing is claimed for
            // a run the window refused: it owns no settings to put back, and the local run still
            // owns the window.
            if (!WINDOW.beginRun()) {
                return;
            }
            grug$controlRunStarted = true;
            stopTutorialForRun(mc);
            shrinkViewForRun(mc);
            minimiseParticlesForRun(mc);
            GrugControlClientForge.beginRun();
        }

        private static boolean grug$controlRunStarted = false;

        /** Whether the second player already said it is waiting for the run script's start file. */
        private static boolean grug$controlRunWaited = false;

        /**
         * Ends the run a joined client started, when the server ends it or the client leaves its
         * server, because a run belongs to the connection that started it. Puts back everything the
         * start changed, so the fog, vignette and lightmap pinning, the hidden cursor and the
         * parked mouse are the client's own again rather than a run's; until this existed they
         * outlived the connection, and later the end of the run. A run the window refused owns
         * nothing, so this does nothing for it.
         */
        static void endControlRun(Minecraft mc) {
            if (!grug$controlRunStarted) {
                return;
            }
            grug$controlRunStarted = false;
            WINDOW.endRun();
            restoreTutorialAfterRun(mc);
            restoreViewAfterRun(mc);
            restoreParticlesAfterRun(mc);
        }

        @GrugGenerated("dev-only: R runs tests and M forces the test resolution")
        private static void handleDevHotkeys(Minecraft mc) {
            // The polls consume the presses they report, so this has to run every tick a press is
            // meant to count. The tick it reports a run press in is the one that starts the run.
            // A client joined to a server has no integrated server to advance the run on, so the
            // press is refused before the window is taken: a run started there would never finish,
            // and the test-sized window, the dither, the particles, the tutorial, the view and the
            // parked cursor would stay for the client's life (#1271). A joined client's run is the
            // control run the server asks it for, which has its own checked start.
            boolean integratedServer = mc.getSingleplayerServer() != null;
            if (WINDOW.tick(KEYS, GrugDevHotkey.startsLocalRun(integratedServer))) {
                stopTutorialForRun(mc);
                shrinkViewForRun(mc);
                minimiseParticlesForRun(mc);
                grug$testRunner = new GrugTestRunner();
                grug$testRunnerFromCI = false;
                advanceTestRunner(mc);
            }
        }

        /** The tutorial step a run found, put back when the run ends. */
        private static TutorialSteps savedTutorialStep = null;

        /**
         * Stops the tutorial before a run starts, because its "Move with WASD" toast stays over the
         * world until the player moves and a run never moves them. Left alone, it appears about
         * five seconds into the run and sits over the right end of the coverage_render shape, which
         * is part of what the capture is compared against. Only the step is set: the tutorial's own
         * tick would recreate a stopped step from the option, so the option is what has to change,
         * and {@link #restoreTutorialAfterRun} puts back the step a run found.
         */
        @GrugGenerated("dev-only: the toast would land in a capture")
        private static void stopTutorialForRun(Minecraft mc) {
            if (savedTutorialStep == null) {
                savedTutorialStep = mc.options.tutorialStep;
                mc.getTutorial().setStep(TutorialSteps.NONE);
            }
        }

        /** Puts the tutorial step back, and only if a run changed it. */
        @GrugGenerated("dev-only: the toast would land in a capture")
        private static void restoreTutorialAfterRun(Minecraft mc) {
            if (savedTutorialStep != null) {
                mc.getTutorial().setStep(savedTutorialStep);
                savedTutorialStep = null;
            }
        }

        /** The render distance a run found, put back when the run ends. */
        private static Integer savedRenderDistance = null;

        /**
         * Shrinks the view to the smallest the game allows before a run starts.
         *
         * <p>A run's room is 13 blocks across, so a default view only streams in far chunks that
         * the light engine and the section rebuilds then have to work through. On a
         * software-rendered CI runner that work outlasts the test's tick budget, so the wait for
         * the world to settle before a capture never finishes. See #253.
         */
        @GrugGenerated("dev-only: the view is shrunk for a run")
        private static void shrinkViewForRun(Minecraft mc) {
            if (savedRenderDistance == null) {
                savedRenderDistance = mc.options.renderDistance().get();
                mc.options.renderDistance().set(2);
            }
        }

        /** Puts the render distance back, and only if a run changed it. */
        @GrugGenerated("dev-only: the view is shrunk for a run")
        private static void restoreViewAfterRun(Minecraft mc) {
            if (savedRenderDistance != null) {
                mc.options.renderDistance().set(savedRenderDistance);
                savedRenderDistance = null;
            }
        }

        /** The particle setting a run found, put back when the run ends. */
        private static ParticleStatus savedParticles = null;

        /**
         * Sets particles to minimal before a run starts, which drops every ordinary particle.
         * Particles come from the world's random, so a capture with one in it is a different
         * picture on every run, and a reference mod's particles, such as the redstone engine's
         * (#581), would fail its screenshots at random.
         */
        @GrugGenerated("dev-only: particles are turned down for a run")
        private static void minimiseParticlesForRun(Minecraft mc) {
            if (savedParticles == null) {
                savedParticles = mc.options.particles().get();
                mc.options.particles().set(ParticleStatus.MINIMAL);
                // The setting only stops new spawns, so drop what is alive (#1272).
                mc.particleEngine.setLevel(mc.level);
            }
        }

        /** Puts the particle setting back, and only if a run changed it. */
        @GrugGenerated("dev-only: particles are turned down for a run")
        private static void restoreParticlesAfterRun(Minecraft mc) {
            if (savedParticles != null) {
                mc.options.particles().set(savedParticles);
                savedParticles = null;
            }
        }

        @GrugGenerated("dev-only: cursor-coordinate readout while M holds the test resolution")
        private static void updateCursorReadout(Minecraft mc) {
            if (WINDOW.resolutionForced() && grug$testRunner == null) {
                updateCursorPositionReadout(mc);
            } else {
                grug$lastCursorX = Integer.MIN_VALUE;
                grug$lastCursorY = Integer.MIN_VALUE;
            }
        }

        private static void advanceTestRunner(Minecraft mc) {
            GrugTestRunner runner = grug$testRunner;
            if (runner == null) return;
            if (mc.getSingleplayerServer() == null || mc.player == null) {
                // A requested world reload has no player until the new world is ready, so there is
                // no test tick to give the runner. It still checks the reload's own deadline, so a
                // world that never comes back fails the run instead of waiting for the job's
                // timeout with no line naming the reload. A run that deadline ends has no player
                // tick left to notice it, so it is cleared here, which is what puts the window and
                // the client back. See #2145.
                runner.checkLevelReloadDeadline();
                if (runner.isFinished()) {
                    noteRunnerEnded(mc, runner);
                }
                return;
            }
            if (runner.startedTests() != grug$clicksTestMark) {
                // A test that starts leaves the previous test's click behind: one whose packet
                // never
                // reached the handler would otherwise hold this test's first click for the whole
                // timeout (#1094).
                grug$clicksTestMark = runner.startedTests();
                GrugClientClicks.reset();
            }
            // A client tick the lockstep did not count is one the server cannot act on yet,
            // because it is already a frame's worth of ticks behind: queueing a runner tick for it
            // is what ran the ticks the client made during a stall of the server thread back to
            // back afterwards. Dropping it coalesces them instead. See GrugTickLockstep and #709.
            if (!GrugGameClock.runnerTickDue) {
                return;
            }
            // Push the execution onto the server thread to prevent ghost blocks & crashes. The
            // whole advance happens there, so the runner's state is only ever touched by one
            // thread.
            //
            // The tick that starts the next test builds that test's room on the server thread,
            // which takes far longer than one frame, and a tick the client queues meanwhile is not
            // the new test's tick: it was meant for the test that is ending. The task carries the
            // number of tests started when it was queued and drops itself if a later start has
            // overtaken it, so a test's first tick is its first tick. See
            // GrugTestRunner#startedTests
            // and #717.
            long startsWhenQueued = runner.startedTests();
            // A click this client sent, whose packet the integrated server has not handled yet,
            // holds this tick: the assertion after a click has to land behind the click (#1094).
            // The hold is taken here, on the client thread, and the tick is simply not queued this
            // client tick; the next one queues it once the handler ran. It cannot be taken inside
            // the queued task, because that task runs on the integrated server's thread, where
            // MinecraftServer.execute runs a task inline instead of queueing it, so putting the
            // task back would recurse the server thread until it ran out of stack.
            if (GrugClientClicks.pending()) {
                return;
            }
            queueRunnerTick(mc, runner, startsWhenQueued);
        }

        /**
         * Queues one runner tick on the integrated server's thread, which is where the runner's
         * state is only ever touched.
         *
         * <p>The caller holds the tick back while a click packet is still unhandled, so a tick that
         * reaches the server here has the click's effect already applied.
         */
        private static void queueRunnerTick(
                Minecraft mc, GrugTestRunner runner, long startsWhenQueued) {
            Runnable tick =
                    new Runnable() {
                        @Override
                        public void run() {
                            Player serverPlayer =
                                    mc.getSingleplayerServer()
                                            .getPlayerList()
                                            .getPlayer(mc.player.getUUID());
                            if (serverPlayer == null) {
                                return;
                            }
                            // Tasks queued before an earlier one finished the run are stale;
                            // the runner has
                            // already been cleared, so skip them rather than dereferencing a
                            // null.
                            if (grug$testRunner != runner) {
                                return;
                            }
                            if (GrugTestRunner.queuedTickIsStale(
                                    startsWhenQueued, runner.startedTests())) {
                                return;
                            }
                            if (GrugClientClicks.pending()) {
                                // This tick was queued before the click it would read was applied;
                                // the client queues a frame's worth at a time, so several arrive
                                // while one is in flight. It is dropped rather than put back:
                                // MinecraftServer.execute runs a task inline on this thread, so
                                // putting it back would recurse, and running it later in a burst is
                                // the back-to-back ticking #709 forbids. The client queues the next
                                // tick, which runs once the handler applied the click (#1094).
                                return;
                            }
                            runner.tick(serverPlayer);
                            if (runner.isFinished()) {
                                noteRunnerEnded(mc, runner);
                            }
                        }
                    };
            mc.getSingleplayerServer().execute(tick);
        }

        /**
         * Clears a run that is over, whether its tests finished or its integrated server went away,
         * and asks the client tick to put back what the run took.
         *
         * <p>Called on the server thread by the run's own last tick, and on the client thread when
         * the server it advances against is gone, so both ends go through the one restore the
         * client tick performs. The disconnect does not run beside a queued tick: {@code
         * Minecraft.disconnect} waits in {@code runTick(false)}, which skips the client tick, until
         * the integrated server is shut down. The monitor keeps the check and the clear together
         * with the finish path's, so the run is ended once whichever thread reaches it first, and a
         * fresh run that has taken its place is left alone.
         *
         * <p>Clearing the runner is what the stale-tick check in {@link #queueRunnerTick} reads, so
         * a tick still queued when the server went away finds no runner and drops itself.
         */
        private static void noteRunnerEnded(Minecraft mc, GrugTestRunner runner) {
            boolean stopClient;
            synchronized (grug$runnerLock) {
                if (grug$testRunner != runner) {
                    return;
                }
                stopClient = grug$testRunnerFromCI;
                grug$testRunner = null;
                grug$testRunnerFromCI = false;
                grug$testRunFinished = true;
                // A click the last test still expected has no test left to hold a tick for, and the
                // next run starts its own count (#1094).
                GrugClientClicks.reset();
            }
            // Outside the monitor because stopping the client fires a Forge event, and a handler
            // must not run with the runner's monitor held. The hotkey path leaves the game running
            // so another R press can start a fresh run. A CI run whose server is gone cannot
            // finish, so the client stops rather than hangs.
            if (stopClient) {
                mc.stop();
            }
        }

        private static void applyWindowSize(Minecraft mc, int width, int height) {
            mc.getWindow().setWindowed(width, height);
            // The framebuffer fields only catch up when the GLFW callback is pumped, and the
            // screenshot size check reads them immediately, so set them explicitly too.
            mc.getWindow().setWidth(width);
            mc.getWindow().setHeight(height);
            mc.resizeDisplay();
        }

        /**
         * Prints the cursor position in the screenshot-crop convention (origin top left, window
         * pixels), the same pair {@link #readCursorPos()} answers for the run. Only prints when it
         * changed, and only while a screen is open and the window is at the test resolution.
         */
        @GrugGenerated("dev-only: cursor-coordinate readout")
        private static void updateCursorPositionReadout(Minecraft mc) {
            if (mc.getWindow().getWidth() != GrugScreenshots.WIDTH
                    || mc.getWindow().getHeight() != GrugScreenshots.HEIGHT
                    || mc.screen == null
                    || mc.getWindow().getScreenWidth() == 0
                    || mc.getWindow().getScreenHeight() == 0) {
                grug$lastCursorX = Integer.MIN_VALUE;
                grug$lastCursorY = Integer.MIN_VALUE;
                return;
            }

            // The pair cursorPos() answers, so chat and the run cannot name different pixels. The
            // guard above holds the framebuffer at the capture size, and the force reaches that by
            // sizing the window in screen points, so the point read here is that pixel too.
            double[] cursor = readCursorPos();
            int screenX = (int) Math.round(cursor[0]);
            int screenY = (int) Math.round(cursor[1]);

            if (screenX == grug$lastCursorX && screenY == grug$lastCursorY) {
                return;
            }
            grug$lastCursorX = screenX;
            grug$lastCursorY = screenY;
            sendMessage(mc.player, "Cursor: " + screenX + ", " + screenY, "");
        }

        private static void sendRedMessage(Player player, String text) {
            sendMessage(player, text, "\u00A7c");
        }

        private static void sendMessage(Player player, String text, String prefix) {
            if (player == null || text == null) return;

            String[] lines = text.split("\n");
            for (String line : lines) {
                LOGGER.info(prefix + line);
            }

            // A CI run is not watched, and the readout is drawn into every capture that reaches
            // down to it, so the log is all it gets. See #412.
            if (GrugReference.isCiChatSilenced()) return;

            // The wrapping every loader shares, so a line wraps the same whichever process said it
            // and a piece never ends in a space, which 1.2.5's chat cannot read (#1215).
            for (String piece : GrugChat.wrap(text)) {
                player.sendSystemMessage(Component.literal(prefix + piece));
            }
        }
    }

    /**
     * The properties of a block that draws its own geometry: it is not a full cube, so it does not
     * occlude, unless it declared set_opaque_cube, whose full, opaque cube occludes as a model
     * does. The game reads this once, when the block is built, so a hot reload that changes it
     * takes effect on the next start.
     */
    private static BlockBehaviour.Properties customRenderProperties(
            BlockBehaviour.Properties properties, GrugBlockData blockData) {
        return blockData.seeThrough() ? properties.noOcclusion() : properties;
    }
}
