package net.grug.minecraft.forge;

import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.forge.block.entity.GrugBlockEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * The whole-stack operations (#2439). The data id is kept in the stack's custom data component and
 * the name in its custom name component, so the game's copy, comparisons and save carry both. An
 * empty stack is this version's null.
 */
final class ForgeStacks implements GrugStacks {
    private static final String DATA = "GrugData";

    private final ForgeAdapter adapter;

    ForgeStacks(ForgeAdapter adapter) {
        this.adapter = adapter;
    }

    private static ItemStack orNull(ItemStack stack) {
        return stack.isEmpty() ? null : stack;
    }

    private static ItemStack copyOf(Object stack) {
        return ((ItemStack) stack).copy();
    }

    @Override
    public Object stackInSlot(Object blockEntity, int slot) {
        return orNull(((Container) blockEntity).getItem(slot));
    }

    @Override
    public void setStackInSlot(Object blockEntity, int slot, Object stack) {
        Container container = (Container) blockEntity;
        container.setItem(slot, copyOf(stack));
        container.setChanged();
    }

    @Override
    public String dataId(Object stack) {
        CustomData data = ((ItemStack) stack).get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;
        CompoundTag tag = data.copyTag();
        return tag.contains(DATA) ? tag.getString(DATA) : null;
    }

    @Override
    public void setDataId(Object stack, String id) {
        CustomData.update(
                DataComponents.CUSTOM_DATA, (ItemStack) stack, tag -> tag.putString(DATA, id));
    }

    @Override
    public String customName(Object stack) {
        Component name = ((ItemStack) stack).get(DataComponents.CUSTOM_NAME);
        return name == null ? null : name.getString();
    }

    @Override
    public void setCustomName(Object stack, String name) {
        if (name == null || name.isEmpty()) {
            ((ItemStack) stack).remove(DataComponents.CUSTOM_NAME);
        } else {
            ((ItemStack) stack).set(DataComponents.CUSTOM_NAME, Component.literal(name));
        }
    }

    @Override
    public boolean wear(Object stackObj, int amount) {
        ItemStack stack = (ItemStack) stackObj;
        boolean[] broke = {false};
        Level level = (Level) adapter.getLevel();
        stack.hurtAndBreak(amount, level.getRandom(), null, () -> broke[0] = true);
        if (broke[0]) {
            stack.shrink(1);
            stack.setDamageValue(0);
        }
        return broke[0];
    }

    @Override
    public String blockCustomName(Object blockEntity) {
        return blockEntity instanceof GrugBlockEntity grug ? grug.outputs().customName() : null;
    }

    @Override
    public Object heldStack(Object player) {
        return orNull(((Player) player).getMainHandItem());
    }

    @Override
    public Object cursorStack(Object player) {
        return orNull(((Player) player).containerMenu.getCarried());
    }

    @Override
    public void setCursorStack(Object player, Object stack) {
        Player target = (Player) player;
        target.containerMenu.setCarried(stack == null ? ItemStack.EMPTY : copyOf(stack));
        target.containerMenu.broadcastChanges();
    }

    @Override
    public Object inventoryStack(Object player, int slot) {
        return orNull(((Player) player).getInventory().items.get(slot));
    }

    @Override
    public int giveStack(Object player, Object stack) {
        ItemStack copy = copyOf(stack);
        ((Player) player).getInventory().add(copy);
        return copy.getCount();
    }

    @Override
    public int takeInventoryItems(Object player, int slot, int count) {
        return ((Player) player).getInventory().removeItem(slot, count).getCount();
    }

    @Override
    public Object copyStack(Object stack) {
        return copyOf(stack);
    }

    /**
     * This version loads its recipes from data packs, so an added one is put into the level's
     * recipe manager under an id of its own, in place of the one added before for the same input.
     */
    @Override
    public void addSmeltingRecipe(Object item, int damage, Object output, float experience) {
        RecipeManager recipes = ((Level) adapter.getLevel()).getRecipeManager();
        ResourceLocation key = BuiltInRegistries.ITEM.getKey((Item) item);
        ResourceLocation id =
                new ResourceLocation(
                        "grug",
                        "smelting/" + key.getNamespace() + "/" + key.getPath() + "_" + damage);
        List<RecipeHolder<?>> kept = new ArrayList<>();
        for (RecipeHolder<?> holder : recipes.getRecipes()) {
            if (!holder.id().equals(id)) kept.add(holder);
        }
        kept.add(
                new RecipeHolder<>(
                        id,
                        new SmeltingRecipe(
                                "",
                                CookingBookCategory.MISC,
                                Ingredient.of((Item) item),
                                copyOf(output),
                                experience,
                                200)));
        recipes.replaceRecipes(kept);
    }

    @Override
    public Object smeltResult(Object item, int damage) {
        Level level = (Level) adapter.getLevel();
        ItemStack input = new ItemStack((Item) item);
        input.setDamageValue(damage);
        return level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, new SimpleContainer(input), level)
                .map(recipe -> recipe.value().getResultItem(level.registryAccess()).copy())
                .orElse(null);
    }
}
