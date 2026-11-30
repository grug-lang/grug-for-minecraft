package net.grug.minecraft.core;

/**
 * Whether a copy or a cut removes the text field's selection, given what the system clipboard did
 * with the text.
 *
 * <p>A host that edits its own field writes the clipboard through AWT, whose write throws for two
 * different clients: a headless client, which has no system clipboard by design and whose paste
 * reads nothing either, and a normal client where another application holds the clipboard, so the
 * clipboard keeps its older contents. The two are not the same edit. The headless client still
 * cuts, because the text the player selected goes where they asked it to go; the client whose write
 * failed must keep the selection, because the paste that follows would insert the clipboard's older
 * contents instead of the cut text (#1968).
 *
 * <p>The loaders probe the clipboard and attempt the write, and pass in which of the three things
 * happened, so the rule is a pure function its unit test covers in every combination without a
 * client or a clipboard. A copy never removes the selection whichever way its write went: the
 * player asked only for the text to reach the clipboard, and losing it on a failed write would be
 * the same defect.
 */
public final class GrugClipboardEdit {
    private GrugClipboardEdit() {}

    /** What the system clipboard did with the text a copy or a cut selected. */
    public enum Write {
        /** The client has no system clipboard at all, as a headless client has none. */
        NO_CLIPBOARD,

        /** The clipboard exists and took the text. */
        WRITTEN,

        /** The clipboard exists but refused the text, as one another application holds does. */
        FAILED
    }

    /**
     * Whether the field removes its selection after the clipboard answered {@code write}.
     *
     * <p>A cut removes it after a write, and also where there is no clipboard at all, which is the
     * headless client the host's own catch described. It keeps it where a clipboard that exists
     * refused the text, so the older contents the player would paste are not what they see in place
     * of the text they cut. A copy never removes it.
     *
     * @param cut whether the player asked for a cut rather than a copy
     * @param write what the system clipboard did with the selected text
     */
    public static boolean deletesSelection(boolean cut, Write write) {
        return cut && write != Write.FAILED;
    }
}
