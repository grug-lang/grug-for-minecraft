package net.grug.minecraft.forge125;

import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.src.ChunkProviderClient;

import org.junit.jupiter.api.Test;

/**
 * The shared chunk question is {@code IChunkProvider.chunkExists}, which a dedicated server can
 * load, and not the client provider's emptiness test.
 *
 * <p>This test names {@code ChunkProviderClient} on purpose: it is the provider whose {@code
 * chunkExists} disagrees with its {@code provideChunk}, so it is what tells the two implementations
 * apart. The client's own emptiness test is in {@link Grug125ClientChunkReceivedTest}.
 */
class Grug125ChunkReceivedTest {

    @Test
    void theSharedQuestionIsChunkExistsEvenForTheClientProvider() {
        ChunkProviderClient provider = new ChunkProviderClient(null);
        assertTrue(provider.chunkExists(6250, 6250), "the premise: the client provider says yes");
        assertTrue(
                Grug125ChunkReceived.received(provider, 6250, 6250),
                "a server path must ask IChunkProvider.chunkExists, because the dedicated server"
                        + " has no ChunkProviderClient to name");
    }
}
