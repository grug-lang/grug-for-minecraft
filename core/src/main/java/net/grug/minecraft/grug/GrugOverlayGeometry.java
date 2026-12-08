package net.grug.minecraft.grug;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What one overlay's render pass drew: every fill, texture, item icon, text, highlight box and
 * tooltip its render() recorded, in the order it recorded them.
 *
 * <p>The reference draws an overlay immediately, so a fill recorded after a texture covers part of
 * it and a text recorded before an item lies under it. The one ordered list is what lets a loader
 * reproduce that: it walks {@link #elements()} and draws each one as it comes. The typed accessors
 * are a view of the same list, for a caller that wants only one kind of element.
 *
 * <p>An overlay pass draws on top of the screen every frame, so nothing here is baked and nothing
 * needs rebuilding: the loader draws what this holds straight away and throws it away. There is no
 * error for a pass that drew nothing, unlike a chunk pass: a frame with nothing new has nothing to
 * draw, and an overlay that is not hovering anything draws no highlight.
 */
public final class GrugOverlayGeometry {
    /** Nothing drawn, which a screen that is not open answers with. */
    public static final GrugOverlayGeometry EMPTY =
            new GrugOverlayGeometry(Collections.<GrugOverlayElement>emptyList());

    private final List<GrugOverlayElement> elements;
    private final List<GrugScreenFill> fills;
    private final List<GrugScreenTexture> textures;
    private final List<GrugScreenItemDraw> items;
    private final List<GrugScreenBox> boxes;
    private final List<GrugScreenText> texts;
    private final List<GrugScreenTooltip> tooltips;

    /**
     * @param elements everything the pass recorded, in the order it recorded them
     */
    public GrugOverlayGeometry(List<GrugOverlayElement> elements) {
        this.elements = Collections.unmodifiableList(elements);
        List<GrugScreenFill> fills = new ArrayList<>();
        List<GrugScreenTexture> textures = new ArrayList<>();
        List<GrugScreenItemDraw> items = new ArrayList<>();
        List<GrugScreenBox> boxes = new ArrayList<>();
        List<GrugScreenText> texts = new ArrayList<>();
        List<GrugScreenTooltip> tooltips = new ArrayList<>();
        for (GrugOverlayElement element : this.elements) {
            if (element instanceof GrugScreenFill) {
                fills.add((GrugScreenFill) element);
            } else if (element instanceof GrugScreenTexture) {
                textures.add((GrugScreenTexture) element);
            } else if (element instanceof GrugScreenItemDraw) {
                items.add((GrugScreenItemDraw) element);
            } else if (element instanceof GrugScreenBox) {
                boxes.add((GrugScreenBox) element);
            } else if (element instanceof GrugScreenText) {
                texts.add((GrugScreenText) element);
            } else if (element instanceof GrugScreenTooltip) {
                tooltips.add((GrugScreenTooltip) element);
            } else {
                throw new IllegalArgumentException("Unknown overlay element: " + element);
            }
        }
        this.fills = Collections.unmodifiableList(fills);
        this.textures = Collections.unmodifiableList(textures);
        this.items = Collections.unmodifiableList(items);
        this.boxes = Collections.unmodifiableList(boxes);
        this.texts = Collections.unmodifiableList(texts);
        this.tooltips = Collections.unmodifiableList(tooltips);
    }

    /**
     * Everything the pass recorded, in the order it recorded it: the order a loader draws them in,
     * so a fill recorded after a texture lands over it and the dim a screen records first stays
     * under everything.
     */
    public List<GrugOverlayElement> elements() {
        return elements;
    }

    /** The flat rectangles this pass recorded, in the order it recorded them. */
    public List<GrugScreenFill> fills() {
        return fills;
    }

    /** The textures this pass recorded, in the order it recorded them. */
    public List<GrugScreenTexture> textures() {
        return textures;
    }

    /** The item icons this pass recorded, in the order it recorded them. */
    public List<GrugScreenItemDraw> items() {
        return items;
    }

    /** The highlight boxes this pass recorded, in the order it recorded them. */
    public List<GrugScreenBox> boxes() {
        return boxes;
    }

    /** The texts this pass recorded, in the order it recorded them. */
    public List<GrugScreenText> texts() {
        return texts;
    }

    /** The tooltips this pass recorded, in the order it recorded them. */
    public List<GrugScreenTooltip> tooltips() {
        return tooltips;
    }
}
