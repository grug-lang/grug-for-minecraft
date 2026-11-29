package net.grug.minecraft.ornithe.mixin;

import net.minecraft.client.gui.GameGui;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * Exposes the lines {@code GameGui} keeps drawing until they fade, so the runner can clear them
 * before a test starts (#1940).
 *
 * <p>This version has no method that clears them and the field is private, so an accessor is the
 * one way to drop them without reflecting on a mapped name, as {@code SoundEngineAccess} does for
 * the sound pool. Alpha 1.1.2's game classes come from this loader's own mappings rather than from
 * a patch this repository keeps.
 */
@Mixin(GameGui.class)
public interface GameGuiAccess {
    @Accessor("chatMessages")
    List<?> grug$chatMessages();
}
