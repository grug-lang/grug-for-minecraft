package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.core.GrugClipboardEdit;
import net.grug.minecraft.core.GrugRunWindow;
import net.grug.minecraft.forge1122.GrugEmptyScreen1122;
import net.grug.minecraft.forge1122.GrugTextFieldAccess1122;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugListMath;
import net.grug.minecraft.grug.GrugOverlay;
import net.grug.minecraft.grug.GrugOverlayGeometry;
import net.grug.minecraft.grug.GrugOwnedScreen;
import net.grug.minecraft.grug.GrugOwnedScreens;
import net.grug.minecraft.grug.GrugSliderMath;
import net.grug.minecraft.grug.GrugWidget;
import net.grug.minecraft.grug.GrugWidgetKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.ChatAllowedCharacters;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The game's screen for one screen a mod owns: it mirrors the mod's widgets into 1.12.2's own and
 * hands every frame and input event back to core, which asks the mod's {@code screen_*} exports.
 *
 * <p>Core owns the lifecycle, the widget model and the ordering: this class adds only what this
 * version has to add. A button is a vanilla {@link GuiButton}, and a slider subclasses it with the
 * same track and handle drawing but no game option behind it. This version has no checkbox, no
 * placeable list and no screen wheel, so a checkbox and a list are hand-drawn from the model and
 * the wheel is taken in the patched input hook. A text field is the game's own {@link
 * GuiTextField}, which is the best of the four loaders: it has a caret, a selection and the
 * clipboard.
 *
 * <p>The press reaches {@code screen_click} before the widget under the mouse, and {@code take()}
 * keeps it from the widget, as the frozen API says. The wheel reaches {@code screen_scroll} before
 * the list. The keyboard reaches the focused text field and is never asked of {@code screen_key}
 * while a field has it, so typing cannot be taken from the field by the mod, except for Escape: the
 * game closes the screen with it, so a mod that runs its screen's own close from screen_key would
 * otherwise never hear of the close. A list the player pressed takes the arrow keys, Home and End
 * after the mod's {@code screen_key} declined them, so a keyboard-only player can move its
 * selection (#1922).
 *
 * <p>The screen never pauses the game: a mod builds in the world it draws over. A screen the game
 * takes away, on Escape or because another screen replaced it, tells core in {@link
 * #onGuiClosed()}, on the next client tick, so a {@code screen_closed} that opens another screen
 * runs after the game finished putting the new screen in place.
 */
public final class GrugOwnedScreenHost extends GuiScreen {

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

    /** The light border and dark interior of the hand-drawn checkbox. */
    private static final int CHECKBOX_BORDER = 0xFFA0A0A0;

    private static final int CHECKBOX_INTERIOR = 0xFF000000;

    /** The tick inside a checked box. */
    private static final int CHECKBOX_MARK = 0xFFFFFFFF;

    /**
     * The side of a checkbox's own box. The box keeps this size whatever width and height the mod
     * declared, as {@code mod_api.json} promises for the game's own checkbox, which is 9 + 8 on
     * 1.20.6; the label sits four pixels to its right.
     */
    private static final int CHECKBOX_BOX = 17;

    /** The label colour of a control the game draws as a plain label. */
    private static final int LABEL = 14737632;

    /** The label colour of a control that is not active. */
    private static final int LABEL_DISABLED = -6250336;

    /**
     * The longest text a field mirror takes from the mod. The game's own field cuts text at a limit
     * of its own, and the mod's text is the truth, so the limit is the largest one that field takes
     * and a value the mod declared or set is never truncated behind its back (#1915).
     */
    private static final int TEXT_FIELD_MAX_LENGTH = Integer.MAX_VALUE;

    private final GrugOwnedScreen screen;

    /** The vanilla button for each button or slider widget, in declaration order. */
    private final Map<GrugWidget, GuiButton> buttons = new LinkedHashMap<>();

    /** Which widget each button in the control list belongs to. */
    private final Map<GuiButton, GrugWidget> buttonWidgets = new LinkedHashMap<>();

    /** The game's field for each text field widget. */
    private final Map<GrugWidget, GuiTextField> fields = new LinkedHashMap<>();

    /**
     * The list the player last pressed, which the selection keys move while no field has the
     * keyboard, or null when no list does. This version has no widget focus of its own, so the
     * press that selected a row is what hands its list the keyboard (#1922).
     */
    private GrugWidget focusedList;

    /**
     * The bounds each field was made with, because the game's field keeps its own as final and a
     * mod's late {@code set_position} is served by making the field again.
     */
    private final Map<GrugWidget, int[]> fieldBounds = new LinkedHashMap<>();

    /** The next id for a button in the control list, which only has to be unique here. */
    private int nextButtonId = 0;

    /**
     * The repeat setting the game had before this host enabled its own, or null while this host has
     * not enabled it. A resize runs {@link #initGui()} again, so the setting is saved once and
     * restored on the close (#1910).
     */
    private Boolean repeatBefore = null;

    /**
     * The screen's open time when this host was made. The game removes a host it replaces, which
     * happens when the mod's own `screen_closed` reopened the screen, and that removal must not end
     * the open time that came after it (#1871's review).
     */
    private final long generation;

    public GrugOwnedScreenHost(GrugOwnedScreen screen) {
        this.screen = screen;
        this.generation = screen.generation();
    }

    /** The model this screen shows, which is what {@code hideOwnedScreen} compares against. */
    public GrugOwnedScreen model() {
        return screen;
    }

    /**
     * Takes the game's screen away when it is this model's host, which is what a screen close asks
     * for. A screen the player opened over the host is theirs to keep, so it stays.
     */
    public static void hideIfShowing(GrugOwnedScreen model) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.currentScreen instanceof GrugOwnedScreenHost
                && ((GrugOwnedScreenHost) minecraft.currentScreen).model() == model) {
            showWorld(minecraft);
        }
    }

    /**
     * Puts the world back after a mod screen. On an active window that is the game's own null
     * screen, which grabs the mouse and gives the player movement and clicks back; the empty screen
     * is only for an inactive one, where this version's renderer opens the in-game menu half a
     * second after the screen becomes null (see {@link GrugEmptyScreen}).
     */
    private static void showWorld(Minecraft minecraft) {
        minecraft.displayGuiScreen(Display.isActive() ? null : new GrugEmptyScreen1122());
    }

    @Override
    public void initGui() {
        // A mod's field is typed into like the game's own chat field, so a held backspace deletes
        // until it is let go rather than once. This version filters a held key's repeat events in
        // LWJGL until they are enabled, the setting its chat screen turns on while it is open, and
        // a resize runs this method again, so the setting it replaces is saved only once (#1910).
        if (repeatBefore == null) {
            repeatBefore = Keyboard.areRepeatEventsEnabled();
            Keyboard.enableRepeatEvents(true);
        }
        // A resize rebuilds the game's widgets from the model: core asks screen_init again first,
        // so the widgets it declared this time are the ones mirrored.
        // The field's caret and selection are the game's, not the model's, so a rebuild carries
        // them to the new field when its text did not change, which is what a player resizing the
        // window expects (#1914).
        GrugWidget focusedWidget = null;
        String focusedText = null;
        int focusedCaret = 0;
        int focusedSelection = 0;
        for (Map.Entry<GrugWidget, GuiTextField> entry : fields.entrySet()) {
            GuiTextField field = entry.getValue();
            if (!field.isFocused()) continue;
            focusedWidget = entry.getKey();
            focusedText = field.getText();
            focusedCaret = field.getCursorPosition();
            focusedSelection = field.getSelectionEnd();
            break;
        }
        buttonList.clear();
        buttons.clear();
        buttonWidgets.clear();
        fields.clear();
        fieldBounds.clear();
        GrugOwnedScreens.initScreen(screen, width, height);
        for (GrugWidget widget : screen.widgets()) {
            if (widget.kind() == GrugWidgetKind.BUTTON) {
                GuiButton button =
                        new GuiButton(
                                nextButtonId++,
                                round(widget.x()),
                                round(widget.y()),
                                Math.max(1, round(widget.width())),
                                Math.max(1, round(widget.height())),
                                widget.text());
                buttonList.add(button);
                buttons.put(widget, button);
                buttonWidgets.put(button, widget);
            } else if (widget.kind() == GrugWidgetKind.SLIDER) {
                GrugSliderButton slider = new GrugSliderButton(nextButtonId++, screen, widget);
                buttonList.add(slider);
                buttons.put(widget, slider);
                buttonWidgets.put(slider, widget);
            } else if (widget.kind() == GrugWidgetKind.TEXT_FIELD) {
                GuiTextField field = newField(widget);
                fields.put(widget, field);
                fieldBounds.put(widget, bounds(widget));
                if (widget == focusedWidget && widget.text().equals(focusedText)) {
                    // The cursor is set first, because the game's own setter for it collapses the
                    // selection onto the caret.
                    field.setCursorPosition(focusedCaret);
                    field.setSelectionPos(focusedSelection);
                    field.setFocused(true);
                }
            }
        }
        // A rebuild drops the keyboard from a list, as it drops the focused field's mirror, so
        // the list a re-init declares starts without it and the player presses a row again.
        focusedList = null;
    }

    /** Rebuilds the widgets the way a resize does, so a test reaches a rebuild without one. */
    public void rebuild() {
        initGui();
    }

    /** Releases one mouse button the way the game's own input loop does when it reaches one. */
    public void releaseMouse(int x, int y, int button) {
        mouseReleased(x, y, button);
    }

    /** The game's field for one the mod declared, at the state the mod last set it to. */
    private GuiTextField newField(GrugWidget widget) {
        GuiTextField field =
                new GuiTextField(
                        0,
                        fontRenderer,
                        round(widget.x()),
                        round(widget.y()),
                        Math.max(1, round(widget.width())),
                        Math.max(1, round(widget.height())));
        field.setMaxStringLength(TEXT_FIELD_MAX_LENGTH);
        field.setText(widget.text());
        field.setFocused(false);
        GrugTextFieldAccess1122.setEnabled(field, widget.active());
        GrugTextFieldAccess1122.setTextColour(field, widget.textColour());
        return field;
    }

    /**
     * Copies what the mod changed outside {@code screen_init} into the game's widgets before the
     * frame: a moved widget, a new label or value, a shown or hidden one. The handlers are told
     * that this is not the player, so a copy never asks {@code screen_widget_changed}.
     */
    private void syncWidgets() {
        for (GrugWidget widget : screen.widgets()) {
            if (widget.kind() == GrugWidgetKind.TEXT_FIELD) {
                syncField(widget);
                continue;
            }
            GuiButton button = buttons.get(widget);
            if (button != null) {
                button.enabled = widget.active();
                button.visible = widget.visible();
                button.x = round(widget.x());
                button.y = round(widget.y());
                button.displayString =
                        widget.kind() == GrugWidgetKind.SLIDER
                                ? widget.sliderLabel()
                                : widget.text();
            }
        }
    }

    private void syncField(GrugWidget widget) {
        GuiTextField field = fields.get(widget);
        int[] bounds = bounds(widget);
        if (field == null || !sameBounds(fieldBounds.get(widget), bounds)) {
            // The game's field keeps its position and size final, so a mod that moved or resized it
            // after it was declared gets a field made at the new geometry, keeping its text and,
            // where the old one had it, the focus and the caret and selection (#1914).
            boolean wasFocused = field != null && field.isFocused();
            int caret = field == null ? 0 : field.getCursorPosition();
            int selection = field == null ? 0 : field.getSelectionEnd();
            String previousText = field == null ? null : field.getText();
            field = newField(widget);
            if (wasFocused && widget.text().equals(previousText)) {
                field.setCursorPosition(caret);
                field.setSelectionPos(selection);
            }
            field.setFocused(wasFocused);
            fields.put(widget, field);
            fieldBounds.put(widget, bounds);
        }
        if (!field.getText().equals(widget.text())) {
            field.setText(widget.text());
        }
        GrugTextFieldAccess1122.setEnabled(field, widget.active());
        if (!widget.active() || !widget.visible()) {
            // A field the mod made inactive or hid gives the keyboard up, as it cannot take a
            // character.
            field.setFocused(false);
        }
        GrugTextFieldAccess1122.setTextColour(field, widget.textColour());
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        // A field's caret blinks on this counter, which the game's own screens advance once a tick.
        for (GuiTextField field : fields.values()) {
            field.updateCursorCounter();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // The first-frame record compares the drawn mark with the hook that cleared it before this
        // frame, so the pass is noted before anything is drawn.
        GrugOverlay.noteFrame(this);
        // A test that parked the cursor for a capture is where the frame must see the mouse: this
        // version reads its pointer from LWJGL's own position, which a warp does not always move,
        // so the parked point wins when a test set one. The click handlers below keep the event's
        // own position, which is where the player really pressed.
        double[] parked =
                GrugRunWindow.parkedMousePosition(mc.displayWidth, mc.displayHeight, width, height);
        if (parked != null) {
            mouseX = (int) parked[0];
            mouseY = (int) parked[1];
        }
        syncWidgets();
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
        syncWidgets();
        drawDefaultBackground();
        for (GrugWidget widget : screen.widgets()) {
            if (!widget.visible()) continue;
            if (widget.kind() == GrugWidgetKind.BUTTON || widget.kind() == GrugWidgetKind.SLIDER) {
                GuiButton button = buttons.get(widget);
                if (button != null) button.drawButton(mc, mouseX, mouseY, 0.0F);
            } else if (widget.kind() == GrugWidgetKind.CHECKBOX) {
                drawCheckbox(widget);
            } else if (widget.kind() == GrugWidgetKind.TEXT_FIELD) {
                GuiTextField field = fields.get(widget);
                if (field != null) field.drawTextBox();
            } else if (widget.kind() == GrugWidgetKind.LIST) {
                drawList(widget);
            }
        }
        // screen_render is asked after the background and the widgets, so a mod draws its labels
        // and titles on top of them.
        GrugOverlayGeometry geometry =
                GrugOwnedScreens.renderScreen(screen, generation, width, height, mouseX, mouseY);
        // screen_render may have closed or reopened the screen too, and neither the old open
        // time's geometry nor its drawn mark belongs to the screen the game shows now (#1885).
        if (!GrugOwnedScreens.stillOpen(screen, generation)) return;
        GrugOverlayHost.drawGeometry(mc, geometry);
        GrugOwnedScreens.noteScreenFrame(screen);
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        // The mod sees the press before the widget under the mouse, and take() keeps it from the
        // widget.
        if (GrugOwnedScreens.clickScreen(
                screen, width, height, x, y, button, GuiScreen.isShiftKeyDown())) {
            GrugOverlay.noteTestPressTaken();
            return;
        }
        // A screen_click answer may have closed or reopened the screen, so the widget loop below
        // would hit-test the new open time's widgets with a press the player made on the old one
        // (#1885).
        if (!GrugOwnedScreens.stillOpen(screen, generation)) return;
        // The mod may have shown, hidden or moved a widget during that call, and the game's copies
        // are a frame behind. A press that lands on a button or a slider is routed by the copies'
        // own visibility, bounds and position, so they are brought up to date first: otherwise a
        // widget the mod just hid still takes the press meant for the widget it revealed. A player
        // pressing twice within one frame reaches this, and so does a test pressing on two ticks,
        // because the runner runs many ticks per frame.
        syncWidgets();
        for (GrugWidget widget : screen.widgets()) {
            if (!widget.visible() || !widget.active()) continue;
            if (!pressReaches(widget, x, y)) continue;
            if (widget.kind() == GrugWidgetKind.TEXT_FIELD) {
                GuiTextField field = fields.get(widget);
                if (field != null) {
                    // One field has the keyboard at a time, so the others give it up first.
                    releaseFields(field);
                    field.mouseClicked(x, y, button);
                    return;
                }
            } else if (widget.kind() == GrugWidgetKind.CHECKBOX) {
                releaseFields(null);
                if (button == 0) {
                    GrugOwnedScreens.checkboxChanged(screen, widget, !widget.checked());
                }
                return;
            } else if (widget.kind() == GrugWidgetKind.LIST) {
                releaseFields(null);
                if (button == 0) {
                    // The press gives this list the keyboard even when it lands below the rows,
                    // because the list's rectangle is what a player points at (#1922).
                    focusedList = widget;
                    int index =
                            GrugListMath.rowAtPainted(
                                    y - round(widget.y()),
                                    Math.max(1, round(widget.height())),
                                    widget.scroll(),
                                    widget.rows(),
                                    widget.rowHeight());
                    if (index >= 0) {
                        GrugOwnedScreens.listRowClicked(screen, widget, index);
                    }
                }
                return;
            }
            // A button or a slider: the game's own press path in the control list takes it.
            break;
        }
        try {
            super.mouseClicked(x, y, button);
        } catch (IOException e) {
            // No control of a mod screen reads or writes anything when pressed.
            throw Grug.fatal("a mod screen's click failed: " + e);
        }
        // A click on an empty spot takes the keyboard away from a focused field, as the API says,
        // and so does a click on a control that is not a field.
        releaseFields(null);
    }

    /**
     * Takes the keyboard from every field but {@code keep}, which may be null, and from the list
     * that had it.
     */
    private void releaseFields(GuiTextField keep) {
        for (GuiTextField field : fields.values()) {
            if (field != keep) field.setFocused(false);
        }
        focusedList = null;
    }

    @Override
    protected void keyTyped(char character, int key) {
        pressKey(
                character,
                key,
                GuiScreen.isCtrlKeyDown(),
                GuiScreen.isShiftKeyDown(),
                GrugOverlayHost.isAltDown(),
                Keyboard.isRepeatEvent());
    }

    /**
     * Delivers one press: a focused field gets it, otherwise {@code screen_key} is asked and a
     * press it does not take reaches the focused list's rows, which the arrow keys, Home and End
     * move (#1922), or closes the screen when it is Escape. A real press and a test's synthetic one
     * both land here, so the two see the same order. Answers whether the press was used up, which
     * is always true because Escape is the screen's own close.
     */
    boolean pressKey(
            char character, int key, boolean ctrl, boolean shift, boolean alt, boolean repeat) {
        // The mod may have rewritten the focused field's text or deactivated it in answer to an
        // earlier event, and the game's field is a frame behind: the key is applied to the model's
        // text, and a field the mod deactivated gives the keyboard up before the next frame copies
        // the flag (#1884). A rewrite moves the caret to the end of the new text, which is what
        // Widget.set_text promises; an echo leaves it where it was.
        syncWidgets();
        GuiTextField focused = focusedField();
        if (focused != null && key != Keyboard.KEY_ESCAPE) {
            // LWJGL hands the game no repeat of a held key while its repeat events are off, and the
            // game's field never sees one then. A test's synthetic press is not filtered by LWJGL,
            // so it drops the same repeats here, which is what this host turning the setting on
            // toggles (#1910).
            if (repeat && !Keyboard.areRepeatEventsEnabled()) return true;
            // The API says screen_key is not asked while a field has the keyboard, so typing
            // cannot be taken from the field by the mod. Escape is the exception: the game closes
            // the screen with it, so asking screen_key first lets a mod whose close saves state
            // hear of the close instead of losing what it would have written.
            if (editField(focused, character, key, ctrl, shift)) reportFieldText(focused);
            return true;
        }
        if (key == Keyboard.KEY_ESCAPE) {
            // Escape is the game's close of the whole screen stack wherever the keyboard focus
            // is, so core asks the open screen's screen_key first and ends the stack after the
            // export returns. A screen_closed that opens a screen again keeps that screen.
            GrugOverlayHost.escapeScreenKey(character, ctrl, shift, repeat);
            return true;
        }
        if (!GrugOverlayHost.pressScreenKey(this, character, key, ctrl, shift, alt, repeat)) {
            listPress(key);
        }
        return true;
    }

    /**
     * Gives one press the mod's {@code screen_key} did not take to the focused list's rows, asking
     * the mod through core as a click on a row does (#1922). A list that is not active or visible
     * keeps its selection, which core decides, and a press of any other key moves nothing.
     */
    private void listPress(int key) {
        // A screen_key answer may have closed or reopened the screen, and the list the press was
        // for belongs to the open time before it (#1885).
        if (focusedList == null || !GrugOwnedScreens.stillOpen(screen, generation)) return;
        int code = GrugOverlay.keyCodeForName(Keyboard.getKeyName(key));
        if (code < 0 || !GrugListMath.isSelectionKey(code)) return;
        GrugOwnedScreens.listRowChanged(
                screen,
                focusedList,
                GrugListMath.selectionAfterKey(focusedList.selected(), focusedList.rows(), code));
    }

    /**
     * Applies one press to the focused field with the modifiers that came with it, which is the
     * edit {@code GuiTextField.textboxKeyTyped} makes with the ones the physical keyboard reports.
     * A test's synthetic press carries its own modifiers, so the field's own method, which reads
     * {@code GuiScreen.isShiftKeyDown()}, would move the caret without selecting on a synthetic
     * Shift+Left (#1911). The field's public helpers are the same ones its own method calls, and
     * the branches below are that method's branches with the flags it was handed.
     *
     * <p>A real press that types a printable character carries the character itself, so an AltGr
     * character reaches the insert branch and is typed while control is held, as the field's own
     * method types it (#1906). Only a test's synthetic control press carries no character, and it
     * presses one of the chords by its key instead.
     *
     * <p>Answers whether the text changed, so only an edit is reported to the mod.
     */
    private boolean editField(
            GuiTextField field, char character, int key, boolean ctrl, boolean shift) {
        if (!field.isFocused() || !GrugTextFieldAccess1122.isEnabled(field)) return false;
        String before = field.getText();
        // The field's own handler switches the four clipboard chords on the character the press
        // carries: a real control press arrives with 1, 3, 22 or 24 whatever the layout's letter
        // key is, and a test's synthetic press carries 0 and the letter's key instead.
        int command = character;
        if (command == 0) {
            if (key == Keyboard.KEY_A) {
                command = 1;
            } else if (key == Keyboard.KEY_C) {
                command = 3;
            } else if (key == Keyboard.KEY_V) {
                command = 22;
            } else if (key == Keyboard.KEY_X) {
                command = 24;
            }
        }
        if (command == 1) {
            field.setCursorPositionEnd();
            field.setSelectionPos(0);
            return !field.getText().equals(before);
        }
        if (command == 3) {
            clipboardEdit(field.getSelectedText(), false);
            return false;
        }
        if (command == 22) {
            field.writeText(GuiScreen.getClipboardString());
            return !field.getText().equals(before);
        }
        if (command == 24) {
            // The field's own handler writes the clipboard and deletes the selection even where
            // that write threw, so this host writes it instead: a headless client still cuts, and
            // a clipboard another application holds keeps the selection (#1968).
            if (!clipboardEdit(field.getSelectedText(), true)) return false;
            field.writeText("");
            return !field.getText().equals(before);
        }
        if (key == Keyboard.KEY_BACK) {
            if (ctrl) {
                field.deleteWords(-1);
            } else {
                field.deleteFromCursor(-1);
            }
            return !field.getText().equals(before);
        }
        if (key == Keyboard.KEY_HOME) {
            if (shift) {
                field.setSelectionPos(0);
            } else {
                field.setCursorPositionZero();
            }
            return false;
        }
        if (key == Keyboard.KEY_LEFT) {
            if (shift) {
                if (ctrl) {
                    field.setSelectionPos(field.getNthWordFromPos(-1, field.getSelectionEnd()));
                } else {
                    field.setSelectionPos(field.getSelectionEnd() - 1);
                }
            } else if (ctrl) {
                field.setCursorPosition(field.getNthWordFromCursor(-1));
            } else {
                field.moveCursorBy(-1);
            }
            return false;
        }
        if (key == Keyboard.KEY_RIGHT) {
            if (shift) {
                if (ctrl) {
                    field.setSelectionPos(field.getNthWordFromPos(1, field.getSelectionEnd()));
                } else {
                    field.setSelectionPos(field.getSelectionEnd() + 1);
                }
            } else if (ctrl) {
                field.setCursorPosition(field.getNthWordFromCursor(1));
            } else {
                field.moveCursorBy(1);
            }
            return false;
        }
        if (key == Keyboard.KEY_END) {
            if (shift) {
                field.setSelectionPos(field.getText().length());
            } else {
                field.setCursorPositionEnd();
            }
            return false;
        }
        if (key == Keyboard.KEY_DELETE) {
            if (ctrl) {
                field.deleteWords(1);
            } else {
                field.deleteFromCursor(1);
            }
            return !field.getText().equals(before);
        }
        if (character == 0 || !ChatAllowedCharacters.isAllowedCharacter(character)) return false;
        field.writeText(Character.toString(character));
        return !field.getText().equals(before);
    }

    /**
     * Writes {@code selected} to the system clipboard and answers whether {@link GrugClipboardEdit}
     * says the field removes the selection.
     *
     * <p>The host owns the field's chords rather than letting {@code textboxKeyTyped} run them, so
     * the game's own {@code setClipboardString}, which swallows the exception and lets its cut
     * delete the selection, is never on this path. The probe is the clipboard the write needs,
     * which a headless client has none of: that client's paste reads nothing, and its cut still
     * removes the text. A clipboard that exists but throws on the write, as one another application
     * holds does, keeps the selection, so a paste cannot insert the clipboard's older contents in
     * its place.
     */
    private static boolean clipboardEdit(String selected, boolean cut) {
        Clipboard clipboard = null;
        try {
            clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
        } catch (RuntimeException e) {
            // A headless client has no system clipboard, which is the client whose paste reads
            // nothing either.
        }
        GrugClipboardEdit.Write write;
        if (clipboard == null) {
            write = GrugClipboardEdit.Write.NO_CLIPBOARD;
        } else {
            try {
                clipboard.setContents(new StringSelection(selected), null);
                write = GrugClipboardEdit.Write.WRITTEN;
            } catch (RuntimeException e) {
                // Another application holds the clipboard, so it keeps its older contents.
                write = GrugClipboardEdit.Write.FAILED;
            }
        }
        return GrugClipboardEdit.deletesSelection(cut, write);
    }

    /**
     * Asks the mod's {@code screen_scroll} for one wheel movement and then the list under the
     * point, which is the order the API gives. Answers whether the export took the movement.
     */
    boolean scroll(int x, int y, double delta) {
        if (GrugOwnedScreens.scrollScreen(screen, width, height, x, y, delta)) {
            GrugOverlay.noteTestPressTaken();
            return true;
        }
        // A screen_scroll answer may have closed or reopened the screen, and the list fallback
        // below would then scroll a list of the new open time with the old event. A scroll that
        // stayed in this open time still reaches the list under the wheel (#1885).
        if (!GrugOwnedScreens.stillOpen(screen, generation)) return true;
        GrugWidget list = GrugOwnedScreens.listAt(screen, x, y);
        if (list != null) {
            // A list that is not active does not move, but the wheel over it is still absorbed
            // there and does not reach the hotbar or a list behind it.
            GrugOwnedScreens.scrollList(screen, list, delta);
            return true;
        }
        return false;
    }

    /** The field that has the keyboard, or null when none does. */
    private GuiTextField focusedField() {
        for (GuiTextField field : fields.values()) {
            if (field.isFocused()) return field;
        }
        return null;
    }

    /** Tells core about an edit a field made, and only when the text really changed. */
    private void reportFieldText(GuiTextField field) {
        for (Map.Entry<GrugWidget, GuiTextField> entry : fields.entrySet()) {
            if (entry.getValue() != field) continue;
            GrugWidget widget = entry.getKey();
            String text = field.getText();
            if (!text.equals(widget.text())) {
                GrugOwnedScreens.textEdited(screen, widget, text);
            }
            return;
        }
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        // The setting this host turned on is the game's, not its own: the screen it hands the
        // keyboard back to gets what it had before, as the game's own chat screen does (#1910).
        if (repeatBefore != null) {
            Keyboard.enableRepeatEvents(repeatBefore);
            repeatBefore = null;
        }
        // The game takes the screen away for Escape, for a screen it put in its place, and for the
        // world being left, and each of those is the same end for the mod. A screen the mod closed
        // itself is already ended, so only one that is still open is noted, and the end waits for
        // the next client tick: the game's own call runs inside `displayGuiScreen` before it
        // assigns the replacement, so a screen_closed that opens another screen would have it
        // dropped.
        if (GrugOwnedScreens.openScreen() == screen && screen.generation() == generation) {
            GrugOwnedScreens.noteGameRemoved(screen, generation);
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        // A slider reports its drag itself, and this version's press path calls this after it.
        if (button instanceof GrugSliderButton) return;
        GrugWidget widget = buttonWidgets.get(button);
        if (widget != null) {
            GrugOwnedScreens.buttonPressed(screen, widget);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        // The world must keep ticking: a mod screen is drawn over a world someone builds in.
        return false;
    }

    /**
     * Whether a press at this point is on the widget the frame drew. A checkbox is a square of the
     * box's own size with its label beside it, whatever rectangle the mod declared, so the empty
     * space past a wide declaration is not part of it, as it is not on the game's own checkbox.
     * Every other widget draws the rectangle it was given.
     */
    private boolean pressReaches(GrugWidget widget, int x, int y) {
        if (widget.kind() != GrugWidgetKind.CHECKBOX) return widget.drawnContains(x, y);
        String label = widget.text();
        int width = CHECKBOX_BOX + 4;
        if (label != null && !label.isEmpty()) {
            width += fontRenderer.getStringWidth(label);
        }
        int left = round(widget.x());
        int top = round(widget.y());
        return x >= left && x < left + width && y >= top && y < top + CHECKBOX_BOX;
    }

    /**
     * The hand-drawn checkbox: this version has none, so its box and tick are drawn here, at the
     * box's own size whatever rectangle the mod declared.
     */
    private void drawCheckbox(GrugWidget widget) {
        int left = round(widget.x());
        int top = round(widget.y());
        int right = left + CHECKBOX_BOX;
        int bottom = top + CHECKBOX_BOX;
        Gui.drawRect(left, top, right, bottom, CHECKBOX_BORDER);
        Gui.drawRect(left + 1, top + 1, right - 1, bottom - 1, CHECKBOX_INTERIOR);
        if (widget.checked()) {
            drawTick(left, top, CHECKBOX_BOX, CHECKBOX_BOX);
        }
        String label = widget.text();
        if (label != null && !label.isEmpty()) {
            fontRenderer.drawStringWithShadow(
                    label,
                    right + 4,
                    top + (CHECKBOX_BOX - 8) / 2,
                    widget.active() ? LABEL : LABEL_DISABLED);
        }
    }

    /**
     * A tick made of two stepped diagonals, because this version draws a rectangle at a time. It
     * sits in the box's own pixels so a box of any size keeps the mark inside it.
     */
    private static void drawTick(int left, int top, int width, int height) {
        int step = Math.max(1, Math.min(width, height) / 10);
        int startX = left + width / 5;
        int startY = top + height / 2;
        for (int i = 0; i < 3; i++) {
            Gui.drawRect(
                    startX + i * step,
                    startY + i * step,
                    startX + i * step + step + 1,
                    startY + i * step + 2 * step,
                    CHECKBOX_MARK);
        }
        int kneeX = startX + 3 * step;
        int kneeY = startY + 3 * step;
        for (int i = 0; i < 4; i++) {
            Gui.drawRect(
                    kneeX + i * step,
                    kneeY - i * step - step,
                    kneeX + i * step + step + 1,
                    kneeY - i * step + step,
                    CHECKBOX_MARK);
        }
    }

    /**
     * The list: this version's own list is not placeable, so its rows and chrome are drawn here.
     */
    private void drawList(GrugWidget widget) {
        int left = round(widget.x());
        int top = round(widget.y());
        int right = left + Math.max(1, round(widget.width()));
        int bottom = top + Math.max(1, round(widget.height()));
        Gui.drawRect(left, top, right, bottom, LIST_BACKGROUND);
        int rowHeight = GrugListMath.paintedRowHeight(widget.rowHeight());
        enableClip(left, top, right, bottom);
        try {
            for (GrugWidget.Row row : widget.frameRows()) {
                int rowTop =
                        top
                                + GrugListMath.paintedRowTop(
                                        row.index(), widget.scroll(), widget.rowHeight());
                if (row.index() == widget.selected()) {
                    Gui.drawRect(left, rowTop, right, rowTop + rowHeight, LIST_SELECTION);
                }
                int rgb = row.rgb() < 0 ? ROW_TEXT : row.rgb();
                fontRenderer.drawStringWithShadow(
                        row.text(), left + 5, rowTop + (rowHeight - 8) / 2, 0xFF000000 | rgb);
                Gui.drawRect(
                        left, rowTop + rowHeight - 1, right, rowTop + rowHeight, LIST_SEPARATOR);
            }
        } finally {
            disableClip();
        }
        drawScrollbar(widget, left, top, right, bottom);
    }

    /** The scrollbar, drawn only while the rows are taller than the list. */
    private void drawScrollbar(GrugWidget widget, int left, int top, int right, int bottom) {
        double max = GrugListMath.maxScroll(widget.rows(), widget.rowHeight(), widget.height());
        if (!(max > 0.0)) return;
        int trackHeight = bottom - top;
        double rowsHeight = widget.rows() * widget.rowHeight();
        int thumbHeight = Math.max(8, round(trackHeight * (trackHeight / rowsHeight)));
        thumbHeight = Math.min(thumbHeight, trackHeight);
        int thumbTop = top + round((trackHeight - thumbHeight) * (widget.scroll() / max));
        int barLeft = right - 6;
        Gui.drawRect(barLeft, top, right, bottom, SCROLLBAR_TRACK);
        Gui.drawRect(barLeft, thumbTop, right, thumbTop + thumbHeight, SCROLLBAR_THUMB);
    }

    /**
     * Clips drawing to a GUI-scaled rectangle. This version's own code never clips, so the scissor
     * is opened and closed here and no other element is expected to have one open.
     */
    private void enableClip(int left, int top, int right, int bottom) {
        ScaledResolution resolution = new ScaledResolution(mc);
        int scale = resolution.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(
                left * scale,
                mc.displayHeight - bottom * scale,
                Math.max(0, right - left) * scale,
                Math.max(0, bottom - top) * scale);
    }

    private static void disableClip() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    private static int round(double value) {
        return (int) Math.round(value);
    }

    private static int[] bounds(GrugWidget widget) {
        return new int[] {
            round(widget.x()),
            round(widget.y()),
            Math.max(1, round(widget.width())),
            Math.max(1, round(widget.height()))
        };
    }

    private static boolean sameBounds(int[] first, int[] second) {
        if (first == null || second == null) return false;
        for (int i = 0; i < first.length; i++) {
            if (first[i] != second[i]) return false;
        }
        return true;
    }

    /**
     * The game's slider for one the mod declared: the same button face, track and handle as this
     * version's own {@code GuiSlider}, but the value is the mod's and no game option is written.
     */
    private static final class GrugSliderButton extends GuiButton {
        private final GrugOwnedScreen screen;
        private final GrugWidget widget;

        /** Is the handle being held, which this version's button has no field for. */
        private boolean dragging;

        /** The pointer position the drag last reported, or NaN before its first report. */
        private double lastReportedX = Double.NaN;

        GrugSliderButton(int id, GrugOwnedScreen screen, GrugWidget widget) {
            super(
                    id,
                    round(widget.x()),
                    round(widget.y()),
                    Math.max(1, round(widget.width())),
                    Math.max(1, round(widget.height())),
                    widget.sliderLabel());
            this.screen = screen;
            this.widget = widget;
        }

        @Override
        public int getHoverState(boolean hovering) {
            // The reference's slider draws the same face whether or not the mouse is over it.
            return 0;
        }

        @Override
        protected void mouseDragged(Minecraft minecraft, int x, int y) {
            if (!this.visible) return;
            if (this.dragging) {
                // This version's draw calls this every frame, so only a pointer the drag has not
                // reported yet is reported again; otherwise a callback that sets a different
                // value is overridden on the next frame (#1967).
                if (GrugSliderMath.pointerMovedSince(this.lastReportedX, x)) report(x);
                this.displayString = widget.sliderLabel();
            }
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            int handle = this.x + round(widget.sliderFraction() * (this.width - 8));
            this.drawTexturedModalRect(handle, this.y, 0, 66, 4, this.height);
            this.drawTexturedModalRect(handle + 4, this.y, 196, 66, 4, this.height);
        }

        @Override
        public boolean mousePressed(Minecraft minecraft, int x, int y) {
            if (!super.mousePressed(minecraft, x, y)) return false;
            report(x);
            this.dragging = true;
            return true;
        }

        @Override
        public void mouseReleased(int x, int y) {
            // The release is the last position a drag reports, so a press, drag and release that
            // all happen between two frames leaves the handle where the player let go of it. A
            // pointer the drag already reported needs no second report, or a callback that set a
            // different value would be overridden by a click that never moved (#1967).
            if (this.dragging && GrugSliderMath.pointerMovedSince(this.lastReportedX, x)) {
                report(x);
            }
            this.dragging = false;
        }

        /** The fraction the handle was left at, which core turns into the mod's value. */
        private void report(int x) {
            // The handle is 8 pixels wide, so its travel is the track minus that; a track no wider
            // than the handle still has to move, so the span never falls to zero (#1909).
            double span = Math.max(1.0, this.width - 8);
            double fraction = (x - (this.x + 4)) / span;
            if (fraction < 0.0) fraction = 0.0;
            if (fraction > 1.0) fraction = 1.0;
            GrugOwnedScreens.sliderMoved(screen, widget, fraction);
            this.lastReportedX = x;
        }
    }
}
