package net.minecraft.client.entity.mob.player;

import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Session;
import net.minecraft.client.entity.particle.EntityPickupParticle;
import net.minecraft.client.gui.screen.inventory.menu.ChestScreen;
import net.minecraft.client.gui.screen.inventory.menu.CraftingTableScreen;
import net.minecraft.client.gui.screen.inventory.menu.FurnaceScreen;
import net.minecraft.client.gui.screen.inventory.menu.SignEditScreen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

public class ClientPlayerEntity extends PlayerEntity {
    public Input input;
    private Minecraft minecraft;

    public ClientPlayerEntity(Minecraft minecraft, World world, Session session) {
        super(world);
        this.minecraft = minecraft;
        if (session != null && session.username != null && session.username.length() > 0) {
            this.skin = "http://www.minecraft.net/skin/" + session.username + ".png";
            System.out.println("Loading texture " + this.skin);
        }

        this.name = session.username;
    }

    @Override
    public void aiTick() {
        super.aiTick();
        this.sidewaysSpeed = this.input.movementSideways;
        this.forwardSpeed = this.input.movementForward;
        this.jumping = this.input.jumping;
    }

    @Override
    public void mobTick() {
        this.input.tick(this);
        if (this.input.sneaking && this.eyeHeightSneakOffset < 0.2F) {
            this.eyeHeightSneakOffset = 0.2F;
        }

        super.mobTick();
    }

    public void releaseAllKeys() {
        this.input.releaseAllKeys();
    }

    public void handleKeyEvent(int key, boolean state) {
        this.input.handleKeyEvent(key, state);
    }

    @Override
    public void writeCustomNbt(NbtCompound nbt) {
        super.writeCustomNbt(nbt);
        nbt.putInt("Score", this.score);
    }

    @Override
    public void readCustomNbt(NbtCompound nbt) {
        super.readCustomNbt(nbt);
        this.score = nbt.getInt("Score");
    }

    @Override
    public void openChestMenu(Inventory inventory) {
        this.minecraft.openScreen(new ChestScreen(this.inventory, inventory));
    }

    @Override
    public void openSignEditor(SignBlockEntity sign) {
        this.minecraft.openScreen(new SignEditScreen(sign));
    }

    @Override
    public void openCraftingMenu() {
        this.minecraft.openScreen(new CraftingTableScreen(this.inventory));
    }

    @Override
    public void openFurnaceMenu(FurnaceBlockEntity furnace) {
        this.minecraft.openScreen(new FurnaceScreen(this.inventory, furnace));
    }

    public void attack(Entity target) {
        int var2 = this.inventory.getAttackDamage(target);
        if (var2 > 0) {
            target.takeDamage(this, var2);
            ItemStack var3 = this.getItemInHand();
            if (var3 != null && target instanceof MobEntity) {
                var3.attack((MobEntity) target);
                if (var3.size <= 0) {
                    var3.onRemoved(this);
                    this.clearItemInHand();
                }
            }
        }
    }

    @Override
    public void pickUp(Entity item, int count) {
        this.minecraft.particleManager.add(
                new EntityPickupParticle(this.minecraft.world, item, this, -0.5F));
    }

    public int getDisplayArmorProtection() {
        return this.inventory.getArmorProtection();
    }

    @Override
    public void interact(Entity target) {
        if (!target.interact(this)) {
            ItemStack var2 = this.getItemInHand();
            if (var2 != null && target instanceof MobEntity) {
                var2.interact((MobEntity) target);
                if (var2.size <= 0) {
                    var2.onRemoved(this);
                    this.clearItemInHand();
                }
            }
        }
    }

    public void sendChat(String content) {}

    public void beforeTick() {}

    @Override
    public boolean isSneaking() {
        return this.input.sneaking;
    }
}
