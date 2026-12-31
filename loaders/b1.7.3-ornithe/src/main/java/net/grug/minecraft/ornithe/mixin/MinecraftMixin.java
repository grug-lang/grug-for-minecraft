package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.core.GrugConnectAddress;
import net.grug.minecraft.core.GrugGameKeyQueue;
import net.grug.minecraft.core.GrugMissingClientMod;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugOwnedScreen;
import net.grug.minecraft.grug.GrugOwnedScreens;
import net.grug.minecraft.ornithe.ClientOrnitheAdapter;
import net.grug.minecraft.ornithe.GrugClientAccess;
import net.grug.minecraft.ornithe.GrugClientHooks;
import net.grug.minecraft.ornithe.OrnitheAdapter;
import net.grug.minecraft.ornithe.client.GrugOverlayHost;
import net.grug.minecraft.ornithe.client.GrugOwnedScreenHost;
import net.grug.minecraft.ornithe.control.GrugControlBetaClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TickTimer;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;

import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin implements GrugClientAccess {

    @Shadow public ClientPlayerEntity player;

    // The timer that decides how many ticks Minecraft.run takes for a frame, which is the game's
    // clock. Its tpsScale is public and multiplies the ticks per second.
    @Shadow private TickTimer timer;

    @Shadow
    public abstract void shutdown();

    // The game's own way of joining a server on startup, which its launcher arguments reach.
    @Shadow
    public abstract void setStartupServer(String address, int port);

    // Minecraft.resize() is private, so it can't be called directly. Java forbids "private
    // abstract", and a shadow only has to be at least as visible as its target, so this is
    // declared protected.
    @Shadow
    protected abstract void resize(int width, int height);

    // The per-tick logic lives in GrugClientHooks so JaCoCo can measure it; see that class.
    @Unique
    private final GrugClientHooks grug$hooks =
            new GrugClientHooks(
                    (Minecraft) (Object) this, this, "Minecraft Beta 1.7.3 - Ornithe with grug");

    // Whether this client has read GRUG_CI_CLIENT_GAME_SPEED, so it is read once rather than every
    // tick. See grug$applyJoinedGameSpeed.
    @Unique private boolean grug$joinedGameSpeedApplied;

    static {
        // fabric.mod.json does not depend on osl-keybinds, because a dedicated server cannot load
        // it, so Fabric will not say that a client lacks it: this does (#163).
        try {
            GrugClientHooks.registerKeybinds();
        } catch (NoClassDefFoundError e) {
            throw GrugMissingClientMod.fatal("osl-keybinds", OrnitheAdapter.CLIENT_NAME, e);
        }
    }

    /**
     * Joins the server named by GRUG_CI_CONNECT ("host:port") as the game starts, which is how the
     * dedicated-server job (#163) puts a real client on the server it drives the tests from. The
     * variable is unset in every other run, which then starts as it always did.
     */
    @Inject(method = "<init>", at = @At("TAIL"))
    private void grug$connectOnStartup(CallbackInfo ci) {
        String connect = System.getenv("GRUG_CI_CONNECT");
        if (connect != null && !connect.isEmpty()) {
            GrugConnectAddress address = GrugConnectAddress.parse(connect);
            setStartupServer(address.host(), address.port());
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void grug$afterClientTick(CallbackInfo ci) {
        Minecraft game = (Minecraft) (Object) this;
        net.grug.minecraft.grug.GrugServerRoots.clientTick(
                game.world, game.world != null && game.world.isMultiplayer, game.paused);
        // Held again after the world's physics, which is when a mob's push has moved the player.
        net.grug.minecraft.ornithe.OrnitheAdapter.holdPlayerForTest(
                ((Minecraft) (Object) this).player);
        net.grug.minecraft.ornithe.control.GrugControlBetaClient.afterClientTick(
                (Minecraft) (Object) this);
    }

    /**
     * Test only: one press a test queued for the game's own key loop is delivered in place of the
     * keyboard's next event, so the loop body below handles it exactly as it handles a physical
     * press (#1752). With nothing queued LWJGL 2's own answer stands, as it always did.
     */
    @Redirect(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Keyboard;next()Z"))
    private boolean grug$gameKeyNext() {
        return GrugGameKeyQueue.next(Keyboard::next);
    }

    @Redirect(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Keyboard;getEventKey()I"))
    private int grug$gameKeyEventKey() {
        return GrugGameKeyQueue.eventKey(Keyboard.getEventKey());
    }

    @Redirect(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Keyboard;getEventKeyState()Z"))
    private boolean grug$gameKeyEventKeyState() {
        return GrugGameKeyQueue.eventKeyState(Keyboard.getEventKeyState());
    }

    /**
     * Runs the joined client's clock at the test speed when the harness asks for it (#2395).
     *
     * <p>The dedicated leg launches the client without {@code GRUG_CI}, because a client with it
     * opens a world of its own and runs tests instead of joining, and that is also what leaves its
     * timer at real time while the server beside it runs at the runner's speed. {@code
     * run-multiplayer.sh} sets {@code GRUG_CI_CLIENT_GAME_SPEED} for the client alone, which runs
     * the timer {@code Minecraft.run} takes the world's ticks from at the same multiplier a
     * client-only leg gets from {@link GrugClientHooks#setGameSpeed}, without a runner: nothing
     * restores it, because no runner owns this client. Unset, the client is unchanged, so every
     * other run of the game is untouched.
     *
     * <p>The value is a whole number of at least 1, capped at {@link
     * ModLoaderAdapter#CLIENT_TICKS_PER_FRAME}, the most ticks the version's timer hands out for
     * one frame, so a larger value buys nothing and the printed line names the speed applied. A
     * value of 1 leaves the clock at real time, which is how a control arm keeps the same tree. A
     * value below 1, or one that is not a whole number, is fatal rather than ignored, like {@code
     * GRUG_CI_MAX_GAME_SPEED}, because a run that quietly used another speed than the one asked for
     * cannot be described.
     */
    @Unique
    private void grug$applyJoinedGameSpeed() {
        if (grug$joinedGameSpeedApplied) return;
        grug$joinedGameSpeedApplied = true;
        String requested = System.getenv("GRUG_CI_CLIENT_GAME_SPEED");
        if (requested == null || requested.isEmpty()) return;
        int requestedSpeed;
        try {
            requestedSpeed = Integer.parseInt(requested);
        } catch (NumberFormatException e) {
            throw Grug.fatal("GRUG_CI_CLIENT_GAME_SPEED is not a whole number: " + requested);
        }
        if (requestedSpeed < 1) {
            throw Grug.fatal("GRUG_CI_CLIENT_GAME_SPEED has to be 1 or more, but is " + requested);
        }
        if (requestedSpeed == 1) return;
        int speed = Math.min(requestedSpeed, (int) ModLoaderAdapter.CLIENT_TICKS_PER_FRAME);
        GrugClientHooks.setGameSpeed(speed);
        System.out.println("[GRUG CI] Joined client game speed " + speed + "x");
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void grug$onClientTick(CallbackInfo ci) {
        grug$applyJoinedGameSpeed();
        // A world reload the runner asked for at a repeat boundary is performed here, before this
        // tick's runner tick, so no test starts inside the call that replaced the world. See
        // #2145.
        ClientOrnitheAdapter.tickLevelReload((Minecraft) (Object) this);
        // A screen the game took away reports itself on the next tick, so a screen_closed that
        // opens another screen runs after the game finished replacing that one.
        GrugOwnedScreens.runGameRemovals();
        net.grug.minecraft.ornithe.OrnitheAdapter.holdPlayerForTest(
                ((Minecraft) (Object) this).player);
        grug$hooks.tick();
        GrugControlBetaClient.onClientTick((Minecraft) (Object) this, grug$hooks);
        GrugOverlayHost.pollWorldKeys((Minecraft) (Object) this);
    }

    /**
     * Ends an open mod screen before the world it draws over is replaced, so its {@code
     * screen_closed} runs while the old world is still readable, and takes the host away with it so
     * a closed screen neither draws over the new world nor takes input meant for it.
     *
     * <p>The hook is on the three-argument overload, which the two shorter ones call, so one world
     * change ends a screen once rather than three times.
     */
    @Inject(
            method =
                    "setWorld(Lnet/minecraft/world/World;Ljava/lang/String;"
                            + "Lnet/minecraft/entity/mob/player/PlayerEntity;)V",
            at = @At("HEAD"))
    private void grug$worldChanged(CallbackInfo ci) {
        GrugOwnedScreen open = GrugOwnedScreens.openScreen();
        GrugOwnedScreens.worldUnloaded();
        // This version's setWorld leaves the open screen in place, so the host whose model just
        // closed is taken away here as well. A world change the game itself ends with openScreen
        // has already removed it, which leaves nothing for this check to take.
        if (open == null) return;
        Minecraft minecraft = (Minecraft) (Object) this;
        if (minecraft.screen instanceof GrugOwnedScreenHost
                && ((GrugOwnedScreenHost) minecraft.screen).model() == open) {
            minecraft.openScreen(null);
        }
    }

    /**
     * Declines the focus-loss pause while a screenshot test run owns the client.
     *
     * <p>When the window is not the active one, this version's frame update opens the in-game menu
     * half a second later and pauses the world behind it. That costs more than the menu over a
     * capture: a paused world stops ticking the block entities the tests placed, so every test
     * after the one that closed its screen meets a frozen world. The pause cannot be undone from a
     * tick either, because the tick that would close the menu does not run while the game is
     * paused. A run owning the client is what makes refusing the pause correct rather than
     * intrusive; the R hotkey leaves the game running and does not.
     *
     * <p>CI's xvfb window reports itself active, so the pause is not reached there and the closes
     * alone pass. This is the guard for a machine whose window is unfocused, and it is what
     * b1.7.3-stationapi already does. See #195.
     */
    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void grug$declinePauseDuringRun(CallbackInfo ci) {
        if (GrugClientHooks.isTestRunActive()) {
            ci.cancel();
        }
    }

    @Override
    public void grug$sendChat(String line) {
        this.player.addMessage(line);
    }

    @Override
    public void grug$resize(int width, int height) {
        this.resize(width, height);
    }

    @Override
    public void grug$setGameSpeed(float speed) {
        this.timer.tpsScale = speed;
    }

    @Override
    public void grug$shutdown() {
        this.shutdown();
    }
}
