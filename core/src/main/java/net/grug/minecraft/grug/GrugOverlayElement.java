package net.grug.minecraft.grug;

/**
 * One thing an overlay's render() recorded for the loader to draw: a flat fill, a texture, an item
 * icon, a highlight box, a text or a tooltip.
 *
 * <p>An overlay is immediate-mode in the reference, so the order the script called its draws in is
 * the order the pixels land in, and a fill recorded after a texture covers part of it. That is why
 * every type shares this one element and {@link GrugOverlayGeometry#elements()} keeps them in that
 * order: the loader draws them in the order they are recorded, whatever kind each one is.
 */
public interface GrugOverlayElement {}
