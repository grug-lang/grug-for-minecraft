package net.minecraft.client.gui.screen.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.SurvivalInteractionManager;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

import java.io.File;

public class SelectWorldScreen extends Screen {
    protected Screen parent;
    protected String title = "Select world";
    private boolean selected = false;

    public SelectWorldScreen(Screen parent) {
        this.parent = parent;
    }

    @Override
    public void init() {
        File var1 = Minecraft.getWorkingDirectory();

        for (int var2 = 0; var2 < 5; var2++) {
            NbtCompound var3 = World.getWorldData(var1, "World" + (var2 + 1));
            if (var3 == null) {
                this.buttons.add(
                        new ButtonWidget(
                                var2,
                                this.width / 2 - 100,
                                this.height / 6 + 24 * var2,
                                "- empty -"));
            } else {
                String var4 = "World " + (var2 + 1);
                long var5 = var3.getLong("SizeOnDisk");
                var4 = var4 + " (" + (float) (var5 / 1024L * 100L / 1024L) / 100.0F + " MB)";
                this.buttons.add(
                        new ButtonWidget(
                                var2, this.width / 2 - 100, this.height / 6 + 24 * var2, var4));
            }
        }

        this.addButtons();
    }

    protected String getWorldName(int index) {
        File var2 = Minecraft.getWorkingDirectory();
        return World.getWorldData(var2, "World" + index) != null ? "World" + index : null;
    }

    public void addButtons() {
        this.buttons.add(
                new ButtonWidget(
                        5, this.width / 2 - 100, this.height / 6 + 120 + 12, "Delete world..."));
        this.buttons.add(
                new ButtonWidget(6, this.width / 2 - 100, this.height / 6 + 168, "Cancel"));
    }

    @Override
    protected void buttonClicked(ButtonWidget button) {
        if (button.active) {
            if (button.id < 5) {
                this.selectWorld(button.id + 1);
            } else if (button.id == 5) {
                this.minecraft.openScreen(new DeleteWorldScreen(this));
            } else if (button.id == 6) {
                this.minecraft.openScreen(this.parent);
            }
        }
    }

    public void selectWorld(int id) {
        this.minecraft.openScreen(null);
        if (!this.selected) {
            this.selected = true;
            this.minecraft.interactionManager = new SurvivalInteractionManager(this.minecraft);
            this.minecraft.startGame("World" + id);
            this.minecraft.openScreen(null);
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        this.renderBackground();
        this.drawCenteredString(this.textRenderer, this.title, this.width / 2, 20, 16777215);
        super.render(mouseX, mouseY, tickDelta);
    }
}
