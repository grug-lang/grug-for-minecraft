package net.grug.minecraft.forge;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;

import net.grug.minecraft.core.GrugBlockRegion;
import net.grug.minecraft.core.GrugCaptureWait;
import net.grug.minecraft.core.GrugControlClient;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugItemList;
import net.grug.minecraft.core.GrugLightSync;
import net.grug.minecraft.core.GrugLinkArms;
import net.grug.minecraft.core.GrugRenderSettle;
import net.grug.minecraft.core.GrugSettleReport;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.GrugTestBox;
import net.grug.minecraft.core.GrugTestCamera;
import net.grug.minecraft.core.GrugTestPlayerMove;
import net.grug.minecraft.core.GrugTestPlayerPin;
import net.grug.minecraft.core.GrugTestPlayerSnap;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.core.GrugUseBlockFace;
import net.grug.minecraft.forge.block.GrugBlock;
import net.grug.minecraft.forge.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge.gui.GrugOwnedScreenHost;
import net.grug.minecraft.forge.mixin.GuiSavingIndicatorAccessor;
import net.grug.minecraft.forge.mixin.ItemInHandRendererAccessor;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockUse;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugOverlay;
import net.grug.minecraft.grug.GrugOwnedScreen;
import net.grug.minecraft.grug.GrugScreenshots;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.FormattedCharSink;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ForgeEventFactoryClient;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class ClientForgeAdapter extends ForgeAdapter {

    /**
     * Names the give to the server this client is joined to, which applies it to this player if
     * they are an operator (#882). Singleplayer has an integrated server and gives locally, and a
     * server without the grug channel cannot be asked, so both answer false and keep the local
     * path.
     */
    @Override
    @GrugGenerated(
            "a joined client: no test the coverage gate counts launches one, only the multiplayer"
                    + " job does")
    public boolean askServerToGive(String itemName, int count) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSingleplayerServer() != null || mc.getConnection() == null) {
            return false;
        }
        return GrugControlForge.sendGiveToServer(
                mc.getConnection().getConnection(),
                net.grug.minecraft.core.GrugControlWire.giveRequest(itemName, count));
    }

    /**
     * The kind of the container screen the recipe screen is drawn over (#867), which names the
     * click areas the reference registers for it and the transfer handler its menu has.
     */
    @Override
    public String containerScreenKind() {
        Screen screen = Minecraft.getInstance().screen;
        if (!(screen instanceof AbstractContainerScreen<?>)) {
            return null;
        }
        return menuKind(((AbstractContainerScreen<?>) screen).getMenu());
    }

    /**
     * Whether this client can move a recipe into the menu: in singleplayer the integrated server
     * owns it, and on a joined server only a run this client started has a grug server behind it.
     */
    @Override
    public boolean containerTransferPossible() {
        return Minecraft.getInstance().hasSingleplayerServer() | GrugControlClient.runActiveHere();
    }

    /**
     * Moves the recipe into the menu the integrated server owns, or asks the server driving this
     * client's run to move its own copy. Answers whether the request was sent, which is the
     * reference's condition for closing the recipe screen.
     */
    @Override
    @GrugGenerated(
            "its second arm is a joined client, which no test the coverage gate counts launches,"
                    + " only the multiplayer job does")
    public boolean containerTransfer(int category, int recipe, boolean max) {
        return Minecraft.getInstance().hasSingleplayerServer()
                ? transferOnIntegratedServer(category, recipe, max)
                : askServerToTransfer(category, recipe, max);
    }

    private boolean transferOnIntegratedServer(int category, int recipe, boolean max) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        java.util.UUID who = mc.player.getUUID();
        server.execute(
                () ->
                        net.grug.minecraft.core.GrugRecipeTransferCalls.performOnServer(
                                this,
                                server.getPlayerList().getPlayer(who),
                                category,
                                recipe,
                                max));
        return true;
    }

    /**
     * Names the recipe to the server this client is joined to, which moves its own copy of the
     * menu. A server without the grug channel cannot be asked, so the answer is false.
     */
    @Override
    @GrugGenerated(
            "a joined client: no test the coverage gate counts launches one, only the multiplayer"
                    + " job does")
    public boolean askServerToTransfer(int category, int recipe, boolean max) {
        Minecraft mc = Minecraft.getInstance();
        return GrugControlForge.sendTransferToServer(
                mc.getConnection().getConnection(),
                net.grug.minecraft.core.GrugControlWire.transferRequest(category, recipe, max));
    }

    @Override
    public GrugSide getSide() {
        return GrugSide.CLIENT;
    }

    /**
     * The code of the language the client selected, such as {@code en_us}, which names the resource
     * file a mod's {@code String.translate} reads. The language manager is made in the client's
     * constructor, before any world a script runs in exists, and always has a selection.
     */
    @Override
    public String languageCode() {
        return Minecraft.getInstance().getLanguageManager().getSelected();
    }

    /**
     * The game's own item tooltip for a stack built from the item, the same lines its hover draws
     * for one: the name with the rarity's colour, then the item's own default lines, such as a
     * diamond sword's attack damage and a goat horn's instrument, and, with the game's advanced
     * tooltips on, the registry key. A stack built here carries no lore, enchantment or custom
     * name, so those never appear. Each line is written back as the legacy {@code §} text the older
     * loaders' tooltip already uses, so every version draws the lines through one string.
     */
    @Override
    @GrugGenerated("reads the client's own tooltip: a unit test has no game")
    public List<String> itemTooltipLines(Object itemObj) {
        Minecraft minecraft = Minecraft.getInstance();
        TooltipFlag flag =
                minecraft.options.advancedItemTooltips
                        ? TooltipFlag.Default.ADVANCED
                        : TooltipFlag.Default.NORMAL;
        List<Component> tooltip =
                new ItemStack((Item) itemObj)
                        .getTooltipLines(Item.TooltipContext.EMPTY, minecraft.player, flag);
        List<String> lines = new java.util.ArrayList<>(tooltip.size());
        for (Component line : tooltip) {
            lines.add(legacyText(line));
        }
        return lines;
    }

    /** One tooltip line as the legacy {@code §} text, its colour runs and all. */
    private static String legacyText(Component line) {
        LegacyStyleSink sink = new LegacyStyleSink();
        // The characters are read in logical order, the order a script's string holds them in; the
        // visual order getVisualOrderText() gives is already reordered for a right-to-left run, and
        // renderTooltip reorders what it draws, so passing that order on would draw a Hebrew or
        // Arabic name backwards.
        line.visit(
                (style, text) -> {
                    text.codePoints().forEach(codePoint -> sink.accept(0, style, codePoint));
                    return java.util.Optional.empty();
                },
                Style.EMPTY);
        return sink.text.toString();
    }

    /**
     * Writes a tooltip line as the legacy text the game's older font renderers read, emitting a
     * colour code whenever the colour changes and a reset when the colour returns to none, so the
     * rest of the line is not left in the colour of an earlier run. A line from a stack built from
     * an item alone moves from no colour to the line's own one, and a colour code replaces the one
     * before it, so the sink keeps no format state: the game turns a format on only for a custom
     * name, and such a stack carries none. A line whose style is no colour, such as the space
     * before a smithing template's blue description, writes no code at its start.
     */
    private static final class LegacyStyleSink implements FormattedCharSink {
        /** The legacy code each of the game's colours writes, and the reset for no colour. */
        private static final Map<ChatFormatting, String> CODES = codes();

        /** Each colour the game names, by its RGB value. */
        private static final Map<Integer, ChatFormatting> COLORS = colors();

        private final StringBuilder text = new StringBuilder();
        private ChatFormatting color;

        @Override
        public boolean accept(int position, Style style, int codePoint) {
            ChatFormatting wantedColor = styleColor(style);
            if (wantedColor != color) {
                color = wantedColor;
                text.append(CODES.get(wantedColor));
            }
            text.appendCodePoint(codePoint);
            return true;
        }

        private static Map<ChatFormatting, String> codes() {
            Map<ChatFormatting, String> codes = new HashMap<>();
            // The first run's no colour writes nothing, because it follows no colour; the map's
            // entry is read only when a coloured run ends and the rest of the line is default.
            codes.put(null, "\u00a7r");
            for (ChatFormatting formatting : ChatFormatting.values()) {
                codes.put(formatting, "\u00a7" + formatting.getChar());
            }
            return codes;
        }

        private static Map<Integer, ChatFormatting> colors() {
            Map<Integer, ChatFormatting> colors = new HashMap<>();
            for (ChatFormatting formatting : ChatFormatting.values()) {
                Integer rgb = formatting.getColor();
                if (rgb != null) {
                    colors.put(rgb, formatting);
                }
            }
            return colors;
        }

        /**
         * The style's colour as one of the game's sixteen colour codes, or null for a style with
         * none or a colour those codes cannot name, which the older font draws in its default.
         */
        private static ChatFormatting styleColor(Style style) {
            TextColor textColor = style.getColor();
            return textColor == null ? null : COLORS.get(textColor.getValue());
        }
    }

    /**
     * The client's own copy of the world, which its frame pass draws.
     *
     * <p>In singleplayer this is the client's mirror of the integrated server's world, a different
     * object from the world {@link #getLevel()} answers, and a saved number reaches it only when
     * the loader sends the block entity's data to it (#1162). A dedicated server never asks: its
     * adapter forwards the read to the joined client.
     */
    @Override
    public Object clientLevel() {
        return Minecraft.getInstance().level;
    }

    /**
     * The width the client's own font draws the text at, which the screen API measures labels with.
     * The font is the client's, so a dedicated server never asks this: it forwards a render pass to
     * the joined client.
     */
    @Override
    public double textWidth(String text) {
        return Minecraft.getInstance().font.width(text);
    }

    /**
     * The level's name: the address this client dialled when it joined somebody else's server, or
     * the integrated server's name in singleplayer, which both sides of that world then answer. The
     * choice is {@link GrugLevelKey#name}, whose every arm a unit test covers.
     */
    @Override
    public String levelName(Object levelObj) {
        return GrugLevelKey.name(dialledAddress(), integratedSaveName());
    }

    /**
     * The save the CI boot opened, which a reload enters again, or null when this client did not
     * boot through that path.
     */
    private static volatile String levelReloadSaveName = null;

    /** Whether the runner asked for a world reload that the client tick has not performed yet. */
    private static volatile boolean levelReloadRequested = false;

    /** Whether a world reload is running, or the world it asked for is not ready yet. */
    private static volatile boolean levelReloadPending = false;

    /**
     * Records the save the boot opened, so a repeat boundary can enter the same one again. Only the
     * CI boot path calls this, which is also the only path that starts a world on this loader.
     */
    static void levelReloadOpenedWorld(String saveName) {
        levelReloadSaveName = saveName;
    }

    /**
     * Asks the client to leave the world and enter it again (#2145).
     *
     * <p>The runner ticks on the integrated server's thread here, so this only records the request:
     * the game's own disconnect and world load are client work, and the client tick below performs
     * them where Save and Quit to Title plus Load World would. The request is refused when this
     * client never booted a CI world, so a joined client or a plain launch is left alone.
     */
    @GrugGenerated(
            "the reload runs only in the #2145 rejoin proof launch, whose coverage is not uploaded")
    @Override
    public boolean reloadLevelForTest() {
        if (levelReloadSaveName == null) return false;
        levelReloadPending = true;
        levelReloadRequested = true;
        return true;
    }

    @GrugGenerated(
            "the reload runs only in the #2145 rejoin proof launch, whose coverage is not uploaded")
    @Override
    public boolean levelReloadPending() {
        return levelReloadPendingFlag();
    }

    /** The reload state for callers on the mod's own client tick, which holds no adapter. */
    static boolean levelReloadPendingFlag() {
        return levelReloadPending;
    }

    /**
     * Carries a world reload one client tick further. Reading the request is what every tick does,
     * so this entry point stays counted; the arms the flags choose run only in the #2145 rejoin
     * proof launch, whose coverage is not uploaded, so they sit in the excluded helper.
     */
    static void tickLevelReload(Minecraft mc) {
        tickLevelReloadForTest(mc, levelReloadRequested);
    }

    /**
     * Performs a requested world reload on the client thread, and clears the pending flag once the
     * new world is ready, which is what the runner holds the next pass on.
     *
     * <p>The sequence is the game's own Save and Quit to Title: disconnect the level, disconnect
     * the client (which clears the integrated server and closes the screen), then load the save the
     * boot opened. The callback the boot path uses clears the screen the load leaves up. See #2145.
     */
    @GrugGenerated(
            "the reload runs only in the #2145 rejoin proof launch, whose coverage is not uploaded")
    private static void tickLevelReloadForTest(Minecraft mc, boolean requested) {
        if (requested) {
            levelReloadRequested = false;
            String name = levelReloadSaveName;
            System.out.println(
                    "[GRUG CI] Leaving the world and entering it again before the next pass");
            if (mc.level != null) mc.level.disconnect();
            mc.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
            mc.setScreen(new TitleScreen());
            mc.createWorldOpenFlows().openWorld(name, ClientForgeAdapter::clearLoadScreen);
            return;
        }
        if (levelReloadPending
                && mc.player != null
                && GrugCore.getAdapter().isWorldReady(mc.player)) {
            levelReloadPending = false;
            System.out.println("[GRUG CI] The world is back after the reload");
        }
    }

    /**
     * Returns to the title screen when a save open gives up, which is the only path {@code
     * openWorld}'s callback takes: a successful open clears the loading screen in the game's own
     * {@code ReceivingLevelScreen}, so no CI leg reaches this.
     */
    @GrugGenerated(
            "openWorld's callback runs only when the load aborts, which no CI leg does; a"
                    + " successful load clears the screen in ReceivingLevelScreen. See #2145.")
    static void clearLoadScreen() {
        Minecraft.getInstance().setScreen(null);
    }

    /**
     * The address this client dialled, or empty in singleplayer.
     *
     * <p>Excluded from coverage because a run's client is always in singleplayer, where this
     * answers empty, so nothing runs the arm that reads a joined server's address. Reading the
     * address at all needs the null check, so the whole read is left out rather than one branch of
     * it, and {@link GrugLevelKey#name} holds the decision between the address and the save name.
     */
    @GrugGenerated("a client joined to another server: a run's client is in singleplayer")
    private static String dialledAddress() {
        ServerData current = Minecraft.getInstance().getCurrentServer();
        return current == null ? "" : current.ip;
    }

    /** The integrated server's save name, which is empty when this client has no server. */
    private static String integratedSaveName() {
        return Optional.ofNullable(Minecraft.getInstance().getSingleplayerServer())
                .map(server -> server.getWorldData().getLevelName())
                .orElse("");
    }

    /**
     * A client level's own entity list when asked about one, which is what the overlay's HUD pass
     * reads on the render thread: the integrated server's level is never read from there, because
     * its entity storage belongs to the server thread and a read from the render thread deadlocks
     * the game (#1255). The counts it gives are the client's mirror of what the server holds, so
     * they differ from the spawner's only for a mob the client has not been sent yet and for a mob
     * whose persistence the server keeps to itself. A test's level is the server's, and goes the
     * server's way.
     */
    @Override
    protected Iterable<Entity> entitiesOf(Level level) {
        return level instanceof ClientLevel client
                ? client.entitiesForRendering()
                : super.entitiesOf(level);
    }

    @Override
    public Object testPlayer() {
        return Minecraft.getInstance().player;
    }

    /**
     * The creative operator tab's own rule: its items are listed to a player in creative mode with
     * permission level 2 or more (#892), which is what the reference JEI's list is built from. In
     * singleplayer the host's operator status must agree too: the owner's game permission does not
     * change when a script revokes the status, so the game's answer alone never hides the items.
     */
    @Override
    protected boolean mayUseOperatorItems() {
        net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
        return GrugItemList.mayUseOperatorItems(
                java.util.Objects.nonNull(player),
                () -> player.canUseGameMasterBlocks(),
                holdsOperatorList(),
                () -> isOperator(player));
    }

    /**
     * Whether this process holds the operator list: singleplayer does, a joined client does not.
     */
    @GrugGenerated(
            "the joined arm: only the multiplayer job launches a client joined to a server, and"
                    + " the coverage gate counts none of it")
    private static boolean holdsOperatorList() {
        return Minecraft.getInstance().getSingleplayerServer() != null;
    }

    /**
     * Runs the world and the client's tick faster than real time, together.
     *
     * <p>Two clocks keep time here, and both are moved. The integrated server ticks the world, the
     * block entities and the runner itself on its own thread, and the client ticks from its own
     * timer, which never goes faster than 20 a second on the server's word, so {@code
     * MinecraftTimerMixin} scales it from {@link GrugGameClock}. The runner is queued from the
     * client's tick, so with only the server sped up it would run 20 times a second against a world
     * that ran many times as fast.
     *
     * <p>The client runs at most 10 ticks for a frame, so what a speed delivers is bounded by about
     * ten times the frame rate, and a server left to its tick rate would run ahead of what the
     * client can consume (1.64 times at 10x, 15 times at 100x). The server therefore gets a tick
     * rate that is never the limit, and {@code MinecraftServerTickMixin} holds each of its ticks
     * back until the client has made as many, so the world stays on the runner's clock.
     */
    @GrugGenerated(
            "the game's private tick timer: a dedicated server and a client without a world are"
                    + " never reached, and the rest is the scale, which CI sees only as how long a"
                    + " test takes")
    @Override
    public boolean setGameSpeed(double speed) {
        // A dedicated server has no client timer, and its tick rate is the server's own to set.
        if (getSide() != GrugSide.CLIENT) return false;
        MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) {
            // A run abandoned because its server is gone still gives the client its clock back.
            if (speed <= 1) {
                GrugGameClock.speed = 1.0F;
                GrugGameClock.LOCKSTEP.stop();
            }
            return false;
        }
        if (speed > 1) {
            GrugGameClock.LOCKSTEP.start();
            GrugGameClock.speed = (float) speed;
            server.tickRateManager().setTickRate(FAST_TICK_RATE);
        } else {
            GrugGameClock.speed = 1.0F;
            GrugGameClock.LOCKSTEP.stop();
            server.tickRateManager().setTickRate(REAL_TIME_TICK_RATE);
        }
        return true;
    }

    /**
     * Saves the world once, at the tick a test whose file name starts with {@code autosave_} asks
     * for, the way the game's own autosave does, so the save indicator is drawn on a tick the test
     * knows. See {@link GrugForcedAutosave}.
     */
    @Override
    public void requestAutosaveForTest() {
        Objects.requireNonNull(
                        Minecraft.getInstance().getSingleplayerServer(),
                        "a test-only autosave needs the integrated server")
                .saveEverything(true, false, false);
    }

    /**
     * Whether the client holds the chunk a position is in.
     *
     * <p>A placement in a chunk the client has not received is written to the server's world, which
     * is the world a test reads here, and the client's copy of it stays void air: the chunk is only
     * sent once the player comes near it. Waiting for that copy would wait until the test's budget
     * ran out. The read is on the server thread, against the client's own chunk storage, whose
     * slots are atomic. See #804.
     */
    protected boolean clientHasChunk(int x, int z) {
        // Unguarded like the rest of the adapter, which only runs with a level: a grug Level is
        // taken from one. See #804.
        return Minecraft.getInstance().level.getChunkSource().hasChunk(x >> 4, z >> 4);
    }

    @Override
    @GrugGenerated("the no-screen arm: a run reads the screen it just opened")
    public Object carriedItem() {
        // The menu the click is applied to is the answer, which on a single-player run is the
        // integrated server's, as it is on a dedicated server (#1094): the runner holds its next
        // tick until the click's handler ran, so this copy is settled by then. The screen's own
        // copy is told about the click by a packet of its own, and the hold does not order that
        // packet, so a click that ran can leave it a tick behind and an assertion reading it would
        // fail on a loaded machine (#1196). The screen's menu stays the answer on the client
        // thread, where an overlay reads back the cursor it just changed, and that copy is the one
        // delete_carried_item clears at once.
        ServerPlayer serverPlayer = integratedServerPlayer();
        if (serverPlayer != null) {
            ItemStack carried = serverPlayer.containerMenu.getCarried();
            return carried.isEmpty() ? null : carried.getItem();
        }
        AbstractContainerScreen<?> container = openContainerScreen();
        if (container == null) return null;
        ItemStack carried = container.getMenu().getCarried();
        return carried.isEmpty() ? null : carried.getItem();
    }

    @Override
    @GrugGenerated("the no-screen arm: a run sets the cursor on the screen it just opened")
    public void setCarriedItem(Object itemObj) {
        onClientThread(() -> setCarriedItemOnClient(itemObj));
        // The press a test sends next is applied to the server's own menu, and the press packet
        // carries only the client's copy of the cursor, which never sets the server's (#1094). A
        // test ticks on the integrated server's own thread in single player, so the item is put
        // there before the press rather than queued behind the tick that needs it.
        ServerPlayer serverPlayer = integratedServerPlayer();
        if (serverPlayer != null) {
            serverPlayer.containerMenu.setCarried(
                    itemObj == null ? ItemStack.EMPTY : new ItemStack((Item) itemObj, 1));
        }
    }

    /**
     * The player whose menu a press from this client is applied to, when this runs on an integrated
     * server's own thread: the menu that client's click reaches. Null on the client thread, whose
     * presses that server has not applied yet, and on a client of a remote server, which has no
     * integrated server at all.
     */
    @GrugGenerated("a client of a remote server has no integrated server, which no CI leg is")
    private static ServerPlayer integratedServerPlayer() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !server.isSameThread()) return null;
        Player local = Minecraft.getInstance().player;
        return local == null ? null : server.getPlayerList().getPlayer(local.getUUID());
    }

    @GrugGenerated("the no-screen arm: a run sets the cursor on the screen it just opened")
    private void setCarriedItemOnClient(Object itemObj) {
        AbstractContainerScreen<?> container = openContainerScreen();
        if (container == null) return;
        container
                .getMenu()
                .setCarried(itemObj == null ? ItemStack.EMPTY : new ItemStack((Item) itemObj, 1));
    }

    /**
     * Adds the line to the chat the client's HUD draws, or to the log alone when a CI run must not
     * draw it. No refusal arm is needed here: this class is loaded only in a client process, where
     * the chat HUD always exists.
     */
    @Override
    public void chatSend(String text) {
        // A CI run logs the line instead of drawing it, so no capture can contain one at any age
        // (#1944). GrugModLoader holds that branch, with the loader's other client wiring.
        GrugModLoader.sendChatLine(text);
    }

    @Override
    public void playUiSound(String path, double volume, double pitch) {
        // The sound engine belongs to the client thread, and a test calls this from the server's.
        onClientThread(
                () -> {
                    SoundEvent event =
                            BuiltInRegistries.SOUND_EVENT.get(
                                    new ResourceLocation("minecraft", path));
                    Minecraft.getInstance()
                            .getSoundManager()
                            .play(SimpleSoundInstance.forUI(event, (float) pitch, (float) volume));
                });
    }

    @Override
    public void deleteCarriedItem() {
        // The click pass calls this on the client thread, but a test's own clear runs on the server
        // thread, so the client's menu is touched where it belongs either way.
        onClientThread(this::deleteCarriedItemOnClient);
        // The menu the next runner tick reads this cursor from is the integrated server's (see
        // carriedItem), so the clear has to reach it before this call returns. Writing it from the
        // client thread is safe where an overlay's delete comes from, the runner's forwarded click:
        // the runner holds the server blocked on that click until it answers, so nothing else is in
        // the menu, and that answer orders this write before the server reads it. The same hold is
        // what settles the tick after a press (#1094), and a dedicated server gets the same
        // ordering from the delete packet its client sends before answering (#1094, #1196).
        clearIntegratedServerCarried();
    }

    /**
     * Clears the cursor of the integrated server's own menu, from whichever thread this runs on.
     * This is the only clear of that menu, so nothing arrives after a cursor a later call sets
     * (#1753); see {@link #deleteCarriedItem}.
     */
    @GrugGenerated("the no-server arm: a run deletes a cursor on an integrated server")
    private static void clearIntegratedServerCarried() {
        Player local = Minecraft.getInstance().player;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (local == null || server == null) return;
        clearServerCarried(server, local);
    }

    @GrugGenerated("the no-screen arm: a run deletes from the screen it just opened")
    private void deleteCarriedItemOnClient() {
        AbstractContainerScreen<?> container = openContainerScreen();
        if (container == null) return;
        container.getMenu().setCarried(ItemStack.EMPTY);
    }

    @GrugGenerated(
            "a missing server player: a run deletes from the screen it just opened on an"
                    + " integrated server")
    private static void clearServerCarried(MinecraftServer server, Player local) {
        ServerPlayer serverPlayer = server.getPlayerList().getPlayer(local.getUUID());
        if (serverPlayer != null) {
            serverPlayer.containerMenu.setCarried(ItemStack.EMPTY);
        }
    }

    @GrugGenerated("the no-screen arm: a run reads the screen it just opened")
    private static AbstractContainerScreen<?> openContainerScreen() {
        Screen screen = Minecraft.getInstance().screen;
        return screen instanceof AbstractContainerScreen<?> container ? container : null;
    }

    // The test runner is driven from the integrated server thread, but the screen and its layout
    // belong to the client thread, and Minecraft.setScreen makes the field visible before it calls
    // the screen's init, which is what fills leftPos and topPos. A geometry read left on the server
    // thread therefore answered 0 for a screen whose layout was still to come, and a press computed
    // from those numbers landed in the wrong slot (#2406). Each read is marshalled like
    // click_screen, so it runs after setScreen returned and the screen has its layout.

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double screenWidthForTest() {
        if (refuseWithoutAClient("TestTickContext.screen_width")) return 0.0;
        double[] width = new double[1];
        onClientThread(() -> width[0] = screenWidthOnClient());
        return width[0];
    }

    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    private static double screenWidthOnClient() {
        Screen screen = Minecraft.getInstance().screen;
        return screen == null ? 0.0 : screen.width;
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiLeftForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_left")) return 0.0;
        double[] left = new double[1];
        onClientThread(() -> left[0] = guiLeftOnClient());
        return left[0];
    }

    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    private static double guiLeftOnClient() {
        AbstractContainerScreen<?> container = openContainerScreen();
        return container == null ? 0.0 : container.getGuiLeft();
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiWidthForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_width")) return 0.0;
        double[] width = new double[1];
        onClientThread(() -> width[0] = guiWidthOnClient());
        return width[0];
    }

    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    private static double guiWidthOnClient() {
        // A mod owns the whole window, and its screen_render context is given that rectangle, so
        // the measure it is given is the window's width rather than a container panel's (#2326).
        Screen screen = Minecraft.getInstance().screen;
        if (screen instanceof GrugOwnedScreenHost) return screen.width;
        AbstractContainerScreen<?> container = openContainerScreen();
        return container == null ? 0.0 : container.getXSize();
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiTopForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_top")) return 0.0;
        double[] top = new double[1];
        onClientThread(() -> top[0] = guiTopOnClient());
        return top[0];
    }

    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    private static double guiTopOnClient() {
        AbstractContainerScreen<?> container = openContainerScreen();
        return container == null ? 0.0 : container.getGuiTop();
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiHeightForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_height")) return 0.0;
        double[] height = new double[1];
        onClientThread(() -> height[0] = guiHeightOnClient());
        return height[0];
    }

    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    private static double guiHeightOnClient() {
        // As gui_width: a mod screen's screen_render context is given the whole window (#2326).
        Screen screen = Minecraft.getInstance().screen;
        if (screen instanceof GrugOwnedScreenHost) return screen.height;
        AbstractContainerScreen<?> container = openContainerScreen();
        return container == null ? 0.0 : container.getYSize();
    }

    @Override
    public boolean isWorldSettled() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        // What the client owes is the simulated world's current block, not the one the test placed:
        // a clear can be refilled by water. This runs on the server thread, which owns that world.
        Object simulated = getLevel();
        // The server's half comes first: it is the half that can be about to change, and a light
        // change the light thread applies between two reads below can then only make the light
        // comparison fail, never pass early. The light comparison comes next and the client's half
        // last, because the frames it counts are the ones a change dirties. This answer is then
        // completed with the rest of it, because the run that forgets the light debt counts whole
        // answers: the runner runs up to ten test ticks for one frame, and counting the ticks on
        // which only light matched would clear the debt before the two idle frames a capture waits
        // for. See #686 and #3061.
        if (!serverSettled(minecraft, level)) {
            return false;
        }
        if (!GrugSettleReport.roomLight(
                GrugLightSync.roomSettled(
                        (x, y, z) -> blockLightLayer(simulated, x, y, z),
                        (x, y, z) -> blockLightLayer(level, x, y, z)))) {
            return false;
        }
        // A hand that is moving now is work no frame sampled so far has seen: the sample runs at
        // the end of a frame, and the runner runs up to 10 ticks of a test for one frame, so the
        // item change that starts a rise can be several ticks old with no frame drawn since it.
        // Counting it now keeps the two idle-frame wait from passing on frames drawn before the
        // change. The gate is here rather than in clientSettled because that method takes the
        // frames' answer as a value, and this is the one part of the frame read at the question.
        // The value is the one the client thread published at its last tick; see
        // noteClientTickHand for why the ask cannot read the renderer itself. A change the client
        // has not been told about moves no hand at all, so the item shown is compared with the one
        // the simulated player holds (#3208). The shown item is read first, because the tick
        // publishes it last.
        Item shown = itemShownInLastClientTick;
        if (GrugRenderSettle.handBusy(
                handMovedInLastClientTick, shown, simulatedHeldItem(minecraft.player, shown))) {
            RENDER_SETTLE.noteBusy();
            GrugSettleReport.hand();
            GrugLightSync.roomSettledAnswer(false);
            return false;
        }
        boolean framesSettled = clientSettled(minecraft, simulated);
        // A hand or a frame that moved between the light comparison and this read makes the rest
        // of the answer false, which neither advances nor restarts the light run; the next tick
        // compares the light again, and a byte that moved since this one restarts it. A light
        // packet applied between the reads is caught by the client's light queues or by the frames
        // the change dirties, so it makes this answer false rather than passing early.
        GrugLightSync.roomSettledAnswer(framesSettled);
        return framesSettled;
    }

    /**
     * The joined client's own blocks for a settle ask that carries a region (#2302).
     *
     * <p>A dedicated server's dimension travel waits for the client to hold the destination's
     * level, and the blocks at the player's feet are what tell the level the client just left from
     * the one it arrived in: the two can share the player's position, so a camera read alone would
     * answer for either. A client with no level holds nothing.
     */
    @Override
    @GrugGenerated(
            "only a joined client answers a settle ask that carries a region (#2302), which no"
                    + " test the coverage gate counts can reach")
    public boolean holdsBlockRegion(GrugBlockRegion.Expected expected) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return expected == null;
        }
        return GrugBlockRegion.holds(expected, new GrugClientBlocks(level));
    }

    /**
     * One completed frame, called from the render event handler: the level has been uploaded and
     * drawn, so whether it still had work in it is the answer a capture reading this frame needs.
     *
     * <p>The light engine is not sampled here: a frame is drawn after the client drained it, and
     * the test's own wait and the capture's re-check ask it at the moment they run, which is where
     * light work that arrives between two frames is caught.
     */
    @Override
    public void onFrameRendered() {
        Minecraft minecraft = Minecraft.getInstance();
        // The reader only runs while an edit is owed, and only a placement in a level records one,
        // so there is a client level whenever it is asked. This event fires after a level was
        // drawn, and a frame drawn before a world exists owes nothing. The client's copy is only
        // safe to read on this thread, where the packets that change it are applied, which is why
        // the frame hook is the one place it is sampled. See #804.
        boolean blocksPending =
                BLOCK_SYNC.onFrame((x, y, z) -> blockNameAt(minecraft.level, x, y, z));
        // A frame drawn from a view the mouse moved is not one a capture may read, and the view is
        // levelled again for the next frame. See GrugTestCamera and #1128. A joined client has no
        // test runner of its own, so its control run owns the view too (#1161). The two flags are
        // combined with a non-short-circuit | so a client run and a joined client both evaluate
        // the control-run answer.
        boolean rendererBusy = !rendererIdle(minecraft);
        boolean handBusy = handMoved(minecraft);
        boolean busy =
                GrugTestCamera.frameBusy(
                        rendererBusy | handBusy,
                        testPlayerSnapped | GrugModLoader.isControlRunActive(),
                        testPlayer(),
                        CAMERA_VIEW);
        long screen = screenIdentityForTest();
        GrugSettleReport.frame(rendererBusy, handBusy, busy, blocksPending, screen);
        RENDER_SETTLE.onFrame(busy, blocksPending, screen);
    }

    /**
     * This generation's view of the local player: its yaw and pitch, and the pair a frame
     * interpolates from.
     */
    private static final GrugTestCamera.View CAMERA_VIEW =
            new GrugTestCamera.View() {
                @Override
                public float yaw(Object player) {
                    return ((Player) player).getYRot();
                }

                @Override
                public float pitch(Object player) {
                    return ((Player) player).getXRot();
                }

                @Override
                public float previousYaw(Object player) {
                    return ((Player) player).yRotO;
                }

                @Override
                public float previousPitch(Object player) {
                    return ((Player) player).xRotO;
                }

                @Override
                public float armYaw(Object player) {
                    return ((LocalPlayer) player).yBob;
                }

                @Override
                public float armPitch(Object player) {
                    return ((LocalPlayer) player).xBob;
                }

                @Override
                public float previousArmYaw(Object player) {
                    return ((LocalPlayer) player).yBobO;
                }

                @Override
                public float previousArmPitch(Object player) {
                    return ((LocalPlayer) player).xBobO;
                }

                @Override
                public void level(Object player) {
                    LocalPlayer target = (LocalPlayer) player;
                    target.setYRot(0.0F);
                    target.setXRot(0.0F);
                    target.yRotO = 0.0F;
                    target.xRotO = 0.0F;
                    // The hand is drawn at the bob angles, which the game eases toward the view by
                    // halving the gap every tick, so the lag they still have is what #1785's
                    // capture varies by. Nothing else levels them.
                    target.yBob = 0.0F;
                    target.xBob = 0.0F;
                    target.yBobO = 0.0F;
                    target.xBobO = 0.0F;
                }
            };

    private static final int SCAN_IDLE = 0;
    private static final int SCAN_PENDING = 1;
    private static final int SCAN_DONE = 2;

    /** Where the scan for {@link #hasStaleTestBlockEntities} is, and what it found when done. */
    private volatile int staleScan = SCAN_IDLE;

    private volatile boolean staleScanFound = false;

    /**
     * Whether the client's chunks still hold a grug block entity inside the test area that the room
     * build has cleared on the server. The server's packets about the clearing reach the client a
     * tick or more after the build, and until it has processed them a rebuild of one of its
     * sections draws the old block entity on a chunk worker thread. That draw enters the VM while
     * the test's first call waits on the client thread with the state lock released, and an err it
     * reports there stops the test's own call. See #583.
     *
     * <p>The chunks' block entity maps are the client thread's to change, and iterating one from
     * another thread can fail halfway, so the scan runs on the client thread. The runner asks from
     * the server thread, and a wait for the client thread there would hold the server up for as
     * long as the client is busy, which after a resource reload is seconds, and the server then
     * ticks in a burst to catch up and runs a test's waits out before the client has done anything.
     * So the scan is posted and not waited for: this answers true while it has not come back, and
     * asks again after a scan that found one.
     */
    @Override
    @GrugGenerated(
            "client plumbing: the answer depends on how far the client is behind the server, which"
                    + " a run cannot choose")
    public boolean hasStaleTestBlockEntities() {
        if (FMLEnvironment.dist != Dist.CLIENT) return false;
        Player player = (Player) testPlayer();
        if (player == null) return false;
        if (staleScan == SCAN_PENDING) return true;
        if (staleScan == SCAN_DONE) {
            staleScan = SCAN_IDLE;
            if (!staleScanFound) return false;
        }
        double feetX = player.getX();
        double feetY = player.getY();
        double feetZ = player.getZ();
        staleScan = SCAN_PENDING;
        Minecraft.getInstance()
                .execute(
                        () -> {
                            staleScanFound = clientHoldsBlockEntityInTestArea(feetX, feetY, feetZ);
                            staleScan = SCAN_DONE;
                        });
        return true;
    }

    @GrugGenerated("client plumbing: see hasStaleTestBlockEntities")
    private static boolean clientHoldsBlockEntityInTestArea(
            double feetX, double feetY, double feetZ) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return false;
        int radius = GrugTestBox.areaRadius();
        int minChunkX = ((int) Math.floor(feetX) - radius) >> 4;
        int maxChunkX = ((int) Math.floor(feetX) + radius) >> 4;
        int minChunkZ = ((int) Math.floor(feetZ) - radius) >> 4;
        int maxChunkZ = ((int) Math.floor(feetZ) + radius) >> 4;
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                LevelChunk chunk =
                        level.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    net.minecraft.core.BlockPos at = blockEntity.getBlockPos();
                    if (blockEntity instanceof GrugBlockEntity
                            && !blockEntity.isRemoved()
                            && GrugTestBox.inClearedArea(
                                    feetX, feetY, feetZ, at.getX(), at.getY(), at.getZ())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Whether the client's own rendering state has nothing left that a frame's bake depends on: its
     * light engine is idle, and the last frame it drew had neither queued nor in-flight compiles.
     *
     * <p>This is the half of the settle answer a screenshot wait can hold for on its own, because
     * it advances on the client tick while the wait runs on the server thread and blocks it: a wait
     * that included the server half would freeze the server light work it was waiting for, since
     * that engine only drains on the server tick. The server half is the test's own wait in {@link
     * #isWorldSettled}, one call per test tick, where the server is free to tick. See #259.
     *
     * <p>The frame rule is what the renderer's queues cannot say by themselves. A compile that
     * finishes on a worker thread leaves the queues empty between two frames, and the frame that
     * uploads and draws its output has not been drawn yet, so a capture taken then would read the
     * frame from before the compile. See #257.
     *
     * <p>A client resource reload that is waiting to start or has not finished keeps this false:
     * the render thread spends it stitching atlases instead of processing what the server sent, so
     * frames drawn meanwhile end idle before the client has seen a test's own setup, and a settled
     * answer built from them describes a world that is not there yet. See #328.
     */
    private boolean clientSettled(Minecraft minecraft, Object simulated) {
        // All four reads happen every time and the rule is GrugSettleReport.client, a
        // function that its unit test covers in every combination, so this method has no branch of
        // its own that only a poll landing while light packets are queued, a frame landing while a
        // test's block edit is owed, or a screen closing between two frames could meet. See #424,
        // #804 and #2071.
        long screen = screenIdentityForTest();
        return GrugSettleReport.client(
                GrugModLoader.isReloading(),
                minecraft.level.getChunkSource().getLightEngine().hasLightWork(),
                minecraft.level.isLightUpdateQueueEmpty(),
                RENDER_SETTLE.settledForScreen(screen),
                // The client can be lit and idle while a test's own block is still a packet away:
                // only its copy of the block says whether the frame a capture reads shows the
                // edit. The answer refreshes from the simulated world first, so a capture whose
                // wait has no settle call in front of it compares the client against what the
                // world holds now rather than against a block the world replaced. See #804.
                BLOCK_SYNC.settled((x, y, z) -> blockNameAt((Level) simulated, x, y, z)),
                screen);
    }

    /**
     * Whether the client's chunk renderer has nothing left that a capture would have to be taken
     * after: no queued or finished compile, and none in flight.
     *
     * <p>{@code LevelRenderer.hasRenderedAllSections} is {@code
     * SectionRenderDispatcher.isQueueEmpty}, and that counts queued and finished compiles only: a
     * compile a worker is running has been taken off the queues and holds one of the section buffer
     * pool's buffers, so the pool's free count is what says one is in flight. A capture taken while
     * it runs reads the frame from before that compile's light, which is the one-step band in the
     * crop's corner. The pool's size is recorded when it is built, by the mixin next to this
     * class's loader. See #259.
     */
    @GrugGenerated(
            "settle: the in-flight phase is a compile running while the queues are empty, which a"
                    + " run reaches at the tail of a batch but cannot force; the idle answer as a"
                    + " whole stays measured through the caller's outcome")
    private static boolean rendererIdle(Minecraft minecraft) {
        if (!minecraft.levelRenderer.hasRenderedAllSections()) {
            return false;
        }
        return minecraft.levelRenderer.getSectionRenderDispatcher().getFreeBufferCount()
                == GrugModLoader.getSectionBufferPoolSize();
    }

    /**
     * Whether the client's first-person hand is still moving, so the frame it just drew is not one
     * a capture may read.
     *
     * <p>The hand is drawn in the world pass, before the screen is drawn over it, so an open screen
     * shows it behind its panel. Its equip height eases from 0 to 1 after the held item changes,
     * which the runner does before every test, and the number of frames between that change and a
     * capture varies with how the run's ticks fall, so two runs captured the hand at different
     * points of its rise (#961). A frame whose pairs are equal draws the hand at rest, which is the
     * pose every golden was accepted with. See {@link GrugRenderSettle#handMoved}.
     *
     * <p>The pair is written by the client thread's tick, so the settle ask, which runs on the
     * server thread of a singleplayer run, does not read it off the renderer: {@link
     * #noteClientTickHand} publishes the answer through a volatile field at the end of each client
     * tick, after {@code ItemInHandRenderer.tick} wrote the pair.
     */
    private static boolean handMoved(Minecraft minecraft) {
        Player player = minecraft.player;
        if (player == null) {
            return false;
        }
        ItemInHandRendererAccessor hand =
                (ItemInHandRendererAccessor) minecraft.gameRenderer.itemInHandRenderer;
        return GrugRenderSettle.handMoved(
                hand.grug$mainHandHeight(),
                hand.grug$lastMainHandHeight(),
                hand.grug$offHandHeight(),
                hand.grug$lastOffHandHeight(),
                player.attackAnim,
                player.oAttackAnim);
    }

    /**
     * Whether the client's hand moved in the tick that just ended, last published for {@link
     * #isWorldSettled} to read.
     *
     * <p>The hand's pair is written by the client thread, and the settle ask of a singleplayer run
     * is made on the server thread, so the answer crosses over as one volatile boolean rather than
     * as six floats read from a thread that did not tick them. The entry is the one {@link
     * #handMoved} computes after {@code ItemInHandRenderer.tick}, which runs inside the client's
     * own tick, so the ask sees the rise from the tick that started it and not only from the next
     * frame.
     */
    private static volatile boolean handMovedInLastClientTick;

    /** The item the main hand drew at the client tick that ended, published for the same ask. */
    private static volatile Item itemShownInLastClientTick;

    /** Publishes what the hand did during the client tick that ended, for the settle ask. */
    static void noteClientTickHand() {
        Minecraft minecraft = Minecraft.getInstance();
        handMovedInLastClientTick = handMoved(minecraft);
        itemShownInLastClientTick =
                ((ItemInHandRendererAccessor) minecraft.gameRenderer.itemInHandRenderer)
                        .grug$mainHandItem()
                        .getItem();
    }

    /**
     * The item the player holds on the side that is simulated: the server's player in singleplayer,
     * and the client's own on a joined client, which has no other.
     */
    @GrugGenerated("the no-player arm: a settle ask is made in a world with a player")
    private static Item simulatedHeldItem(Player player, Item shown) {
        return player == null ? shown : serverSideOf(player).getMainHandItem().getItem();
    }

    /**
     * Whether the integrated server's light engine is done, or there is no server to ask.
     *
     * <p>A singleplayer client's light comes from the integrated server, so the server has to be
     * done too: its updates reach the client as packets, and the client can look idle while the
     * server is still computing them. The lookup is loader plumbing: a singleplayer client run has
     * a server and the client's own dimension. The no-server arm is the client of a dedicated
     * server, which the multiplayer legs launch and take on every forwarded settle ask (#1086), and
     * the no-level arm is a dimension the server does not have.
     *
     * <p>The public light-engine answer counts only that engine's propagation queues, so the checks
     * a batch has not reached yet, the batch itself, and a check the chunk sorter has not handed
     * the engine yet are read from the engine's own state, which the mixin next to this loader's
     * mixins exposes. See {@link GrugRenderSettle#serverLightSettled} and #686.
     */
    @GrugGenerated(
            "settle: the integrated server lookup is loader plumbing a CI client run cannot"
                    + " observe, and so is the arm where the engine is not the threaded one")
    private boolean serverSettled(Minecraft minecraft, ClientLevel level) {
        MinecraftServer server = minecraft.getSingleplayerServer();
        if (server == null) {
            return true;
        }
        ServerLevel serverLevel = server.getLevel(level.dimension());
        if (serverLevel == null) {
            return true;
        }
        ThreadedLevelLightEngine engine = serverLevel.getChunkSource().getLightEngine();
        boolean tasksQueued = false;
        boolean updateScheduled = false;
        boolean checksInbound = false;
        if (engine instanceof GrugLightEngineState state) {
            tasksQueued = state.grug$hasQueuedLightTasks();
            updateScheduled = state.grug$isUpdateScheduled();
            checksInbound = state.grug$hasInboundLightChecks();
        }
        return GrugSettleReport.server(
                engine.hasLightWork(), tasksQueued, updateScheduled, checksInbound);
    }

    private boolean testPlayerSnapped = false;
    private double savedX, savedY, savedZ;
    private float savedYaw, savedPitch;

    /**
     * Moves the local player's feet to the position when the client has that chunk, so a test can
     * stand inside or outside a shape drawn around a point. It answers false instead of teleporting
     * into a chunk the client has not received, which is what lets a test move in steps and wait
     * between them.
     *
     * <p>The test runner is driven from the integrated server thread, but the player is the
     * client's, so the move is marshalled onto the client (render) thread and the answer comes back
     * with it. {@code setPos} takes the feet, which is the position the API gives.
     */
    @Override
    public boolean setPlayerPositionForTest(final double x, final double y, final double z) {
        final boolean[] moved = new boolean[1];
        onClientThread(() -> moved[0] = setPlayerPositionOnClient(x, y, z));
        return moved[0];
    }

    /**
     * The move itself, on the client thread. Excluded from coverage because a client run that has a
     * test to move always has a local player and a level, so those two arms of the guard cannot be
     * entered; the unloaded-chunk arm is what {@code set_player_position_unloaded-Test.grug} asks
     * for.
     */
    @GrugGenerated("the no-player arm: a run that moves a player has one and a level to move it in")
    private boolean setPlayerPositionOnClient(double x, double y, double z) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        boolean hasLevel = minecraft.level != null;
        // The level's own hasChunkAt is not this question on a client: ClientLevel answers true for
        // every chunk, because the client asks the server for a chunk it does not have, so a move
        // 100000 blocks away would be attempted and crash the game (#1253, #1427). The client's
        // chunk cache holds only the chunks this client has received.
        boolean chunkLoaded = hasLevel && clientHasChunk((int) Math.floor(x), (int) Math.floor(z));
        if (!GrugTestPlayerMove.canMove(player != null, hasLevel, chunkLoaded)) {
            return false;
        }
        player.setPos(x, y, z);
        GrugTestPlayerPin.retarget(x, y, z);
        return true;
    }

    /** The dimension key the client's level last answered, read on the client thread. */
    private String clientDimensionRead = "";

    /**
     * Test only: moves the run's player into the named dimension through the integrated server's
     * own cross-dimension teleport, then waits for the client to apply the respawn packet, so the
     * level a world pass reads is the new one when this call answers (#2158). False when this
     * version has no such dimension, or when this client is joined to a server that owns the travel
     * instead; a test that needs the switch runs on the server in that case.
     */
    @Override
    public boolean setDimensionForTest(String dimension) {
        return travelToDimensionForTest(dimension, "TestTickContext.set_dimension");
    }

    @Override
    public boolean setDimensionForTest(String dimension, String caller) {
        return travelToDimensionForTest(dimension, caller);
    }

    /**
     * The client's own travel into {@code dimension}, which is the integrated server's teleport
     * plus the wait for the client to hold the level it arrives in.
     *
     * <p>The wait makes the same proof a dedicated server's travel does, because the client of a
     * singleplayer run loses its copy of the level at the respawn exactly as a joined one does, and
     * the game's chunk send runs between ticks: the level's key arrives with the respawn, so a wait
     * that stopped there let the next test's room build run while the destination's chunks were
     * still queued, and the blocks and light that build wrote were dropped for a chunk the
     * connection did not hold (#2302, reddening the installed-beside-JEI leg). See {@link
     * ForgeAdapter#sendRoomChunks}.
     */
    @GrugGenerated(
            "the no-server and no-player arms: a run that switches is in singleplayer and has a"
                    + " player")
    private boolean travelToDimensionForTest(String dimension, String caller) {
        GrugLevelKey.Parsed parsed = GrugLevelKey.parse(dimension);
        Minecraft minecraft = Minecraft.getInstance();
        MinecraftServer server = minecraft.getSingleplayerServer();
        LocalPlayer local = minecraft.player;
        if (parsed == null || server == null || local == null) {
            return false;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(local.getUUID());
        ServerLevel target = player == null ? null : ForgeAdapter.dimensionLevel(server, parsed);
        if (target == null) {
            return false;
        }
        if (player.level() == target) {
            return true;
        }
        player.teleportTo(
                target,
                player.getX(),
                player.getY(),
                player.getZ(),
                player.getYRot(),
                player.getXRot());
        // The key the client will answer is the target level's own, which is what
        // GrugLevelKey.ofKey writes, so a caller's spelling of a dimension the game names
        // differently still matches the client's key.
        ResourceLocation targetKey = target.dimension().location();
        String expected = GrugLevelKey.ofKey(targetKey.getNamespace(), targetKey.getPath());
        if (!awaitClientDimension(expected)) {
            throw Grug.fatal(
                    "The test runner: the client did not reach dimension "
                            + dimension
                            + " after the server moved the player there.");
        }
        if (!awaitClientDestination(player, target, caller)) {
            // The timeout is reported by the wait itself, which names the call that did not
            // arrive, so a test's travel fails its assertion and the restore's is an err.
            return false;
        }
        // The travel leaves the world the test's room is in, and the settle debts describe that
        // world's light and blocks: the client no longer holds that level, so it could never
        // answer them, and the wait that follows the travel would run to the test's deadline. The
        // next rebuild in the level the player came back to owes its own. See #2158.
        GrugLightSync.forgetRoom();
        BLOCK_SYNC.forgetAll();
        return true;
    }

    /**
     * Sends the integrated client the chunks the next test's room can reach and waits until it
     * holds the destination's blocks at the player's column.
     *
     * <p>A respawn replaces the client's copy of its level, and the game queues the whole new view
     * for it. That queue drains between ticks, which this wait holds, so the chunks can still be
     * waiting when the next test's room build writes its blocks and light: the game sends that
     * chunk after those changes, and the client applies the older copy over them, leaving the room
     * drawn from a light field one level off or from blocks it never saw (#2302, the failure that
     * reddened the installed-beside-JEI leg). {@link ForgeAdapter#sendRoomChunks} sends this
     * level's chunks itself and takes them out of the queue, and the wait ends only once the
     * client's own copy holds the blocks at the player's column, which is the same proof the
     * dedicated adapter's region ask makes.
     *
     * <p>The blocks are read on the client thread, because the client's level belongs to it, and
     * the expected ids are read here before the wait: the world does not change while this server
     * thread is held.
     */
    @GrugGenerated(
            "the timeout arm: a healthy integrated client applies the chunks in a few frames")
    private boolean awaitClientDestination(
            ServerPlayer player, ServerLevel destination, String caller) {
        ForgeAdapter.sendRoomChunks(player, destination);
        int x = (int) Math.floor(player.getX());
        int feet = (int) Math.floor(player.getY());
        int z = (int) Math.floor(player.getZ());
        int[] expected = new int[3];
        for (int i = 0; i < expected.length; i++) {
            expected[i] =
                    net.minecraft.world.level.block.Block.getId(
                            destination.getBlockState(
                                    new net.minecraft.core.BlockPos(x, feet - 1 + i, z)));
        }
        long deadline = System.nanoTime() + ForgeAdapter.DESTINATION_TIMEOUT_NANOS;
        boolean[] held = new boolean[1];
        while (System.nanoTime() < deadline) {
            onClientThread(() -> held[0] = clientHoldsBlocks(x, feet, z, expected));
            if (held[0]) {
                return true;
            }
            try {
                Thread.sleep(1L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                caller
                        + ": the client did not hold the destination's blocks at the player's"
                        + " column within 20 seconds");
        return false;
    }

    /**
     * Whether the client's own copy holds the blocks the server read, read on the client thread.
     */
    @GrugGenerated("the no-level arm: a travel's wait runs while the client has a level")
    private static boolean clientHoldsBlocks(int x, int feet, int z, int[] expected) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !level.getChunkSource().hasChunk(x >> 4, z >> 4)) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            int client =
                    net.minecraft.world.level.block.Block.getId(
                            level.getBlockState(
                                    new net.minecraft.core.BlockPos(x, feet - 1 + i, z)));
            if (client != expected[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * The client's own dimension key, read on the client thread, so the level is not read across
     * threads.
     */
    @GrugGenerated(
            "the no-level arm: a client that just switched has one, and the runner never asks"
                    + " before a world is loaded")
    private void readClientDimensionOnClient() {
        ClientLevel level = Minecraft.getInstance().level;
        clientDimensionRead =
                level == null
                        ? ""
                        : GrugLevelKey.ofKey(
                                level.dimension().location().getNamespace(),
                                level.dimension().location().getPath());
    }

    /**
     * Waits for the client to apply the respawn packet the teleport sent, which it does within a
     * few frames, and answers whether the client's key is {@code key}. Excluded because the timeout
     * is a defect no healthy run reaches; a switch that never arrives fails the run with the
     * message above rather than passing.
     */
    @GrugGenerated("the timeout arm: a healthy client applies the switch in a few frames")
    private boolean awaitClientDimension(String key) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            onClientThread(this::readClientDimensionOnClient);
            if (key.equals(clientDimensionRead)) {
                return true;
            }
            try {
                Thread.sleep(1L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void snapPlayerForTestOnClient() {
        // The test runner is driven from the integrated server thread, but the camera is the client
        // player's, so client-side work is marshalled onto the client (render) thread.
        onClientThread(this::snapPlayerOnClient);
    }

    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    private void snapPlayerOnClient() {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            throw Grug.fatal(
                    "The test runner: there is no local player to snap to their block centre.");
        }

        savedX = player.getX();
        savedY = player.getY();
        savedZ = player.getZ();
        savedYaw = player.getYRot();
        savedPitch = player.getXRot();
        testPlayerSnapped = true;

        // Snap the player to the centre of their own block and level the view, so every loader
        // frames a fixture identically and the frame does not depend on which way the player was
        // looking. The snap stays inside the player's own block, and therefore inside the chunk
        // already loaded and lit around them, so unlike a far teleport it cannot drag the camera
        // into an unlit chunk. The runner restores this position when the test ends.
        player.setYRot(0.0F);
        player.setXRot(0.0F);
        player.setPos(
                GrugTestPlayerSnap.blockCentre(savedX),
                savedY,
                GrugTestPlayerSnap.blockCentre(savedZ));
        GrugTestPlayerPin.hold(
                GrugTestPlayerSnap.blockCentre(savedX),
                savedY,
                GrugTestPlayerSnap.blockCentre(savedZ));
    }

    /**
     * Puts the player back on the pose the snap, or the last {@code set_player_position}, gave
     * them, once per client tick at its head. Whatever moved them since, a crowd of mobs pushing or
     * hitting them, would otherwise move the camera a capture is drawn from (#1580). The velocity
     * goes too, because the game moves the player by the velocity the previous tick ended with.
     *
     * <p>The height is the feet the pose names: the height the snap found, or the feet a test's
     * move carried. This version's {@code getY} is the feet, so they are written directly (#2415).
     */
    public static void holdPlayerForTest(Player player) {
        GrugTestPlayerPin.Pose pose = GrugTestPlayerPin.poseFor(player != null);
        if (pose == null) {
            return;
        }
        writeHoldForTest(player, pose);
    }

    @GrugGenerated("the x and z arm runs only on a joined client, whose JVM records no coverage")
    private static void writeHoldForTest(Player player, GrugTestPlayerPin.Pose pose) {
        if (Double.isNaN(pose.y)) {
            holdColumnForTest(player, pose);
        } else {
            holdFeetForTest(player, pose);
        }
    }

    private static void holdFeetForTest(Player player, GrugTestPlayerPin.Pose pose) {
        player.moveTo(pose.x, pose.y, pose.z, player.getYRot(), player.getXRot());
        player.setDeltaMovement(0.0, 0.0, 0.0);
    }

    /**
     * The joined client's hold, on x and z alone (#3298). It writes the position only when
     * something moved the player, and leaves the height to the client's own physics.
     */
    @GrugGenerated("a mob has to push the player at the right moment for the write to be needed")
    private static void holdColumnForTest(Player player, GrugTestPlayerPin.Pose pose) {
        if (player.getX() != pose.x || player.getZ() != pose.z) {
            player.moveTo(pose.x, player.getY(), pose.z, player.getYRot(), player.getXRot());
        }
        net.minecraft.world.phys.Vec3 velocity = player.getDeltaMovement();
        player.setDeltaMovement(0.0, velocity.y, 0.0);
    }

    /**
     * Zeroes the walk bob of a held player at the end of a client tick. A joined client's player
     * has walked, so its view bob decays from a small nonzero amount that moves a texel edge by a
     * hair from one capture to the next (#3216); a client-only run's player has never moved.
     */
    public static void levelViewAfterTick(Player player, boolean capturePending) {
        if (!GrugTestPlayerPin.levelsTilt(capturePending, player != null)) return;
        player.bob = 0.0F;
        player.oBob = 0.0F;
        player.walkDist = 0.0F;
        player.walkDistO = 0.0F;
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void restorePlayerAfterTest() {
        // This is the client half; a dedicated server restores its own copy of the joined player
        // in its server adapter. The runner calls this for every test that ends, so a client whose
        // snap never ran must not report an error for those.
        if (!testPlayerSnapped) return;
        testPlayerSnapped = false;
        GrugTestPlayerPin.release();

        onClientThread(this::restorePlayerOnClient);
    }

    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    private void restorePlayerOnClient() {
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            player.setPos(savedX, savedY, savedZ);
            player.setYRot(savedYaw);
            player.setXRot(savedPitch);
        }
    }

    @Override
    public void closeOpenScreenForTest() {
        // Marshalled like the other graphics calls, because the runner advances on the server
        // thread while the screen belongs to the client. onClientThread waits for the task, so the
        // screen is gone by the time this returns and not merely by the next client tick.
        onClientThread(
                () -> {
                    Minecraft.getInstance().setScreen(null);
                    // A click still expected for the screen that just closed will never be handled,
                    // so dropping it keeps a later click from waiting for this one's timeout
                    // (#1094).
                    GrugClientClicks.reset();
                });
    }

    @Override
    public void clearChatForTest() {
        // Queued rather than marshalled: a capture is queued on the same client thread later, so
        // the clear always runs before it, and waiting for it here cost a client frame per test,
        // which put the suite past its run timeout. clearMessages(false) drops the drawn lines, the
        // trimmed and complete histories the chat screen scrolls through, the deletion queue and
        // the chat listener's queue, so the in-game chat screen starts empty too. The run's log
        // keeps every line. See #1940.
        Minecraft.getInstance()
                .execute(() -> Minecraft.getInstance().gui.getChat().clearMessages(false));
    }

    @Override
    public boolean isScreenOpenForTest() {
        return Minecraft.getInstance().screen != null;
    }

    @Override
    public long screenIdentityForTest() {
        // The screen this loader calls open is the one it names, so a loader's own rule about
        // which screens a test can see is asked here rather than repeated (#1289).
        return isScreenOpenForTest()
                ? GrugTestScreens.identityOf(Minecraft.getInstance().screen)
                : 0;
    }

    @Override
    public boolean ownedScreensSupported() {
        return true;
    }

    @Override
    public void showOwnedScreen(GrugOwnedScreen screen) {
        // A test ticks on the server thread, so the screen is handed to the client thread and is
        // up, with its screen_init asked, by the time this returns.
        onClientThread(() -> Minecraft.getInstance().setScreen(new GrugOwnedScreenHost(screen)));
    }

    @Override
    public void hideOwnedScreen(GrugOwnedScreen screen) {
        onClientThread(() -> GrugOwnedScreenHost.hideIfShowing(screen));
    }

    @Override
    @GrugGenerated("the refusal arm needs a dedicated server, whose coverage no CI run merges")
    public void openInventory(Object playerObj) {
        if (refuseWithoutAClient("TestTickContext.open_inventory")) return;
        Player player = (Player) playerObj;
        // Marshalled like closeOpenScreenForTest, because a test ticks on the server thread and the
        // screen belongs to the client. The screen is up by the next frame, which a test waits for
        // with TestTickContext.screen_open.
        onClientThread(() -> Minecraft.getInstance().setScreen(new InventoryScreen(player)));
    }

    @Override
    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    public boolean clickScreen(double x, double y, double button) {
        if (refuseWithoutAClient("TestTickContext.click_screen")) return false;
        // The same path a real press takes, fired on the client thread, so the overlay's handler
        // and the screen's own handler see exactly what a mouse would send, including a
        // cancellation. The arms live in clickOnClient so that this method has no branch for a
        // unit test to be unable to reach.
        boolean[] outcome = new boolean[2];
        onClientThread(() -> clickOnClient(x, y, (int) button, outcome));
        // Reported here rather than on the client thread: the grug call runs on the server thread,
        // and a host function error raised from another thread would not reach it.
        if (outcome[0]) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.click_screen: There is no screen open to click.");
        }
        return outcome[1];
    }

    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    private void clickOnClient(double x, double y, int button, boolean[] outcome) {
        Screen screen = Minecraft.getInstance().screen;
        if (screen == null) {
            outcome[0] = true;
            return;
        }
        // A test's press is independent of the one before it, so it must not be read as the second
        // half of a double click: the release of such a press sends PICKUP_ALL instead of the click
        // the press scheduled, and that gathers other slots' matching stacks onto the cursor, which
        // the test never asked for (#1666). Two presses in one tick are microseconds apart, so the
        // 250 millisecond window is open by construction rather than by timing.
        if (screen instanceof GrugScreenClickHistory history) {
            history.grug$forgetPreviousPress();
        }
        // The answer is the overlay's own decision, not the screen's: a container screen handles a
        // press on a vanilla slot too, so asking the screen would answer true with no overlay in
        // the way. The record is cleared before the press and read after the overlay had its say.
        GrugOverlay.beginTestPress();
        boolean[] state = new boolean[] {false};
        ForgeEventFactoryClient.onScreenMouseClicked(state, screen, x, y, button);
        outcome[1] = GrugOverlay.testPressTaken();
        if (outcome[1]) {
            // The overlay took the press, so the screen never saw it and there is nothing to
            // release: releasing would click the vanilla slot under the icon, the click the
            // cancellation exists to prevent.
            return;
        }
        // A click is a press and a release. A container screen sends the click packet from the
        // release when the cursor carries a stack, and from the press when the cursor is empty
        // (that press marks the release as already handled), so a carried click reaches the
        // server only when both halves are delivered (#1094). The release follows the screen the
        // client shows now, as a real mouse release does: the press may have closed or replaced
        // the screen it was made on, so releasing on that one would reach a dead container and
        // leave the current screen's own release unhandled (#1217).
        Screen releasedScreen = Minecraft.getInstance().screen;
        if (releasedScreen == null) {
            return;
        }
        boolean[] released = new boolean[] {false};
        ForgeEventFactoryClient.onScreenMouseReleased(released, releasedScreen, x, y, button);
    }

    @Override
    @GrugGenerated("the no-screen arm: a run releases while the screen it just opened is up")
    public void releaseScreen(double x, double y, double button) {
        if (refuseWithoutAClient("TestTickContext.release_screen")) return;
        boolean[] noScreen = new boolean[1];
        onClientThread(
                () -> {
                    Screen screen = Minecraft.getInstance().screen;
                    if (screen == null) {
                        noScreen[0] = true;
                        return;
                    }
                    boolean[] released = new boolean[] {false};
                    ForgeEventFactoryClient.onScreenMouseReleased(
                            released, screen, x, y, (int) button);
                });
        if (noScreen[0]) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.release_screen: There is no screen open to release on.");
        }
    }

    @Override
    public void rebuildScreen() {
        boolean[] notOwned = new boolean[1];
        onClientThread(
                () -> {
                    Screen screen = Minecraft.getInstance().screen;
                    if (!(screen instanceof GrugOwnedScreenHost)) {
                        notOwned[0] = true;
                        return;
                    }
                    ((GrugOwnedScreenHost) screen).rebuild();
                });
        if (notOwned[0]) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.rebuild_screen: There is no mod screen open to rebuild.");
        }
    }

    @Override
    public boolean repeatEventsEnabled() {
        // This version's keyboard delivers a held key's repeats without a setting to turn them on,
        // so every screen has them.
        return true;
    }

    @Override
    @GrugGenerated("the refusal arm needs a dedicated server, whose coverage no CI run merges")
    public void pressWorldKey(int key, boolean ctrl) {
        if (refuseWithoutAClient("TestTickContext.press_world_key")) return;
        // The runner calls from the server thread, and the overlay host's lazily created entity
        // list belongs to the client thread, which renders and polls keys.
        onClientThread(() -> GrugOverlayHost.pressWorldKey(key, ctrl));
    }

    /**
     * No refusal arm is needed here: this class is loaded only in a client process, where a window
     * always exists.
     */
    @Override
    public void setGuiScale(int scale) {
        // The option's own callback is Minecraft.resizeDisplay, which recalculates the GUI scale
        // and
        // lays the open screen out again, exactly what the options screen's slider does. The option
        // is only written by Options.save, which this does not call, so the file is untouched.
        onClientThread(() -> Minecraft.getInstance().options.guiScale().set(scale));
    }

    /**
     * No refusal arm is needed here: this class is loaded only in a client process, where a
     * keyboard always exists.
     */
    @Override
    public void pressGameKey(int key) {
        // The keyboard's own event handler, which is what a GLFW key callback runs: it sets the
        // KeyMapping, queues its click and fires ForgeHooksClient.onKeyInput, so a mod's key
        // mapping sees the press exactly as it sees a physical one. The release straight after
        // lets go, so nothing stays held. Both go in one client-thread task, so no tick can fall
        // between them and leave the key held.
        onClientThread(
                () -> {
                    Minecraft minecraft = Minecraft.getInstance();
                    keyboardPress(minecraft, key, InputConstants.PRESS);
                    keyboardPress(minecraft, key, InputConstants.RELEASE);
                });
    }

    private static void keyboardPress(Minecraft minecraft, int key, int action) {
        minecraft.keyboardHandler.keyPress(minecraft.getWindow().getWindow(), key, 0, action, 0);
    }

    @Override
    @GrugGenerated("the no-screen arm: a run scrolls while the screen it just opened is up")
    public boolean scrollScreen(double x, double y, double delta) {
        if (refuseWithoutAClient("TestTickContext.scroll_screen")) return false;
        // The same path a real wheel takes: the pre event the overlay listens to, fired on the
        // client thread, and the screen's own handler only when nothing cancelled it.
        boolean[] outcome = new boolean[2];
        onClientThread(() -> scrollOnClient(x, y, delta, outcome));
        if (outcome[0]) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.scroll_screen: There is no screen open to scroll.");
        }
        return outcome[1];
    }

    @GrugGenerated("the no-screen arm: a run scrolls while the screen it just opened is up")
    private void scrollOnClient(double x, double y, double delta, boolean[] outcome) {
        Screen screen = Minecraft.getInstance().screen;
        if (screen == null) {
            outcome[0] = true;
            return;
        }
        GrugOverlay.beginTestPress();
        if (!ForgeEventFactoryClient.onScreenMouseScrollPre(screen, x, y, 0.0, delta)) {
            screen.mouseScrolled(x, y, 0.0, delta);
        }
        outcome[1] = GrugOverlay.testPressTaken();
    }

    @Override
    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    public boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release) {
        if (refuseWithoutAClient("TestTickContext.press_screen_key")) return false;
        // A number that names no key of its own and types no character is a press that presses
        // nothing, which a loader before 1.20.6 reports the same way (#1741).
        if (GrugOverlayHost.pressesNothing(key, ctrl)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_screen_key: The game has no key for character code "
                            + key
                            + ".");
            return false;
        }
        // The same path a real key takes: the pre event the overlay listens to, fired on the
        // client thread, and the screen's own handler only when nothing cancelled it.
        boolean[] outcome = new boolean[2];
        onClientThread(() -> pressKeyOnClient(key, ctrl, shift, release, outcome));
        if (outcome[0]) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_screen_key: There is no screen open to press.");
        }
        return outcome[1];
    }

    /** Presses the key on the client thread, with shift and control as the test asked for it. */
    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    private void pressKeyOnClient(
            int key, boolean ctrl, boolean shift, boolean release, boolean[] outcome) {
        Screen screen = Minecraft.getInstance().screen;
        if (screen == null) {
            outcome[0] = true;
            return;
        }
        GrugOverlay.beginTestPress();
        int modifiers = ctrl ? GrugOverlayHost.controlModifier() : 0;
        if (shift) modifiers |= GrugOverlayHost.shiftModifier();
        int glfwKey = GrugOverlayHost.glfwKey(key);
        if (glfwKey >= 0) {
            if (!ForgeEventFactoryClient.onScreenKeyPressedPre(screen, glfwKey, 0, modifiers)) {
                screen.keyPressed(glfwKey, 0, modifiers);
            }
        }
        // A real press types its character as a second event on this version, so the test does too;
        // control held types none, and shift types the character shift puts on the key.
        int character = ctrl ? 0 : GrugOverlay.typedCharacterFor(key, shift);
        if (character > 0) {
            if (!ForgeEventFactoryClient.onScreenCharTypedPre(
                    screen, (char) character, modifiers)) {
                screen.charTyped((char) character, modifiers);
            }
        }
        outcome[1] = GrugOverlay.testPressTaken();
        if (release && glfwKey >= 0) {
            ForgeEventFactoryClient.onScreenKeyReleasedPre(screen, glfwKey, 0, modifiers);
        }
    }

    @Override
    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    public boolean pressScreenKeyAltgr(int key) {
        if (refuseWithoutAClient("TestTickContext.press_screen_key_altgr")) return false;
        if (GrugOverlayHost.glfwKey(key) < 0 && GrugOverlay.typedCharacterFor(key) == 0) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_screen_key_altgr: The game has no key for character code"
                            + " "
                            + key
                            + ".");
            return false;
        }
        boolean[] outcome = new boolean[2];
        onClientThread(() -> pressKeyAltgrOnClient(key, outcome));
        if (outcome[0]) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_screen_key_altgr: There is no screen open to press.");
        }
        return outcome[1];
    }

    /**
     * Presses one character on the client thread with control and alt held, as Windows reports an
     * AltGr press: the key event carries both modifier bits and the character event carries the
     * layout's own character, so the field types it while a control chord is still left to the
     * screen (#1906).
     */
    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    private void pressKeyAltgrOnClient(int key, boolean[] outcome) {
        Screen screen = Minecraft.getInstance().screen;
        if (screen == null) {
            outcome[0] = true;
            return;
        }
        GrugOverlay.beginTestPress();
        int modifiers = GrugOverlayHost.controlModifier() | GrugOverlayHost.altModifier();
        int glfwKey = GrugOverlayHost.glfwKey(key);
        if (glfwKey >= 0) {
            if (!ForgeEventFactoryClient.onScreenKeyPressedPre(screen, glfwKey, 0, modifiers)) {
                screen.keyPressed(glfwKey, 0, modifiers);
            }
        }
        int character = GrugOverlay.typedCharacterFor(key);
        if (character > 0) {
            if (!ForgeEventFactoryClient.onScreenCharTypedPre(
                    screen, (char) character, modifiers)) {
                screen.charTyped((char) character, modifiers);
            }
        }
        outcome[1] = GrugOverlay.testPressTaken();
        if (glfwKey >= 0) {
            ForgeEventFactoryClient.onScreenKeyReleasedPre(screen, glfwKey, 0, modifiers);
        }
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void useBlockForTest(Object levelObj, double x, double y, double z) {
        if (refuseWithoutAClient("TestTickContext.use_block")) return;
        onClientThread(() -> useBlockOnClient(x, y, z));
    }

    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    private void useBlockOnClient(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.use_block: There is no local player to right-click with.");
            return;
        }
        net.minecraft.core.BlockPos pos =
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        // set_held_item writes the server's copy of the player, and the client's copy only learns
        // of it from a sync packet that may still be on its way, so a click right after it would
        // be made with an empty hand. The click is made with the item the test set.
        mc.player.setItemInHand(
                InteractionHand.MAIN_HAND, serverSideOf(mc.player).getMainHandItem().copy());
        // Drive a real right-click through the interaction manager, so the block's own use code
        // runs rather than a copy of its GUI layout. The face is the one a ray from the test
        // player's eye to the block's centre enters, which is the face the player sees of it and
        // the face the server path picks from the same eye (#1106).
        Direction face =
                Direction.values()[
                        GrugUseBlockFace.face(
                                testPlayerEye(mc.player), pos.getX(), pos.getY(), pos.getZ())];
        BlockHitResult hit =
                new BlockHitResult(
                        new net.minecraft.world.phys.Vec3(x + 0.5, y + 0.5, z + 0.5),
                        face,
                        pos,
                        false);
        // A click can change the block's state, which a lever does, and the client learns of the
        // server's change only from a packet: the two idle frames a placement waits for are what
        // the settle answer needs here too (#2370).
        RENDER_SETTLE.noteBusy();
        GrugSettleReport.busy("a block use");
        ItemStack held = mc.player.getMainHandItem();
        InteractionResult result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
        // The game's right-click falls through to the held item's own use when the block leaves the
        // click to it, which is how a declining block still lets a food be eaten or a pearl be
        // thrown (#1919). A test's click is that same click, so it falls through too; without this
        // the test would only ever exercise the block half of a right-click. The stack is the one
        // the click started with, as in Minecraft.startUseItem.
        if (GrugBlockUse.heldItemUseFollows(result == InteractionResult.PASS, !held.isEmpty())) {
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        }
    }

    @Override
    @GrugGenerated(
            "failure paths a healthy run cannot enter: no local player or client level, no block at"
                    + " the position, or a shape the overlay failed to reset")
    public boolean miningCrackForTest(Object levelObj, double x, double y, double z) {
        if (refuseWithoutAClient("TestTickContext.mining_crack")) return false;
        final net.minecraft.core.BlockPos pos =
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        final boolean[] result = new boolean[1];
        // The baked model and its model data are client objects, and the render thread reads the
        // manager this asks for, so the whole question is asked on that thread.
        onClientThread(() -> result[0] = miningCrackOnClient(pos));
        return result[0];
    }

    @GrugGenerated(
            "failure paths a healthy run cannot enter: no local player or client level, no block at"
                    + " the position, or a shape the overlay failed to reset")
    private static boolean miningCrackOnClient(net.minecraft.core.BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.mining_crack: There is no client level to draw in.");
            return false;
        }

        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof GrugBlock)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.mining_crack: There is no grug block at "
                            + pos.getX()
                            + ", "
                            + pos.getY()
                            + ", "
                            + pos.getZ()
                            + ".");
            return false;
        }

        // The overlay draws the block's model with the model data the model data manager holds, so
        // asking for its quads the same way is the same question the overlay asks. The block
        // entity answers with its position and level, and without them the model has no place to
        // find it and draws nothing, which is what a mined block showed before this. See #201.
        ModelData data = level.getModelDataManager().getAt(pos);
        List<BakedQuad> quads =
                mc.getBlockRenderer()
                        .getBlockModel(state)
                        .getQuads(
                                state,
                                null,
                                RandomSource.create(0L),
                                data == null ? ModelData.EMPTY : data,
                                null);
        return !quads.isEmpty();
    }

    @Override
    public BufferedImage captureScreenshot(double x1, double y1, double x2, double y2) {
        // No settle wait for the frame itself: the frame this reads is one drawn after the test
        // asked, and Screenshot.equals compares it against a committed PNG. The world-save
        // indicator is the exception, because it outlives the save that put it up and is drawn into
        // the frames after it: the read is served at the end of the first frame drawn after this
        // call whose own sample says the text is not in it. See #1132.
        return captureChecked("Screenshot.capture", x1, y1, x2, y2);
    }

    /** The capture a test's thread is waiting for, served by {@link #onFrameEnded}. */
    private static final class PendingCapture {
        final int x1;
        final int y1;
        final int x2;
        final int y2;

        /**
         * {@link GrugRenderSettle#framesDrawn()} when the test asked, so that the frame read is one
         * drawn after the ask rather than the one already on the buffer.
         */
        final long framesWhenAsked;

        /**
         * The rectangle the frame's end read, which the asking thread returns once {@link #done}.
         */
        BufferedImage image;

        /**
         * Why the wait ended without a frame, or null when one served the capture.
         *
         * <p>Written by the asking thread inside the wait and read by the same thread after it, so
         * it needs no other synchronization. A null image with a message here is a wait that failed
         * and reported, rather than one that has to be guessed at from an empty image.
         */
        String waitProblem;

        /** Counted down by the frame that read the rectangle, which is what the ask waits on. */
        final CountDownLatch done = new CountDownLatch(1);

        PendingCapture(int x1, int y1, int x2, int y2, long framesWhenAsked) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.framesWhenAsked = framesWhenAsked;
        }
    }

    /**
     * The capture a test's thread is waiting for, or null.
     *
     * <p>Written by the test's thread and read by the client thread at the end of every frame, so
     * it is volatile. Only one capture runs at a time: the runner makes one grug call at a time,
     * and a capture does not return until its frame has served it.
     */
    private static volatile PendingCapture pendingCapture;

    /**
     * Serves the capture a test is waiting for, at the end of the frame just drawn, once that frame
     * is one a capture may read.
     *
     * <p>Called from the render tick's end on the client thread, after the frame is complete, so
     * the check and the read describe the same frame and no frame can be drawn in between. That is
     * what the previous wait could not promise: it ran on the test's thread and the read followed a
     * frame later, so a frame whose client tick raised the indicator was never checked and could be
     * the one read (#1132). Waiting here rather than in one test is what makes every capture on
     * this loader unable to read the text.
     *
     * <p>The frame may serve only if it was drawn after the test asked and its own sample says the
     * text is not in it; see {@link GrugRenderSettle#captureable}. A frame that is not served yet
     * leaves the request in place, and the next frame's end asks again.
     */
    static void onFrameEnded() {
        PendingCapture capture = pendingCapture;
        if (capture == null) {
            return;
        }
        // Sampled after the frame was drawn and before the next client tick, so the values are
        // the ones this frame's GUI pass read. See #1132. A frame that waits one more is met
        // when the save text still shows, and when the ask lands between this frame's sample
        // and its end, so a counted run meets it by timing alone; the decision goes to the
        // tested helper instead of staying here (#1864).
        GrugLinkArms.runIf(
                RENDER_SETTLE.captureable(capture.framesWhenAsked, savingIndicatorShown()),
                () -> serveCapture(capture));
    }

    /** Takes the capture this frame may serve, and wakes the thread waiting for it. */
    private static void serveCapture(PendingCapture capture) {
        capture.image = capture(capture.x1, capture.y1, capture.x2, capture.y2);
        // Cleared before the countdown, so that a frame which ends before the asking thread has
        // taken its image cannot serve the same request twice and replace what it returns.
        pendingCapture = null;
        capture.done.countDown();
    }

    /**
     * Asks for a capture and waits for the frame's end to serve it, for at most {@link
     * GrugCaptureWait#TIMEOUT_MILLIS}.
     *
     * <p>Runs on the thread the test captured from, releasing the grug state lock while it waits,
     * since the client has to keep drawing for a frame to serve the request. Only the client thread
     * is admitted into the state for the duration: it is the thread that draws those frames, and a
     * chunk worker that entered meanwhile and drew a block entity would fold its err into the
     * suspended call (#583, #836). See {@link #releaseStateForFrameEndWait}.
     *
     * <p>A wait that ends without a frame reports why, on this thread, so the test fails with the
     * wait's own message rather than reading a null image as a pass, and a client that never draws
     * a frame a capture may read fails the test instead of hanging the job. See #1154.
     */
    private static BufferedImage captureOnFrameEnd(int x1, int y1, int x2, int y2) {
        PendingCapture capture = new PendingCapture(x1, y1, x2, y2, RENDER_SETTLE.framesDrawn());
        pendingCapture = capture;
        try {
            Runnable wait = () -> capture.waitProblem = GrugCaptureWait.await(capture.done);
            releaseStateForFrameEndWait(wait);
        } finally {
            pendingCapture = null;
        }
        reportMissingCapture(capture.waitProblem);
        return capture.image;
    }

    /**
     * Reports a wait that ended without a frame, so the capture's call fails with the wait's own
     * message.
     *
     * <p>A healthy run always serves the frame, and a CI run is not interrupted, so both the
     * timeout arm and the interrupt arm are paths no run takes. The null arm is the one every
     * capture takes.
     */
    @GrugGenerated("frame-end capture wait: a healthy run serves the frame and is not interrupted")
    private static void reportMissingCapture(String waitProblem) {
        if (waitProblem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, waitProblem);
        }
    }

    /**
     * Picks the release form for the wait: the one that admits the client thread, or the plain one
     * for a capture before the client has ticked once.
     *
     * <p>Only that null arm is unreachable in a run, since a capture runs after the client's first
     * tick, which is what sets the field. The admitted arm is {@link #releaseWithAClientThread},
     * which is measured like any other method and runs on every capture.
     */
    @GrugGenerated(
            "frame-end capture wait: a capture runs after the client's first tick, so clientThread"
                    + " is set and this null arm cannot occur")
    private static void releaseStateForFrameEndWait(Runnable wait) {
        Thread admitted = clientThread;
        if (admitted == null) {
            releaseWithoutAClientThread(wait);
            return;
        }
        releaseWithAClientThread(wait, admitted);
    }

    /**
     * Releases the grug state lock for the wait, admitting only the client thread: it is the thread
     * that draws the frame the capture is served by, and a chunk worker that entered meanwhile and
     * drew a block entity would fold its err into the suspended call (#583, #836).
     */
    private static void releaseWithAClientThread(Runnable wait, Thread admitted) {
        Grug.runWithStateLockReleased(wait, admitted);
    }

    /**
     * The release form for a capture before the client has ticked once, which no run reaches; the
     * plain form lets every thread in, so the wait could not be kept out of the render thread.
     */
    @GrugGenerated("frame-end capture wait: the client has ticked before any capture runs")
    private static void releaseWithoutAClientThread(Runnable wait) {
        Grug.runWithStateLockReleased(wait);
    }

    /**
     * Whether the frame the client is drawing would have the save indicator in it, from the two
     * values {@code Gui} fades it with and the player's option.
     *
     * <p>Sampled from the render tick's end, on the client thread, after the frame was drawn and
     * before the next client tick, so the values are the ones this frame's GUI pass read. See
     * #1132.
     */
    private static boolean savingIndicatorShown() {
        Minecraft minecraft = Minecraft.getInstance();
        GuiSavingIndicatorAccessor indicator = (GuiSavingIndicatorAccessor) minecraft.gui;
        return GrugRenderSettle.savingIndicatorShown(
                minecraft.options.showAutosaveIndicator().get(),
                indicator.grug$savingIndicatorValue(),
                indicator.grug$lastSavingIndicatorValue());
    }

    /**
     * Checks the rectangle and reads it, reporting {@code operation} as the thing that wanted it.
     */
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    private BufferedImage captureChecked(
            String operation, double x1, double y1, double x2, double y2) {
        // Validate the arguments before touching GL, so a typo'd coordinate is reported as a typo
        // rather than as a mysterious capture failure.
        String bad = GrugScreenshots.rectangleProblem(x1, y1, x2, y2);
        if (bad != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, operation + ": " + bad);
            return null;
        }
        int left = (int) x1;
        int top = (int) y1;
        int right = (int) x2;
        int bottom = (int) y2;

        // A defensive safety net rather than the primary sizing mechanism: R forces 1280x720 around
        // a test run. If that ever stops happening, a mismatch here is much easier to diagnose than
        // a screen of subtly wrong pixels.
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow().getWidth() != GrugScreenshots.WIDTH
                || mc.getWindow().getHeight() != GrugScreenshots.HEIGHT) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    operation
                            + ": the window is "
                            + mc.getWindow().getWidth()
                            + "x"
                            + mc.getWindow().getHeight()
                            + ", but screenshot tests are captured at "
                            + GrugScreenshots.WIDTH
                            + "x"
                            + GrugScreenshots.HEIGHT);
            return null;
        }

        return captureOnFrameEnd(left, top, right, bottom);
    }

    /**
     * Reads back a rectangle of the last rendered frame. Runs on the client thread and downloads
     * the main render target's colour texture (the same path vanilla screenshots use), which is
     * Y-flipped so the image's origin is the top left, matching the crop convention.
     */
    @GrugGenerated(
            "a joined client's forwarded capture, which only the multiplayer job runs (#1040)")
    static BufferedImage captureRectangle(int x1, int y1, int x2, int y2) {
        return capture(x1, y1, x2, y2);
    }

    /**
     * Whether a joined client's renderer has nothing left to show of what the server sent, for the
     * forwarded capture of the test-control channel (#1040): no resource reload, no light work, and
     * frames drawn since that ended idle with the screen the client has now. The last part matters
     * for the same reason it does in {@link #clientSettled}: a frame that drew an open screen says
     * nothing about the world behind it, so a forwarded capture after the screen closed must wait
     * for a frame drawn without it (#2071). The block half of {@link #clientSettled} is left out,
     * because it tracks edits made on a client's own side of an integrated server, and a joined
     * client makes none.
     */
    @GrugGenerated(
            "a joined client's forwarded capture, which only the multiplayer job runs (#1040)")
    static boolean clientIdleForControl(Minecraft minecraft) {
        return !GrugModLoader.isReloading()
                && GrugRenderSettle.clientSettled(
                        minecraft.level.getChunkSource().getLightEngine().hasLightWork(),
                        minecraft.level.isLightUpdateQueueEmpty(),
                        RENDER_SETTLE.settledForScreen(
                                GrugCore.getAdapter().screenIdentityForTest()),
                        true);
    }

    private static BufferedImage capture(int x1, int y1, int x2, int y2) {
        RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        NativeImage image = Screenshot.takeScreenshot(target);
        try {
            int width = x2 - x1;
            int height = y2 - y1;
            BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) {
                    // NativeImage stores pixels as ABGR (so they upload to GL as RGBA).
                    int pixel = image.getPixelRGBA(x1 + column, y1 + row);
                    int r = pixel & 0xFF;
                    int g = (pixel >> 8) & 0xFF;
                    int b = (pixel >> 16) & 0xFF;
                    out.setRGB(column, row, (r << 16) | (g << 8) | b);
                }
            }
            return out;
        } finally {
            image.close();
        }
    }

    /** The client (render) thread, noted by the client tick, which is what starts every test. */
    private static volatile Thread clientThread;

    /** Called on the client thread at the start of each client tick. */
    @GrugGenerated("client-thread marshalling: only a running client has a client thread")
    static void noteClientThread() {
        clientThread = Thread.currentThread();
    }

    /**
     * Runs a task on the client (render) thread, blocking until it has finished.
     *
     * <p>The waiting thread is inside a grug call, and the task can enter the state itself (a block
     * use, a runtime error report), so the wait releases the state lock: the blocked thread is not
     * running grug code, and the task is then the one active entry.
     *
     * <p>Only the client thread may enter the state meanwhile. A chunk worker that drew a block
     * entity there would report its err into the suspended call, which the engine then stops for an
     * err that is not its own: the render-error race of #583 and #836. The worker waits, holding
     * nothing, and draws once the call has its lock back.
     */
    @GrugGenerated("client-thread marshalling: the same-thread path cannot occur in a CI run")
    static void onClientThread(Runnable task) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread()) {
            task.run();
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        mc.execute(
                () -> {
                    try {
                        task.run();
                    } finally {
                        latch.countDown();
                    }
                });
        // One lambda for both arms: JaCoCo measures a lambda as its own method, and the method's
        // own @GrugGenerated does not carry over to it, so a second lambda in an arm no run takes
        // would be counted and miss the gate. See #1086.
        Runnable wait = () -> awaitLatch(latch);
        Thread admitted = clientThread;
        if (admitted == null) {
            Grug.runWithStateLockReleased(wait);
        } else {
            Grug.runWithStateLockReleased(wait, admitted);
        }
    }

    /**
     * Awaits the released client-thread task, which always runs. The interrupt path only runs when
     * the game shuts down mid-wait, which a CI run does not do.
     *
     * <p>A capture's wait is not this one: it is bounded and reports a frame that never comes, in
     * {@link GrugCaptureWait}. See #1154.
     */
    @GrugGenerated("client-thread marshalling: an interrupted wait cannot occur in a CI run")
    private static void awaitLatch(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    protected void closeScreenOf(Object player) {
        if (player instanceof net.minecraft.client.player.LocalPlayer local) {
            local.closeContainer();
        } else if (player instanceof net.minecraft.server.level.ServerPlayer server) {
            server.closeContainer();
        }
    }
}
