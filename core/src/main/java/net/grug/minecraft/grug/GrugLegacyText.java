package net.grug.minecraft.grug;

/**
 * The legacy {@code §} codes a version's own font can draw, so a text path hands the font only
 * codes it reads as the colour or style the script meant.
 *
 * <p>Beta 1.7.3's and Alpha's {@code TextRenderer} reads every {@code §x} pair as one of the
 * sixteen colours and draws a pair it does not know as white, so the {@code §o} of a blue italic
 * line there does not add italics: it resets the blue the line had just set, and the line draws
 * white. Such a version has no italic to switch on, so the code is dropped instead and the line
 * keeps the blue it set. A reset is different: the font draws the code it does not know as white,
 * which is exactly what a reset means, so {@code §r} stays. 1.2.5's font reads colours and styles
 * and draws a pair outside its own set as white in the same way, so it keeps its own wider set. A
 * version whose tooltip draws a component rather than the codes, such as 1.20.6, reads every code
 * it can express and needs no such filter.
 */
public final class GrugLegacyText {
    /** The sixteen colour codes, which every version's font reads. */
    public static final String COLOURS = "0123456789abcdef";

    /**
     * The colour-only fonts' codes: the colours and the reset, which such a font draws as the white
     * it falls back to for a code it does not know ({@code TextRenderer.renderString}'s {@code k =
     * 15}), so it stays.
     */
    public static final String COLOURS_AND_RESET = COLOURS + "r";

    /** The colour codes and the styles 1.2.5's font reads. */
    public static final String COLOURS_AND_STYLES = COLOURS + "klmnor";

    @GrugGenerated("utility class: never instantiated")
    private GrugLegacyText() {}

    /**
     * {@code text} with every {@code §} pair whose code is not in {@code codes} dropped, so a code
     * the font cannot express neither draws as another colour nor leaves the text after it to be
     * read as one. The code is matched without case, as the fonts match it. A {@code §} with no
     * character after it names no code and is dropped too.
     */
    public static String supported(String text, String codes) {
        StringBuilder kept = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character != 167) {
                kept.append(character);
                continue;
            }
            if (index + 1 < text.length()
                    && codes.indexOf(Character.toLowerCase(text.charAt(index + 1))) >= 0) {
                kept.append(character).append(text.charAt(index + 1));
                index++;
            } else if (index + 1 < text.length()) {
                index++;
            }
        }
        return kept.toString();
    }
}
