package net.grug.minecraft.forge.gui;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.forge.GrugOverlayHost;
import net.grug.minecraft.grug.GrugListMath;
import net.grug.minecraft.grug.GrugOverlay;
import net.grug.minecraft.grug.GrugOverlayGeometry;
import net.grug.minecraft.grug.GrugOwnedScreen;
import net.grug.minecraft.grug.GrugOwnedScreens;
import net.grug.minecraft.grug.GrugWidget;
import net.grug.minecraft.grug.GrugWidgetKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The game's screen for one screen a mod owns: it mirrors the mod's widgets into the game's own and
 * hands every frame and input event back to core, which asks the mod's {@code screen_*} exports.
 *
 * <p>Core owns the lifecycle, the widget model and the ordering: this class adds only what a loader
 * has to add. It builds a vanilla button, checkbox, slider, text field or list for each widget the
 * mod declared, copies what the mod set into them before the frame, and reports what the player did
 * while a widget's own handler runs, so core changes the model before it asks {@code
 * screen_widget_changed} and the export reads the value the action left.
 *
 * <p>The press reaches {@code screen_click} before the widget under the mouse, and {@code take()}
 * keeps it from the widget, as the frozen API says. The wheel reaches {@code screen_scroll} before
 * the list. The keyboard reaches the focused text field and is never asked of {@code screen_key}
 * while a field has it, so typing cannot be taken from the field by the mod. A list the player gave
 * the focus takes the arrow keys, Home and End after the mod's {@code screen_key} declined them, so
 * a keyboard-only player can move its selection (#1922).
 *
 * <p>The screen never pauses the game: a mod builds in the world it draws over. A screen the game
 * takes away, on Escape or because another screen replaced it, tells core in {@link #removed()}, on
 * the next client tick, so a {@code screen_closed} that opens another screen runs after the game
 * finished putting the new screen in place.
 */
public final class GrugOwnedScreenHost extends Screen {

    /** The list's own translucent background, as the reference's selector list draws it. */
    private static final int LIST_BACKGROUND = 0x33000000;

    /** The row a list has selected, drawn under its text. */
    private static final int LIST_SELECTION = 0x66FFFFFF;

    /** The line between two rows. */
    private static final int LIST_SEPARATOR = 0x22FFFFFF;

    /** The list's scrollbar track and thumb. */
    private static final int SCROLLBAR_TRACK = 0x30FFFFFF;

    private static final int SCROLLBAR_THUMB = 0xA0FFFFFF;

    /**
     * The colour a row is drawn in when {@code screen_list_row} set none, as the reference draws.
     */
    private static final int ROW_TEXT = 0xFFFFFF;

    /**
     * The most text the game's own field takes. The mod's text is the truth and core puts no limit
     * on it, so the field is given the largest length its own int takes and a value the mod
     * declared or set is never truncated behind its back (#1915).
     */
    private static final int TEXT_FIELD_MAX_LENGTH = Integer.MAX_VALUE;

    private final GrugOwnedScreen screen;
    private final Map<GrugWidget, AbstractWidget> mirrors = new LinkedHashMap<>();

    /**
     * The screen's open time when this host was made. The game removes a host it replaces, which
     * happens when the mod's own {@code screen_closed} reopened the screen, and that removal must
     * not end the open time that came after it (#1871's review).
     */
    private final long generation;

    /** Whether the game's widgets are being copied from the model, so their handlers stay quiet. */
    private boolean syncing;

    /** The key whose press is still held, so the next press of it is reported as a repeat. */
    private int heldKey = -1;

    /**
     * The field the player last had focused, with its text and caret at the moment the game cleared
     * the focus, so a rebuild can put them back (#1914).
     */
    private GrugWidget rememberedFocus;

    private boolean carryingFocus;
    private String rememberedText = "";
    private int rememberedCaret;
    private int rememberedSelection;

    public GrugOwnedScreenHost(GrugOwnedScreen screen) {
        super(Component.literal("Grug screen"));
        this.screen = screen;
        this.generation = screen.generation();
    }

    /** The model this screen shows, which is what {@code hideOwnedScreen} compares against. */
    public GrugOwnedScreen model() {
        return screen;
    }

    /**
     * Takes the game's screen away when it is this model's host, and leaves whatever else the
     * player has open up: another screen the player opened over it is theirs to keep. A hide is
     * handed here whenever a model's open time ends, including one the game already replaced, so
     * the check belongs beside the host it asks about rather than in the adapter.
     */
    public static void hideIfShowing(GrugOwnedScreen model) {
        Screen current = Minecraft.getInstance().screen;
        if (current instanceof GrugOwnedScreenHost host && host.model() == model) {
            Minecraft.getInstance().setScreen(null);
        }
    }

    @Override
    protected void init() {
        // A resize rebuilds the game's widgets from the model: core asks screen_init again first,
        // so the widgets it declared this time are the ones mirrored. The focused field's caret
        // and selection are remembered by clearFocus and setInitialFocus, because the game drops
        // the focus before this runs (#1914).
        clearWidgets();
        mirrors.clear();
        GrugOwnedScreens.initScreen(screen, width, height);
        for (GrugWidget widget : screen.widgets()) {
            AbstractWidget mirror = mirrorOf(widget);
            mirrors.put(widget, mirror);
            addRenderableWidget(mirror);
        }
    }

    /** Rebuilds the widgets the way a resize does, so a test reaches a rebuild without one. */
    public void rebuild() {
        rebuildWidgets();
    }

    /**
     * Remembers the field the player is typing into, so a rebuild can put the caret and selection
     * back on it (#1914). A widget that is not a field takes the memory away, because the focus the
     * game gave it is the player's current one.
     */
    @Override
    public void setFocused(GuiEventListener focused) {
        super.setFocused(focused);
        if (!carryingFocus) rememberedFocus = null;
        if (!(focused instanceof EditBox)) return;
        for (Map.Entry<GrugWidget, AbstractWidget> entry : mirrors.entrySet()) {
            if (entry.getValue() == focused) {
                rememberedFocus = entry.getKey();
                return;
            }
        }
    }

    /**
     * Takes the focused field's caret and selection while the game still has them, because the game
     * clears the focus before it rebuilds the widgets. A focus loss that is not a rebuild leaves
     * the memory cleared, so a plain click takes the keyboard away for good.
     */
    @Override
    public void clearFocus() {
        if (getFocused() instanceof EditBox) {
            for (Map.Entry<GrugWidget, AbstractWidget> entry : mirrors.entrySet()) {
                if (entry.getValue() != getFocused()) continue;
                EditBox field = (EditBox) entry.getValue();
                rememberedFocus = entry.getKey();
                rememberedText = field.getValue();
                rememberedCaret = field.getCursorPosition();
                rememberedSelection = GrugTextFieldAccess.highlightPosition(field);
                break;
            }
        }
        carryingFocus = true;
        super.clearFocus();
        carryingFocus = false;
    }

    /**
     * Puts the caret, the selection and the focus back after a rebuild, which runs this once the
     * new widgets exist. The state is applied only while the field the mod declared still holds the
     * text it had, which is what {@code GrugWidget.setText} promises (#1914).
     */
    @Override
    protected void setInitialFocus() {
        // The remembered field is put back before the game's own default runs, and that default is
        // skipped when the field is restored. The default focuses the first focusable widget when
        // the last input came from the keyboard, and that focus runs this screen's setFocused with
        // carryingFocus false, which would forget the field first (#1914's review).
        if (rememberedFocus != null) {
            AbstractWidget mirror = mirrors.get(rememberedFocus);
            if (mirror instanceof EditBox) {
                EditBox field = (EditBox) mirror;
                if (rememberedText.equals(field.getValue())) {
                    field.setCursorPosition(rememberedCaret);
                    field.setHighlightPos(rememberedSelection);
                    setFocused(field);
                    return;
                }
            }
        }
        super.setInitialFocus();
    }

    /**
     * The width the frame draws for a widget, which is the declared one rounded to whole pixels
     * with a side of at least one, the same rectangle {@link GrugWidget#drawnContains} hit-tests
     * (#2326). The game's own widget is the copy a press is routed through on this loader, so its
     * bounds have to be that drawn rectangle: a zero pixel side the mod declares still draws one
     * pixel, and a copy built from the unrounded declaration would refuse the press the player sees
     * land on it.
     */
    private static int drawnWidth(GrugWidget widget) {
        return Math.max(1, (int) Math.round(widget.width()));
    }

    /**
     * The height the frame draws for a widget, with the same one pixel floor as {@link
     * #drawnWidth}.
     */
    private static int drawnHeight(GrugWidget widget) {
        return Math.max(1, (int) Math.round(widget.height()));
    }

    /** The game's own widget for one the mod declared, at the state the mod last set it to. */
    private AbstractWidget mirrorOf(GrugWidget widget) {
        int x = (int) Math.round(widget.x());
        int y = (int) Math.round(widget.y());
        int widgetWidth = drawnWidth(widget);
        int widgetHeight = drawnHeight(widget);
        if (widget.kind() == GrugWidgetKind.BUTTON) {
            return Button.builder(
                            Component.literal(widget.text()),
                            button -> GrugOwnedScreens.buttonPressed(screen, widget))
                    .bounds(x, y, widgetWidth, widgetHeight)
                    .build();
        }
        if (widget.kind() == GrugWidgetKind.CHECKBOX) {
            return Checkbox.builder(Component.literal(widget.text()), this.font)
                    .pos(x, y)
                    .selected(widget.checked())
                    .onValueChange(
                            (checkbox, checked) -> {
                                if (!syncing) {
                                    GrugOwnedScreens.checkboxChanged(screen, widget, checked);
                                }
                            })
                    .build();
        }
        if (widget.kind() == GrugWidgetKind.SLIDER) {
            return new GrugSlider(screen, widget);
        }
        if (widget.kind() == GrugWidgetKind.TEXT_FIELD) {
            EditBox field =
                    new EditBox(this.font, x, y, widgetWidth, widgetHeight, Component.literal(""));
            // The mod's text is the truth and core imposes no limit, so the game's own field takes
            // the whole of it rather than cutting the model's text behind its back (#1915).
            field.setMaxLength(TEXT_FIELD_MAX_LENGTH);
            field.setValue(widget.text());
            field.setTextColor(widget.textColour());
            field.setEditable(widget.active());
            field.setResponder(
                    text -> {
                        if (!syncing) {
                            GrugOwnedScreens.textEdited(screen, widget, text);
                        }
                    });
            return field;
        }
        return new GrugListWidget(screen, widget);
    }

    /**
     * Copies what the mod changed outside {@code screen_init} into the game's widgets before the
     * frame: a moved widget, a new label or value, a shown or hidden one. The handlers are told
     * that this is not the player, so a copy never asks {@code screen_widget_changed}.
     */
    private void syncMirrors() {
        syncing = true;
        try {
            for (Map.Entry<GrugWidget, AbstractWidget> entry : mirrors.entrySet()) {
                GrugWidget widget = entry.getKey();
                AbstractWidget mirror = entry.getValue();
                mirror.active = widget.active();
                mirror.visible = widget.visible();
                mirror.setX((int) Math.round(widget.x()));
                mirror.setY((int) Math.round(widget.y()));
                if (widget.kind() == GrugWidgetKind.CHECKBOX) {
                    syncCheckbox(widget, (Checkbox) mirror);
                } else if (widget.kind() == GrugWidgetKind.TEXT_FIELD) {
                    syncTextField(widget, (EditBox) mirror);
                } else if (widget.kind() == GrugWidgetKind.SLIDER) {
                    ((GrugSlider) mirror).mirrorModel();
                } else {
                    mirror.setWidth(drawnWidth(widget));
                    mirror.setHeight(drawnHeight(widget));
                    // A list's own message is its name, not the mod's text: only a button has a
                    // label to copy here.
                    if (widget.kind() == GrugWidgetKind.BUTTON) {
                        syncMessage(widget, mirror);
                    }
                }
            }
        } finally {
            syncing = false;
        }
    }

    /**
     * Copies a checkbox's label, its tick and the size the game gives a checkbox with that label.
     * The game's checkbox has no setter for its tick, so its own toggle is used while the sync is
     * marked, which flips the box and leaves the mod's handler quiet.
     */
    private void syncCheckbox(GrugWidget widget, Checkbox checkbox) {
        String label = widget.text();
        if (!checkbox.getMessage().getString().equals(label)) {
            checkbox.setMessage(Component.literal(label));
            checkbox.setWidth(Checkbox.getBoxSize(this.font) + 4 + this.font.width(label));
        }
        if (checkbox.selected() != widget.checked()) {
            checkbox.onPress();
        }
    }

    private void syncTextField(GrugWidget widget, EditBox field) {
        field.setWidth(drawnWidth(widget));
        field.setHeight(drawnHeight(widget));
        String text = widget.text();
        if (!field.getValue().equals(text)) {
            field.setValue(text);
        }
        field.setTextColor(widget.textColour());
        field.setEditable(widget.active());
    }

    private void syncMessage(GrugWidget widget, AbstractWidget mirror) {
        String text = widget.text();
        if (!mirror.getMessage().getString().equals(text)) {
            mirror.setMessage(Component.literal(text));
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // This is the frame a test of the screen's mod waits on, and its start is where the
        // screen-open clearing has to show, so the first-frame record compares the two.
        GrugOverlay.noteFrame(this);
        syncMirrors();
        // The rows are asked before anything is drawn, because the lists draw the answers this
        // frame.
        GrugOwnedScreens.prepareFrame(screen);
        // A row export may have closed or reopened the screen, which ends this host's open time:
        // the copies it would sync and draw belong to the new open time, which its own host owns
        // (#1885).
        if (!GrugOwnedScreens.stillOpen(screen, generation)) return;
        // A row export may have moved, shown or hidden a widget while it answered, and the game's
        // copies are a frame behind: syncing again here draws and hit-tests the widgets the mod
        // laid out for this frame (#1871's review).
        syncMirrors();
        super.render(graphics, mouseX, mouseY, partialTick);
        // screen_render is asked after the background and the widgets, so a mod draws its labels
        // and titles on top of them.
        GrugOverlayGeometry geometry =
                GrugOwnedScreens.renderScreen(screen, generation, width, height, mouseX, mouseY);
        // screen_render may have closed or reopened the screen too, and neither the old open
        // time's geometry nor its drawn mark belongs to the screen the game shows now (#1885).
        if (!GrugOwnedScreens.stillOpen(screen, generation)) return;
        GrugOverlayHost.drawGeometry(graphics, geometry);
        GrugOwnedScreens.noteScreenFrame(screen);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // The mod sees the press before the widget under the mouse, and take() keeps it from the
        // widget.
        if (GrugOwnedScreens.clickScreen(
                screen, width, height, mouseX, mouseY, button, Screen.hasShiftDown())) {
            GrugOverlay.noteTestPressTaken();
            // A press the mod took may have moved or hidden a widget, and the next press is
            // routed by the game's copies.
            syncMirrors();
            return true;
        }
        // A screen_click answer may have closed or reopened the screen, so the widget loop below
        // would hit-test the new open time's widgets with a press the player made on the old one
        // (#1885).
        if (!GrugOwnedScreens.stillOpen(screen, generation)) return true;
        // The mod may have shown, hidden or moved a widget during that call, and the game's copies
        // are a frame behind. A press is routed by the copies' own visibility and bounds, so they
        // are brought up to date first: otherwise a list the mod just hid still takes the press
        // meant for the widget it revealed underneath, which a player pressing twice within one
        // frame reaches and a test pressing on two ticks does too, because the runner runs many
        // ticks per frame.
        syncMirrors();
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        if (!handled) {
            // A click on an empty spot takes the keyboard away from a focused field, as the API
            // says.
            setFocused(null);
        }
        return handled;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // The mod sees the wheel before the list under it, and take() keeps the list still.
        if (GrugOwnedScreens.scrollScreen(screen, width, height, mouseX, mouseY, scrollY)) {
            GrugOverlay.noteTestPressTaken();
            return true;
        }
        // A screen_scroll answer may have closed or reopened the screen, and the list fallback
        // below would then scroll a list of the new open time with the old event. A scroll that
        // stayed in this open time still reaches the list under the wheel (#1885).
        if (!GrugOwnedScreens.stillOpen(screen, generation)) return true;
        // The list under the wheel answers for it even when it is not active, so the wheel never
        // reaches a list the frame draws behind it: an inactive list is absorbed and does not
        // move. The game's own hit test skips a widget that is not active, so the list is found
        // here instead of through super.
        GrugWidget list = GrugOwnedScreens.listAt(screen, mouseX, mouseY);
        if (list != null) {
            GrugOwnedScreens.scrollList(screen, list, scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // The mod may have rewritten the focused field's text or deactivated it in answer to an
        // earlier event, and the game's copy is a frame behind: the text this key is applied to is
        // the model's, and a field the mod deactivated gives the keyboard up before the next frame
        // copies the flag (#1884).
        syncMirrors();
        // A focused text field gets the key, and the mod is not asked at all while it has it,
        // except for Escape: Escape is the game's close of the whole screen stack wherever the
        // keyboard focus is, so the mod sees it first through screen_key and the stack ends after
        // the export returns.
        if (this.getFocused() instanceof EditBox && keyCode != GrugOverlay.KEY_ESCAPE) {
            EditBox field = (EditBox) this.getFocused();
            // The game's own field refuses a key only while its active flag is still the frame's
            // copy, so the model's own answer decides here (#1884).
            if (field.active) {
                // The field asks the physical keyboard for shift, so a test press could not select
                // with it; the shift the press itself carried moves the caret here instead.
                if (moveCaretWithShift(field, keyCode, modifiers)) return true;
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
            setFocused(null);
        }
        int key = GrugOverlayHost.overlayKey(keyCode);
        if (key >= 0) {
            boolean repeat = keyCode == heldKey;
            heldKey = keyCode;
            boolean ctrl = (modifiers & GrugOverlayHost.controlModifier()) != 0;
            boolean shift = (modifiers & GrugOverlayHost.shiftModifier()) != 0;
            if (key == GrugOverlay.KEY_ESCAPE) {
                // Escape is the game's close of the whole stack, so core asks the open screen's
                // screen_key and then ends every screen, asking screen_closed once on the screen
                // that received the press. Reading the screen in core, not this host, matters when
                // the press was queued for a screen the mod has already closed.
                GrugOwnedScreens.escape(0.0, ctrl, shift, repeat, GrugCore.getAdapter());
                return true;
            }
            boolean taken = GrugOwnedScreens.keyScreen(screen, key, 0.0, ctrl, shift, repeat);
            if (taken) {
                GrugOverlay.noteTestPressTaken();
            }
            if (taken) return true;
        }
        // A list the player gave the focus moves its selection with the keys it takes, after the
        // mod's screen_key declined them, so a keyboard-only player reaches a list's rows (#1922).
        // A screen_key answer may have closed or reopened the screen, and the list the press was
        // for belongs to the open time before it (#1885).
        if (!GrugOwnedScreens.stillOpen(screen, generation)) return true;
        if (this.getFocused() instanceof GrugListWidget list
                && list.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /**
     * Moves the focused field's caret with the shift the press carried, and answers whether the
     * press was one of the four caret keys. The game's own field moves its caret only after asking
     * the physical keyboard for shift, so a test press selected nothing on this loader and the
     * rebuild test could not make the backward selection the restore reads (#1911, #1914). The
     * field's own move methods take the flag, which is the state a real shift press leaves, so a
     * real press moves the same way here as through the game. A control chord is the game's,
     * because a word move asks the field for a word position, and every other key is the field's
     * own.
     */
    private static boolean moveCaretWithShift(EditBox field, int keyCode, int modifiers) {
        // A press that carries shift and no chord flag: a control word move or an AltGr character
        // stays with the game's own handler, and a lock bit beside shift changes nothing.
        if ((modifiers & GrugOverlayHost.shiftModifier()) == 0) return false;
        if ((modifiers & (GrugOverlayHost.controlModifier() | GrugOverlayHost.altModifier()))
                != 0) {
            return false;
        }
        if (keyCode == GrugOverlay.KEY_LEFT) {
            field.moveCursor(-1, true);
            return true;
        }
        if (keyCode == GrugOverlay.KEY_RIGHT) {
            field.moveCursor(1, true);
            return true;
        }
        if (keyCode == GrugOverlay.KEY_HOME) {
            field.moveCursorToStart(true);
            return true;
        }
        if (keyCode == GrugOverlay.KEY_END) {
            field.moveCursorToEnd(true);
            return true;
        }
        return false;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == heldKey) {
            heldKey = -1;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        // The same sync as keyPressed, because a rewrite or a deactivation may have landed between
        // the two events (#1884).
        syncMirrors();
        if (this.getFocused() instanceof EditBox) {
            if (((EditBox) this.getFocused()).active) {
                return super.charTyped(codePoint, modifiers);
            }
            setFocused(null);
        }
        int character = GrugOverlay.characterCode(codePoint);
        if (character != 0) {
            boolean ctrl = (modifiers & GrugOverlayHost.controlModifier()) != 0;
            boolean alt = (modifiers & GrugOverlayHost.altModifier()) != 0;
            boolean shift = (modifiers & GrugOverlayHost.shiftModifier()) != 0;
            if (GrugOwnedScreens.keyScreen(
                    screen,
                    0.0,
                    character,
                    GrugOverlay.characterEventIsChord(ctrl, alt),
                    shift,
                    false)) {
                GrugOverlay.noteTestPressTaken();
                return true;
            }
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public void removed() {
        super.removed();
        // The game takes the screen away for Escape, for a screen it put in its place, and for the
        // world being left, and each of those is the same end for the mod. A screen the mod closed
        // itself is already ended, so only one that is still open is noted, and the end waits for
        // the next client tick: the game's own call runs inside `setScreen` before it assigns the
        // replacement, so a screen_closed that opens another screen would have it dropped. A host
        // the game replaced because screen_closed reopened the same screen carries the open time
        // that already ended, so its removal is not noted and the newer open time survives.
        if (GrugOwnedScreens.openScreen() == screen && screen.generation() == generation) {
            GrugOwnedScreens.noteGameRemoved(screen, generation);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /**
     * The game's slider for one the mod declared: it reports the fraction the player left the
     * handle at, and takes back the value the mod kept, which is the clamped one when its export
     * snapped the value.
     */
    private static final class GrugSlider extends AbstractSliderButton {
        private final GrugOwnedScreen screen;
        private final GrugWidget widget;

        GrugSlider(GrugOwnedScreen screen, GrugWidget widget) {
            super(
                    (int) Math.round(widget.x()),
                    (int) Math.round(widget.y()),
                    drawnWidth(widget),
                    drawnHeight(widget),
                    Component.literal(widget.sliderLabel()),
                    widget.sliderFraction());
            this.screen = screen;
            this.widget = widget;
        }

        /** Copies the mod's value into the handle, silently. */
        void mirrorModel() {
            this.value = widget.sliderFraction();
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            // The message is the widget's text unchanged, which the mod formats the value into.
            String label = widget.sliderLabel();
            if (!getMessage().getString().equals(label)) {
                setMessage(Component.literal(label));
            }
        }

        @Override
        protected void applyValue() {
            GrugOwnedScreens.sliderMoved(screen, widget, this.value);
            // The mod's export may have kept a different value, so the handle follows what it kept.
            this.value = widget.sliderFraction();
        }

        /**
         * Moves the handle to the mouse along the same travel the handle is drawn on, which is the
         * track less the 8-pixel handle. The game's own arithmetic divides by {@code width - 8}, so
         * a track as wide as the handle would divide by zero and leave the value at NaN, where the
         * slider never moves; the travel never falls below one pixel here (#1909).
         */
        private void moveHandleTo(double mouseX) {
            double before = this.value;
            double fraction = (mouseX - (getX() + 4)) / Math.max(1.0, getWidth() - 8);
            if (fraction < 0.0) fraction = 0.0;
            if (fraction > 1.0) fraction = 1.0;
            this.value = fraction;
            if (before != this.value) applyValue();
            updateMessage();
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            moveHandleTo(mouseX);
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
            // The parent's drag reads the same zero span this replaces, so it is not called.
            moveHandleTo(mouseX);
        }
    }

    /**
     * The list: the game's own selection lists are tied to their own entry classes, so this draws
     * the rectangle, the rows the mod answered, the selection and the scrollbar itself, and reports
     * the row the player clicked.
     */
    private static final class GrugListWidget extends AbstractWidget {
        private final GrugOwnedScreen screen;
        private final GrugWidget widget;

        GrugListWidget(GrugOwnedScreen screen, GrugWidget widget) {
            super(
                    (int) Math.round(widget.x()),
                    (int) Math.round(widget.y()),
                    drawnWidth(widget),
                    drawnHeight(widget),
                    Component.literal(widget.name()));
            this.screen = screen;
            this.widget = widget;
        }

        @Override
        protected void renderWidget(
                GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int left = getX();
            int top = getY();
            int right = left + getWidth();
            int bottom = top + getHeight();
            graphics.fill(left, top, right, bottom, LIST_BACKGROUND);
            Font font = Minecraft.getInstance().font;
            int rowHeight = rowHeight();
            // A partly visible row is drawn, and the scissor keeps it inside the list, as the
            // reference's own list does.
            graphics.enableScissor(left, top, right, bottom);
            for (GrugWidget.Row row : widget.frameRows()) {
                int rowTop =
                        top
                                + GrugListMath.paintedRowTop(
                                        row.index(), widget.scroll(), widget.rowHeight());
                if (row.index() == widget.selected()) {
                    graphics.fill(left, rowTop, right, rowTop + rowHeight, LIST_SELECTION);
                }
                int rgb = row.rgb() < 0 ? ROW_TEXT : row.rgb();
                graphics.drawString(
                        font,
                        row.text(),
                        left + 5,
                        rowTop + (rowHeight - 8) / 2,
                        0xFF000000 | rgb,
                        true);
                graphics.fill(
                        left, rowTop + rowHeight - 1, right, rowTop + rowHeight, LIST_SEPARATOR);
            }
            graphics.disableScissor();
            drawScrollbar(graphics, left, top, right, bottom);
        }

        private int rowHeight() {
            return GrugListMath.paintedRowHeight(widget.rowHeight());
        }

        /** The scrollbar, drawn only while the rows are taller than the list. */
        private void drawScrollbar(GuiGraphics graphics, int left, int top, int right, int bottom) {
            double max = GrugListMath.maxScroll(widget.rows(), widget.rowHeight(), widget.height());
            if (!(max > 0.0)) return;
            int trackHeight = bottom - top;
            double rowsHeight = widget.rows() * widget.rowHeight();
            int thumbHeight =
                    Math.max(8, (int) Math.round(trackHeight * (trackHeight / rowsHeight)));
            thumbHeight = Math.min(thumbHeight, trackHeight);
            int thumbTop =
                    top + (int) Math.round((trackHeight - thumbHeight) * (widget.scroll() / max));
            int barLeft = right - 6;
            graphics.fill(barLeft, top, right, bottom, SCROLLBAR_TRACK);
            graphics.fill(barLeft, thumbTop, right, thumbTop + thumbHeight, SCROLLBAR_THUMB);
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            return GrugOwnedScreens.scrollList(screen, widget, scrollY);
        }

        /**
         * Moves the selection with the arrow keys, Home and End, and asks the mod through {@link
         * GrugOwnedScreens#listRowChanged} as a click on a row does (#1922). The press is taken
         * even when the selection cannot move, so an arrow at the list's edge does not hand the
         * keyboard back to the game's own focus navigation.
         */
        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (!GrugListMath.isSelectionKey(keyCode)) return false;
            GrugOwnedScreens.listRowChanged(
                    screen,
                    widget,
                    GrugListMath.selectionAfterKey(widget.selected(), widget.rows(), keyCode));
            return true;
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            int index =
                    GrugListMath.rowAtPainted(
                            mouseY - getY(),
                            getHeight(),
                            widget.scroll(),
                            widget.rows(),
                            widget.rowHeight());
            if (index >= 0) {
                GrugOwnedScreens.listRowClicked(screen, widget, index);
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            output.add(NarratedElementType.TITLE, Component.literal(widget.name()));
        }
    }
}
