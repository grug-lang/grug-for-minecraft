package net.grug.minecraft.forge125;

import net.minecraft.src.IChunkProvider;

/**
 * Whether a 1.2.5 level holds a chunk, asked in a way the dedicated server can load.
 *
 * <p>The question is {@code IChunkProvider.chunkExists}: a server's {@code
 * ChunkProviderLoadOrGenerate} answers it from the chunks it holds and loads none to answer, so a
 * host call can ask it. A multiplayer client's {@code ChunkProviderClient} answers it true for
 * every chunk, so the client asks {@code Grug125ClientChunkReceived.received} instead, whose
 * emptiness test names that client provider. Naming it here would make the dedicated server, whose
 * jar has no such class, fail to load this class with a {@code NoClassDefFoundError} (#2031).
 */
final class Grug125ChunkReceived {
    private Grug125ChunkReceived() {}

    static boolean received(IChunkProvider provider, int chunkX, int chunkZ) {
        return provider.chunkExists(chunkX, chunkZ);
    }
}
