package net.grug.minecraft.gui;

/**
 * The one line text field of a GUI (#2439): what a press and a key do to it, and what they say to
 * {@code gui_button}. The smoketest's {@code overlay_contexts.c} is the model.
 */
public final class GrugTextField {
    /** The most characters a field holds. */
    public static final int MAX_LENGTH = 255;

    public final String name;
    public String text;
    public final int x;
    public final int y;
    public final int width;
    public final int height;

    /** Whether a right press empties it. */
    public final boolean search;

    /** Whether it has the keyboard, which it does when its screen opens. */
    public boolean focused = true;

    public GrugTextField(
            String name, String text, int x, int y, int width, int height, boolean search) {
        this.name = name;
        this.text = text;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.search = search;
    }

    /**
     * Takes a press at ({@code px}, {@code py}) from the panel's corner. Null means the press is
     * not the field's, an empty string that the field took it and there is nothing to say.
     */
    public String press(int px, int py, int button, int panelHeight) {
        int top = y < 0 ? y + panelHeight : y;
        if (px >= x && px < x + width && py >= top && py < top + height) {
            focused = true;
            if (button == 1 && search) {
                text = "";
                return name + ":";
            }
            return "";
        }
        if (button == 0) focused = false;
        return null;
    }

    /**
     * Takes a key while the field has the keyboard, and answers what the edit says, or null when
     * the key edits nothing.
     *
     * @param typed the character the key types, or 0 for none
     */
    public String type(char typed, boolean backspace) {
        if (!focused) return null;
        if (backspace) {
            if (!text.isEmpty()) text = text.substring(0, text.length() - 1);
        } else if (typed >= ' ' && typed != 127) {
            if (text.length() < MAX_LENGTH) text = text + typed;
        } else {
            return null;
        }
        return name + ":" + text;
    }

    /** A redraw of a screen with a field of the same name leaves the keyboard where it was. */
    public void keepFocus(GrugTextField before) {
        if (before != null && before.name.equals(name)) focused = before.focused;
    }
}
