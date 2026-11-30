package net.minecraft.client.entity.mob.player;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Session;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.network.packet.AddItemPacket;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.EntityAnimationPacket;
import net.minecraft.network.packet.PlayerInventoryPacket;
import net.minecraft.network.packet.PlayerMovePacket;
import net.minecraft.network.packet.PlayerMovePacket$Angles;
import net.minecraft.network.packet.PlayerMovePacket$Position;
import net.minecraft.network.packet.PlayerMovePacket$PositionAndAngles;
import net.minecraft.world.World;

public class LocalClientPlayerEntity extends ClientPlayerEntity {
    private ClientNetworkHandler networkHandler;
    private int ticksSinceSendInventory = 0;
    private double sentX;
    private double sentMinY;
    private double sentY;
    private double sentZ;
    private float sentYaw;
    private float sentPitch;
    private PlayerInventory sentInventory = new PlayerInventory(null);

    public LocalClientPlayerEntity(
            Minecraft minecraft,
            World world,
            Session session,
            ClientNetworkHandler networkHandler) {
        super(minecraft, world, session);
        this.networkHandler = networkHandler;
    }

    @Override
    public void tick() {
        super.tick();
        this.sendMovement();
    }

    @Override
    public void beforeTick() {
        this.sendMovement();
    }

    public void sendMovement() {
        if (this.ticksSinceSendInventory++ == 20) {
            if (!this.inventory.contentEquals(this.sentInventory)) {
                this.networkHandler.sendPacket(new PlayerInventoryPacket(-1, this.inventory.items));
                this.networkHandler.sendPacket(
                        new PlayerInventoryPacket(-2, this.inventory.crafting));
                this.networkHandler.sendPacket(new PlayerInventoryPacket(-3, this.inventory.armor));
                this.sentInventory = this.inventory.copy();
            }

            this.ticksSinceSendInventory = 0;
        }

        double var1 = this.x - this.sentX;
        double var3 = this.shape.minY - this.sentMinY;
        double var5 = this.y - this.sentY;
        double var7 = this.z - this.sentZ;
        double var9 = this.yaw - this.sentYaw;
        double var11 = this.pitch - this.sentPitch;
        boolean var13 = var3 != 0.0 || var5 != 0.0 || var1 != 0.0 || var7 != 0.0;
        boolean var14 = var9 != 0.0 || var11 != 0.0;
        if (var13 && var14) {
            this.networkHandler.sendPacket(
                    new PlayerMovePacket$PositionAndAngles(
                            this.x,
                            this.shape.minY,
                            this.y,
                            this.z,
                            this.yaw,
                            this.pitch,
                            this.onGround));
        } else if (var13) {
            this.networkHandler.sendPacket(
                    new PlayerMovePacket$Position(
                            this.x, this.shape.minY, this.y, this.z, this.onGround));
        } else if (var14) {
            this.networkHandler.sendPacket(
                    new PlayerMovePacket$Angles(this.yaw, this.pitch, this.onGround));
        } else {
            this.networkHandler.sendPacket(new PlayerMovePacket(this.onGround));
        }

        if (var13) {
            this.sentX = this.x;
            this.sentMinY = this.shape.minY;
            this.sentY = this.y;
            this.sentZ = this.z;
        }

        if (var14) {
            this.sentYaw = this.yaw;
            this.sentPitch = this.pitch;
        }
    }

    @Override
    protected void spawnItem(ItemEntity item) {
        System.out.println("Dropping?");
        AddItemPacket var2 = new AddItemPacket(item);
        this.networkHandler.sendPacket(var2);
        item.x = var2.x / 32.0;
        item.y = var2.y / 32.0;
        item.z = var2.z / 32.0;
        item.velocityX = var2.velocityX / 128.0;
        item.velocityY = var2.velocityY / 128.0;
        item.velocityZ = var2.velocityZ / 128.0;
    }

    @Override
    public void sendChat(String content) {
        this.networkHandler.sendPacket(new ChatMessagePacket(content));
    }

    @Override
    public void swingArm() {
        super.swingArm();
        this.networkHandler.sendPacket(new EntityAnimationPacket(this, 1));
    }
}
