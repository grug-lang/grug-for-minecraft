package net.grug.minecraft.grug;

import java.util.Collections;
import java.util.List;

/**
 * What one overlay's render pass drew: the flat fills, textures, item icons, texts, highlight boxes
 * and tooltips its render() recorded, in the order it drew them.
 *
 * <p>An overlay pass draws on top of the screen every frame, so nothing here is baked and nothing
 * needs rebuilding: the loader draws what this holds straight away and throws it away. There is no
 * error for a pass that drew nothing, unlike a chunk pass: a frame with nothing new has nothing to
 * draw, and an overlay that is not hovering anything draws no highlight.
 */
public final class GrugOverlayGeometry {
    /** Nothing drawn, which a screen that is not open answers with. */
    public static final GrugOverlayGeometry EMPTY =
            new GrugOverlayGeometry(
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptyList(),
                    Collections.emptyList());

    private final List<GrugScreenFill> fills;
    private final List<GrugScreenTexture> textures;
    private final List<GrugScreenItemDraw> items;
    private final List<GrugScreenBox> boxes;
    private final List<GrugScreenText> texts;
    private final List<GrugScreenTooltip> tooltips;

    public GrugOverlayGeometry(
            List<GrugScreenFill> fills,
            List<GrugScreenTexture> textures,
            List<GrugScreenItemDraw> items,
            List<GrugScreenBox> boxes,
            List<GrugScreenText> texts,
            List<GrugScreenTooltip> tooltips) {
        this.fills = Collections.unmodifiableList(fills);
        this.textures = Collections.unmodifiableList(textures);
        this.items = Collections.unmodifiableList(items);
        this.boxes = Collections.unmodifiableList(boxes);
        this.texts = Collections.unmodifiableList(texts);
        this.tooltips = Collections.unmodifiableList(tooltips);
    }

    /**
     * The flat rectangles to fill, in the order the script drew them, before everything else: a
     * recipe screen dims the whole window and then draws itself over the dim.
     */
    public List<GrugScreenFill> fills() {
        return fills;
    }

    /**
     * The textures to draw, in the order the script drew them, after the fills and before
     * everything else: the reference draws a slot's backdrop under the item it holds.
     */
    public List<GrugScreenTexture> textures() {
        return textures;
    }

    /** The item icons to draw, in the order the script drew them. */
    public List<GrugScreenItemDraw> items() {
        return items;
    }

    /** The highlight boxes to draw, in the order the script drew them. */
    public List<GrugScreenBox> boxes() {
        return boxes;
    }

    /**
     * The texts to draw, in the order the script drew them, after the textures and icons and before
     * the boxes.
     */
    public List<GrugScreenText> texts() {
        return texts;
    }

    /**
     * The tooltips to draw, in the order the script drew them, after everything else: a tooltip
     * lies over the screen and over the overlay's own drawings.
     */
    public List<GrugScreenTooltip> tooltips() {
        return tooltips;
    }
}
