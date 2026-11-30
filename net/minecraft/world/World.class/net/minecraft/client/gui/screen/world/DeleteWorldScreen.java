package net.minecraft.client.gui.screen.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.world.World;

import java.io.File;

public class DeleteWorldScreen extends SelectWorldScreen {
    public DeleteWorldScreen(Screen screen) {
        super(screen);
        this.title = "Delete world";
    }

    @Override
    public void addButtons() {
        this.buttons.add(
                new ButtonWidget(6, this.width / 2 - 100, this.height / 6 + 168, "Cancel"));
    }

    @Override
    public void selectWorld(int id) {
        String var2 = this.getWorldName(id);
        if (var2 != null) {
            this.minecraft.openScreen(
                    new ConfirmScreen(
                            this,
                            "Are you sure you want to delete this world?",
                            "'" + var2 + "' will be lost forever!",
                            id));
        }
    }

    @Override
    public void confirmResult(boolean result, int id) {
        if (result) {
            File var3 = Minecraft.getWorkingDirectory();
            World.deleteWorld(var3, this.getWorldName(id));
        }

        this.minecraft.openScreen(this.parent);
    }
}
