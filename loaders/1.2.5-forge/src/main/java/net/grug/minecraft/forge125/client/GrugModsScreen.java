package net.grug.minecraft.forge125.client;

import net.grug.minecraft.grug.GrugModsScreenLayout;
import net.grug.minecraft.grug.GrugModsScreenModel;
import net.minecraft.src.GuiButton;
import net.minecraft.src.GuiScreen;

import java.util.List;

/** The mod manager's screen (#335): one button per grug mod, and a popup that blocks the rest. */
public class GrugModsScreen extends GuiScreen {
    private static final int FIRST_MOD = 0;
    private static final int PREVIOUS = 10;
    private static final int NEXT = 11;
    private static final int DONE = 12;
    private static final int ACCEPT = 13;
    private static final int DECLINE = 14;
    private static final int UPDATE_ALL = 15;
    private static final int FIRST_UPDATE = 20;

    private final GuiScreen parent;
    private final GrugModsScreenModel model;

    public GrugModsScreen(GuiScreen parent, GrugModsScreenModel model) {
        this.parent = parent;
        this.model = model;
    }

    @Override
    public void initGui() {
        controlList.clear();
        int x = width / 2 - 100;
        boolean blocked = model.popup() != null;
        List<String> labels = model.labels();
        List<Boolean> updates = model.updates();
        int firstRow = GrugModsScreenLayout.firstRowY(model.shortageLineCount());
        for (int i = 0; i < labels.size(); i++) {
            int rowY = firstRow + GrugModsScreenLayout.ROW_PITCH * i;
            int modWidth = updates.get(i) ? 150 : 200;
            controlList.add(new GuiButton(FIRST_MOD + i, x, rowY, modWidth, 20, labels.get(i)));
            if (updates.get(i)) {
                controlList.add(new GuiButton(FIRST_UPDATE + i, x + 154, rowY, 46, 20, "Update"));
            }
        }
        String updateAll = model.updateAllLabel();
        if (updateAll != null) {
            controlList.add(
                    new GuiButton(
                            UPDATE_ALL, x + 24, GrugModsScreenLayout.PAGER_Y, 152, 20, updateAll));
        }
        controlList.add(new GuiButton(PREVIOUS, x, GrugModsScreenLayout.PAGER_Y, 20, 20, "<"));
        controlList.add(new GuiButton(NEXT, x + 180, GrugModsScreenLayout.PAGER_Y, 20, 20, ">"));
        // A game short of a resource has no safe place to go but out: a world saved without them
        // that did not fit would lose them (#510).
        controlList.add(
                new GuiButton(
                        DONE, x, 186, 200, 20, model.shortOfResources() ? "Quit game" : "Done"));
        if (blocked) {
            controlList.add(new GuiButton(ACCEPT, x, 112, 98, 20, "Accept"));
            controlList.add(new GuiButton(DECLINE, x + 102, 112, 98, 20, "Decline"));
        }
        for (Object control : controlList) {
            GuiButton button = (GuiButton) control;
            boolean popupButton = button.id == ACCEPT || button.id == DECLINE;
            button.enabled = popupButton || (!blocked && enabled(button.id));
        }
    }

    private boolean enabled(int id) {
        if (id == DONE) return true;
        if (model.busy()) return false;
        if (id == PREVIOUS) return model.hasPrevious();
        if (id == NEXT) return model.hasNext();
        return true;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == DONE) {
            if (model.shortOfResources()) mc.shutdown();
            else mc.displayGuiScreen(parent);
            return;
        }
        if (button.id == PREVIOUS) model.previous();
        else if (button.id == NEXT) model.next();
        else if (button.id == ACCEPT) model.accept();
        else if (button.id == DECLINE) model.decline();
        else if (button.id == UPDATE_ALL) model.clickUpdateAll();
        else if (button.id >= FIRST_UPDATE) model.clickUpdate(button.id - FIRST_UPDATE);
        else model.click(button.id - FIRST_MOD);
        initGui();
    }

    @Override
    protected void keyTyped(char character, int key) {
        // Escape would leave for the title screen, which a game short of a resource must not reach.
        if (model.shortOfResources()) return;
        super.keyTyped(character, key);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (model.poll()) {
            initGui();
        }
        drawDefaultBackground();
        int shortageLines = model.shortageLineCount();
        drawCenteredString(
                fontRenderer,
                "Grug Mods",
                width / 2,
                GrugModsScreenLayout.titleY(shortageLines),
                0xFFFFFF);
        int lineY = GrugModsScreenLayout.FIRST_LINE_Y;
        for (String line : model.kindLines()) {
            drawCenteredString(fontRenderer, line, width / 2, lineY, 0xFF5555);
            lineY += GrugModsScreenLayout.LINE_PITCH;
        }
        if (model.restartNeeded()) {
            drawCenteredString(fontRenderer, "Restart the game to apply", width / 2, 174, 0xFFFF55);
        }
        String status = model.status();
        if (status != null) {
            drawCenteredString(fontRenderer, status, width / 2, 210, 0xFFFFFF);
            double progress = model.progress();
            if (progress >= 0) {
                int x = width / 2 - 100;
                drawRect(x - 1, 221, x + 201, 229, 0xFF000000);
                drawRect(x, 222, x + 200, 228, 0xFF555555);
                drawRect(x, 222, x + (int) (200 * progress), 228, 0xFF55FF55);
            }
        } else {
            int errorY = 210;
            for (String line : model.errorLines(400, fontRenderer::getStringWidth)) {
                drawCenteredString(fontRenderer, line, width / 2, errorY, 0xFF5555);
                errorY += 10;
            }
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        String popup = model.popup();
        if (popup != null) {
            drawRect(width / 2 - 110, 56, width / 2 + 110, 140, 0xEE000000);
            int y = 62;
            for (String line : GrugModsScreenModel.wrap(popup, 200, fontRenderer::getStringWidth)) {
                drawString(fontRenderer, line, width / 2 - 100, y, 0xFFFFFF);
                y += 10;
            }
            // The popup's own buttons, drawn again over its backdrop.
            for (Object control : controlList) {
                GuiButton button = (GuiButton) control;
                if (button.id == ACCEPT || button.id == DECLINE) {
                    button.drawButton(mc, mouseX, mouseY);
                }
            }
        }
    }
}
