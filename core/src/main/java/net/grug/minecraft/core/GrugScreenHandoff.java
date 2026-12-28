package net.grug.minecraft.core;

import java.util.function.Consumer;

/**
 * Carries a screen a server opened to its integrated client: the server thread must not touch the
 * client's screen, and contents sent before the client has the screen are dropped.
 *
 * <p>The server {@link #request requests}, the client thread {@link #openOnClient opens}, and only
 * then does the server's thread {@link #sendOnServer send} the contents. Each step happens once,
 * and a newer request replaces an older one.
 */
public final class GrugScreenHandoff<T> {
    private T requested;
    private T opened;

    public synchronized void request(T screen) {
        requested = screen;
        opened = null;
    }

    public void openOnClient(Consumer<? super T> open) {
        T screen;
        synchronized (this) {
            screen = requested;
        }
        if (screen == null) return;
        open.accept(screen);
        synchronized (this) {
            if (requested == screen) {
                requested = null;
                opened = screen;
            }
        }
    }

    public void sendOnServer(Consumer<? super T> send) {
        T screen;
        synchronized (this) {
            screen = opened;
            opened = null;
        }
        if (screen != null) send.accept(screen);
    }
}
